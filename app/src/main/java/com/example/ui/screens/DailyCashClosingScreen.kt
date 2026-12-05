package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AiAlertItem
import com.example.model.AiExceptionScope
import com.example.model.AiTargetType
import com.example.model.AppModule
import com.example.model.CashClosing
import com.example.model.CashClosingSummary
import com.example.model.PermissionAction
import com.example.model.UserRole
import com.example.ui.components.AiAlertDetailDialog
import com.example.ui.components.InlineAiRowIndicators
import com.example.ui.components.StatusBadge
import com.example.ui.components.aiAuditCardBorder
import com.example.ui.components.aiAuditCardContainerColor
import com.example.ui.theme.*
import com.example.viewmodel.WaterPlantViewModel
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun DailyCashClosingScreen(
    viewModel: WaterPlantViewModel,
    onClosingSubmitted: () -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val currentUser by viewModel.currentUser.collectAsState()
    val paymentsList by viewModel.payments.collectAsState()
    val expensesList by viewModel.expenses.collectAsState()
    val deliveriesList by viewModel.deliveries.collectAsState()
    val previousClosings by viewModel.cashClosings.collectAsState()
    val aiSettings by viewModel.aiSettings.collectAsState()
    val gestureSettings by viewModel.gestureSettings.collectAsState()
    val allAiAlerts by viewModel.allAiAlerts.collectAsState()
    val cashSummary: CashClosingSummary = remember(today, paymentsList, expensesList, deliveriesList, previousClosings) {
        viewModel.getDailyCashSummary(today)
    }
    val closingAiAlerts = remember(allAiAlerts) {
        allAiAlerts.filter { it.targetType == AiTargetType.CASH_CLOSING }
    }
    val isAdmin = currentUser.isSuperAdmin || currentUser.role == UserRole.ADMIN
    val canSubmitClosing = isAdmin ||
        viewModel.hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.ADD)
    val canApproveClosing = isAdmin ||
        viewModel.hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.APPROVE)
    val canDeleteClosing = isAdmin ||
        viewModel.hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.DELETE)

    // Unified drawer expected closing: Last Day Closing + Today Cash Collection - Today Cash Expense (all cash expenses)
    val todayCollectionCash = cashSummary.customerCashCollected
    val todayExpenseCash = cashSummary.liveAllCashExpenses
    val expectedDrawerCash = cashSummary.liveCashInHand

    var actualCashText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var showPastClosings by remember { mutableStateOf(false) }
    var closingToApprove by remember { mutableStateOf<CashClosing?>(null) }
    var closingToReject by remember { mutableStateOf<CashClosing?>(null) }
    var closingToDelete by remember { mutableStateOf<CashClosing?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var expandedClosingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var activeAiAlert by remember { mutableStateOf<AiAlertItem?>(null) }
    val submitGuard = remember { AtomicBoolean(false) }

    val parsedActualCash = actualCashText.toDoubleOrNull()
    val actualCash = parsedActualCash ?: 0.0
    val difference = actualCash - expectedDrawerCash
    val isBalanced = kotlin.math.abs(difference) < 0.01
    val isShortage = difference < -0.01

    fun formatRs(amount: Double, showPlus: Boolean = false): String {
        val absRounded = kotlin.math.round(kotlin.math.abs(amount)).toLong()
        val prefix = when {
            amount < -0.01 -> "-Rs. "
            showPlus && absRounded > 0L -> "+Rs. "
            else -> "Rs. "
        }
        return prefix + numberFmt.format(absRounded)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(WaterSkySurface),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. COMPACT LIVE CASH IN HAND NUMBER BOARD
        item {
            LiveCashInHandNumberBoard(
                liveCash = expectedDrawerCash,
                today = today,
                formattedCash = formatRs(expectedDrawerCash)
            )
        }

        // Optional compact AI Cash Closing Alerts
        if (aiSettings.enabled && closingAiAlerts.isNotEmpty()) {
            items(closingAiAlerts, key = { it.id }) { alert ->
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = aiAuditCardContainerColor(listOf(alert), aiSettings, Color(0xFFFFF8E1))
                    ),
                    border = aiAuditCardBorder(listOf(alert), aiSettings, BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f))),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { activeAiAlert = alert }
                        .testTag("cash_closing_ai_alert_${alert.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = alert.title(aiSettings.language),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyDark,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 6.dp)
                        )
                        InlineAiRowIndicators(
                            alerts = listOf(alert),
                            settings = aiSettings,
                            onOpenAlert = { activeAiAlert = it }
                        )
                    }
                }
            }
        }

        // 2. COMPACT CASH SUMMARY CARD:
        //    Line 1: Last Day Drawer Closing | Rs. X
        //    Middle: Daily Cash vs Expense (Today Collection | Today Expense)
        //    Line 3: Expected Drawer Closing | Rs. X
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, BorderLight),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cash_closing_summary_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Row 1: Last Day Drawer Closing (single crisp line)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LockClock,
                                contentDescription = null,
                                tint = WaterNavyPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Last Day Drawer Closing",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimaryDark,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = formatRs(cashSummary.openingCash),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = WaterNavyPrimary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.testTag("last_day_drawer_closing_value")
                        )
                    }

                    HorizontalDivider(color = BorderLight.copy(alpha = 0.8f))

                    // Row 2: Daily Cash vs Expense (Today's Collection & Combined Cash Expense)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Daily Cash vs Expense",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = WaterNavyPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (cashSummary.digitalCollected > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = WaterSkyLight
                                ) {
                                    Text(
                                        text = "Online: ${formatRs(cashSummary.digitalCollected)}",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = WaterNavyPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Today Collection Tile
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SuccessGreenLight,
                                border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.22f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("today_collection_tile")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 9.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Collection",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SuccessGreen,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = formatRs(todayCollectionCash, showPlus = true),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = SuccessGreen,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ArrowDownward,
                                        contentDescription = "Collection",
                                        tint = SuccessGreen,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }

                            // Today Expense Tile (Combines all cash expenses without OPEX/CAPEX jargon)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ErrorRedLight,
                                border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.22f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("today_expense_tile")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 9.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Expense",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ErrorRed,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = if (todayExpenseCash > 0.0) "-${formatRs(todayExpenseCash)}" else "Rs. 0",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = ErrorRed,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ArrowUpward,
                                        contentDescription = "Expense",
                                        tint = ErrorRed,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = BorderLight.copy(alpha = 0.8f))

                    // Row 3: Expected Drawer Closing (single highlighted line)
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = WaterSkyLight,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Expected Drawer Closing",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyDark,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Text(
                                text = formatRs(expectedDrawerCash),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                color = WaterNavyPrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("expected_drawer_closing_value")
                            )
                        }
                    }
                }
            }
        }

        // 3. COMPACT PHYSICAL CASH COUNT CARD
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, BorderLight),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Header row + Match Expected pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Physical Cash Count",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            color = WaterNavyPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = WaterSkyLight,
                            border = BorderStroke(1.dp, WaterAqua.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .clickable {
                                    actualCashText = kotlin.math.round(expectedDrawerCash).toLong().toString()
                                }
                                .testTag("fill_expected_cash_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoFixHigh,
                                    contentDescription = "Match Expected",
                                    tint = WaterNavyPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Match Expected",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WaterNavyPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Compact Actual Cash Input
                    CompactClosingInputBox(
                        value = actualCashText,
                        onValueChange = { actualCashText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' } },
                        prefix = "Rs.",
                        placeholder = "Actual Cash Counted*",
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("actual_cash_in_hand_input")
                    )

                    // Compact 1-Line Difference Indicator
                    if (actualCashText.isNotBlank() && parsedActualCash != null) {
                        val statusBg = when {
                            isBalanced -> SuccessGreenLight
                            isShortage -> ErrorRedLight
                            else -> WarningAmberLight
                        }
                        val statusFg = when {
                            isBalanced -> SuccessGreen
                            isShortage -> ErrorRed
                            else -> WarningAmber
                        }
                        val statusIcon = when {
                            isBalanced -> Icons.Default.CheckCircle
                            isShortage -> Icons.Default.Warning
                            else -> Icons.Default.Info
                        }
                        val statusLabel = when {
                            isBalanced -> "Balanced • Cash matches"
                            isShortage -> "Shortage • Needs approval"
                            else -> "Surplus • Needs approval"
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = statusBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 9.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = statusIcon,
                                        contentDescription = null,
                                        tint = statusFg,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = statusLabel,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp,
                                        color = statusFg,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (isBalanced) "Rs. 0" else formatRs(difference, showPlus = true),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp,
                                    color = statusFg,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Compact Notes Input
                    CompactClosingInputBox(
                        value = notes,
                        onValueChange = { notes = it },
                        prefix = null,
                        placeholder = "Closing Notes (Optional)",
                        keyboardType = KeyboardType.Text,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("closing_notes_input")
                    )

                    com.example.util.SpellCheckSuggestionBar(
                        text = notes,
                        enabled = gestureSettings.spellCheckEnabled,
                        onApplyText = { notes = it }
                    )

                    // Submit Button (42dp compact + atomic double-tap protection)
                    Button(
                        onClick = {
                            if (canSubmitClosing && parsedActualCash != null && submitGuard.compareAndSet(false, true)) {
                                val effectiveSummary = cashSummary.copy(
                                    cashExpenses = todayExpenseCash,
                                    expectedClosingCash = expectedDrawerCash
                                )
                                viewModel.submitCashClosing(effectiveSummary, parsedActualCash, notes.trim())
                                actualCashText = ""
                                notes = ""
                                onClosingSubmitted()
                                submitGuard.set(false)
                            }
                        },
                        colors = waterPrimaryButtonColors(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .testTag("submit_cash_closing_btn"),
                        shape = RoundedCornerShape(10.dp),
                        enabled = canSubmitClosing && parsedActualCash != null
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (canSubmitClosing) "Submit Cash Closing" else "View-Only",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 4. PAST CLOSINGS HEADER WITH SHOW / HIDE TOGGLE BUTTON
        item {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = Color.White,
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = WaterNavyPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Past Closings (${previousClosings.size})",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = WaterNavyPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (canDeleteClosing && previousClosings.isNotEmpty() && showPastClosings) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ErrorRedLight,
                                modifier = Modifier
                                    .clickable { showClearAllDialog = true }
                                    .testTag("clear_all_past_closings_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteSweep,
                                        contentDescription = "Clear Past Closings",
                                        tint = ErrorRed,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Clear",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ErrorRed,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        // Dedicated Show / Hide Past Closings Toggle Button
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (showPastClosings) WaterNavyPrimary else WaterSkyLight,
                            border = BorderStroke(1.dp, WaterNavyPrimary.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .clickable { showPastClosings = !showPastClosings }
                                .testTag("toggle_past_closings_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (showPastClosings) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPastClosings) "Hide Past Closings" else "View Past Closings",
                                    tint = if (showPastClosings) Color.White else WaterNavyPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (showPastClosings) "Hide" else "View",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (showPastClosings) Color.White else WaterNavyPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. PAST CLOSING LIST (Shown only when toggled ON)
        if (showPastClosings) {
            if (previousClosings.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.HistoryToggleOff,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "No past closing records yet.",
                                color = TextSecondaryDark,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            } else {
                items(previousClosings, key = { it.id }) { close ->
                    val isExpanded = close.id in expandedClosingIds
                    val status = close.effectiveApprovalStatus
                    val (badgeLabel, badgeBg, badgeFg) = when {
                        close.isBalanced -> Triple("Balanced", SuccessGreenLight, SuccessGreen)
                        status == "APPROVED" -> Triple("Approved", SuccessGreenLight, SuccessGreen)
                        status == "REJECTED" -> Triple("Rejected", ErrorRedLight, ErrorRed)
                        else -> Triple("Pending (${close.difference.toInt()})", WarningOrangeLight, WarningOrange)
                    }

                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, if (isExpanded) WaterAqua.copy(alpha = 0.6f) else BorderLight),
                        elevation = CardDefaults.cardElevation(defaultElevation = if (isExpanded) 2.dp else 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("past_closing_card_${close.id}")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedClosingIds = if (isExpanded) {
                                            expandedClosingIds - close.id
                                        } else {
                                            expandedClosingIds + close.id
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = WaterSkyLight,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.CalendarToday,
                                                contentDescription = null,
                                                tint = WaterNavyPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = close.date,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.5.sp,
                                            color = WaterNavyPrimary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = formatRs(close.actualClosingCash),
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 11.sp,
                                                color = TextPrimaryDark,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            StatusBadge(
                                                text = badgeLabel,
                                                backgroundColor = badgeBg,
                                                textColor = badgeFg
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = if (isExpanded) WaterNavyPrimary else WaterSkyLight,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("past_closing_dropdown_${close.id}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = if (isExpanded) "Hide details" else "Show details",
                                            tint = if (isExpanded) Color.White else WaterNavyPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = isExpanded,
                                enter = expandVertically(),
                                exit = shrinkVertically()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFFF8FAFC))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    HorizontalDivider(color = BorderLight)
                                    PastClosingDetailRow("Closed By", close.closedBy.ifBlank { "Staff" })
                                    PastClosingDetailRow("Last Day Closing", formatRs(close.openingCash))
                                    PastClosingDetailRow("Collection", formatRs(close.customerCashCollected, showPlus = true), SuccessGreen)
                                    PastClosingDetailRow("Expense", if (close.cashExpenses > 0.0) "-${formatRs(close.cashExpenses)}" else "Rs. 0", ErrorRed)
                                    PastClosingDetailRow("Expected Closing", formatRs(close.expectedClosingCash), WaterNavyPrimary)
                                    PastClosingDetailRow("Actual Counted", formatRs(close.actualClosingCash), WaterNavyDark)
                                    if (!close.isBalanced) {
                                        PastClosingDetailRow(
                                            "Difference",
                                            formatRs(close.difference, showPlus = true),
                                            if (close.difference < 0) ErrorRed else WarningOrange
                                        )
                                    }
                                    PastClosingDetailRow(
                                        "Next Day Opening",
                                        formatRs(close.carryForwardOpeningCash),
                                        WaterNavyPrimary
                                    )
                                    if (close.notes.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(7.dp),
                                            color = Color.White,
                                            border = BorderStroke(1.dp, BorderLight),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Note: ${close.notes}",
                                                fontSize = 10.sp,
                                                color = TextSecondaryDark,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }
                                    }

                                    if (canApproveClosing && close.isDifferencePendingApproval) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 3.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { closingToReject = close },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.weight(1f).height(34.dp)
                                            ) {
                                                Text("Reject Diff", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                            }
                                            Button(
                                                onClick = { closingToApprove = close },
                                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.weight(1f).height(34.dp)
                                            ) {
                                                Text("Approve Diff", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }

                                    if (canDeleteClosing) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(
                                                onClick = { closingToDelete = close },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.testTag("delete_closing_btn_${close.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteOutline,
                                                    contentDescription = "Delete Record",
                                                    tint = ErrorRed,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Delete Record",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ErrorRed,
                                                    maxLines = 1,
                                                    softWrap = false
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
        }
    }

    // Dialogs (single clean set — duplicates removed)
    closingToApprove?.let { closing ->
        AlertDialog(
            onDismissRequest = { closingToApprove = null },
            containerColor = Color.White,
            title = { Text("Approve Cash Closing Difference?", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = WaterNavyPrimary) },
            text = {
                Text(
                    "Difference ${formatRs(closing.difference, showPlus = true)} will be settled. Next day opens with actual drawer cash (${formatRs(closing.actualClosingCash)}).",
                    fontSize = 11.5.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.approveCashClosingDifference(closing.id)
                        closingToApprove = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White)
                ) {
                    Text("Approve", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { closingToApprove = null }) { Text("Cancel") }
            }
        )
    }

    closingToReject?.let { closing ->
        AlertDialog(
            onDismissRequest = { closingToReject = null },
            containerColor = Color.White,
            title = { Text("Reject Cash Closing Difference?", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ErrorRed) },
            text = {
                Text(
                    "Difference will NOT be deducted. Next day continues from Expected Cash (${formatRs(closing.expectedClosingCash)}).",
                    fontSize = 11.5.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.rejectCashClosingDifference(closing.id)
                        closingToReject = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White)
                ) {
                    Text("Reject", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { closingToReject = null }) { Text("Cancel") }
            }
        )
    }

    closingToDelete?.let { closing ->
        AlertDialog(
            onDismissRequest = { closingToDelete = null },
            containerColor = Color.White,
            title = { Text("Delete Past Closing Record?", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ErrorRed) },
            text = {
                Text(
                    "Delete cash closing record for ${closing.date} (${formatRs(closing.actualClosingCash)})? This will also sync to cloud.",
                    fontSize = 11.5.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCashClosing(closing.id)
                        expandedClosingIds = expandedClosingIds - closing.id
                        closingToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White)
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { closingToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            containerColor = Color.White,
            title = { Text("Clear All Past Closing Records?", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ErrorRed) },
            text = {
                Text(
                    "Remove all ${previousClosings.size} saved cash closing record(s)?",
                    fontSize = 11.5.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearPastCashClosings(beforeDate = null)
                        expandedClosingIds = emptySet()
                        showClearAllDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White)
                ) {
                    Text("Clear All", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (activeAiAlert != null) {
        AiAlertDetailDialog(
            alert = activeAiAlert!!,
            settings = aiSettings,
            onToggleLanguage = { viewModel.toggleAiLanguage() },
            onApplyFix = { alert -> viewModel.applyAiAlertFix(alert) },
            onAllowOnce = { alert -> viewModel.ignoreAiAlertException(alert, AiExceptionScope.ONE_TIME) },
            onAlwaysAllowRule = { alert -> viewModel.ignoreAiAlertException(alert, AiExceptionScope.ALWAYS_RULE) },
            onMarkAsLearned = { alert -> viewModel.ignoreAiAlertException(alert, AiExceptionScope.ONE_TIME) },
            onDismiss = { activeAiAlert = null }
        )
    }
}

@Composable
private fun CompactClosingInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    prefix: String?,
    placeholder: String,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, BorderLight),
        modifier = modifier.height(40.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!prefix.isNullOrBlank()) {
                Text(
                    text = prefix,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    color = WaterNavyPrimary,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 11.5.sp,
                        color = TextMuted,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    textStyle = TextStyle(
                        color = TextPrimaryDark,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    cursorBrush = SolidColor(WaterNavyPrimary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun PastClosingDetailRow(
    label: String,
    value: String,
    valueColor: Color = TextPrimaryDark
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = TextSecondaryDark,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun LiveCashInHandNumberBoard(
    liveCash: Double,
    today: String,
    formattedCash: String
) {
    val isNonNegative = liveCash >= -0.01

    val pulseTransition = rememberInfiniteTransition(label = "live_cash_pulse")
    val liveDotAlpha by pulseTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_dot_alpha"
    )

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_cash_in_hand_board")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF071B30), Color(0xFF0E355A), Color(0xFF0A2540))
                    )
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                // Top Bar: Compact Title + Pulsing LIVE pill (zero wrap)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = "Cash in Hand Meter",
                            tint = WaterCyanBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "CASH IN HAND",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF10B981).copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .alpha(liveDotAlpha)
                                    .clip(CircleShape)
                                    .background(Color(0xFF34D399))
                            )
                            Text(
                                text = "LIVE • $today",
                                color = Color(0xFFA7F3D0),
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Compact Digital Number Board Display
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF04101E),
                    border = BorderStroke(
                        1.dp,
                        if (isNonNegative) Color(0xFF34D399).copy(alpha = 0.45f) else Color(0xFFF87171).copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formattedCash,
                            color = if (isNonNegative) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                            fontSize = 25.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.testTag("live_cash_in_hand_value")
                        )
                    }
                }
            }
        }
    }
}
