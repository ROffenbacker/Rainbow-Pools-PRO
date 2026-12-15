package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.util.ChemicalProductImageResolver
import java.util.Locale

private data class ChemicalFallbackVisual(
    val icon: ImageVector,
    val tint: Color,
    val bg: Color
)

private fun resolveChemicalFallbackVisual(name: String, category: String): ChemicalFallbackVisual {
    val n = name.lowercase(Locale.US)
    val c = category.lowercase(Locale.US)
    return when {
        n.contains("muriatic") || (n.contains("acid") && !n.contains("cyanuric")) || c.contains("ph") ->
            ChemicalFallbackVisual(Icons.Default.Science, Color(0xFFD97706), Color(0xFFFEF3C7))
        n.contains("shock") || n.contains("hypo") || c.contains("shock") ->
            ChemicalFallbackVisual(Icons.Default.Bolt, Color(0xFF7C3AED), Color(0xFFEDE9FE))
        n.contains("salt") || c.contains("salt") ->
            ChemicalFallbackVisual(Icons.Default.Grain, Color(0xFF0D9488), Color(0xFFCCFBF1))
        n.contains("algaecide") || n.contains("algicide") || c.contains("algaecide") ->
            ChemicalFallbackVisual(Icons.Default.Spa, Color(0xFF059669), Color(0xFFD1FAE5))
        n.contains("trichlor") || n.contains("tablet") || n.contains("tabs") ->
            ChemicalFallbackVisual(Icons.Default.CleaningServices, Color(0xFF2563EB), Color(0xFFDBEAFE))
        n.contains("chlorine") || c.contains("sanitizer") ->
            ChemicalFallbackVisual(Icons.Default.LocalDrink, Color(0xFF0284C7), Color(0xFFE0F2FE))
        else ->
            ChemicalFallbackVisual(Icons.Default.WaterDrop, Color(0xFF0284C7), Color(0xFFE0F2FE))
    }
}

/**
 * Crisp white-backed product packaging thumbnail for chemical inventory items.
 * Uses [ChemicalProductImageResolver] verified retail product photos with automatic
 * primary -> secondary URL failover before falling back to a category vector icon.
 */
@Composable
fun ChemicalProductThumbnail(
    name: String,
    category: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fallback = remember(name, category) { resolveChemicalFallbackVisual(name, category) }
    val curatedCandidates = remember(name, category) {
        ChemicalProductImageResolver.resolveCuratedProductImageUrls(name, category)
    }
    var candidateUrls by remember(name, category) {
        val initial = buildList {
            val cached = ChemicalProductImageResolver.getCachedUrl(context, name, category)
            if (!cached.isNullOrBlank()) add(cached)
            curatedCandidates.forEach { if (it !in this) add(it) }
        }
        mutableStateOf(initial)
    }
    var activeIndex by remember(name, category) { mutableIntStateOf(0) }

    LaunchedEffect(name, category) {
        if (candidateUrls.isEmpty()) {
            val resolved = ChemicalProductImageResolver.resolveProductImageUrl(
                context = context,
                name = name,
                category = category
            )
            if (!resolved.isNullOrBlank()) {
                candidateUrls = listOf(resolved)
                activeIndex = 0
            }
        }
    }

    val activeUrl = candidateUrls.getOrNull(activeIndex)
    val shape = RoundedCornerShape(10.dp)
    Surface(
        shape = shape,
        color = if (!activeUrl.isNullOrBlank()) Color.White else fallback.bg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        modifier = modifier
            .size(size)
            .testTag("chem_product_thumb_${ChemicalProductImageResolver.normalizeCacheKey(name, category)}")
    ) {
        if (!activeUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(activeUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "$name product image",
                contentScale = ContentScale.Fit,
                onError = {
                    if (activeIndex + 1 < candidateUrls.size) {
                        activeIndex += 1
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .padding(2.dp),
                loading = {
                    ChemicalFallbackIconBox(fallback)
                },
                error = {
                    ChemicalFallbackIconBox(fallback)
                }
            )
        } else {
            ChemicalFallbackIconBox(fallback)
        }
    }
}

@Composable
private fun ChemicalFallbackIconBox(fallback: ChemicalFallbackVisual) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(fallback.bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = fallback.icon,
            contentDescription = null,
            tint = fallback.tint,
            modifier = Modifier.size(20.dp)
        )
    }
}
