/* Rainbow Pools Admin Dashboard — Offline & Performance Service Worker */
const SW_VERSION = "rp-dashboard-v52";
const APP_SHELL_CACHE = `${SW_VERSION}-shell`;
const STATIC_RUNTIME_CACHE = `${SW_VERSION}-static`;
const MAP_TILE_CACHE = `${SW_VERSION}-tiles`;
const ACTIVE_CACHES = new Set([APP_SHELL_CACHE, STATIC_RUNTIME_CACHE, MAP_TILE_CACHE]);

const CORE_SHELL_ASSETS = [
  "./",
  "./index.html",
  "./manifest.webmanifest",
  "./icon.svg",
  "./leaflet.css",
  "./leaflet.js"
];

const MAX_TILE_ENTRIES = 180;
const NAV_NETWORK_TIMEOUT_MS = 10000;

function isApiOrDynamicRequest(request, url) {
  if (request.method !== "GET") return true;
  if (url.protocol !== "http:" && url.protocol !== "https:") return true;
  if (request.headers.has("Authorization") || request.headers.has("X-RP-Local-Token")) return true;

  // Never cache local Android Wi-Fi sync APIs, auth endpoints, or SSL setup scripts
  if (url.origin === self.location.origin) {
    if (
      url.pathname.startsWith("/api/") ||
      url.pathname.startsWith("/.netlify/") ||
      url.pathname === "/ssl-setup" ||
      url.pathname === "/sw.js" ||
      url.pathname === "/portal" ||
      url.pathname.startsWith("/portal/") ||
      url.pathname === "/customer-portal.html" ||
      url.pathname === "/platform-admin.html"
    ) {
      return true;
    }
  }

  // Never cache live Firebase Auth / Firestore / Cloud API traffic
  const host = url.hostname.toLowerCase();
  if (
    host.endsWith("firestore.googleapis.com") ||
    host.endsWith("identitytoolkit.googleapis.com") ||
    host.endsWith("securetoken.googleapis.com") ||
    host.endsWith("firebaseinstallations.googleapis.com") ||
    host === "nominatim.openstreetmap.org" ||
    host === "api.open-meteo.com" ||
    host === "api.weather.gov" ||
    host === "mesonet.agron.iastate.edu"
  ) {
    return true;
  }
  return false;
}

function isMapTileUrl(url) {
  const host = url.hostname.toLowerCase();
  return (
    host.includes("arcgisonline.com") ||
    host.includes("tile.openstreetmap.org")
  );
}

function isImmutableThirdPartyAsset(url) {
  const host = url.hostname.toLowerCase();
  return (
    host === "fonts.googleapis.com" ||
    host === "fonts.gstatic.com" ||
    (host === "www.gstatic.com" && url.pathname.startsWith("/firebasejs/")) ||
    host === "unpkg.com"
  );
}

function isSameOriginStaticAsset(url) {
  if (url.origin !== self.location.origin) return false;
  return (
    url.pathname.endsWith(".css") ||
    url.pathname.endsWith(".js") ||
    url.pathname.endsWith(".svg") ||
    url.pathname.endsWith(".png") ||
    url.pathname.endsWith(".jpg") ||
    url.pathname.endsWith(".jpeg") ||
    url.pathname.endsWith(".webp") ||
    url.pathname.endsWith(".woff2") ||
    url.pathname.endsWith(".webmanifest") ||
    url.pathname.startsWith("/assets/")
  );
}

async function trimCache(cacheName, maxEntries) {
  try {
    const cache = await caches.open(cacheName);
    const keys = await cache.keys();
    if (keys.length <= maxEntries) return;
    const excess = keys.length - maxEntries;
    for (let i = 0; i < excess; i++) {
      await cache.delete(keys[i]);
    }
  } catch {
    // Ignore storage quota / trim errors
  }
}

function fetchWithTimeout(request, timeoutMs) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error("SW_NETWORK_TIMEOUT")), timeoutMs);
    fetch(request, { cache: "no-cache" })
      .then(response => {
        clearTimeout(timer);
        resolve(response);
      })
      .catch(err => {
        clearTimeout(timer);
        reject(err);
      });
  });
}

self.addEventListener("install", event => {
  event.waitUntil(
    (async () => {
      const cache = await caches.open(APP_SHELL_CACHE);
      await Promise.allSettled(
        CORE_SHELL_ASSETS.map(async assetPath => {
          try {
            const req = new Request(assetPath, { cache: "reload" });
            const res = await fetch(req);
            if (res && res.ok) {
              await cache.put(assetPath, res.clone());
            }
          } catch {
            // Allow install to succeed even if a single optional asset is unreachable
          }
        })
      );
      await self.skipWaiting();
    })()
  );
});

self.addEventListener("activate", event => {
  event.waitUntil(
    (async () => {
      const names = await caches.keys();
      const shellCache = await caches.open(APP_SHELL_CACHE);
      const hasFreshShell = Boolean(await shellCache.match("./index.html"));
      if (!hasFreshShell) {
        const prevShellNames = names.filter(n => n.startsWith("rp-dashboard-") && n.endsWith("-shell") && n !== APP_SHELL_CACHE);
        for (const oldName of prevShellNames) {
          try {
            const oldCache = await caches.open(oldName);
            const oldIndex = (await oldCache.match("./index.html")) || (await oldCache.match("./"));
            if (oldIndex) {
              await shellCache.put("./index.html", oldIndex.clone());
              await shellCache.put("./", oldIndex.clone());
              break;
            }
          } catch {}
        }
      }
      await Promise.all(
        names
          .filter(name => name.startsWith("rp-dashboard-") && !ACTIVE_CACHES.has(name))
          .map(name => caches.delete(name))
      );
      await self.clients.claim();
    })()
  );
});

self.addEventListener("fetch", event => {
  const request = event.request;
  let url;
  try {
    url = new URL(request.url);
  } catch {
    return;
  }

  if (isApiOrDynamicRequest(request, url)) {
    return;
  }

  // 1. HTML Navigations: Network-First with fast 2.5s timeout fallback to cached app shell
  if (request.mode === "navigate" || (url.origin === self.location.origin && (url.pathname === "/" || url.pathname === "/index.html"))) {
    event.respondWith(
      (async () => {
        const shellCache = await caches.open(APP_SHELL_CACHE);
        try {
          const networkResponse = await fetchWithTimeout(request, NAV_NETWORK_TIMEOUT_MS);
          if (networkResponse && networkResponse.ok && networkResponse.type === "basic") {
            shellCache.put("./index.html", networkResponse.clone()).catch(() => {});
            shellCache.put("./", networkResponse.clone()).catch(() => {});
          }
          return networkResponse;
        } catch {
          const cached =
            (await shellCache.match(request, { ignoreSearch: true })) ||
            (await shellCache.match("./index.html")) ||
            (await shellCache.match("./"));
          if (cached) return cached;
          return new Response(
            `<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Rainbow Pools Offline</title><style>body{font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;background:#081428;color:#e2e8f0;margin:0;padding:32px;line-height:1.55}.card{max-width:620px;margin:24px auto;background:#0f1d35;border:1px solid #243b61;border-radius:16px;padding:24px;box-shadow:0 20px 45px rgba(0,0,0,.35)}h2{margin:0 0 10px;color:#fff;font-size:22px}p{color:#cbd5e1;font-size:14px;margin:0 0 12px}.tip{background:#091122;border:1px solid #1e3a5f;border-radius:10px;padding:12px 14px;font-size:13px;color:#7dd3fc;margin:14px 0}.btns{display:flex;flex-wrap:wrap;gap:10px;margin-top:16px}button,a.btn{display:inline-block;padding:10px 15px;border-radius:10px;font-weight:700;font-size:13px;text-decoration:none;border:none;cursor:pointer;background:#0284c7;color:#fff}a.btn.green{background:#059669}button.alt,a.btn.alt{background:#1e293b;border:1px solid #334155;color:#e2e8f0}</style></head><body><div class="card"><h2>Rainbow Pools Offline</h2><p>The dashboard could not reach your Android phone or the internet, and no cached copy was found yet.</p><div class="tip"><strong>Just uninstalled &amp; reinstalled the app?</strong><br>Reinstalling generates a new local HTTPS certificate and security token on your phone. Open the HTTP link below (port 8765) to re-trust the new certificate or connect right away, or reset this browser's offline cache.</div><div class="btns"><a id="btn-http-ssl" class="btn green" href="#">Re-Trust Phone SSL (:8765)</a><a id="btn-http-open" class="btn" href="#">Open HTTP Portal (:8765)</a><button id="btn-reset-sw" class="alt" type="button">Reset Offline Cache &amp; Retry</button><button class="alt" type="button" onclick="location.reload()">Retry Now</button></div></div><script>(function(){var h=location.hostname;var p=Number(location.port)||8766;var hp=(location.protocol==="https:"&&p>1)?(p-1):8765;var base="http://"+h+":"+hp;document.getElementById("btn-http-ssl").href=base+"/ssl-setup";document.getElementById("btn-http-open").href=base+"/";document.getElementById("btn-reset-sw").addEventListener("click",async function(){try{if(navigator.serviceWorker){var regs=await navigator.serviceWorker.getRegistrations();await Promise.all(regs.map(function(r){return r.unregister();}));}if(window.caches){var ks=await caches.keys();await Promise.all(ks.map(function(k){return caches.delete(k);}));}}catch(e){}location.reload();});})();</script></body></html>`,
            { status: 503, headers: { "Content-Type": "text/html; charset=utf-8" } }
          );
        }
      })()
    );
    return;
  }

  // 2. Same-origin static assets (CSS, JS, SVG, manifest, bundled images): Stale-While-Revalidate
  if (isSameOriginStaticAsset(url)) {
    event.respondWith(
      (async () => {
        const cache = await caches.open(APP_SHELL_CACHE);
        const cached = await cache.match(request, { ignoreSearch: true });
        const networkPromise = fetch(request)
          .then(response => {
            if (response && response.ok && (response.type === "basic" || response.type === "cors")) {
              cache.put(request, response.clone()).catch(() => {});
            }
            return response;
          })
          .catch(() => null);
        return cached || (await networkPromise) || new Response("", { status: 504 });
      })()
    );
    return;
  }

  // 3. Versioned third-party assets (Google Fonts, Firebase JS SDK, Leaflet CDN): Cache-First
  if (isImmutableThirdPartyAsset(url)) {
    event.respondWith(
      (async () => {
        const cache = await caches.open(STATIC_RUNTIME_CACHE);
        const cached = await cache.match(request);
        if (cached) return cached;
        try {
          const response = await fetch(request);
          if (response && (response.ok || response.type === "opaque")) {
            cache.put(request, response.clone()).catch(() => {});
          }
          return response;
        } catch {
          return new Response("", { status: 504 });
        }
      })()
    );
    return;
  }

  // 4. Map tiles: Cache-First with bounded storage
  if (isMapTileUrl(url)) {
    event.respondWith(
      (async () => {
        const cache = await caches.open(MAP_TILE_CACHE);
        const cached = await cache.match(request);
        if (cached) return cached;
        try {
          const response = await fetch(request);
          if (response && (response.ok || response.type === "opaque")) {
            await cache.put(request, response.clone());
            trimCache(MAP_TILE_CACHE, MAX_TILE_ENTRIES);
          }
          return response;
        } catch {
          return new Response("", { status: 504 });
        }
      })()
    );
  }
});

self.addEventListener("message", event => {
  const data = event.data || {};
  const reply = payload => {
    if (event.ports && event.ports[0]) {
      event.ports[0].postMessage(payload);
    } else if (event.source && typeof event.source.postMessage === "function") {
      event.source.postMessage(payload);
    }
  };

  if (data.type === "SKIP_WAITING") {
    self.skipWaiting();
    reply({ ok: true, type: "SKIP_WAITING" });
    return;
  }

  if (data.type === "CLEAR_CACHES") {
    event.waitUntil(
      (async () => {
        const names = await caches.keys();
        await Promise.all(
          names.filter(n => n.startsWith("rp-dashboard-")).map(n => caches.delete(n))
        );
        const shellCache = await caches.open(APP_SHELL_CACHE);
        await Promise.allSettled(
          CORE_SHELL_ASSETS.map(async assetPath => {
            const res = await fetch(new Request(assetPath, { cache: "reload" }));
            if (res && res.ok) await shellCache.put(assetPath, res.clone());
          })
        );
        reply({ ok: true, type: "CLEAR_CACHES", version: SW_VERSION });
      })()
    );
    return;
  }

  if (data.type === "GET_CACHE_STATS") {
    event.waitUntil(
      (async () => {
        const countOf = async name => {
          try {
            const c = await caches.open(name);
            return (await c.keys()).length;
          } catch {
            return 0;
          }
        };
        const [shellCount, staticCount, tileCount] = await Promise.all([
          countOf(APP_SHELL_CACHE),
          countOf(STATIC_RUNTIME_CACHE),
          countOf(MAP_TILE_CACHE)
        ]);
        reply({
          ok: true,
          type: "GET_CACHE_STATS",
          version: SW_VERSION,
          shellCount,
          staticCount,
          tileCount
        });
      })()
    );
  }
});
