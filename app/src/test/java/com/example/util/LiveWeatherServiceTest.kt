package com.example.util

import com.example.data.model.Customer
import com.example.ui.components.buildInteractiveRadarHtml
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class LiveWeatherServiceTest {

    @Test
    fun parseNwsAlerts_filtersTestAlertsAndSortsMajorSeverityFirst() {
        val sampleJson = JSONObject(
            """
            {
              "features": [
                {
                  "id": "alert-test",
                  "properties": {
                    "status": "Test",
                    "event": "Test Tornado Warning",
                    "severity": "Extreme",
                    "headline": "Do not display"
                  }
                },
                {
                  "id": "alert-mod",
                  "properties": {
                    "status": "Actual",
                    "event": "Heat Advisory",
                    "severity": "Moderate",
                    "headline": "Heat index values up to 108 expected.",
                    "instruction": "Hydrate frequently on poolside routes.",
                    "areaDesc": "Hillsborough County",
                    "expires": "2026-11-24T22:00:00-05:00"
                  }
                },
                {
                  "id": "alert-sev",
                  "properties": {
                    "status": "Actual",
                    "event": "Severe Thunderstorm Warning",
                    "severity": "Severe",
                    "headline": "60 mph wind gusts and cloud-to-ground lightning.",
                    "instruction": "Move indoors immediately away from metal poles.",
                    "areaDesc": "Seffner; Brandon; Tampa",
                    "ends": "2026-11-24T17:30:00-05:00"
                  }
                }
              ]
            }
            """.trimIndent()
        )

        val parsed = LiveWeatherService.parseNwsAlerts(sampleJson)
        assertEquals(2, parsed.size)
        assertEquals("Severe Thunderstorm Warning", parsed[0].event)
        assertEquals(WeatherAlertSeverity.SEVERE, parsed[0].severity)
        assertTrue(parsed[0].isMajor)
        assertEquals("Heat Advisory", parsed[1].event)
        assertEquals(WeatherAlertSeverity.MODERATE, parsed[1].severity)
        assertTrue(parsed[1].isMajor)
    }

    @Test
    fun formatGreetingWithDate_andWmoDescriptions_areFormattedCleanly() {
        val greeting = LiveWeatherService.formatGreetingWithDate()
        assertTrue(
            "Greeting should include morning/afternoon/evening and bullet separator",
            greeting.contains(" • ") && (
                greeting.startsWith("Good Morning") ||
                    greeting.startsWith("Good Afternoon") ||
                    greeting.startsWith("Good Evening")
                )
        )
        val (stormLabel, stormEmoji) = LiveWeatherService.describeWmoCode(95, true)
        assertEquals("Thunderstorm", stormLabel)
        assertEquals("⛈️", stormEmoji)
    }

    @Test
    fun buildInteractiveRadarHtml_includesLeafletNoaaNexradEsriAndRouteStops() {
        val stop = Customer(
            id = "c1",
            name = "Test Pool",
            address = "123 Pool Way, Seffner, FL",
            phone = "813-555-0100",
            email = "pool@example.com",
            latitude = 27.99,
            longitude = -82.28,
            serviceDayOfWeek = "Monday"
        )
        val html = buildInteractiveRadarHtml(
            centerLat = 27.9897,
            centerLon = -82.2789,
            locationLabel = "Seffner / Tampa Bay, FL",
            routeStops = listOf(stop),
            isDark = true
        )
        assertTrue(html.contains("./leaflet.js"))
        assertTrue(html.contains("https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0/"))
        assertTrue(html.contains("nexrad-n0q-900913"))
        assertTrue(html.contains("window.__setRadarBaseLayer"))
        assertTrue(
            "Android radar HTML must default to Satellite base layer",
            html.contains("window.__setRadarBaseLayer(\"satellite\")")
        )
        assertTrue(html.contains("World_Street_Map"))
        assertTrue(html.contains("World_Imagery"))
        assertTrue(html.contains("World_Topo_Map"))
        assertTrue(html.contains("Test Pool"))
        assertFalse("Must not use CartoDB API-key-gated tiles", html.contains("basemaps.cartocdn.com"))
        assertFalse("Must not use zoom-capped RainViewer tiles", html.contains("rainviewer.com"))
        assertEquals(
            com.example.ui.components.RadarBaseLayer.SATELLITE,
            com.example.ui.components.RadarBaseLayer.STANDARD.next()
        )
        assertEquals(
            com.example.ui.components.RadarBaseLayer.TERRAIN,
            com.example.ui.components.RadarBaseLayer.SATELLITE.next()
        )
        assertEquals(
            com.example.ui.components.RadarBaseLayer.STANDARD,
            com.example.ui.components.RadarBaseLayer.TERRAIN.next()
        )
    }

    @Test
    fun webPortalAndEmbeddedAsset_haveMatchingWeatherRadarAndMajorAlertSupport() {
        val projectRoot = File(".").canonicalFile.let { dir ->
            if (File(dir, "public/index.html").exists()) dir else dir.parentFile
        }
        val publicHtml = File(projectRoot, "public/index.html").readText()
        val assetHtml = File(projectRoot, "app/src/main/assets/webadmin/index.html").readText()
        assertEquals("public/index.html and embedded webadmin/index.html must match", publicHtml, assetHtml)
        assertTrue(publicHtml.contains("id=\"hero-weather-pill\""))
        assertTrue(publicHtml.contains("id=\"major-weather-alerts-banner\""))
        assertTrue(publicHtml.contains("function openLiveWeatherRadarModal()"))
        assertTrue(publicHtml.contains("RADAR_LAYER_ORDER = [\"standard\", \"satellite\", \"terrain\"]"))
        assertTrue(publicHtml.contains("World_Street_Map"))
        assertTrue(publicHtml.contains("World_Imagery"))
        assertTrue(publicHtml.contains("World_Topo_Map"))
        assertTrue(publicHtml.contains("api.weather.gov/alerts/active"))
        assertTrue(publicHtml.contains("https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0/"))
        assertTrue(publicHtml.contains("nexrad-n0q-900913"))
        assertFalse("Must not use CartoDB API-key-gated tiles", publicHtml.contains("basemaps.cartocdn.com"))
        assertFalse("Must not use zoom-capped RainViewer tiles", publicHtml.contains("rainviewer.com"))
        val publicSw = File(projectRoot, "public/sw.js").readText()
        val assetSw = File(projectRoot, "app/src/main/assets/webadmin/sw.js").readText()
        assertEquals("public/sw.js and embedded webadmin/sw.js must match", publicSw, assetSw)
        assertTrue(publicSw.contains("mesonet.agron.iastate.edu"))
        assertFalse(publicSw.contains("basemaps.cartocdn.com"))
        assertFalse(publicSw.contains("rainviewer.com"))
        val stopsIdx = publicHtml.indexOf("id=\"route-stops-list\"")
        val mapIdx = publicHtml.indexOf("id=\"route-map-container\"")
        assertTrue("Daily route stops must appear before route map in web portal", stopsIdx in 1 until mapIdx)
        assertFalse("Total drive distance/hours badge should be removed", publicHtml.contains("Drive: \${currentMiles.toFixed(1)} mi"))
        assertFalse(publicHtml.contains("All edits to customers, routes, work orders, technicians, chemicals, Sparkling Clean reports, and invoices auto-sync"))
        assertTrue("Website radar map must have explicit height to prevent 0px blank mount", publicHtml.contains("height:360px;min-height:360px"))
        assertTrue("Website radar map must include OSM fallback if Esri tiles fail", publicHtml.contains("attachOsmFallback"))

        assertTrue("Website radar map must default to Satellite view", publicHtml.contains("radarStyle: \"satellite\""))
        assertTrue("Website route map must default to Satellite view", publicHtml.contains("leafletMapStyle: \"satellite\""))
        assertTrue("Hero header must pair Good Morning and Weather Radar inline", publicHtml.contains("class=\"hero-status-pair\""))
        assertFalse("Hero header must omit MRR chip", publicHtml.contains("/ mo MRR &rarr;"))

        val dialogKt = File(projectRoot, "app/src/main/java/com/example/ui/components/LiveWeatherRadarDialog.kt").readText()
        assertTrue("Android radar dialog must default to Satellite base layer", dialogKt.contains("mutableStateOf(RadarBaseLayer.SATELLITE)"))
        assertTrue("Android radar dialog must use native Compose LiveNativeRadarMap", dialogKt.contains("private fun LiveNativeRadarMap("))
        assertTrue("Android native radar must include NOAA NEXRAD frames", dialogKt.contains("NOAA_NEXRAD_FRAMES"))
        assertTrue("Android radar dialog must support full-screen radar mode", dialogKt.contains("live_weather_radar_fullscreen_container") && dialogKt.contains("weather_radar_fullscreen_btn"))
        assertTrue("Android fullscreen radar must include toggle-able weather telemetry HUD", dialogKt.contains("weather_radar_hud_toggle_btn") && dialogKt.contains("weather_radar_fullscreen_hud"))
        assertTrue("Web radar modal must support full-screen radar mode", publicHtml.contains("radar-fullscreen") && publicHtml.contains("btn-radar-fullscreen-toggle"))
        assertTrue("Web fullscreen radar must include toggle-able weather telemetry HUD", publicHtml.contains("btn-radar-hud-toggle") && publicHtml.contains("radar-fullscreen-weather-hud"))
        assertFalse("Android radar dialog must not embed fragile WebView in dialog", dialogKt.contains("import android.webkit.WebView"))
    }
}
