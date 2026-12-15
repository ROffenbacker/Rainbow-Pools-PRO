package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Customer
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.PoolHealthTier
import com.example.util.PoolWaterHealthScore
import java.util.Locale

enum class AccountsTableSortColumn {
    NAME,
    ROUTE,
    RATE
}

private val ROUTE_DAY_ORDER = mapOf(
    "monday" to 1,
    "tuesday" to 2,
    "wednesday" to 3,
    "thursday" to 4,
    "friday" to 5,
    "saturday" to 6,
    "sunday" to 7
)

fun routeDaySortIndex(day: String): Int =
    ROUTE_DAY_ORDER[day.trim().lowercase(Locale.US)] ?: 99

/**
 * Sticky-style top header for the virtualized Accounts table inside a LazyColumn.
 */
@Composable
fun AccountsTableHeader(
    hasAdminAccess: Boolean,
    sortColumn: AccountsTableSortColumn,
    sortAscending: Boolean,
    onToggleSort: (AccountsTableSortColumn) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val headerBg = if (isDark) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)
    }
    val borderColor = MaterialTheme.colorScheme.outlineVariant

    fun sortLabel(base: String, column: AccountsTableSortColumn): String {
        return if (sortColumn == column) {
            "$base ${if (sortAscending) "↑" else "↓"}"
        } else {
            base
        }
    }

    Surface(
        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
        color = headerBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("accounts_table_header")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = sortLabel("ACCOUNT", AccountsTableSortColumn.NAME),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.5.sp),
                fontWeight = FontWeight.ExtraBold,
                color = if (sortColumn == AccountsTableSortColumn.NAME) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .weight(1.9f)
                    .clickable { onToggleSort(AccountsTableSortColumn.NAME) }
                    .testTag("accounts_sort_name")
            )
            Text(
                text = sortLabel("ROUTE", AccountsTableSortColumn.ROUTE),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.5.sp),
                fontWeight = FontWeight.ExtraBold,
                color = if (sortColumn == AccountsTableSortColumn.ROUTE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .width(68.dp)
                    .clickable { onToggleSort(AccountsTableSortColumn.ROUTE) }
                    .testTag("accounts_sort_route")
            )
            if (hasAdminAccess) {
                Text(
                    text = sortLabel("RATE", AccountsTableSortColumn.RATE),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.5.sp),
                    fontWeight = FontWeight.ExtraBold,
                    color = if (sortColumn == AccountsTableSortColumn.RATE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .width(56.dp)
                        .clickable { onToggleSort(AccountsTableSortColumn.RATE) }
                        .testTag("accounts_sort_rate")
                )
            }
            Box(modifier = Modifier.width(44.dp))
        }
    }
}

/**
 * High-density spreadsheet row for a single pool account. Designed for lazy virtualization
 * across 100+ accounts while keeping full profile details and quick actions 1 tap away.
 */
@Composable
fun AccountsTableRow(
    customer: Customer,
    visitCount: Int,
    index: Int,
    isLast: Boolean,
    hasAdminAccess: Boolean,
    onRowClick: () -> Unit,
    onStartService: () -> Unit,
    onOpenPortal: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSendSms: () -> Unit,
    onLogWaterChemistry: () -> Unit,
    onCreateInvoice: () -> Unit,
    modifier: Modifier = Modifier,
    healthScore: PoolWaterHealthScore? = null
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    var menuExpanded by remember { mutableStateOf(false) }

    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val rowBg = if (index % 2 == 1) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.22f else 0.24f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    val isSalt = customer.poolType.contains("salt", ignoreCase = true)
    val accentColor = when {
        isSalt && isDark -> Color(0xFF2DD4BF)
        isSalt -> Color(0xFF0D9488)
        isDark -> Color(0xFF60A5FA)
        else -> Color(0xFF2563EB)
    }
    val dayShort = remember(customer.serviceDayOfWeek) {
        val clean = customer.serviceDayOfWeek.trim()
        if (clean.length >= 3) clean.take(3).replaceFirstChar { it.uppercaseChar() } else clean.ifBlank { "—" }
    }
    val techShort = remember(customer.assignedTechnician) {
        customer.assignedTechnician.trim().substringBefore(' ').ifBlank { "Unassigned" }
    }
    val gallonsCompact = remember(customer.poolGallons) {
        when {
            customer.poolGallons <= 0 -> null
            customer.poolGallons >= 1000 -> "${String.format(Locale.US, "%.0f", customer.poolGallons / 1000.0)}k gal"
            else -> "${customer.poolGallons} gal"
        }
    }
    val hasPetWarning = remember(customer.petWarning) {
        val p = customer.petWarning.trim().lowercase(Locale.US)
        p.isNotBlank() && p != "none" && p != "no" && p != "no pets" && p != "n/a"
    }
    val streetAddress = remember(customer.address) {
        customer.address.substringBefore(',').trim()
    }
    val subLine = remember(streetAddress, isSalt, gallonsCompact, customer.gateCode, hasPetWarning) {
        buildList {
            if (streetAddress.isNotBlank()) add(streetAddress)
            add(if (isSalt) "Salt" else "Cl")
            if (gallonsCompact != null) add(gallonsCompact)
            if (customer.gateCode.isNotBlank()) add("Gate")
            if (hasPetWarning) add("Pet")
        }.joinToString(" • ")
    }
    val rateStr = remember(customer.monthlyRate) {
        "$${String.format(Locale.US, "%,d", customer.monthlyRate.toInt())}"
    }

    val bottomShape = if (isLast) {
        RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp)
    } else {
        RoundedCornerShape(0.dp)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(bottomShape)
            .background(rowBg)
            .drawBehind {
                val stroke = 1.dp.toPx()
                // Left & right hairline borders connecting seamlessly with the header
                drawLine(
                    color = borderColor,
                    start = Offset(stroke / 2f, 0f),
                    end = Offset(stroke / 2f, size.height),
                    strokeWidth = stroke
                )
                drawLine(
                    color = borderColor,
                    start = Offset(size.width - stroke / 2f, 0f),
                    end = Offset(size.width - stroke / 2f, size.height),
                    strokeWidth = stroke
                )
                if (isLast) {
                    drawLine(
                        color = borderColor,
                        start = Offset(0f, size.height - stroke / 2f),
                        end = Offset(size.width, size.height - stroke / 2f),
                        strokeWidth = stroke
                    )
                }
            }
            .testTag("account_table_row_${customer.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onRowClick)
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Account Name + Street / Pool Spec Summary (2 compact lines)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1.9f)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .height(32.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(accentColor)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = customer.name,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                lineHeight = 16.sp
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (healthScore != null && healthScore.lsiValue != null) {
                            val badgeColor = when (healthScore.tier) {
                                PoolHealthTier.PRISTINE -> if (isDark) Color(0xFF34D399) else Color(0xFF059669)
                                PoolHealthTier.WATCH -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
                                PoolHealthTier.ATTENTION -> if (isDark) Color(0xFFFB7185) else Color(0xFFDC2626)
                            }
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = badgeColor.copy(alpha = if (isDark) 0.18f else 0.12f),
                                border = BorderStroke(0.75.dp, badgeColor.copy(alpha = 0.42f)),
                                modifier = Modifier.testTag("account_health_badge_${customer.id}")
                            ) {
                                Text(
                                    text = "${healthScore.grade} ${healthScore.score}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        lineHeight = 11.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.Black,
                                    color = badgeColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = subLine,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            lineHeight = 13.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Route Day + Assigned Tech
            Column(
                modifier = Modifier.width(68.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.55f else 0.75f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Text(
                        text = dayShort,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            lineHeight = 12.sp
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = techShort,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        lineHeight = 12.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Monthly Rate + Visit Count (Admin)
            if (hasAdminAccess) {
                Column(
                    modifier = Modifier.width(56.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = rateStr,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.5.sp,
                            lineHeight = 15.sp
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.End
                    )
                    Text(
                        text = if (visitCount == 1) "1 visit" else "$visitCount visits",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            lineHeight = 12.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.End
                    )
                }
            }

            // Row Actions Overflow Menu (48dp touch target)
            Box(
                modifier = Modifier.width(44.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(40.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("account_row_menu_${customer.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Account actions for ${customer.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Service Pool", fontWeight = FontWeight.SemiBold) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.CleaningServices,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onStartService()
                        },
                        modifier = Modifier.testTag("service_customer_button_${customer.id}")
                    )
                    DropdownMenuItem(
                        text = { Text("Open Full Profile") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRowClick()
                        },
                        modifier = Modifier.testTag("view_profile_btn_${customer.id}")
                    )
                    DropdownMenuItem(
                        text = { Text("Log Chemistry") },
                        leadingIcon = { Icon(Icons.Default.Science, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onLogWaterChemistry()
                        }
                    )
                    if (customer.phone.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text("Call Customer") },
                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}"))
                                    )
                                }.onFailure {
                                    Toast.makeText(context, "Unable to open phone dialer", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Send SMS") },
                        leadingIcon = { Icon(Icons.Default.Sms, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onSendSms()
                        }
                    )
                    if (hasAdminAccess) {
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Edit Account") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Bill Monthly Rate ($rateStr)") },
                            leadingIcon = { Icon(Icons.Default.Paid, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onCreateInvoice()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Customer Portal") },
                            leadingIcon = { Icon(Icons.Default.OpenInBrowser, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOpenPortal()
                            }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Delete Account",
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                            modifier = Modifier.testTag("delete_customer_button_${customer.id}")
                        )
                    }
                }
            }
        }

        if (!isLast) {
            HorizontalDivider(
                thickness = 0.75.dp,
                color = borderColor.copy(alpha = 0.65f)
            )
        }
    }
}
