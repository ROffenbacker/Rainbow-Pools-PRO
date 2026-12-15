package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.Customer
import com.example.data.model.DailyProgressSummary
import com.example.data.model.Technician
import com.example.data.model.TechnicianWeeklySummary
import com.example.data.model.WeeklyTargetMode
import com.example.ui.MainViewModel
import com.example.ui.NavigationDestination
import com.example.ui.components.TechnicianProfileDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

@Composable
fun TechnicianDashboardScreen(
    viewModel: MainViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val summary by viewModel.weeklyProgressSummary.collectAsState()
    val currentTech by viewModel.currentTechnician.collectAsState()
    val allTechnicians by viewModel.allTechnicians.collectAsState()
    val selectedDay by viewModel.dashboardSelectedDay.collectAsState()
    val weekOffset by viewModel.dashboardWeekOffset.collectAsState()
    val techFilter by viewModel.dashboardTechFilter.collectAsState()
    val dailyGoal by viewModel.dailyPoolTarget.collectAsState()
    val targetMode by viewModel.weeklyTargetMode.collectAsState()
    val includeSaturday by viewModel.includeSaturdayTarget.collectAsState()
    val hasAdminAccess by viewModel.hasAdminAccess.collectAsState()

    val allCustomers by viewModel.allCustomers.collectAsState()
    val allRouteStops by viewModel.allRouteStops.collectAsState()
    val allReports by viewModel.visibleReports.collectAsState()
    var activeProfileTech by remember { mutableStateOf<Technician?>(null) }
    var techToEdit by remember { mutableStateOf<Technician?>(null) }
    var techToChangePin by remember { mutableStateOf<Technician?>(null) }

    BackHandler {
        onNavigateBack()
    }

    activeProfileTech?.let { profileTech ->
        TechnicianProfileDialog(
            technician = profileTech,
            allCustomers = allCustomers,
            allRouteStops = allRouteStops,
            allReports = allReports,
            hasAdminAccess = hasAdminAccess,
            onDismiss = { activeProfileTech = null },
            onJumpToTechRoute = { techName ->
                viewModel.setRouteTechFilter(techName)
                viewModel.navigateTo(NavigationDestination.ROUTE)
            },
            onSelectCustomer = { cust -> viewModel.openCustomerProfile(cust) },
            onEditTechnician = if (hasAdminAccess) { { techToEdit = profileTech } } else null,
            onChangePin = if (hasAdminAccess) { { techToChangePin = profileTech } } else null
        )
    }

    techToEdit?.let { editing ->
        TechnicianEditDialog(
            technician = editing,
            title = "Edit Technician Details",
            onDismiss = { techToEdit = null },
            onSave = { updatedTech ->
                viewModel.saveTechnician(updatedTech)
                techToEdit = null
            }
        )
    }

    techToChangePin?.let { targetTech ->
        var newPin by remember(targetTech.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { techToChangePin = null },
            title = { Text("Change PIN for ${targetTech.name}", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Enter a new 4-digit numeric login PIN:")
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) newPin = it },
                        label = { Text("New 4-Digit PIN") },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                        ),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_change_pin_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveTechnician(targetTech.copy(pin = newPin))
                        techToChangePin = null
                    },
                    enabled = newPin.length == 4,
                    modifier = Modifier.testTag("dashboard_save_pin_button")
                ) {
                    Text("Save PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { techToChangePin = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    TechnicianDashboardContent(
        summary = summary,
        currentTechnician = currentTech,
        allTechnicians = allTechnicians,
        hasAdminAccess = hasAdminAccess,
        selectedDay = selectedDay,
        weekOffset = weekOffset,
        techFilter = techFilter,
        dailyGoal = dailyGoal,
        targetMode = targetMode,
        includeSaturdayTarget = includeSaturday,
        onSelectDay = { viewModel.selectDashboardDay(it) },
        onShiftWeek = { viewModel.shiftDashboardWeek(it) },
        onResetWeekToCurrent = { viewModel.resetDashboardWeekToCurrent() },
        onSelectTechFilter = { viewModel.setDashboardTechFilter(it) },
        onOpenTechProfile = { tech -> activeProfileTech = tech },
        onUpdateTargetSettings = { newGoal, newMode, newIncludeSat ->
            viewModel.setDailyPoolTarget(newGoal)
            viewModel.setWeeklyTargetMode(newMode)
            viewModel.setIncludeSaturdayTarget(newIncludeSat)
        },
        onStartService = { customer -> viewModel.startServiceForCustomer(customer) },
        onLogWaterChemistry = { customer -> viewModel.openWaterChemistryForCustomer(customer) },
        onOpenCustomerProfile = { customer -> viewModel.openCustomerProfile(customer) },
        onNavigateBack = onNavigateBack,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TechnicianDashboardContent(
    summary: TechnicianWeeklySummary,
    currentTechnician: Technician,
    allTechnicians: List<Technician>,
    selectedDay: String,
    weekOffset: Int,
    techFilter: String?,
    dailyGoal: Int,
    targetMode: WeeklyTargetMode,
    includeSaturdayTarget: Boolean,
    onSelectDay: (String) -> Unit,
    onShiftWeek: (Int) -> Unit,
    onResetWeekToCurrent: () -> Unit,
    onSelectTechFilter: (String?) -> Unit,
    onUpdateTargetSettings: (Int, WeeklyTargetMode, Boolean) -> Unit,
    onStartService: (Customer) -> Unit,
    onLogWaterChemistry: (Customer) -> Unit,
    onOpenCustomerProfile: (Customer) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    hasAdminAccess: Boolean = currentTechnician.isLead,
    onOpenTechProfile: (Technician) -> Unit = {}
) {
    var showEditTargetDialog by remember { mutableStateOf(false) }

    val selectedDayBucket = summary.days.firstOrNull {
        it.dayName.equals(selectedDay, ignoreCase = true)
    } ?: summary.days.firstOrNull { it.isToday } ?: summary.days.firstOrNull()

    val weeklyPct = if (summary.totalTarget > 0) {
        ((summary.totalServiced.toFloat() / summary.totalTarget.toFloat()) * 100f).toInt().coerceIn(0, 999)
    } else if (summary.totalServiced > 0) 100 else 0

    if (showEditTargetDialog) {
        EditWeeklyTargetDialog(
            currentGoal = dailyGoal,
            currentMode = targetMode,
            currentIncludeSaturday = includeSaturdayTarget,
            onDismiss = { showEditTargetDialog = false },
            onSave = { goal, mode, sat ->
                onUpdateTargetSettings(goal, mode, sat)
                showEditTargetDialog = false
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("tech_dashboard_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .testTag("dashboard_lazy_column"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Top Title & Back Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dashboard_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Route"
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.tech_dashboard_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.tech_dashboard_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    FilledTonalButton(
                        onClick = { showEditTargetDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_edit_target_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (targetMode == WeeklyTargetMode.DAILY_GOAL) {
                                "Goal: $dailyGoal/day"
                            } else {
                                "Route Target"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 2. Hero Weekly Completion Card with Ocean Gradient + Progress Ring + Week Switcher
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_hero_card")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = com.example.ui.theme.resolveCardHeroGradientColors(
                                        com.example.ui.theme.LocalAppThemeMode.current,
                                        com.example.ui.theme.LocalIsDarkTheme.current
                                    )
                                )
                            )
                            .padding(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Week Switcher Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = { onShiftWeek(-1) },
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("dashboard_prev_week_btn")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.NavigateBefore,
                                            contentDescription = "Previous Week",
                                            tint = Color.White
                                        )
                                    }
                                }

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable(enabled = weekOffset != 0) { onResetWeekToCurrent() }
                                        .padding(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = when (weekOffset) {
                                            0 -> "THIS WEEK"
                                            -1 -> "LAST WEEK"
                                            else -> "${-weekOffset} WEEKS AGO"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.sp,
                                        color = Color(0xFFBAE6FD)
                                    )
                                    Text(
                                        text = summary.weekLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }

                                Surface(
                                    onClick = { onShiftWeek(1) },
                                    enabled = weekOffset < 0,
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = if (weekOffset < 0) 0.16f else 0.06f),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("dashboard_next_week_btn")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                                            contentDescription = "Next Week",
                                            tint = if (weekOffset < 0) Color.White else Color.White.copy(alpha = 0.35f)
                                        )
                                    }
                                }
                            }

                            // Hero Ring & Headline Metric
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                WeeklyCircularProgressRing(
                                    serviced = summary.totalServiced,
                                    target = summary.totalTarget,
                                    percentage = weeklyPct,
                                    modifier = Modifier.size(84.dp)
                                )

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val viewerLabel = summary.technicianFilterName ?: "All Technicians"
                                    val inspectedTech = allTechnicians.firstOrNull {
                                        it.name.equals(techFilter, ignoreCase = true)
                                    } ?: currentTechnician
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = viewerLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFE0F7FA),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            onClick = { onOpenTechProfile(inspectedTech) },
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color.White.copy(alpha = 0.2f),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                            modifier = Modifier.testTag("dashboard_open_tech_profile_btn")
                                        ) {
                                            Text(
                                                text = "360° Profile",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${summary.totalServiced} of ${summary.totalTarget} pools",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )

                                    val remaining = (summary.totalTarget - summary.totalServiced).coerceAtLeast(0)
                                    val statusText = when {
                                        summary.totalTarget == 0 -> "No target set"
                                        summary.totalServiced >= summary.totalTarget -> "Weekly target achieved"
                                        else -> "$remaining pools remaining to hit target"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (summary.totalServiced >= summary.totalTarget && summary.totalTarget > 0) {
                                            Color(0xFF10B981).copy(alpha = 0.25f)
                                        } else {
                                            Color.White.copy(alpha = 0.16f)
                                        }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (summary.totalServiced >= summary.totalTarget && summary.totalTarget > 0) {
                                                    Icons.Filled.EmojiEvents
                                                } else {
                                                    Icons.Filled.Speed
                                                },
                                                contentDescription = null,
                                                tint = Color(0xFFFDE68A),
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = statusText,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }

                            // Technician Filter Strip
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val isCurrentSelected = techFilter == null
                                item {
                                    FilterChip(
                                        selected = isCurrentSelected,
                                        onClick = { onSelectTechFilter(null) },
                                        label = {
                                            Text(
                                                text = "My Stats (${currentTechnician.name.split(" ").firstOrNull() ?: currentTechnician.name})",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(15.dp))
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = Color.White.copy(alpha = 0.14f),
                                            labelColor = Color.White,
                                            iconColor = Color.White,
                                            selectedContainerColor = Color.White,
                                            selectedLabelColor = Color(0xFF0B2562),
                                            selectedLeadingIconColor = Color(0xFF0B2562)
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isCurrentSelected,
                                            borderColor = Color.White.copy(alpha = 0.35f)
                                        ),
                                        modifier = Modifier.testTag("tech_filter_mine")
                                    )
                                }

                                if (hasAdminAccess) {
                                    item {
                                        val isAllSelected = techFilter == "ALL"
                                        FilterChip(
                                            selected = isAllSelected,
                                            onClick = { onSelectTechFilter("ALL") },
                                            label = {
                                                Text("All Team", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            },
                                            leadingIcon = {
                                                Icon(Icons.Filled.Group, contentDescription = null, modifier = Modifier.size(15.dp))
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = Color.White.copy(alpha = 0.14f),
                                                labelColor = Color.White,
                                                iconColor = Color.White,
                                                selectedContainerColor = Color.White,
                                                selectedLabelColor = Color(0xFF0B2562),
                                                selectedLeadingIconColor = Color(0xFF0B2562)
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = isAllSelected,
                                                borderColor = Color.White.copy(alpha = 0.35f)
                                            ),
                                            modifier = Modifier.testTag("tech_filter_all")
                                        )
                                    }

                                    items(
                                        allTechnicians.filter {
                                            it.isActive && !it.name.equals(currentTechnician.name, ignoreCase = true)
                                        }
                                    ) { otherTech ->
                                        val selectedOther = techFilter.equals(otherTech.name, ignoreCase = true)
                                        FilterChip(
                                            selected = selectedOther,
                                            onClick = { onSelectTechFilter(otherTech.name) },
                                            label = {
                                                Text(
                                                    otherTech.name.split(" ").firstOrNull() ?: otherTech.name,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = Color.White.copy(alpha = 0.14f),
                                                labelColor = Color.White,
                                                selectedContainerColor = Color.White,
                                                selectedLabelColor = Color(0xFF0B2562)
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = selectedOther,
                                                borderColor = Color.White.copy(alpha = 0.35f)
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Three KPI Cards Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardKpiTile(
                        title = "Today",
                        value = "${summary.todayServiced}/${summary.todayTarget}",
                        subtitle = if (summary.todayServiced >= summary.todayTarget && summary.todayTarget > 0) "Goal hit" else "Pools done",
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_today_progress")
                    )
                    DashboardKpiTile(
                        title = "Daily Avg",
                        value = String.format(Locale.US, "%.1f", summary.averagePerActiveDay),
                        subtitle = "Pools / day",
                        accentColor = Color(0xFF10B981),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_daily_avg")
                    )
                    DashboardKpiTile(
                        title = "Peak Day",
                        value = summary.bestDaySummary?.let { "${it.shortDay} (${it.servicedCount})" } ?: "--",
                        subtitle = "${summary.waterTestsThisWeek} water tests",
                        accentColor = Color(0xFF7C3AED),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_peak_day")
                    )
                }
            }

            // 4. Primary Weekly Bar Chart Card: Pools Serviced vs Target
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("weekly_progress_bar_chart_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Header + Legend
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.BarChart,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.tech_dashboard_chart_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Tap any day bar to inspect pools",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Color Legend
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ChartLegendItem(
                                color = Color(0xFF0288D1),
                                label = "Serviced (In Progress)"
                            )
                            ChartLegendItem(
                                color = Color(0xFF10B981),
                                label = "Target Met"
                            )
                            ChartLegendItem(
                                color = Color(0xFF94A3B8).copy(alpha = 0.45f),
                                label = stringResource(R.string.tech_dashboard_target_legend)
                            )
                        }

                        // Target Mode Switcher Pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = targetMode == WeeklyTargetMode.DAILY_GOAL,
                                onClick = {
                                    onUpdateTargetSettings(dailyGoal, WeeklyTargetMode.DAILY_GOAL, includeSaturdayTarget)
                                },
                                label = { Text("Daily Goal ($dailyGoal/day)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mode_daily_goal_chip")
                            )
                            FilterChip(
                                selected = targetMode == WeeklyTargetMode.SCHEDULED_STOPS,
                                onClick = {
                                    onUpdateTargetSettings(dailyGoal, WeeklyTargetMode.SCHEDULED_STOPS, includeSaturdayTarget)
                                },
                                label = { Text("Scheduled Route", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mode_scheduled_stops_chip")
                            )
                        }

                        // Interactive Grouped Bar Chart Canvas
                        WeeklyTargetGroupedBarChart(
                            days = summary.days,
                            selectedDayName = selectedDayBucket?.dayName ?: selectedDay,
                            dailyGoalReference = if (targetMode == WeeklyTargetMode.DAILY_GOAL) dailyGoal else null,
                            onSelectDay = { onSelectDay(it.dayName) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(225.dp)
                                .testTag("weekly_progress_bar_chart_canvas")
                        )

                        // Friendly Empty-State Notice if no serviced pools yet this week
                        AnimatedVisibility(visible = summary.totalServiced == 0) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dashboard_empty_week_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Route,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.tech_dashboard_empty_week),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    TextButton(
                                        onClick = onNavigateBack,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("empty_week_route_cta")
                                    ) {
                                        Text("Open Route", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Selected Day Breakdown & Actionable Pool Queue
            if (selectedDayBucket != null) {
                item {
                    DayBreakdownCard(
                        day = selectedDayBucket,
                        onStartService = onStartService,
                        onLogWaterChemistry = onLogWaterChemistry,
                        onOpenCustomerProfile = onOpenCustomerProfile
                    )
                }
            }

            // 6. Technician Team Progress Comparison (Admin/Lead only)
            if (hasAdminAccess && summary.teamEntries.isNotEmpty()) {
                item {
                    TeamWeeklyComparisonCard(summary = summary)
                }
            }
        }
    }
}

@Composable
private fun WeeklyCircularProgressRing(
    serviced: Int,
    target: Int,
    percentage: Int,
    modifier: Modifier = Modifier
) {
    val targetFraction = if (target > 0) (serviced.toFloat() / target.toFloat()).coerceIn(0f, 1f) else if (serviced > 0) 1f else 0f
    val animatedSweep by animateFloatAsState(
        targetValue = targetFraction * 360f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "ring_sweep"
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 10.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)

            // Track
            drawArc(
                color = Color.White.copy(alpha = 0.2f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Progress arc
            val ringColor = if (serviced >= target && target > 0) Color(0xFF34D399) else Color(0xFF38BDF8)
            if (animatedSweep > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$percentage%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = Color.White
            )
            Text(
                text = "DONE",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFBAE6FD)
            )
        }
    }
}

@Composable
private fun DashboardKpiTile(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChartLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun WeeklyTargetGroupedBarChart(
    days: List<DailyProgressSummary>,
    selectedDayName: String,
    dailyGoalReference: Int?,
    onSelectDay: (DailyProgressSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxDataValue = remember(days, dailyGoalReference) {
        val rawMax = maxOf(
            days.maxOfOrNull { maxOf(it.servicedCount, it.targetCount) } ?: 4,
            dailyGoalReference ?: 0,
            4
        )
        // Nice clean top ceiling divisible by 2
        val padded = rawMax + 1
        if (padded % 2 == 0) padded else padded + 1
    }

    val animatedServicedFractions = days.map { day ->
        animateFloatAsState(
            targetValue = (day.servicedCount.toFloat() / maxDataValue.toFloat()).coerceIn(0f, 1f),
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "serviced_${day.dayName}"
        ).value
    }
    val animatedTargetFractions = days.map { day ->
        animateFloatAsState(
            targetValue = (day.targetCount.toFloat() / maxDataValue.toFloat()).coerceIn(0f, 1f),
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "target_${day.dayName}"
        ).value
    }

    val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val targetBarColor = MaterialTheme.colorScheme.secondaryContainer
    val targetStrokeColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val selectedOutlineColor = MaterialTheme.colorScheme.primary
    val goalLineColor = Color(0xFFF59E0B)

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // Left Y-axis scale ticks (Max, Mid, 0)
            Column(
                modifier = Modifier
                    .width(26.dp)
                    .fillMaxHeight()
                    .padding(top = 18.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = maxDataValue.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = ceil(maxDataValue / 2.0).toInt().toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "0",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Main Canvas + Value Top Badges
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 20.dp, bottom = 4.dp)
                        .pointerInput(days) {
                            detectTapGestures { offset ->
                                if (days.isNotEmpty()) {
                                    val slotWidth = size.width / days.size
                                    val idx = (offset.x / slotWidth).toInt().coerceIn(0, days.lastIndex)
                                    onSelectDay(days[idx])
                                }
                            }
                        }
                ) {
                    val chartWidth = size.width
                    val chartHeight = size.height
                    if (days.isEmpty() || chartHeight <= 0f) return@Canvas

                    // Horizontal grid lines at 0%, 50%, 100%
                    listOf(0f, 0.5f, 1f).forEach { fraction ->
                        val y = chartHeight - (chartHeight * fraction)
                        drawLine(
                            color = gridLineColor,
                            start = Offset(0f, y),
                            end = Offset(chartWidth, y),
                            strokeWidth = if (fraction == 0f) 2f else 1.2f
                        )
                    }

                    // Optional Dashed Daily Target Line
                    if (dailyGoalReference != null && dailyGoalReference > 0) {
                        val refFraction = (dailyGoalReference.toFloat() / maxDataValue.toFloat()).coerceIn(0f, 1f)
                        val refY = chartHeight - (chartHeight * refFraction)
                        drawLine(
                            color = goalLineColor.copy(alpha = 0.85f),
                            start = Offset(0f, refY),
                            end = Offset(chartWidth, refY),
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        )
                    }

                    val slotWidth = chartWidth / days.size
                    val pairWidth = (slotWidth * 0.72f).coerceAtMost(42.dp.toPx())
                    val singleBarWidth = (pairWidth - 3.dp.toPx()) / 2f
                    val gapBetweenBars = 3.dp.toPx()

                    days.forEachIndexed { index, day ->
                        val slotCenterX = (index * slotWidth) + (slotWidth / 2f)
                        val leftBarX = slotCenterX - (pairWidth / 2f)
                        val rightBarX = leftBarX + singleBarWidth + gapBetweenBars
                        val isSelected = day.dayName.equals(selectedDayName, ignoreCase = true)

                        // Selected slot highlight backdrop
                        if (isSelected) {
                            drawRoundRect(
                                color = selectedOutlineColor.copy(alpha = 0.08f),
                                topLeft = Offset(index * slotWidth + 2.dp.toPx(), 0f),
                                size = Size(slotWidth - 4.dp.toPx(), chartHeight),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                            )
                        }

                        // Target Bar (Left of pair)
                        val targetFraction = animatedTargetFractions[index]
                        val targetBarHeight = if (day.targetCount > 0) {
                            (chartHeight * targetFraction).coerceAtLeast(4.dp.toPx())
                        } else {
                            2.dp.toPx()
                        }
                        val targetTop = chartHeight - targetBarHeight
                        drawRoundRect(
                            color = targetBarColor,
                            topLeft = Offset(leftBarX, targetTop),
                            size = Size(singleBarWidth, targetBarHeight),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                        )
                        if (day.targetCount > 0) {
                            drawRoundRect(
                                color = targetStrokeColor,
                                topLeft = Offset(leftBarX, targetTop),
                                size = Size(singleBarWidth, targetBarHeight),
                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }

                        // Serviced Bar (Right of pair)
                        val servicedFraction = animatedServicedFractions[index]
                        val servicedBarHeight = if (day.servicedCount > 0) {
                            (chartHeight * servicedFraction).coerceAtLeast(6.dp.toPx())
                        } else {
                            3.dp.toPx()
                        }
                        val servicedTop = chartHeight - servicedBarHeight
                        val servicedBrush = when {
                            day.servicedCount == 0 -> Brush.verticalGradient(
                                listOf(Color(0xFFCBD5E1), Color(0xFF94A3B8))
                            )
                            day.targetCount > 0 && day.servicedCount >= day.targetCount -> Brush.verticalGradient(
                                listOf(Color(0xFF34D399), Color(0xFF059669))
                            )
                            else -> Brush.verticalGradient(
                                listOf(Color(0xFF38BDF8), Color(0xFF0284C7))
                            )
                        }
                        drawRoundRect(
                            brush = servicedBrush,
                            topLeft = Offset(rightBarX, servicedTop),
                            size = Size(singleBarWidth, servicedBarHeight),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                        )
                    }
                }

                // Serviced / Target top value readouts
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    days.forEach { day ->
                        val isSelected = day.dayName.equals(selectedDayName, ignoreCase = true)
                        Text(
                            text = "${day.servicedCount}/${day.targetCount}",
                            fontSize = 10.sp,
                            fontWeight = if (isSelected || day.isToday) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = when {
                                day.targetCount > 0 && day.servicedCount >= day.targetCount -> Color(0xFF059669)
                                isSelected -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Bottom Accessible Day Labels Row (48dp height touch targets)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 32.dp)
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            days.forEach { day ->
                val isSelected = day.dayName.equals(selectedDayName, ignoreCase = true)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectDay(day) }
                        .testTag("chart_day_${day.dayName}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = day.shortDay,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected || day.isToday) FontWeight.ExtraBold else FontWeight.Medium,
                        color = when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            day.isToday -> Color(0xFF059669)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    if (day.isToday || isSelected) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(if (day.isToday) Color(0xFF10B981) else MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayBreakdownCard(
    day: DailyProgressSummary,
    onStartService: (Customer) -> Unit,
    onLogWaterChemistry: (Customer) -> Unit,
    onOpenCustomerProfile: (Customer) -> Unit
) {
    val pct = if (day.targetCount > 0) {
        ((day.servicedCount.toFloat() / day.targetCount.toFloat()) * 100f).toInt().coerceIn(0, 999)
    } else if (day.servicedCount > 0) 100 else 0

    val statusBadge = when {
        day.targetCount == 0 && day.servicedCount == 0 -> "Off / Rest Day" to MaterialTheme.colorScheme.surfaceVariant
        day.servicedCount >= day.targetCount -> "Target Met" to Color(0xFFDCFCE7)
        day.servicedCount > 0 -> "In Progress ($pct%)" to Color(0xFFE0F2FE)
        else -> "Pending Start" to Color(0xFFFEF3C7)
    }
    val statusTextColor = when {
        day.targetCount == 0 && day.servicedCount == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
        day.servicedCount >= day.targetCount -> Color(0xFF15803D)
        day.servicedCount > 0 -> Color(0xFF0369A1)
        else -> Color(0xFFB45309)
    }
    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.US) }

    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("day_breakdown_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (day.isToday) "${day.dayName} (Today)" else day.dayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${day.servicedCount} serviced of ${day.targetCount} target • ${day.scheduledCount} scheduled",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusBadge.second
                ) {
                    Text(
                        text = statusBadge.first,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusTextColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Serviced Pools List
            if (day.servicedPools.isNotEmpty()) {
                val isDark = com.example.ui.theme.LocalIsDarkTheme.current
                Text(
                    text = "Completed Pools (${day.servicedPools.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isDark) Color(0xFF34D399) else Color(0xFF15803D)
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    day.servicedPools.forEach { pool ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isDark) Color(0xFF064E3B).copy(alpha = 0.35f) else Color(0xFFF0FDF4),
                            border = BorderStroke(
                                1.75.dp,
                                if (isDark) Color(0xFF34D399).copy(alpha = 0.72f) else Color(0xFF16A34A).copy(alpha = 0.75f)
                            ),
                            shadowElevation = 3.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isDark) Color(0xFF059669) else Color(0xFF16A34A),
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "Serviced",
                                            tint = Color.White,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pool.customerName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFFD1FAE5) else Color(0xFF14532D),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${pool.sourceLabel} • ${timeFormatter.format(Date(pool.timestamp))}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isDark) Color(0xFF6EE7B7) else Color(0xFF166534)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Remaining Pending Pools
            if (day.pendingCustomers.isNotEmpty()) {
                val isDark = com.example.ui.theme.LocalIsDarkTheme.current
                val themeMode = com.example.ui.theme.LocalAppThemeMode.current
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Text(
                    text = "Remaining Scheduled (${day.pendingCustomers.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    day.pendingCustomers.forEach { customer ->
                        val vTheme = getCustomerVisualTheme(customer, isDark, themeMode)
                        Surface(
                            onClick = { onOpenCustomerProfile(customer) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.75.dp,
                                vTheme.borderColor.copy(alpha = if (isDark) 0.80f else 0.82f)
                            ),
                            shadowElevation = 3.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(vTheme.cardTint, MaterialTheme.colorScheme.surface)
                                        )
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = vTheme.primaryColor,
                                    border = BorderStroke(1.dp, vTheme.accentStripe),
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "#${customer.stopOrder}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Black,
                                            color = Color.White
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = customer.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${customer.poolType} • ${"%,d".format(customer.poolGallons)} gal",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = vTheme.onContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { onStartService(customer) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Service", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            if (day.servicedPools.isEmpty() && day.pendingCustomers.isEmpty()) {
                Text(
                    text = "No pools scheduled or logged for ${day.dayName}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TeamWeeklyComparisonCard(summary: TechnicianWeeklySummary) {
    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("team_leaderboard_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = Color(0xFFD97706),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Team Weekly Progress",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            summary.teamEntries.forEach { entry ->
                val progress = if (entry.targetThisWeek > 0) {
                    (entry.servicedThisWeek.toFloat() / entry.targetThisWeek.toFloat()).coerceIn(0f, 1f)
                } else 0f

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = entry.technicianName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (entry.isCurrentTech) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (entry.isCurrentTech) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = entry.truckNumber,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${entry.servicedThisWeek} / ${entry.targetThisWeek}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (entry.servicedThisWeek >= entry.targetThisWeek && entry.targetThisWeek > 0) {
                                Color(0xFF059669)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (entry.servicedThisWeek >= entry.targetThisWeek && entry.targetThisWeek > 0) {
                            Color(0xFF10B981)
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditWeeklyTargetDialog(
    currentGoal: Int,
    currentMode: WeeklyTargetMode,
    currentIncludeSaturday: Boolean,
    onDismiss: () -> Unit,
    onSave: (Int, WeeklyTargetMode, Boolean) -> Unit
) {
    var goal by remember { mutableIntStateOf(currentGoal) }
    var mode by remember { mutableStateOf(currentMode) }
    var includeSaturday by remember { mutableStateOf(currentIncludeSaturday) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("edit_target_dialog"),
        title = {
            Text("Weekly Target Settings", fontWeight = FontWeight.ExtraBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = "Set how daily completion bars are measured against technician targets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Daily Pool Target Stepper
                Text(
                    text = "Daily Pool Target",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { if (goal > 1) goal -= 1 },
                        enabled = goal > 1,
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("target_decrement_btn")
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Decrease Target")
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$goal pools",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${goal * (if (includeSaturday) 6 else 5)} weekly goal",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedButton(
                        onClick = { if (goal < 20) goal += 1 },
                        enabled = goal < 20,
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("target_increment_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Increase Target")
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(3, 4, 5, 6, 8).forEach { preset ->
                        FilterChip(
                            selected = goal == preset,
                            onClick = { goal = preset },
                            label = { Text("$preset/day", fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                HorizontalDivider()

                // Include Saturday switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Include Saturday Target",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Count Saturday toward fixed weekly goals",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = includeSaturday,
                        onCheckedChange = { includeSaturday = it }
                    )
                }

                // Target Mode Choice
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = mode == WeeklyTargetMode.DAILY_GOAL,
                        onClick = { mode = WeeklyTargetMode.DAILY_GOAL },
                        label = { Text("Fixed Goal", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = mode == WeeklyTargetMode.SCHEDULED_STOPS,
                        onClick = { mode = WeeklyTargetMode.SCHEDULED_STOPS },
                        label = { Text("Scheduled Route", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(goal, mode, includeSaturday) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("target_save_btn")
            ) {
                Text("Save Target")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}
