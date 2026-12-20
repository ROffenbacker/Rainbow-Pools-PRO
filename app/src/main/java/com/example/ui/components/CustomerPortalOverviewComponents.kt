package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.CompanyBranding
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.Customer
import com.example.data.model.PoolEquipment
import com.example.data.model.ServiceReport
import com.example.ui.theme.LocalReducedMotion
import com.example.util.CustomerArrivalEstimate
import com.example.util.CustomerVacationNotice
import com.example.util.EquipmentProfileEngine
import com.example.util.PortalMaintenanceRecommendation
import com.example.util.PortalRecommendationSeverity
import com.example.util.WarrantyStatusLevel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val EmeraldOk = Color(0xFF15803D)
private val AmberWarn = Color(0xFFD97706)
private val CoralAlert = Color(0xFFDC2626)
private val AquaAccent = Color(0xFF0284C7)

/**
 * Displays the customer's upcoming Technician Arrival Estimate computed by RouteOptimizer.
 */
@Composable
fun PortalTechnicianEtaCard(
    arrival: CustomerArrivalEstimate,
    vacationNotice: CustomerVacationNotice,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .testTag("portal_arrival_eta_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.LocalShipping,
                                contentDescription = "Technician arrival estimate",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Technician Arrival Estimate",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ElevateProvenanceBadge(
                                provenance = ElevateDataProvenance.CALCULATED,
                                modifier = Modifier.testTag("portal_eta_provenance_badge")
                            )
                            Text(
                                text = "${arrival.serviceDayOfWeek} • #${arrival.stopSequenceNumber}/${arrival.totalStopsOnRoute}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${arrival.estimatedArrivalTime} – ${arrival.estimatedDepartureTime}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Assigned Technician",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${arrival.technicianName} • ${arrival.truckNumber}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Est. On-Site",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "~${arrival.estimatedServiceMinutes} min",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (vacationNotice.enabled) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AmberWarn.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FlightTakeoff,
                            contentDescription = "Vacation notice active",
                            tint = AmberWarn,
                            modifier = Modifier.size(16.dp)
                        )
                        val range = listOf(vacationNotice.startDateIso, vacationNotice.endDateIso)
                            .filter { it.isNotBlank() }
                            .joinToString(" to ")
                            .ifBlank { "Active" }
                        Text(
                            text = "Vacation Notice Active ($range)${if (vacationNotice.instructions.isNotBlank()) " — ${vacationNotice.instructions}" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

/**
 * Branded latest pool service report card with visual color-coded chemistry range gauges
 * and 1-tap Branded PDF Report download + Email/Share.
 */
@Composable
fun PortalLatestSparklingReportCard(
    customer: Customer,
    latestReport: ServiceReport?,
    branding: CompanyBranding,
    companyParams: CompanyChemicalParameters,
    onDownloadPdf: (ServiceReport) -> Unit,
    onShareReport: (ServiceReport) -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFmt = remember { SimpleDateFormat("MMMM d, yyyy", Locale.US) }
    val reducedMotion = LocalReducedMotion.current
    var showPrintSummaryPreview by remember(latestReport?.id) { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("portal_sparkling_report_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Sparkling Top Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary
                            )
                        )
                    )
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (latestReport == null || latestReport.waterClarity.contains("Clear", ignoreCase = true)) {
                                "Your pool is sparkling clean!"
                            } else {
                                "Latest Water Quality Update"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (latestReport != null) {
                                "Serviced ${dateFmt.format(Date(latestReport.serviceTimestamp))} by ${latestReport.technicianName}"
                            } else {
                                "${customer.poolType} • %,d Gallons • ${customer.serviceDayOfWeek} Route".format(Locale.US, customer.poolGallons)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.2f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = latestReport?.waterClarity ?: "Scheduled",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Featured Service Photo if available
                val photoUri = latestReport?.photoUri.orEmpty()
                if (photoUri.isNotBlank()) {
                    AsyncImage(
                        model = photoUri,
                        contentDescription = "Latest service visit pool photograph",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(168.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                }

                // Visual Chemistry Range Gauges (inspired by modern pool report dashboards)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Water Chemistry Balance",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (latestReport != null) {
                        ElevateProvenanceBadge(
                            provenance = ElevateDataProvenance.MEASURED,
                            modifier = Modifier.testTag("portal_chem_provenance_badge")
                        )
                    }
                }

                if (latestReport == null) {
                    Text(
                        text = "Your chemistry range bars will populate automatically as soon as ${branding.companyName.ifBlank { "Rainbow Pools" }} completes your next weekly service.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    ChemistryRangeGaugeRow(
                        label = "Free Chlorine",
                        valueText = "${String.format(Locale.US, "%.1f", latestReport.freeChlorine)} ppm",
                        value = latestReport.freeChlorine.toFloat(),
                        minRange = 0f,
                        maxRange = 10f,
                        idealMin = 2.0f,
                        idealMax = 4.0f,
                        targetHint = "Ideal 2.0–4.0 ppm"
                    )
                    ChemistryRangeGaugeRow(
                        label = "pH Level",
                        valueText = String.format(Locale.US, "%.2f", latestReport.pH),
                        value = latestReport.pH.toFloat(),
                        minRange = 6.4f,
                        maxRange = 8.4f,
                        idealMin = 7.2f,
                        idealMax = 7.6f,
                        targetHint = "Ideal 7.2–7.6"
                    )
                    ChemistryRangeGaugeRow(
                        label = "Total Alkalinity",
                        valueText = "${latestReport.totalAlkalinity} ppm",
                        value = latestReport.totalAlkalinity.toFloat(),
                        minRange = 40f,
                        maxRange = 200f,
                        idealMin = 80f,
                        idealMax = 120f,
                        targetHint = "Ideal 80–120 ppm"
                    )
                    ChemistryRangeGaugeRow(
                        label = "Cyanuric Acid (CYA)",
                        valueText = "${latestReport.cyanuricAcid} ppm",
                        value = latestReport.cyanuricAcid.toFloat(),
                        minRange = 0f,
                        maxRange = 150f,
                        idealMin = 30f,
                        idealMax = 50f,
                        targetHint = "Ideal 30–50 ppm"
                    )
                    ChemistryRangeGaugeRow(
                        label = "Calcium Hardness",
                        valueText = "${latestReport.calciumHardness} ppm",
                        value = latestReport.calciumHardness.toFloat(),
                        minRange = 50f,
                        maxRange = 600f,
                        idealMin = 200f,
                        idealMax = 400f,
                        targetHint = "Ideal 200–400 ppm"
                    )

                    if (latestReport.saltPpm > 0) {
                        ChemistryRangeGaugeRow(
                            label = "Salt Level",
                            valueText = "${latestReport.saltPpm} ppm",
                            value = latestReport.saltPpm.toFloat(),
                            minRange = 1500f,
                            maxRange = 4500f,
                            idealMin = 2700f,
                            idealMax = 3400f,
                            targetHint = "Ideal 2,700–3,400 ppm"
                        )
                    }

                    HorizontalDivider()

                    // Expandable Customer-Safe Branded Print & Email Summary Hierarchy
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(ElevateTokens.HairlineWidth, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            TextButton(
                                onClick = { showPrintSummaryPreview = !showPrintSummaryPreview },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("portal_report_preview_toggle")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Print,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (showPrintSummaryPreview) "Hide PDF / Email Summary Preview" else "Preview PDF & Email Summary",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = if (showPrintSummaryPreview) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            AnimatedVisibility(
                                visible = showPrintSummaryPreview,
                                enter = fadeIn(animationSpec = elevateTweenSpec(reducedMotion, 160)),
                                exit = fadeOut(animationSpec = elevateTweenSpec(reducedMotion, 160))
                            ) {
                                val appliedChems = buildList {
                                    if (latestReport.liquidChlorineOz > 0) add("${companyParams.formatLiquidChlorine(latestReport.liquidChlorineOz)} Liquid Chlorine")
                                    if (latestReport.muriaticAcidOz > 0) add("${companyParams.formatMuriaticAcid(latestReport.muriaticAcidOz)} Muriatic Acid")
                                    if (latestReport.trichlorTabsCount > 0) add("${latestReport.trichlorTabsCount} Trichlor Tabs")
                                    if (latestReport.shockLbs > 0) add("${companyParams.formatShock(latestReport.shockLbs)} Shock")
                                    if (latestReport.bakingSodaLbs > 0) add("${companyParams.formatBakingSoda(latestReport.bakingSodaLbs)} Alkalinity Plus")
                                    if (latestReport.saltLbs > 0) add("${companyParams.formatSalt(latestReport.saltLbs)} Pool Salt")
                                }
                                val completedChecklistCount = listOf(
                                    latestReport.skimmerBasketsEmptied,
                                    latestReport.pumpBasketEmptied,
                                    latestReport.surfaceSkimmed,
                                    latestReport.wallsBrushed,
                                    latestReport.vacuumedOrRoboticChecked,
                                    latestReport.equipmentInspected,
                                    latestReport.gateLockedOnDeparture
                                ).count { it }
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp)
                                        .testTag("portal_report_preview_body")
                                ) {
                                    Text(
                                        text = "${branding.companyName.ifBlank { "Rainbow Pools" }} Official Visit Summary • ${dateFmt.format(Date(latestReport.serviceTimestamp))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Checklist Completed: $completedChecklistCount / 7 Tasks${if (latestReport.gateLockedOnDeparture) " • Gate Secured ✓" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (appliedChems.isEmpty()) {
                                            "Treatments Applied: Routine sanitation only (balanced)"
                                        } else {
                                            "Treatments Applied: ${appliedChems.joinToString(", ")}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (latestReport.technicianNotes.isNotBlank()) {
                                        Text(
                                            text = "Visit Summary: \"${latestReport.technicianNotes}\"",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Download Branded PDF & Share Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onDownloadPdf(latestReport) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("portal_download_report_pdf_btn")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Branded PDF Report", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onShareReport(latestReport) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .heightIn(min = 48.dp)
                                .testTag("portal_share_latest_report_btn")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChemistryRangeGaugeRow(
    label: String,
    valueText: String,
    value: Float,
    minRange: Float,
    maxRange: Float,
    idealMin: Float,
    idealMax: Float,
    targetHint: String
) {
    val inIdeal = value in idealMin..idealMax
    val statusColor = when {
        inIdeal -> EmeraldOk
        value < idealMin * 0.85f || value > idealMax * 1.15f -> CoralAlert
        else -> AmberWarn
    }
    val fraction = ((value - minRange) / (maxRange - minRange).coerceAtLeast(0.01f)).coerceIn(0.02f, 0.98f)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = targetHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            val totalWidth = maxWidth
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFFF59E0B),
                                Color(0xFF22C55E),
                                Color(0xFF16A34A),
                                Color(0xFFF59E0B),
                                Color(0xFFEF4444)
                            )
                        )
                    )
            )
            val markerOffset = (totalWidth - 12.dp) * fraction
            Box(
                modifier = Modifier
                    .offset(x = markerOffset)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(2.5.dp, statusColor, CircleShape)
            )
        }
    }
}

/**
 * Visual Service & Equipment Photographs Gallery pulling real visit photos and equipment photos.
 */
@Composable
fun PortalServicePhotosGalleryCard(
    reports: List<ServiceReport>,
    equipmentList: List<PoolEquipment>,
    modifier: Modifier = Modifier
) {
    val dateFmt = remember { SimpleDateFormat("MMM d", Locale.US) }
    val galleryItems = remember(reports, equipmentList) {
        buildList {
            reports.filter { it.photoUri.isNotBlank() }.forEach { r ->
                add(
                    Triple(
                        r.photoUri,
                        r.photoProofLabel.ifBlank { r.waterClarity },
                        "Visit • ${dateFmt.format(Date(r.serviceTimestamp))}"
                    )
                )
            }
            equipmentList.forEach { eq ->
                EquipmentProfileEngine.parsePhotos(eq.photoUrisJson).forEach { photo ->
                    add(
                        Triple(
                            photo.uri,
                            "${eq.category}: ${photo.caption}",
                            "Equip • ${dateFmt.format(Date(photo.takenAtMillis))}"
                        )
                    )
                }
            }
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("portal_service_photos_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = "Service photographs",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Service Photographs (${galleryItems.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            if (galleryItems.isEmpty()) {
                Text(
                    text = "Visit completion photos, gate-secured proof, and equipment pad photos uploaded by your technician will appear here automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    galleryItems.take(15).forEach { (uri, caption, sub) ->
                        Column(
                            modifier = Modifier.width(126.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AsyncImage(
                                model = uri,
                                contentDescription = caption,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 126.dp, height = 96.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                            Text(
                                text = caption,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Customer-facing Equipment Inventory + Automated Maintenance Recommendations tab content.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortalEquipmentAndRecommendationsSection(
    customer: Customer,
    equipmentList: List<PoolEquipment>,
    recommendations: List<PortalMaintenanceRecommendation>,
    onRequestRecommendedService: (PortalMaintenanceRecommendation) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Automated Maintenance Recommendations Card
        ElevatedCard(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("portal_maintenance_recommendations_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lightbulb,
                        contentDescription = "Maintenance recommendations",
                        tint = AquaAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Maintenance Recommendations (${recommendations.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                if (recommendations.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmeraldOk.copy(alpha = 0.1f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldOk, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Everything looks healthy! Your latest water readings, filter pressure, and logged equipment are all on track.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                } else {
                    recommendations.forEach { rec ->
                        val tint = when (rec.severity) {
                            PortalRecommendationSeverity.ACTION_NEEDED -> CoralAlert
                            PortalRecommendationSeverity.RECOMMENDED -> AmberWarn
                            PortalRecommendationSeverity.INFO -> AquaAccent
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = tint.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = rec.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = tint.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = rec.severity.label.uppercase(Locale.US),
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = tint,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = rec.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FilledTonalButton(
                                    onClick = { onRequestRecommendedService(rec) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 40.dp)
                                        .testTag("portal_rec_request_${rec.id}")
                                ) {
                                    Text("Request This Service", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Digital Pool Equipment System Profile (Read-Only Customer View)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("portal_equipment_list_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Build,
                        contentDescription = "Pool equipment system",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Your Pool Equipment System (${equipmentList.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Model numbers, warranties & preventive care records",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (equipmentList.isEmpty()) {
                    if (customer.equipmentNotes.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("System Summary on File", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(customer.equipmentNotes, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    } else {
                        Text(
                            text = "Your technician will catalog your pump, filter, heater, and chlorinator specs here during your next equipment inspection.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    equipmentList.forEach { eq ->
                        val age = remember(eq.installDateMillis) {
                            EquipmentProfileEngine.calculateEquipmentAge(eq.installDateMillis)
                        }
                        val warranty = remember(eq.warrantyExpirationMillis) {
                            EquipmentProfileEngine.evaluateWarrantyStatus(eq.warrantyExpirationMillis)
                        }
                        val latestLog = remember(eq.maintenanceHistoryJson) {
                            EquipmentProfileEngine.parseMaintenanceHistory(eq.maintenanceHistoryJson).firstOrNull()
                        }
                        val warrantyColor = when (warranty.level) {
                            WarrantyStatusLevel.ACTIVE -> EmeraldOk
                            WarrantyStatusLevel.EXPIRING_SOON -> AmberWarn
                            WarrantyStatusLevel.EXPIRED -> CoralAlert
                            WarrantyStatusLevel.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = EquipmentProfileEngine.formatDisplayTitle(eq),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                val specLine = listOfNotNull(
                                    eq.serialNumber.takeIf { it.isNotBlank() }?.let { "S/N: $it" },
                                    eq.voltage.takeIf { it.isNotBlank() },
                                    eq.horsepowerOrCapacity.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                if (specLine.isNotEmpty()) {
                                    Text(
                                        text = specLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (age != null) {
                                        EquipmentMiniPill(
                                            text = age.formattedAge,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            bg = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    }
                                    if (warranty.level != WarrantyStatusLevel.UNKNOWN) {
                                        EquipmentMiniPill(
                                            text = warranty.statusLabel,
                                            tint = warrantyColor,
                                            bg = warrantyColor.copy(alpha = 0.12f),
                                            icon = if (warranty.level == WarrantyStatusLevel.ACTIVE) Icons.Default.VerifiedUser else Icons.Default.Warning
                                        )
                                    }
                                }
                                if (latestLog != null) {
                                    Text(
                                        text = "Last Maintenance (${EquipmentProfileEngine.formatShortDate(latestLog.dateMillis)}): ${latestLog.taskSummary}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
