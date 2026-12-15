package com.example.util

import android.content.Context
import android.location.Geocoder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class AddressSuggestion(
    val description: String,
    val primaryText: String,
    val secondaryText: String,
    val placeId: String = "",
    val magicKey: String = "",
    val source: String = "google" // "google" or "arcgis"
)

data class GeocodedLocation(
    val latitude: Double,
    val longitude: Double,
    val formattedAddress: String,
    val source: String,
    val score: Double = 100.0
)

/**
 * High-precision address autocomplete & rooftop geocoding service.
 *
 * Priority order:
 * 1. Google Maps Places Autocomplete + Place Details / Geocoding API (when `MAPS_API_KEY` is set in Secrets).
 * 2. Esri ArcGIS World Geocoding Service (rooftop US street accuracy, zero-key fallback).
 * 3. OpenStreetMap Nominatim / Android system Geocoder fallback.
 */
object AddressAutocompleteService {

    private const val TAG = "AddressAutocomplete"

    private const val GOOGLE_AUTOCOMPLETE_URL = "https://maps.googleapis.com/maps/api/place/autocomplete/json"
    private const val GOOGLE_PLACE_DETAILS_URL = "https://maps.googleapis.com/maps/api/place/details/json"
    private const val GOOGLE_GEOCODE_URL = "https://maps.googleapis.com/maps/api/geocode/json"
    private const val ARCGIS_SUGGEST_URL = "https://geocode.arcgis.com/arcgis/rest/services/World/GeocodeServer/suggest"
    private const val ARCGIS_FIND_URL = "https://geocode.arcgis.com/arcgis/rest/services/World/GeocodeServer/findAddressCandidates"
    private const val NOMINATIM_URL = "https://nominatim.openstreetmap.org/search"

    // Default bias around Tampa Bay / Seffner depot
    const val DEFAULT_BIAS_LAT = 27.9506
    const val DEFAULT_BIAS_LON = -82.4572

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private val geocodeCache = ConcurrentHashMap<String, GeocodedLocation>()

    private val FUSED_STREET_SUFFIX_REGEX = Regex(
        """\b(Blvd|Ave|St|Dr|Rd|Ln|Ct|Cir|Way|Pl|Pkwy|Trl|Ter|Hwy|Loop|Run|Pass|Xing)([A-Z][a-z]{2,})"""
    )

    /**
     * Repairs common address formatting issues before geocoding — for example:
     * `"1827 Bayshore BlvdTampa, FL 33606"` -> `"1827 Bayshore Blvd, Tampa, FL 33606"`.
     */
    fun sanitizeAddress(raw: String): String {
        val trimmed = raw.trim().replace(Regex("""\s+"""), " ")
        if (trimmed.isEmpty()) return ""
        val splitFused = FUSED_STREET_SUFFIX_REGEX.replace(trimmed) { m ->
            "${m.groupValues[1]}, ${m.groupValues[2]}"
        }
        return splitFused
            .replace(Regex(""",\s*,"""), ",")
            .replace(Regex("""\s+,"""), ",")
            .trim()
    }

    /**
     * Returns true when coordinates are empty, zero, out-of-bounds, or still set to
     * legacy placeholder defaults.
     */
    fun isMissingOrDefaultCoordinate(lat: Double, lon: Double): Boolean {
        if (!lat.isFinite() || !lon.isFinite()) return true
        if (abs(lat) < 0.001 && abs(lon) < 0.001) return true
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return true
        // Legacy Tampa default fallback
        if (abs(lat - 27.9506) < 0.0005 && abs(lon - (-82.4572)) < 0.0005) return true
        return false
    }

    fun haversineMiles(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 3958.8
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    private fun urlEncode(v: String): String = URLEncoder.encode(v, "UTF-8")

    /**
     * Fetches live address suggestions while the user types.
     * Uses Google Places Autocomplete first when `MAPS_API_KEY` is configured, then
     * falls back seamlessly to ArcGIS World Geocoder Suggest.
     */
    suspend fun suggestAddresses(
        query: String,
        biasLat: Double = DEFAULT_BIAS_LAT,
        biasLon: Double = DEFAULT_BIAS_LON,
        limit: Int = 5
    ): List<AddressSuggestion> = withContext(Dispatchers.IO) {
        val clean = sanitizeAddress(query)
        if (clean.length < 3) return@withContext emptyList()

        val apiKey = RouteEtaService.resolveMapsApiKey()
        if (apiKey.isNotBlank()) {
            val googleResults = fetchGooglePlacesSuggestions(clean, apiKey, biasLat, biasLon, limit)
            if (googleResults.isNotEmpty()) return@withContext googleResults
        }

        fetchArcGisSuggestions(clean, biasLat, biasLon, limit)
    }

    /**
     * Resolves a selected [AddressSuggestion] to its exact rooftop coordinates & formatted address.
     */
    suspend fun resolveSuggestion(
        suggestion: AddressSuggestion,
        context: Context? = null
    ): GeocodedLocation? = withContext(Dispatchers.IO) {
        val apiKey = RouteEtaService.resolveMapsApiKey()
        if (suggestion.source == "google" && suggestion.placeId.isNotBlank() && apiKey.isNotBlank()) {
            val details = fetchGooglePlaceDetails(suggestion.placeId, apiKey)
            if (details != null) {
                geocodeCache[sanitizeAddress(details.formattedAddress).lowercase(Locale.US)] = details
                geocodeCache[sanitizeAddress(suggestion.description).lowercase(Locale.US)] = details
                return@withContext details
            }
        }
        if (suggestion.source == "arcgis" && suggestion.magicKey.isNotBlank()) {
            val hit = fetchArcGisGeocode(suggestion.description, suggestion.magicKey)
            if (hit != null) {
                geocodeCache[sanitizeAddress(hit.formattedAddress).lowercase(Locale.US)] = hit
                geocodeCache[sanitizeAddress(suggestion.description).lowercase(Locale.US)] = hit
                return@withContext hit
            }
        }
        geocodeAddress(suggestion.description, context)
    }

    /**
     * Geocodes a free-text street address with rooftop precision.
     * Priority: Google Maps Geocoding API -> ArcGIS World Geocoder -> Nominatim -> Android Geocoder.
     */
    suspend fun geocodeAddress(
        rawAddress: String,
        context: Context? = null,
        bypassCache: Boolean = false
    ): GeocodedLocation? = withContext(Dispatchers.IO) {
        val clean = sanitizeAddress(rawAddress)
        if (clean.length < 4) return@withContext null
        val cacheKey = clean.lowercase(Locale.US)
        if (!bypassCache) {
            geocodeCache[cacheKey]?.let { return@withContext it }
        }

        val apiKey = RouteEtaService.resolveMapsApiKey()
        if (apiKey.isNotBlank()) {
            val gHit = fetchGoogleGeocode(clean, apiKey)
            if (gHit != null) {
                geocodeCache[cacheKey] = gHit
                return@withContext gHit
            }
        }

        val arcHit = fetchArcGisGeocode(clean, null)
        if (arcHit != null) {
            geocodeCache[cacheKey] = arcHit
            return@withContext arcHit
        }

        val nomHit = fetchNominatimGeocode(clean)
        if (nomHit != null) {
            geocodeCache[cacheKey] = nomHit
            return@withContext nomHit
        }

        if (context != null) {
            val androidHit = fetchAndroidGeocoder(context, clean)
            if (androidHit != null) {
                geocodeCache[cacheKey] = androidHit
                return@withContext androidHit
            }
        }

        null
    }

    private fun fetchGooglePlacesSuggestions(
        query: String,
        apiKey: String,
        biasLat: Double,
        biasLon: Double,
        limit: Int
    ): List<AddressSuggestion> {
        return runCatching {
            val url = "$GOOGLE_AUTOCOMPLETE_URL?input=${urlEncode(query)}" +
                "&types=address" +
                "&components=country:us" +
                "&location=$biasLat,$biasLon&radius=80000" +
                "&key=${urlEncode(apiKey)}"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                val root = JSONObject(body)
                val status = root.optString("status")
                if (status != "OK") {
                    if (status != "ZERO_RESULTS") {
                        Log.w(TAG, "Google Places Autocomplete status=$status msg=${root.optString("error_message")}")
                    }
                    return emptyList()
                }
                val preds = root.optJSONArray("predictions") ?: return emptyList()
                buildList {
                    for (i in 0 until minOf(preds.length(), limit)) {
                        val item = preds.optJSONObject(i) ?: continue
                        val desc = item.optString("description").trim()
                        val placeId = item.optString("place_id").trim()
                        val sf = item.optJSONObject("structured_formatting")
                        val primary = sf?.optString("main_text")?.trim().orEmpty().ifBlank { desc }
                        val secondary = sf?.optString("secondary_text")?.trim().orEmpty()
                        if (desc.isNotBlank() && placeId.isNotBlank()) {
                            add(
                                AddressSuggestion(
                                    description = desc,
                                    primaryText = primary,
                                    secondaryText = secondary,
                                    placeId = placeId,
                                    source = "google"
                                )
                            )
                        }
                    }
                }
            }
        }.getOrElse { e ->
            Log.w(TAG, "Google Places Autocomplete failed: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchGooglePlaceDetails(
        placeId: String,
        apiKeyOverride: String? = null
    ): GeocodedLocation? = withContext(Dispatchers.IO) {
        val apiKey = apiKeyOverride?.trim()?.takeIf { it.isNotBlank() } ?: RouteEtaService.resolveMapsApiKey()
        if (placeId.isBlank() || apiKey.isBlank()) return@withContext null
        runCatching {
            val url = "$GOOGLE_PLACE_DETAILS_URL?place_id=${urlEncode(placeId)}" +
                "&fields=formatted_address,geometry/location" +
                "&key=${urlEncode(apiKey)}"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val root = JSONObject(resp.body?.string().orEmpty())
                if (root.optString("status") != "OK") return@withContext null
                val result = root.optJSONObject("result") ?: return@withContext null
                val loc = result.optJSONObject("geometry")?.optJSONObject("location") ?: return@withContext null
                val lat = loc.optDouble("lat", Double.NaN)
                val lon = loc.optDouble("lng", Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) return@withContext null
                val formatted = result.optString("formatted_address").trim()
                GeocodedLocation(
                    latitude = lat,
                    longitude = lon,
                    formattedAddress = formatted,
                    source = "google",
                    score = 100.0
                )
            }
        }.getOrNull()
    }

    private fun fetchGoogleGeocode(address: String, apiKey: String): GeocodedLocation? {
        return runCatching {
            val url = "$GOOGLE_GEOCODE_URL?address=${urlEncode(address)}&components=country:US&key=${urlEncode(apiKey)}"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val root = JSONObject(resp.body?.string().orEmpty())
                if (root.optString("status") != "OK") return null
                val results = root.optJSONArray("results") ?: return null
                val first = results.optJSONObject(0) ?: return null
                val loc = first.optJSONObject("geometry")?.optJSONObject("location") ?: return null
                val lat = loc.optDouble("lat", Double.NaN)
                val lon = loc.optDouble("lng", Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) return null
                val formatted = first.optString("formatted_address").trim().ifBlank { address }
                GeocodedLocation(
                    latitude = lat,
                    longitude = lon,
                    formattedAddress = formatted,
                    source = "google",
                    score = 100.0
                )
            }
        }.getOrNull()
    }

    private fun fetchArcGisSuggestions(
        query: String,
        biasLat: Double,
        biasLon: Double,
        limit: Int
    ): List<AddressSuggestion> {
        return runCatching {
            val url = "$ARCGIS_SUGGEST_URL?text=${urlEncode(query)}" +
                "&category=Address" +
                "&countryCode=USA" +
                "&location=$biasLon,$biasLat" +
                "&maxSuggestions=$limit" +
                "&f=json"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val root = JSONObject(resp.body?.string().orEmpty())
                val arr = root.optJSONArray("suggestions") ?: return emptyList()
                buildList {
                    for (i in 0 until minOf(arr.length(), limit)) {
                        val item = arr.optJSONObject(i) ?: continue
                        val text = item.optString("text").trim()
                        val magicKey = item.optString("magicKey").trim()
                        if (text.isBlank()) continue
                        val parts = text.split(",", limit = 2)
                        val primary = parts[0].trim()
                        val secondary = parts.getOrNull(1)?.trim().orEmpty()
                        add(
                            AddressSuggestion(
                                description = text,
                                primaryText = primary,
                                secondaryText = secondary,
                                magicKey = magicKey,
                                source = "arcgis"
                            )
                        )
                    }
                }
            }
        }.getOrElse { e ->
            Log.w(TAG, "ArcGIS suggest failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchArcGisGeocode(address: String, magicKey: String?): GeocodedLocation? {
        return runCatching {
            val sb = StringBuilder(ARCGIS_FIND_URL)
                .append("?SingleLine=").append(urlEncode(address))
                .append("&countryCode=USA")
                .append("&maxLocations=1")
                .append("&outFields=Match_addr,Addr_type")
                .append("&f=json")
            if (!magicKey.isNullOrBlank()) {
                sb.append("&magicKey=").append(urlEncode(magicKey))
            }
            val req = Request.Builder().url(sb.toString()).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val root = JSONObject(resp.body?.string().orEmpty())
                val candidates = root.optJSONArray("candidates") ?: return null
                val first = candidates.optJSONObject(0) ?: return null
                val score = first.optDouble("score", 0.0)
                if (score < 70.0) return null
                val loc = first.optJSONObject("location") ?: return null
                val lat = loc.optDouble("y", Double.NaN)
                val lon = loc.optDouble("x", Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) return null
                val formatted = first.optString("address").trim().ifBlank { address }
                GeocodedLocation(
                    latitude = lat,
                    longitude = lon,
                    formattedAddress = formatted,
                    source = "arcgis",
                    score = score
                )
            }
        }.getOrNull()
    }

    private fun fetchNominatimGeocode(address: String): GeocodedLocation? {
        return runCatching {
            val url = "$NOMINATIM_URL?format=json&limit=1&countrycodes=us&q=${urlEncode(address)}"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "RainbowPoolsPro/1.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty().trim()
                if (!body.startsWith("[")) return null
                val arr = org.json.JSONArray(body)
                val first = arr.optJSONObject(0) ?: return null
                val lat = first.optString("lat").toDoubleOrNull() ?: return null
                val lon = first.optString("lon").toDoubleOrNull() ?: return null
                GeocodedLocation(
                    latitude = lat,
                    longitude = lon,
                    formattedAddress = first.optString("display_name").ifBlank { address },
                    source = "nominatim",
                    score = 80.0
                )
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private suspend fun fetchAndroidGeocoder(context: Context, address: String): GeocodedLocation? {
        return runCatching {
            if (!Geocoder.isPresent()) return null
            val geocoder = Geocoder(context, Locale.US)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine<GeocodedLocation?> { cont ->
                    geocoder.getFromLocationName(address, 1) { list ->
                        val hit = list.firstOrNull()
                        if (cont.isActive) {
                            cont.resume(
                                hit?.let {
                                    GeocodedLocation(
                                        latitude = it.latitude,
                                        longitude = it.longitude,
                                        formattedAddress = it.getAddressLine(0) ?: address,
                                        source = "android-geocoder",
                                        score = 85.0
                                    )
                                }
                            )
                        }
                    }
                }
            } else {
                val hit = geocoder.getFromLocationName(address, 1)?.firstOrNull() ?: return null
                GeocodedLocation(
                    latitude = hit.latitude,
                    longitude = hit.longitude,
                    formattedAddress = hit.getAddressLine(0) ?: address,
                    source = "android-geocoder",
                    score = 85.0
                )
            }
        }.getOrNull()
    }
}
