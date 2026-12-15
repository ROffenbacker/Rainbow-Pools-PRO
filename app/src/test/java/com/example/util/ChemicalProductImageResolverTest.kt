package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChemicalProductImageResolverTest {

    @Test
    fun `curated catalog resolves verified HTTPS product images for all standard pool chemicals`() {
        val standardSkus = listOf(
            "Liquid Chlorine (12.5%)" to "Sanitizer",
            "31.45% Muriatic Acid" to "pH Reducer",
            "3\" Trichlor Tablets" to "Sanitizer",
            "Cal-Hypo 73% Shock" to "Shock",
            "Sodium Bicarbonate" to "Alkalinity",
            "Pure Pool Solar Salt" to "Salt",
            "40# Pool Salt (SPS-40)" to "Salt",
            "60% Poly Algaecide" to "Algaecide",
            "Soda Ash (pH Up)" to "pH Increaser",
            "Surface Magic Cleaner (2oz)" to "Specialty",
            "Cyanuric Acid Stabilizer" to "Stabilizer",
            "Calcium Hardness Increaser" to "Balancer",
            "Orenda PR-10000 Phosphate Remover" to "Phosphate",
            "Pool Water Clarifier" to "Clarifier"
        )

        standardSkus.forEach { (name, category) ->
            val urls = ChemicalProductImageResolver.resolveCuratedProductImageUrls(name, category)
            assertTrue("Expected curated product image for $name", urls.isNotEmpty())
            assertTrue("Expected HTTPS URL for $name", urls.first().startsWith("https://"))
        }

        // Cyanuric acid must NOT collide with Muriatic Acid
        val cyaUrl = ChemicalProductImageResolver.resolveCuratedProductImageUrls("Cyanuric Acid", "Stabilizer").first()
        val muriaticUrl = ChemicalProductImageResolver.resolveCuratedProductImageUrls("31.45% Muriatic Acid", "pH Reducer").first()
        assertTrue(cyaUrl != muriaticUrl)

        // Trichlor tablets must NOT collide with Liquid Chlorine
        val tabsUrl = ChemicalProductImageResolver.resolveCuratedProductImageUrls("3\" Trichlor Tablets", "Sanitizer").first()
        val liqUrl = ChemicalProductImageResolver.resolveCuratedProductImageUrls("Liquid Chlorine (12.5%)", "Sanitizer").first()
        assertTrue(tabsUrl != liqUrl)

        // Unknown custom SKU should return empty curated list so live search runs
        assertTrue(ChemicalProductImageResolver.resolveCuratedProductImageUrls("Custom Pool Enzyme X99", "Specialty").isEmpty())
    }

    @Test
    fun `buildSearchQuery builds targeted queries for pool chemicals and custom SKUs`() {
        assertTrue(
            ChemicalProductImageResolver.buildSearchQuery("Liquid Chlorine 12.5%", "Sanitizer")
                .contains("chlorine", ignoreCase = true)
        )
        assertTrue(
            ChemicalProductImageResolver.buildSearchQuery("3\" Trichlor Tablets", "Sanitizer")
                .contains("trichlor", ignoreCase = true)
        )
        assertTrue(
            ChemicalProductImageResolver.buildSearchQuery("Custom Enzyme Blend", "Specialty")
                .contains("Custom Enzyme Blend")
        )
    }

    @Test
    fun `extractBingThumbnailUrl parses turl and direct mm bing thumbnail links`() {
        val htmlWithTurl = """<a class="iusc" m="{&quot;turl&quot;:&quot;https://tse2.mm.bing.net/th?id=OIP.abc123&amp;pid=Api&quot;}"></a>"""
        assertEquals(
            "https://tse2.mm.bing.net/th?id=OIP.abc123&pid=Api",
            ChemicalProductImageResolver.extractBingThumbnailUrl(htmlWithTurl)
        )

        val htmlDirect = """<img src="https://tse1.mm.bing.net/th/id/OIP.xyz987?w=180&amp;h=180" />"""
        assertEquals(
            "https://tse1.mm.bing.net/th/id/OIP.xyz987?w=180&h=180",
            ChemicalProductImageResolver.extractBingThumbnailUrl(htmlDirect)
        )
        assertNull(ChemicalProductImageResolver.extractBingThumbnailUrl("<div>no images</div>"))
    }

    @Test
    fun `cache stores and retrieves custom URLs and returns curated URL immediately`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val curatedImmediate = ChemicalProductImageResolver.getCachedUrl(ctx, "Surface Magic Cleaner (2oz)", "Specialty")
        assertNotNull(curatedImmediate)
        assertTrue(curatedImmediate!!.contains("SurfaceMagic", ignoreCase = true))

        ChemicalProductImageResolver.saveCustomUrl(
            ctx,
            "Custom Pool Defoamer",
            "Specialty",
            "https://tse3.mm.bing.net/th?id=OIP.defoamer123"
        )
        assertEquals(
            "https://tse3.mm.bing.net/th?id=OIP.defoamer123",
            ChemicalProductImageResolver.getCachedUrl(ctx, "Custom Pool Defoamer", "Specialty")
        )
    }
}
