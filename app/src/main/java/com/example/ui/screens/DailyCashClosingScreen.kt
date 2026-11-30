package com.example.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import com.example.model.AiAlertItem
import com.example.model.AiTargetType
import com.example.model.AppModule
import com.example.model.CashClosing
import com.example.model.CashClosingSummary
import com.example.model.PermissionAction
import com.example.model.UserRole
import com.example.ui.components.AiAlertDetailDialog
import com.example.ui.components.InlineAiRowIndicators
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.aiAuditCardBorder
import com.example.ui.components.aiAuditCardContainerColor
import com.example.ui.theme.*
import com.example.viewmodel.WaterPlantViewModel
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun DailyCashClosingScreen(
    viewModel: WaterPlantViewModel,
    onClosingSubmitted: () -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
    val currentUser by viewModel.currentUser.collectAsState()
    val paymentsList by viewModel.payments.collectAsState()
    val expensesList by viewModel.expenses.collectAsState()
    val deliveriesList by viewModel.deliveries.collectAsState()
    val previousClosings by viewModel.cashClosings.collectAsState()
    val aiSettings by viewModel.aiSettings.collectAsState()
    val allAiAlerts by viewModel.allAiAlerts.collectAsState()
    val cashSummary: CashClosingSummary = remember(today, paymentsList, expensesList, deliveriesList, previousClosings) {
        viewModel.getDailyCashSummary(today)
    }
    val closingAiAlerts = remember(allAiAlerts) {
        allAiAlerts.filter { it.targetType == AiTargetType.CASH_CLOSING }
    }
    val canApproveClosing = currentUser.role == UserRole.ADMIN ||
        viewModel.hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.APPROVE)

    var actualCashText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var closingToApprove by remember { mutableStateOf<CashClosing?>(null) }
    var closingToReject by remember { mutableStateOf<CashClosing?>(null) }
    var activeAiAlert by remember { mutableStateOf<AiAlertItem?>(null) }

    val actualCash = actualCashText.toDoubleOrNull() ?: 0.0
    val difference = actualCash - cashSummary.expectedClosingCash
    val isBalanced = kotlin.math.abs(difference) < 0.01
    val isShortage = difference < -0.01
    val isSurplus = difference > 0.01

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(WaterSkySurface),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. LIVE CASH IN HAND NUMBER BOARD METER (Auto-adds payments, auto-deducts BOTH OPEX & CAPEX cash expenses)
        item {
            LiveCashInHandNumberBoard(
                cashSummary = cashSummary,
                today = today
            )
        }

        // 0.5 AI ACCOUNTANT CASH CLOSING ALERTS (Unclosed day reminder / shortage / surplus)
        if (aiSettings.enabled && closingAiAlerts.isNotEmpty()) {
            items(closingAiAlerts, key = { it.id }) { alert ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = aiAuditCardContainerColor(listOf(alert), aiSettings, Color(0xFFFFF8E1))
                    ),
                    border = aiAuditCardBorder(listOf(alert), aiSettings, BorderStroke(1.dp, WarningAmber.copy(alpha = 0.55f))),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { activeAiAlert = alert }
                        .testTag("cash_closing_ai_alert_${alert.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = alert.title(aiSettings.language),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyDark
                            )
                            Text(
                                text = alert.message(aiSettings.language),
                                fontSize = 10.sp,
                                color = TextPrimaryDark,
                                lineHeight = 14.sp
                            )
                        }
                        InlineAiRowIndicators(
                            alerts = listOf(alert),
                            settings = aiSettings,
                            onOpenAlert = { activeAiAlert = it }
                        )
                    }
                }
            }
        }

        // 1. Header Card with Formula Explanation
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = WaterNavyPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Daily Cash Closing Drawer",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "روزانہ کیش گنتی اور حساب بندش",
                                color = WaterCyanBright,
                                fontSize = 10.5.sp
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = WaterBlueDeep
                        ) {
                            Text(
                                text = today,
                                color = WaterSkyLight,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Formula: Daily Net = Daily Received − OPEX Expenses (Pay from Sale only)",
                        color = WaterSkyLight.copy(alpha = 0.9f),
                        fontSize = 10.sp
                    )
                }
            }
        }

        // 1.5 Daily Received vs OPEX (From Sale) Net Summary Card
        item {
            val isDailyPositive = cashSummary.dailyNetReceivedAfterOpex >= 0.0
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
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
                        Column {
                            Text(
                                text = "Daily Received vs OPEX (From Sale)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = WaterNavyPrimary
                            )
                            Text(
                                text = "روزانہ وصولی منفی صرف آپریٹنگ (سیل سے) اخراجات",
                                fontSize = 9.5.sp,
                                color = TextSecondaryDark
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = WaterSkyLight
                        ) {
                            Text(
                                text = "OPEX • SALE ONLY",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = WaterNavyPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }

                    CalculationRow(
                        label = "Daily Received Amount (آج کی کل وصولی)",
                        amount = cashSummary.totalReceivedAmount,
                        isPositive = true,
                        icon = Icons.Default.Payments,
                        color = SuccessGreen
                    )

                    if (cashSummary.digitalCollected > 0.0) {
                        Text(
                            text = "   Cash: Rs. ${cashSummary.customerCashCollected.toInt()}  •  Online/Bank: Rs. ${cashSummary.digitalCollected.toInt()}",
                            fontSize = 9.5.sp,
                            color = TextMuted
                        )
                    }

                    CalculationRow(
                        label = "- Daily Expenses (OPEX • From Sale Only)",
                        amount = cashSummary.opexFromSaleExpenses,
                        isPositive = false,
                        icon = Icons.Default.RemoveCircle,
                        color = ErrorRed
                    )

                    if (cashSummary.excludedCapexExpenses > 0.0 || cashSummary.excludedInvestmentExpenses > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFF8FAFC),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val parts = buildList {
                                if (cashSummary.excludedCapexExpenses > 0.0) {
                                    add("CAPEX: Rs. ${cashSummary.excludedCapexExpenses.toInt()}")
                                }
                                if (cashSummary.excludedInvestmentExpenses > 0.0) {
                                    add("Investment: Rs. ${cashSummary.excludedInvestmentExpenses.toInt()}")
                                }
                            }.joinToString(" • ")
                            Text(
                                text = "Excluded from Daily Closing: $parts",
                                fontSize = 9.5.sp,
                                color = TextMuted,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Net Daily Balance (Received − Expense)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = WaterNavyPrimary
                            )
                            Text(
                                text = "آج کی خالص بچت (وصولی منفی OPEX سیل خرچ)",
                                fontSize = 9.5.sp,
                                color = TextSecondaryDark
                            )
                        }
                        Text(
                            text = "${if (isDailyPositive) "" else "-"}Rs. ${kotlin.math.abs(cashSummary.dailyNetReceivedAfterOpex).toInt()}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.5.sp,
                            color = if (isDailyPositive) SuccessGreen else ErrorRed
                        )
                    }
                }
            }
        }

        // 2. The Cash Breakdown Ledger Card
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Cash Drawer Closing (دراز کیش حساب)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = WaterNavyPrimary
                    )

                    CalculationRow(
                        label = "Opening Drawer Cash (صبح کا کیش)",
                        amount = cashSummary.openingCash,
                        isPositive = true,
                        icon = Icons.Default.LockClock,
                        color = WaterNavyPrimary
                    )

                    CalculationRow(
                        label = "+ Cash Collections (گاہکوں سے نقد)",
                        amount = cashSummary.customerCashCollected,
                        isPositive = true,
                        icon = Icons.Default.AddCircle,
                        color = SuccessGreen
                    )

                    CalculationRow(
                        label = "- Cash OPEX Expenses (From Sale Only)",
                        amount = cashSummary.cashExpenses,
                        isPositive = false,
                        icon = Icons.Default.RemoveCircle,
                        color = ErrorRed
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Expected Drawer Cash",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = WaterNavyPrimary
                            )
                            Text(
                                text = "حساب کے مطابق دراز میں کیش ہونا چاہیے",
                                fontSize = 10.sp,
                                color = TextSecondaryDark
                            )
                        }

                        Text(
                            text = "Rs. ${cashSummary.expectedClosingCash.toInt()}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = WaterNavyPrimary
                        )
                    }
                }
            }
        }

        // 3. Counted Cash Entry & Difference Indicator
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Physical Cash Count (گن کر لکھا گیا کیش)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = WaterNavyPrimary
                    )

                    OutlinedTextField(
                        value = actualCashText,
                        onValueChange = { actualCashText = it },
                        label = { Text("Actual Cash in Hand (دراز میں موجود کل رقم)*") },
                        placeholder = { Text("Enter physical notes counted") },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimaryDark,
                            unfocusedTextColor = TextPrimaryDark,
                            focusedBorderColor = WaterNavyPrimary,
                            unfocusedBorderColor = BorderLight
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            TextButton(onClick = { actualCashText = cashSummary.expectedClosingCash.toInt().toString() }) {
                                Text("Matches Expected", fontSize = 9.5.sp, color = WaterAqua)
                            }
                        }
                    )

                    // Difference Banner
                    if (actualCashText.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                isBalanced -> SuccessGreenLight
                                isShortage -> ErrorRedLight
                                else -> WarningAmberLight
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            isBalanced -> Icons.Default.CheckCircle
                                            isShortage -> Icons.Default.Warning
                                            else -> Icons.Default.Info
                                        },
                                        contentDescription = null,
                                        tint = when {
                                            isBalanced -> SuccessGreen
                                            isShortage -> ErrorRed
                                            else -> WarningAmber
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when {
                                                isBalanced -> "Balanced! Cash drawer matches"
                                                isShortage -> "Shortage (کیش میں کمی ہے!)"
                                                else -> "Surplus (کیش میں زیادتی ہے)"
                                            },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = when {
                                                isBalanced -> SuccessGreen
                                                isShortage -> ErrorRed
                                                else -> WarningAmber
                                            },
                                            maxLines = 2
                                        )
                                        Text(
                                            text = when {
                                                isBalanced -> "حساب بالکل برابر ہے"
                                                isShortage -> "Admin approval required (منظوری کیلئے جائے گا)"
                                                else -> "Admin approval required (منظوری کیلئے جائے گی)"
                                            },
                                            fontSize = 9.5.sp,
                                            color = TextSecondaryDark,
                                            lineHeight = 13.sp,
                                            maxLines = 2
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = Color.White.copy(alpha = 0.85f)
                                ) {
                                    Text(
                                        text = if (isBalanced) "Rs. 0" else "Rs. ${difference.toInt()}",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp,
                                        color = when {
                                            isBalanced -> SuccessGreen
                                            isShortage -> ErrorRed
                                            else -> WarningAmber
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        if (!isBalanced) {
                            Text(
                                text = "Note: If Admin approves, next day opens with actual drawer cash (Rs. ${actualCash.toInt()}). If not approved, next day continues from expected cash (Rs. ${cashSummary.expectedClosingCash.toInt()}).",
                                fontSize = 9.5.sp,
                                color = TextSecondaryDark
                            )
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Closing Notes / Reason for Difference (نوٹس)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimaryDark,
                            unfocusedTextColor = TextPrimaryDark,
                            focusedBorderColor = WaterNavyPrimary,
                            unfocusedBorderColor = BorderLight
                        )
                    )

                    Button(
                        onClick = {
                            if (actualCashText.isNotEmpty()) {
                                viewModel.submitCashClosing(cashSummary, actualCash, notes)
                                onClosingSubmitted()
                            }
                        },
                        colors = waterPrimaryButtonColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        enabled = actualCashText.isNotEmpty()
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Submit Cash Closing & Lock Day",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // 4. Past Closing Records
        item {
            SectionHeader(
                title = "Past Closing Records",
                urduTitle = "گزشتہ دنوں کی بندش"
            )
        }

        if (previousClosings.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(20.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No previous closing records yet. Today's submission will appear here.",
                            color = TextMuted,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        } else {
            items(previousClosings, key = { it.id }) { close ->
                val status = close.effectiveApprovalStatus
                val (badgeLabel, badgeBg, badgeFg) = when {
                    close.isBalanced -> Triple("Balanced", SuccessGreenLight, SuccessGreen)
                    status == "APPROVED" -> Triple("Approved (Drawer Cash)", SuccessGreenLight, SuccessGreen)
                    status == "REJECTED" -> Triple("Rejected (Expected Cash)", ErrorRedLight, ErrorRed)
                    else -> Triple("Pending Admin (Diff: ${close.difference.toInt()})", WarningOrangeLight, WarningOrange)
                }

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = close.date,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    color = WaterNavyPrimary
                                )
                                Text(
                                    text = "Closed by: ${close.closedBy}",
                                    fontSize = 10.sp,
                                    color = TextSecondaryDark
                                )
                                Text(
                                    text = "Expected: Rs.${close.expectedClosingCash.toInt()} • Drawer: Rs.${close.actualClosingCash.toInt()}",
                                    fontSize = 9.5.sp,
                                    color = TextMuted
                                )
                                Text(
                                    text = "Next Day Opening: Rs. ${close.carryForwardOpeningCash.toInt()}",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WaterNavyPrimary
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Rs. ${close.actualClosingCash.toInt()}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = TextPrimaryDark
                                )
                                StatusBadge(
                                    text = badgeLabel,
                                    backgroundColor = badgeBg,
                                    textColor = badgeFg
                                )
                            }
                        }

                        if (canApproveClosing && close.isDifferencePendingApproval) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { closingToReject = close },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(36.dp)
                                ) {
                                    Text("Reject Diff", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { closingToApprove = close },
                                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(36.dp)
                                ) {
                                    Text("Approve Diff", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    closingToApprove?.let { closing ->
        AlertDialog(
            onDismissRequest = { closingToApprove = null },
            containerColor = Color.White,
            title = { Text("Approve Cash Closing Difference?", fontWeight = FontWeight.Bold, color = WaterNavyPrimary) },
            text = {
                Text(
                    "Difference Rs. ${closing.difference.toInt()} will be settled. Next day opens with actual drawer cash (Rs. ${closing.actualClosingCash.toInt()}).",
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
                    Text("Approve (منظور)", fontWeight = FontWeight.Bold)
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
            title = { Text("Reject Cash Closing Difference?", fontWeight = FontWeight.Bold, color = ErrorRed) },
            text = {
                Text(
                    "Difference will NOT be deducted. Next day continues from Expected Cash (Rs. ${closing.expectedClosingCash.toInt()}).",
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
                    Text("Reject (مسترد)", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { closingToReject = null }) { Text("Cancel") }
            }
        )
    }

    if (activeAiAlert != null) {
        AiAlertDetailDialog(
            alert = activeAiAlert!!,
            settings = aiSettings,
            onToggleLanguage = { viewModel.toggleAiLanguage() },
            onApplyFix = { alert -> viewModel.applyAiAlertFix(alert) },
            onMarkAsLearned = { alert -> viewModel.ignoreAiAlertException(alert) },
            onDismiss = { activeAiAlert = null }
        )
    }
}

@Composable
fun CalculationRow(
    label: String,
    amount: Double,
    isPositive: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = label, fontSize = 10.5.sp, color = TextSecondaryDark)
        }

        Text(
            text = "Rs. ${amount.toInt()}",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun LiveCashInHandNumberBoard(
    cashSummary: CashClosingSummary,
    today: String
) {
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val liveCash = cashSummary.liveCashInHand
    val isNonNegative = liveCash >= -0.01
    val formattedLiveCash = remember(liveCash) {
        val absRounded = kotlin.math.round(kotlin.math.abs(liveCash)).toLong()
        val prefix = if (liveCash < -0.01) "-Rs. " else "Rs. "
        prefix + numberFmt.format(absRounded)
    }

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
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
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
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Top Bar: Title + Pulsing LIVE pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = WaterCyanBright.copy(alpha = 0.16f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = "Cash in Hand Meter",
                                tint = WaterCyanBright,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "CASH IN HAND METER",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp
                            )
                            Text(
                                text = "موجودہ کیش میٹر (لائیو نمبر بورڈ)",
                                color = WaterSkyLight.copy(alpha = 0.88f),
                                fontSize = 9.5.sp
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF10B981).copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .alpha(liveDotAlpha)
                                    .clip(CircleShape)
                                    .background(Color(0xFF34D399))
                            )
                            Text(
                                text = "LIVE • $today",
                                color = Color(0xFFA7F3D0),
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.4.sp
                            )
                        }
                    }
                }

                // Digital Number Board Display
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF04101E),
                    border = BorderStroke(
                        1.dp,
                        if (isNonNegative) Color(0xFF34D399).copy(alpha = 0.45f) else Color(0xFFF87171).copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = formattedLiveCash,
                            color = if (isNonNegative) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.sp,
                            modifier = Modifier.testTag("live_cash_in_hand_value")
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Opening + Cash In − Cash Expenses (OPEX & CAPEX)",
                            color = WaterSkyLight.copy(alpha = 0.72f),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Live 4-Metric Strip (Opening | +Cash In | -OPEX | -CAPEX)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LiveCashMiniTile(
                        label = "Opening",
                        value = "Rs.${numberFmt.format(cashSummary.openingCash.toLong())}",
                        accentColor = WaterSkyLight,
                        modifier = Modifier.weight(1f)
                    )
                    LiveCashMiniTile(
                        label = "+ Cash In",
                        value = "+${numberFmt.format(cashSummary.customerCashCollected.toLong())}",
                        accentColor = Color(0xFF4ADE80),
                        modifier = Modifier.weight(1f)
                    )
                    LiveCashMiniTile(
                        label = "- OPEX",
                        value = "-${numberFmt.format(cashSummary.liveOpexCashExpenses.toLong())}",
                        accentColor = Color(0xFFFBBF24),
                        modifier = Modifier.weight(1f)
                    )
                    LiveCashMiniTile(
                        label = "- CAPEX",
                        value = "-${numberFmt.format(cashSummary.liveCapexCashExpenses.toLong())}",
                        accentColor = Color(0xFFF87171),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveCashMiniTile(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White.copy(alpha = 0.08f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                color = WaterSkyLight.copy(alpha = 0.78f),
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                color = accentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1
            )
        }
    }
}

