package com.example.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Resolves and caches clean, real commercial pool chemical product packaging images.
 *
 * Known pool chemical SKUs resolve immediately to curated, verified white-background
 * retail product photos (with a verified secondary fallback URL), while unrecognized
 * custom SKUs fall back to Bing product image search backed by in-memory and
 * SharedPreferences caching.
 */
object ChemicalProductImageResolver {

    private const val PREFS_NAME = "chemical_product_images_v2"
    private const val KEY_PREFIX_URL = "url_"
    private const val KEY_PREFIX_TS = "ts_"
    private const val POSITIVE_TTL_MS = 30L * 24L * 60L * 60L * 1000L // 30 days
    private const val NEGATIVE_TTL_MS = 2L * 60L * 60L * 1000L // 2 hours

    private val memoryCache = ConcurrentHashMap<String, String>()
    private val negativeCache = ConcurrentHashMap<String, Long>()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val bingThumbRegex = Regex(
        """https://tse[0-9]\.mm\.bing\.net/th(?:/id/[^"'\\\s<>]+|\?id=OIP\.[^"'\\\s<>]+)"""
    )
    private val bingMediaUrlRegex = Regex(
        """&quot;turl&quot;:&quot;(https://[^"<>]+?)&quot;|"turl":"(https://[^"<>]+?)""""
    )

    // Verified white-background commercial pool chemical product packaging URLs
    private val URLS_LIQUID_CHLORINE = listOf(
        "https://i5.walmartimages.com/seo/Pool-Essentials-Chlorinating-Liquid-for-Swimming-Pools-1-Gallon_4e23871c-32bf-43de-a425-055fee33d915.05789ea9762c5e0efa2af6695013ae55.jpeg?odnHeight=256&odnWidth=256&odnBg=FFFFFF",
        "https://tricorbraun.ca/content/images/thumbs/0014749_25-gallon-10-liter-translucent-yellow-hdpe-rt-series-chlorine-jug-63-mm-neck-finish-square-base.jpeg"
    )
    private val URLS_MURIATIC_ACID = listOf(
        "https://i5.walmartimages.com/asr/7c99a480-fca1-4a2c-9013-067876614298.6f5718df9bbea702de3fd8d0be516530.jpeg?odnHeight=256&odnWidth=256&odnBg=FFFFFF",
        "https://i5.walmartimages.com/seo/Transchem-Muriatic-Acid-1-gal-Liquid_ea49e3cf-ba70-446f-a096-7dabe24cc768.4e4e7d2a4f4da24313e9c359d0c1eb1f.jpeg?odnHeight=256&odnWidth=256&odnBg=FFFFFF"
    )
    private val URLS_TRICHLOR_TABS = listOf(
        "https://i5.walmartimages.com/seo/Swim-3-Inch-Stabilized-Chlorine-Tablets-Sanitizing-Swimming-Pools-Individually-Wrapped-Slow-Dissolving-90-Available-Chlorine-Tri-Chlor-50-Pounds-C305_b25f9054-5760-4c27-b54b-5282bd16d70d.215667055381c5b605a8691b7e42f25c.jpeg?odnHeight=256&odnWidth=256&odnBg=FFFFFF",
        "https://shastapoolsupply.com/cdn/shop/files/sunchlorinetabs_1.png"
    )
    private val URLS_CAL_HYPO_SHOCK = listOf(
        "https://poolife.com/wp-content/uploads/sites/8/2022/01/22405-a-plf-turbo-shk-1lb-front.png",
        "https://hthpools.com/cdn/shop/files/hth-pool-shock-13.3oz_1946x.webp?v=1789567023"
    )
    private val URLS_SODIUM_BICARB = listOf(
        "https://i5.walmartimages.com/seo/In-The-Swim-Alkalinity-Increaser-Swimming-Pools-Raises-Alkalinity-Balances-pH-Levels-Swimming-Pool-Water-100-Sodium-Bicarbonate-50-Pounds-Y7340_391eb18c-219a-4e87-a0ed-a0c39ea28ec2.cf6d87a7837b66f9e9e0ff76bca9d502.jpeg?odnHeight=256&odnWidth=256&odnBg=FFFFFF",
        "https://www.ahperformance.com/wp-content/uploads/2024/01/product-imagespool-pack.jpg.jpg"
    )
    private val URLS_POOL_SALT = listOf(
        "https://i5.walmartimages.com/seo/Morton-Professional-Quick-Dissolving-Pool-Salt-40-lbs_277d8df6-ea2b-46f6-9e36-7723746f71ad.ae34231826458a66d649d2f68c90fbf4.jpeg?odnHeight=256&odnWidth=256&odnBg=FFFFFF"
    )
    private val URLS_POLY_ALGAECIDE = listOf(
        "https://i5.walmartimages.com/seo/ProTeam-Polyquat-60-1-qt_ece95c20-1164-48e8-846e-e2bb817a7a1a.b86f5664b57cf227a376ed798b45f286.jpeg?odnHeight=256&odnWidth=256&odnBg=FFFFFF"
    )
    private val URLS_SODA_ASH = listOf(
        "https://i5.walmartimages.com/asr/ce6b9d51-7635-4366-b95e-2e8c8b706518.f1b86b4fd3f94f9b9ff38b5c5b015e9e.jpeg?odnHeight=256&odnWidth=256&odnBg=FFFFFF",
        "https://i5.walmartimages.com/seo/HTH-Pool-Care-pH-up-Powder-4-lb-Pool-Chemical-pH-Increaser-to-Balance-Chemistry-and-Improve-Water-Clarity_baed0a82-e570-4a35-8ae0-16ef2bb99118.d49ec66ddf18f18098d95ac71072d65c.jpeg?odnHeight=256&odnWidth=256&odnBg=FFFFFF"
    )
    private val URLS_SURFACE_MAGIC = listOf(
        "https://www.thepoolsupplywarehouse.com/cdn/shop/products/Jack_sMagicSurfaceMagic-2oz.-JMSURFACE02.jpg",
        "https://media.poolwarehouse.com/wp-content/uploads/2022/06/Jacks-Magic-Surface-Magic-2oz-Bottle.jpg"
    )
    private val URLS_STABILIZER = listOf(
        "https://i5.walmartimages.com/dfw/84bce68-ff48/k2-_10c47931-e940-4c48-a905-b26f37fcab52.v1.webp?odnHeight=256&odnWidth=256&odnBg=FFFFFF"
    )
    private val URLS_CALCIUM_HARDNESS = listOf(
        "https://hthpools.com/cdn/shop/files/hth-pool-hardness-increaser-4lb_1946x.webp?v=1789660385"
    )
    private val URLS_PHOSPHATE_REMOVER = listOf(
        "https://i5.walmartimages.com/seo/Orenda-PR-10000-QT-Phosphate-Remover-Concentrate-1-Quart_e6ac2c98-e815-41f2-89bf-0acb5481c654.5f0be167fd1fbd606d86215903379e40.jpeg?odnHeight=256&odnWidth=256&odnBg=FFFFFF",
        "https://poolsupplies.nyc3.cdn.digitaloceanspaces.com/media/7d1c4169875074f6678272c282ed3708.450x450.jpg"
    )
    private val URLS_CLARIFIER = listOf(
        "https://i5.walmartimages.com/asr/82430051-b590-4f53-bf44-f713e02fde04_1.ca8168b126fd50fc0f2ad1b0df223fda.jpeg?odnHeight=256&odnWidth=256&odnBg=FFFFFF"
    )

    fun normalizeCacheKey(name: String, category: String = ""): String {
        val cleanName = name.trim().lowercase(Locale.US)
            .replace(Regex("""[^a-z0-9]+"""), "_")
            .trim('_')
        val cleanCat = category.trim().lowercase(Locale.US)
            .replace(Regex("""[^a-z0-9]+"""), "_")
            .trim('_')
        return if (cleanName.isNotEmpty()) cleanName else cleanCat.ifEmpty { "pool_chemical" }
    }

    /**
     * Returns verified primary + fallback retail product packaging URLs for known commercial
     * pool chemicals, or an empty list for unrecognized custom SKUs.
     */
    fun resolveCuratedProductImageUrls(name: String, category: String = ""): List<String> {
        val n = name.trim().lowercase(Locale.US)
        val c = category.trim().lowercase(Locale.US)
        if (n.isEmpty() && c.isEmpty()) return emptyList()
        return when {
            n.contains("surface magic") || n.contains("jck-50-806") || n.contains("jack's magic") || n.contains("jacks magic") ->
                URLS_SURFACE_MAGIC
            n.contains("cyanuric") || n.contains("stabilizer") || Regex("""\bcya\b""").containsMatchIn(n) ->
                URLS_STABILIZER
            n.contains("muriatic") || n.contains("aaa-50-8602") || (n.contains("acid") && !n.contains("cyanuric")) ->
                URLS_MURIATIC_ACID
            n.contains("trichlor") || n.contains("tablet") || n.contains("tabs") || n.contains("puck") ->
                URLS_TRICHLOR_TABS
            n.contains("shock") || n.contains("cal-hypo") || n.contains("cal hypo") || n.contains("calcium hypochlorite") ->
                URLS_CAL_HYPO_SHOCK
            n.contains("liquid chlorine") || n.contains("chlorinating liquid") || n.contains("sodium hypochlorite") ||
                (n.contains("chlorine") && (n.contains("12.5") || n.contains("10%") || n.contains("gal") || n.contains("bleach"))) ||
                n == "chlorine" ->
                URLS_LIQUID_CHLORINE
            n.contains("bicarb") || n.contains("baking soda") || n.contains("alkalinity") ->
                URLS_SODIUM_BICARB
            n.contains("soda ash") || n.contains("ph up") || n.contains("ph increaser") || n.contains("sodium carbonate") ->
                URLS_SODA_ASH
            n.contains("salt") || n.contains("sps-40") || n.contains("aaa-50-3460") || c.contains("salt") ->
                URLS_POOL_SALT
            n.contains("algaecide") || n.contains("algicide") || n.contains("polyquat") || n.contains("poly 60") || c.contains("algaecide") ->
                URLS_POLY_ALGAECIDE
            n.contains("calcium") || n.contains("hardness") ->
                URLS_CALCIUM_HARDNESS
            n.contains("phosphate") || n.contains("pr-10000") || n.contains("pr10000") || n.contains("phosfree") ->
                URLS_PHOSPHATE_REMOVER
            n.contains("clarifier") ->
                URLS_CLARIFIER
            else -> emptyList()
        }
    }

    fun getCuratedFallbackUrl(name: String, category: String = ""): String? {
        return resolveCuratedProductImageUrls(name, category).getOrNull(1)
    }

    fun buildSearchQuery(name: String, category: String = ""): String {
        val raw = name.trim()
        val lower = raw.lowercase(Locale.US)
        if (raw.isEmpty()) return "swimming pool chemical bottle product white background"
        return when {
            lower.contains("liquid chlorine") || (lower.contains("chlorine") && lower.contains("12.5")) ->
                "liquid pool chlorine 12.5 gallon jug product"
            lower.contains("trichlor") || lower.contains("tablet") || lower.contains("tabs") || lower.contains("puck") ->
                "3 inch trichlor pool chlorine tablets 50lb bucket product"
            lower.contains("muriatic") || (lower.contains("acid") && !lower.contains("cyanuric")) ->
                "muriatic acid pool 1 gallon bottle product"
            lower.contains("shock") || lower.contains("cal-hypo") || lower.contains("cal hypo") ->
                "cal hypo 73 pool shock 1 lb bag product"
            lower.contains("bicarb") || lower.contains("baking soda") ->
                "sodium bicarbonate pool alkalinity increaser 50lb bag product"
            lower.contains("salt") ->
                "morton pool salt 40 lb bag product"
            lower.contains("algaecide") || lower.contains("algicide") || lower.contains("polyquat") ->
                "polyquat 60 swimming pool algaecide bottle product"
            lower.contains("stabilizer") || lower.contains("cyanuric") || lower.contains("cya") ->
                "pool stabilizer cyanuric acid container product"
            lower.contains("soda ash") || lower.contains("ph up") ->
                "pool soda ash ph increaser container product"
            lower.contains("calcium") && lower.contains("hard") ->
                "pool calcium hardness increaser bucket product"
            lower.contains("phosphate") ->
                "orenda pr-10000 pool phosphate remover bottle product"
            lower.contains("clarifier") ->
                "swimming pool water clarifier bottle product"
            lower.contains("surface magic") ->
                "Jacks Magic Surface Magic 2oz bottle product"
            else -> {
                val cleaned = raw.replace(Regex("""["'()]+"""), " ").replace(Regex("""\s+"""), " ").trim()
                val suffix = if (lower.contains("pool")) "bottle product white background" else "swimming pool chemical product bottle white background"
                "$cleaned $suffix"
            }
        }
    }

    fun getCachedUrl(context: Context, name: String, category: String = ""): String? {
        val key = normalizeCacheKey(name, category)
        memoryCache[key]?.takeIf { it.startsWith("https://") }?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_PREFIX_URL + key, null)?.trim().orEmpty()
        val storedTs = prefs.getLong(KEY_PREFIX_TS + key, 0L)
        if (stored.startsWith("https://") && (System.currentTimeMillis() - storedTs) < POSITIVE_TTL_MS) {
            memoryCache[key] = stored
            return stored
        }
        return resolveCuratedProductImageUrls(name, category).firstOrNull()
    }

    fun saveCustomUrl(context: Context, name: String, category: String = "", url: String) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://")) return
        val key = normalizeCacheKey(name, category)
        memoryCache[key] = cleanUrl
        negativeCache.remove(key)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PREFIX_URL + key, cleanUrl)
            .putLong(KEY_PREFIX_TS + key, System.currentTimeMillis())
            .apply()
    }

    suspend fun resolveProductImageUrl(
        context: Context,
        name: String,
        category: String = "",
        forceRefresh: Boolean = false
    ): String? {
        val curatedPrimary = resolveCuratedProductImageUrls(name, category).firstOrNull()
        val key = normalizeCacheKey(name, category)
        if (!forceRefresh) {
            getCachedUrl(context, name, category)?.let { return it }
            val failedAt = negativeCache[key]
            if (failedAt != null && (System.currentTimeMillis() - failedAt) < NEGATIVE_TTL_MS) {
                return null
            }
        } else if (!curatedPrimary.isNullOrBlank()) {
            return curatedPrimary
        }

        if (!curatedPrimary.isNullOrBlank()) {
            return curatedPrimary
        }

        val query = buildSearchQuery(name, category)
        val resolved = withContext(Dispatchers.IO) {
            fetchFromBingImages(query)
        }

        if (!resolved.isNullOrBlank() && resolved.startsWith("https://")) {
            saveCustomUrl(context, name, category, resolved)
            return resolved
        } else {
            negativeCache[key] = System.currentTimeMillis()
            return null
        }
    }

    private fun fetchFromBingImages(query: String): String? {
        return runCatching {
            val encoded = Uri.encode(query)
            val url = "https://www.bing.com/images/async?q=$encoded&first=0&count=6&mmasync=1"
            val req = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string().orEmpty()
                extractBingThumbnailUrl(body)
            }
        }.getOrNull()
    }

    internal fun extractBingThumbnailUrl(html: String): String? {
        if (html.isBlank()) return null
        val turlMatch = bingMediaUrlRegex.find(html)
        val rawTurl = turlMatch?.groups?.get(1)?.value ?: turlMatch?.groups?.get(2)?.value
        if (!rawTurl.isNullOrBlank()) {
            val cleaned = rawTurl
                .replace("&amp;", "&")
                .replace("\\u0026", "&")
                .replace("\\/", "/")
                .trim()
            if (cleaned.startsWith("https://")) return cleaned
        }
        val directMatch = bingThumbRegex.find(html)?.value
        if (!directMatch.isNullOrBlank()) {
            return directMatch
                .replace("&amp;", "&")
                .replace("\\u0026", "&")
                .trim()
        }
        return null
    }
}
