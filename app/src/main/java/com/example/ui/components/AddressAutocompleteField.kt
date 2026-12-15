package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.util.AddressAutocompleteService
import com.example.util.AddressSuggestion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Address input field with live Google Maps (Places Autocomplete) + rooftop ArcGIS fallback
 * suggestions while typing, plus instant coordinate verification for accurate map pins.
 */
@Composable
fun AddressAutocompleteField(
    address: String,
    onAddressChange: (String) -> Unit,
    onLocationResolved: (formattedAddress: String, latitude: Double, longitude: Double, source: String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Service Address *",
    isError: Boolean = false,
    errorText: String? = null,
    verifiedLatitude: Double? = null,
    verifiedLongitude: Double? = null,
    verifiedSource: String? = null,
    testTag: String = "address_autocomplete_input"
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var suggestions by remember { mutableStateOf<List<AddressSuggestion>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var isResolving by remember { mutableStateOf(false) }
    var suppressNextQuery by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(address) {
        if (suppressNextQuery) {
            suppressNextQuery = false
            return@LaunchedEffect
        }
        val query = address.trim()
        if (query.length < 3) {
            suggestions = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        delay(280)
        isSearching = true
        val hits = runCatching {
            AddressAutocompleteService.suggestAddresses(query = query, limit = 5)
        }.getOrDefault(emptyList())
        suggestions = hits
        isSearching = false
    }

    val hasVerifiedCoords = verifiedLatitude != null &&
        verifiedLongitude != null &&
        !AddressAutocompleteService.isMissingOrDefaultCoordinate(verifiedLatitude, verifiedLongitude)

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = address,
            onValueChange = { next ->
                suppressNextQuery = false
                statusMessage = null
                onAddressChange(next)
            },
            label = { Text(label) },
            placeholder = { Text("Start typing street address...") },
            isError = isError,
            supportingText = {
                val currentStatusMessage = statusMessage
                when {
                    isError && !errorText.isNullOrBlank() -> Text(errorText)
                    isResolving -> Text("Pinpointing exact rooftop location...")
                    !currentStatusMessage.isNullOrBlank() -> Text(currentStatusMessage)
                    hasVerifiedCoords -> {
                        val badge = when (verifiedSource) {
                            "google" -> "Google Maps pin verified"
                            "arcgis" -> "Rooftop map pin verified"
                            else -> "Map pin coordinates ready"
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "$badge (${String.format("%.4f", verifiedLatitude)}, ${String.format("%.4f", verifiedLongitude)})",
                                color = Color(0xFF10B981)
                            )
                        }
                    }
                    else -> Text("Pick a suggested address or tap Verify Pin for exact map placement")
                }
            },
            trailingIcon = {
                if (isSearching || isResolving) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else if (address.trim().length >= 5) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                isResolving = true
                                suggestions = emptyList()
                                val hit = AddressAutocompleteService.geocodeAddress(
                                    rawAddress = address,
                                    context = context,
                                    bypassCache = true
                                )
                                isResolving = false
                                if (hit != null) {
                                    suppressNextQuery = true
                                    onLocationResolved(
                                        hit.formattedAddress.ifBlank { AddressAutocompleteService.sanitizeAddress(address) },
                                        hit.latitude,
                                        hit.longitude,
                                        hit.source
                                    )
                                    statusMessage = null
                                } else {
                                    statusMessage = "Could not locate address — check street number & city"
                                }
                            }
                        },
                        modifier = Modifier.testTag("${testTag}_verify_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = "Verify map pin",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )

        if (suggestions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                tonalElevation = 4.dp,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTag}_suggestions")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    suggestions.forEachIndexed { idx, suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    suppressNextQuery = true
                                    suggestions = emptyList()
                                    onAddressChange(suggestion.description)
                                    scope.launch {
                                        isResolving = true
                                        val resolved = AddressAutocompleteService.resolveSuggestion(
                                            suggestion = suggestion,
                                            context = context
                                        )
                                        isResolving = false
                                        if (resolved != null) {
                                            suppressNextQuery = true
                                            onLocationResolved(
                                                resolved.formattedAddress.ifBlank { suggestion.description },
                                                resolved.latitude,
                                                resolved.longitude,
                                                resolved.source
                                            )
                                            statusMessage = null
                                        }
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = suggestion.primaryText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (suggestion.secondaryText.isNotBlank()) {
                                    Text(
                                        text = suggestion.secondaryText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = if (suggestion.source == "google") "Google" else "Maps",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (idx < suggestions.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }
    }
}
