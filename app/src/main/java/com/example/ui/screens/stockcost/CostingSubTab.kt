package com.example.ui.screens.stockcost

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.components.MobileFormDialog
import com.example.ui.theme.*
import com.example.viewmodel.WaterPlantViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val CORE_OPERATIONAL_CATEGORY_IDS = setOf(
    "cat_salary",
    "cat_fuel",
    "cat_vehicle_maint",
    "cat_maint",
    "cat_electricity"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CostingSubTab(
    viewModel: WaterPlantViewModel,
    isAdmin: Boolean,
    canEditCosting: Boolean = isAdmin,
    canDeleteCosting: Boolean = isAdmin,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    if (!isAdmin) {
        AccessDeniedCard()
        return
    }

    val bottleSizes by viewModel.bottleSizes.collectAsState()
    val bottleCostings by viewModel.bottleCostings.collectAsState()
    val monthlyOperationalCosts by viewModel.monthlyOperationalCosts.collectAsState()
    val monthlyRecurringExpenses by viewModel.monthlyRecurringExpenses.collectAsState()
    val expenseCategories by viewModel.expenseCategories.collectAsState()
    val plantWorkers by viewModel.plantWorkers.collectAsState()
    val deliveries by viewModel.deliveries.collectAsState()
    val expenses by viewModel.expenses.collectAsState()
    val payments by viewModel.payments.collectAsState()
    val cashClosings by viewModel.cashClosings.collectAsState()

    val todayDate = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var selectedPnlPeriod by remember { mutableStateOf(CostingReportPeriod.DAILY) }
    var pnlReferenceDate by remember { mutableStateOf(todayDate) }
    var selectedMonth by remember { mutableStateOf(todayDate.take(7)) }
    var showMonthPickerDialog by remember { mutableStateOf(false) }

    // Bottle Costing modal & collapse states
    var showSizePickerDialog by remember { mutableStateOf(false) }
    var activeBottleFormTarget by remember { mutableStateOf<Pair<BottleSize, CostingPackingType>?>(null) }
    var costingToDelete by remember { mutableStateOf<BottleCostingRecord?>(null) }
    var showSavedBottleCostings by remember { mutableStateOf(false) }

    // Monthly Operational Cost UI states (collapsed & read-only by default)
    var showMonthlyOpBreakdown by remember { mutableStateOf(false) }
    var isEditingBudgets by remember { mutableStateOf(false) }
    var showAllCategories by remember { mutableStateOf(false) }

    val dailyCashSummary = remember(selectedPnlPeriod, pnlReferenceDate, deliveries, payments, expenses, cashClosings) {
        if (selectedPnlPeriod == CostingReportPeriod.DAILY) {
            viewModel.getDailyCashSummary(pnlReferenceDate)
        } else null
    }
    val dailySubmittedClosing = remember(selectedPnlPeriod, pnlReferenceDate, cashClosings) {
        if (selectedPnlPeriod == CostingReportPeriod.DAILY) {
            cashClosings.filter { it.date == pnlReferenceDate }.maxByOrNull { it.closedAt }
        } else null
    }

    val pnlReport = remember(
        selectedPnlPeriod,
        pnlReferenceDate,
        deliveries,
        payments,
        expenses,
        expenseCategories,
        bottleSizes,
        bottleCostings,
        monthlyOperationalCosts,
        monthlyRecurringExpenses,
        plantWorkers
    ) {
        viewModel.getCostingProfitLossReport(selectedPnlPeriod, pnlReferenceDate)
    }

    // Live Category-wise Monthly Operational Cost rows (Staff from Staff module, Actuals from Expenses tab)
    val categoryRows = remember(
        selectedMonth,
        expenses,
        expenseCategories,
        monthlyOperationalCosts,
        plantWorkers
    ) {
        viewModel.getMonthlyOperationalCategorySummary(selectedMonth)
    }

    val daysInSelectedMonth = remember(selectedMonth) {
        val parts = selectedMonth.split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
        Calendar.getInstance().apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, (m - 1).coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH).coerceAtLeast(28)
    }

    // Draft editable budget texts keyed by categoryId
    var draftBudgets by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    LaunchedEffect(selectedMonth, monthlyOperationalCosts, categoryRows.map { it.categoryId to it.budgetAmount }) {
        draftBudgets = categoryRows
            .filterNot { it.isStaffAuto }
            .associate { row -> row.categoryId to cleanCostingNumber(row.budgetAmount) }
    }

    // Compute live preview totals using draft budgets (Actual > Budget whenever Actual > 0)
    val previewMonthlyTotal = remember(categoryRows, draftBudgets) {
        categoryRows.sumOf { row ->
            if (row.isStaffAuto) {
                row.actualAmount
            } else if (row.actualAmount > 0.0) {
                row.actualAmount
            } else {
                (draftBudgets[row.categoryId]?.toDoubleOrNull() ?: row.budgetAmount).coerceAtLeast(0.0)
            }
        }
    }
    val previewDailyShare = if (daysInSelectedMonth > 0) previewMonthlyTotal / daysInSelectedMonth else 0.0

    val primaryRows = remember(categoryRows) {
        categoryRows.filter { row ->
            row.categoryId in CORE_OPERATIONAL_CATEGORY_IDS ||
                row.actualAmount > 0.0 ||
                row.budgetAmount > 0.0 ||
                row.isLegacyOnly
        }
    }
    val extraRows = remember(categoryRows, primaryRows) {
        val primaryIds = primaryRows.map { it.categoryId }.toSet()
        categoryRows.filterNot { it.categoryId in primaryIds }
    }
    val visibleCategoryRows = if (showAllCategories) categoryRows else primaryRows

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("costing_sub_tab"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // =========================================================
        // SECTION 1: PROFIT & LOSS DASHBOARD (DETAILED BREAKDOWN COLLAPSED BY DEFAULT)
        // =========================================================
        item {
            CostingProfitLossDashboard(
                selectedPeriod = selectedPnlPeriod,
                onPeriodSelected = { selectedPnlPeriod = it },
                referenceDate = pnlReferenceDate,
                onReferenceDateChanged = { newDate ->
                    pnlReferenceDate = newDate
                    if (newDate.length >= 7) {
                        selectedMonth = newDate.take(7)
                    }
                },
                report = pnlReport,
                dailyCashSummary = dailyCashSummary,
                dailySubmittedClosing = dailySubmittedClosing,
                monthVsMonthGrowthBlock = remember(pnlReferenceDate, deliveries, expenses, bottleSizes) {
                    viewModel.formatMonthVsMonthGrowthBlock(pnlReferenceDate)
                }
            )
        }

        // =========================================================
        // SECTION 2: BOTTLE COSTING (BUTTON -> SIZE PICKER -> COMPACT FORM + SAVED LIST)
        // =========================================================
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, BorderLight),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bottle_costing_section_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header with primary "Bottle Costing" Button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = WaterNavyPrimary.copy(alpha = 0.1f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.LocalDrink,
                                        contentDescription = null,
                                        tint = WaterNavyPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Bottle Costing",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = WaterNavyPrimary
                                )
                                if (bottleCostings.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = WaterSkyLight
                                    ) {
                                        Text(
                                            text = "${bottleCostings.size}",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = WaterNavyPrimary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (bottleCostings.isNotEmpty()) {
                                Surface(
                                    onClick = { showSavedBottleCostings = !showSavedBottleCostings },
                                    shape = RoundedCornerShape(8.dp),
                                    color = WaterSkyLight,
                                    border = BorderStroke(1.dp, WaterNavyPrimary.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("toggle_bottle_costing_list_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = if (showSavedBottleCostings) "Hide" else "View",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = WaterNavyPrimary,
                                            maxLines = 1
                                        )
                                        Icon(
                                            imageVector = if (showSavedBottleCostings) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = if (showSavedBottleCostings) "Hide Bottle Costing" else "View Bottle Costing",
                                            tint = WaterNavyPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            if (canEditCosting) {
                                Button(
                                    onClick = { showSizePickerDialog = true },
                                    colors = waterPrimaryButtonColors(),
                                    shape = RoundedCornerShape(9.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("bottle_costing_open_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Open Bottle Costing",
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "Add Cost",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Saved Bottle Costings List (collapsed by default — expands via View button)
                    if (showSavedBottleCostings && bottleCostings.isNotEmpty()) {
                        HorizontalDivider(color = BorderLight)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            bottleCostings.forEach { rec ->
                                val effectiveCost = rec.effectiveUnitCostForPnl()
                                val displayTitle = cleanBaseBottleName(rec.bottleSizeName)
                                val packTag = if (rec.packingType == CostingPackingType.SINGLE) {
                                    "Single"
                                } else {
                                    "${rec.packingType.shortLabel} (${rec.packQty})"
                                }

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFF8FAFC),
                                    border = BorderStroke(1.dp, BorderLight),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = canEditCosting) {
                                            val matchedSize = bottleSizes.find { it.id.equals(rec.bottleSizeId, ignoreCase = true) }
                                                ?: BottleSize(id = rec.bottleSizeId, name = rec.bottleSizeName, packQuantity = rec.packQty)
                                            activeBottleFormTarget = matchedSize to rec.packingType
                                        }
                                        .testTag("saved_bottle_costing_${rec.id}")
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
                                            Text(
                                                text = displayTitle,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = WaterNavyDark,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(5.dp),
                                                color = WaterNavyPrimary.copy(alpha = 0.09f)
                                            ) {
                                                Text(
                                                    text = packTag,
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = WaterNavyPrimary,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                )
                                            }
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = SuccessGreenLight
                                            ) {
                                                Text(
                                                    text = "Rs. ${formatPnlAmount(effectiveCost)}",
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = SuccessGreen,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                                                )
                                            }
                                            if (canEditCosting) {
                                                IconButton(
                                                    onClick = {
                                                        val matchedSize = bottleSizes.find { it.id.equals(rec.bottleSizeId, ignoreCase = true) }
                                                            ?: BottleSize(id = rec.bottleSizeId, name = rec.bottleSizeName, packQuantity = rec.packQty)
                                                        activeBottleFormTarget = matchedSize to rec.packingType
                                                    },
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .testTag("edit_bottle_costing_${rec.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Edit,
                                                        contentDescription = "Edit Bottle Costing",
                                                        tint = WaterNavyPrimary,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                            if (canDeleteCosting) {
                                                IconButton(
                                                    onClick = { costingToDelete = rec },
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .testTag("delete_bottle_costing_${rec.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.DeleteOutline,
                                                        contentDescription = "Delete Bottle Costing",
                                                        tint = TextMuted,
                                                        modifier = Modifier.size(15.dp)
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

        // =========================================================
        // SECTION 3: MONTHLY OPERATIONAL COST (LIVE FROM EXPENSES + STAFF + BUDGETS)
        // =========================================================
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, BorderLight),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("monthly_operational_costs_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header + Month Picker
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = WaterNavyPrimary.copy(alpha = 0.1f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.AccountBalance,
                                        contentDescription = null,
                                        tint = WaterNavyPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Monthly Operational Cost",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = WaterNavyPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = WaterNavyPrimary.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, WaterNavyPrimary.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showMonthPickerDialog = true }
                                    .testTag("monthly_op_month_picker_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = "Select Month",
                                        tint = WaterNavyPrimary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = selectedMonth,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = WaterNavyPrimary
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    showMonthlyOpBreakdown = !showMonthlyOpBreakdown
                                    if (!showMonthlyOpBreakdown) isEditingBudgets = false
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = WaterSkyLight,
                                border = BorderStroke(1.dp, WaterNavyPrimary.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .height(28.dp)
                                    .testTag("toggle_monthly_op_list_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (showMonthlyOpBreakdown) "Hide" else "View",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = WaterNavyPrimary,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = if (showMonthlyOpBreakdown) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = if (showMonthlyOpBreakdown) "Hide Operational Cost" else "View Operational Cost",
                                        tint = WaterNavyPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Compact Active Monthly / Daily Summary Bar (always visible; tap to toggle breakdown)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(WaterSkyLight.copy(alpha = 0.65f))
                            .clickable {
                                showMonthlyOpBreakdown = !showMonthlyOpBreakdown
                                if (!showMonthlyOpBreakdown) isEditingBudgets = false
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Monthly: Rs. ${formatPnlAmount(previewMonthlyTotal)}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = WaterNavyPrimary,
                            modifier = Modifier.testTag("monthly_op_total_text")
                        )
                        Text(
                            text = "Daily: Rs. ${formatPnlAmount(previewDailyShare)}/d",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterBlueDeep
                        )
                    }

                    if (showMonthlyOpBreakdown) {
                        // Table Column Header with Edit Icon Button to toggle budget editing
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFF1F5F9))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Category",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyDark,
                                modifier = Modifier.weight(1.4f)
                            )
                            Row(
                                modifier = Modifier.weight(0.95f),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Budget",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = WaterNavyDark
                                )
                                if (canEditCosting && !isEditingBudgets) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Surface(
                                        onClick = { isEditingBudgets = true },
                                        shape = RoundedCornerShape(5.dp),
                                        color = WaterNavyPrimary.copy(alpha = 0.12f),
                                        modifier = Modifier.testTag("edit_monthly_op_budgets_btn")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = "Edit Budgets",
                                                tint = WaterNavyPrimary,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = "Edit",
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = WaterNavyPrimary
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = "Actual",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = SuccessGreen,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.85f)
                            )
                        }

                        // Category-Wise Rows (Fixed read-only text by default; editable only when Edit icon is tapped)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            visibleCategoryRows.forEach { row ->
                                val budgetText = draftBudgets[row.categoryId] ?: cleanCostingNumber(row.budgetAmount)
                                val draftBudgetVal = budgetText.toDoubleOrNull() ?: 0.0
                                val isUsingActual = row.actualAmount > 0.0
                                val isUsingBudget = !isUsingActual && draftBudgetVal > 0.0

                                OperationalCategoryBudgetRow(
                                    row = row,
                                    budgetText = budgetText,
                                    onBudgetChange = { newVal ->
                                        if (canEditCosting && isEditingBudgets) {
                                            draftBudgets = draftBudgets + (row.categoryId to filterCostingDecimal(newVal))
                                        }
                                    },
                                    isUsingActual = isUsingActual,
                                    isUsingBudget = isUsingBudget,
                                    isEditMode = canEditCosting && isEditingBudgets
                                )
                            }

                            // Compact Toggle for Extra Categories
                            if (extraRows.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable { showAllCategories = !showAllCategories }
                                        .padding(vertical = 4.dp)
                                        .testTag("toggle_all_op_categories_btn"),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (showAllCategories) "Show Core Categories" else "More Categories (+${extraRows.size})",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = WaterBlueDeep
                                    )
                                    Icon(
                                        imageVector = if (showAllCategories) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        tint = WaterBlueDeep,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }

                            // Save / Cancel Buttons shown ONLY while in Budget Edit Mode
                            if (canEditCosting && isEditingBudgets) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            // Reset draft budgets back to saved values and exit edit mode
                                            draftBudgets = categoryRows
                                                .filterNot { it.isStaffAuto }
                                                .associate { r -> r.categoryId to cleanCostingNumber(r.budgetAmount) }
                                            isEditingBudgets = false
                                        },
                                        shape = RoundedCornerShape(9.dp),
                                        modifier = Modifier
                                            .weight(0.4f)
                                            .height(38.dp)
                                            .testTag("cancel_edit_monthly_op_costs_btn")
                                    ) {
                                        Text(
                                            text = "Cancel",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextSecondaryDark
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            val parsedBudgets = draftBudgets
                                                .mapValues { (_, text) -> (text.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) }
                                            viewModel.saveMonthlyCategoryBudgets(selectedMonth, parsedBudgets) { success, msg ->
                                                if (success) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    isEditingBudgets = false
                                                }
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        colors = waterPrimaryButtonColors(),
                                        shape = RoundedCornerShape(9.dp),
                                        modifier = Modifier
                                            .weight(0.6f)
                                            .height(38.dp)
                                            .testTag("save_monthly_op_costs_btn")
                                    ) {
                                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Save ($selectedMonth)",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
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

    // 1. Bottle Size Picker Dialog (on tapping "Bottle Costing" button)
    if (showSizePickerDialog) {
        BottleSizePickerDialog(
            bottleSizes = bottleSizes,
            savedCostings = bottleCostings,
            onDismiss = { showSizePickerDialog = false },
            onSelectSizeAndPacking = { size, packType ->
                showSizePickerDialog = false
                activeBottleFormTarget = size to packType
            }
        )
    }

    // 2. Bottle Costing Form Dialog (Single / Packet / Carton)
    activeBottleFormTarget?.let { (size, packType) ->
        BottleCostingFormDialog(
            bottleSize = size,
            initialPackingType = packType,
            savedCostings = bottleCostings,
            todayDate = todayDate,
            onDismiss = { activeBottleFormTarget = null },
            onSave = { record ->
                viewModel.saveBottleCosting(record) { success, msg ->
                    if (success) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        activeBottleFormTarget = null
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    // 3. Delete Costing Confirmation Dialog
    costingToDelete?.let { costing ->
        AlertDialog(
            onDismissRequest = { costingToDelete = null },
            containerColor = Color.White,
            titleContentColor = ErrorRed,
            textContentColor = TextPrimaryDark,
            title = { Text("Delete Bottle Costing?", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ErrorRed) },
            text = {
                Text(
                    "Delete costing for ${cleanBaseBottleName(costing.bottleSizeName)} (${costing.packingType.shortLabel})?",
                    fontSize = 12.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteBottleCosting(costing.id) { ok, msg ->
                            if (ok) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            costingToDelete = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { costingToDelete = null }) { Text("Cancel", color = TextSecondaryDark) }
            }
        )
    }

    // 4. Month Picker Dialog
    if (showMonthPickerDialog) {
        MonthPickerDialogComposable(
            initialMonth = selectedMonth,
            onDismiss = { showMonthPickerDialog = false },
            onMonthSelected = { newMonth ->
                selectedMonth = newMonth
                if (pnlReferenceDate.take(7) != newMonth) {
                    pnlReferenceDate = "$newMonth-01"
                }
                showMonthPickerDialog = false
            }
        )
    }
}

@Composable
private fun OperationalCategoryBudgetRow(
    row: MonthlyOperationalCategoryRow,
    budgetText: String,
    onBudgetChange: (String) -> Unit,
    isUsingActual: Boolean,
    isUsingBudget: Boolean,
    isEditMode: Boolean = false
) {
    val bgColor = if (row.isStaffAuto) Color(0xFFEFF6FF) else Color(0xFFF8FAFC)
    val borderColor = when {
        row.isStaffAuto -> WaterNavyPrimary.copy(alpha = 0.22f)
        isUsingActual -> SuccessGreen.copy(alpha = 0.3f)
        else -> BorderLight
    }

    Surface(
        shape = RoundedCornerShape(9.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("op_category_row_${row.categoryId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Column 1: Category Name + Active Source Tag
            Column(modifier = Modifier.weight(1.4f)) {
                Text(
                    text = row.label,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = WaterNavyDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val (badgeText, badgeBg, badgeFg) = when {
                    row.isStaffAuto -> Triple("Staff (${row.activeStaffCount})", WaterNavyPrimary.copy(alpha = 0.1f), WaterNavyPrimary)
                    isUsingActual -> Triple("Actual Active", SuccessGreenLight, SuccessGreen)
                    isUsingBudget -> Triple("Budget Active", Color(0xFFE2E8F0), WaterNavyDark)
                    else -> Triple("Expenses", Color(0xFFF1F5F9), TextMuted)
                }
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }

            // Column 2: Fixed Read-Only Budget Text (default) OR Editable Input (when Edit icon tapped)
            Box(
                modifier = Modifier.weight(0.95f),
                contentAlignment = Alignment.Center
            ) {
                if (row.isStaffAuto) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, WaterNavyPrimary.copy(alpha = 0.2f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .testTag("auto_staff_labor_card")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Auto",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = WaterNavyPrimary
                            )
                        }
                    }
                } else if (isEditMode) {
                    CompactInlineBudgetInput(
                        value = budgetText,
                        onValueChange = onBudgetChange,
                        readOnly = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("budget_input_${row.categoryId}")
                    )
                } else {
                    val budgetAmountVal = budgetText.toDoubleOrNull() ?: 0.0
                    Text(
                        text = if (budgetAmountVal > 0.0) "Rs. ${formatPnlAmount(budgetAmountVal)}" else "—",
                        fontSize = 10.5.sp,
                        fontWeight = if (budgetAmountVal > 0.0) FontWeight.Bold else FontWeight.Medium,
                        color = if (budgetAmountVal > 0.0) WaterNavyDark else TextMuted,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.testTag("budget_fixed_${row.categoryId}")
                    )
                }
            }

            // Column 3: Live Actual from Expenses / Staff
            Column(
                modifier = Modifier.weight(0.85f),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "Rs. ${formatPnlAmount(row.actualAmount)}",
                    fontSize = 10.5.sp,
                    fontWeight = if (row.actualAmount > 0.0) FontWeight.ExtraBold else FontWeight.Medium,
                    color = when {
                        row.isStaffAuto -> WaterNavyPrimary
                        row.actualAmount > 0.0 -> SuccessGreen
                        else -> TextMuted
                    },
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag("actual_amount_${row.categoryId}")
                )
                if (!row.isStaffAuto && row.expenseCount > 0) {
                    Text(
                        text = "${row.expenseCount} exp",
                        fontSize = 8.sp,
                        color = TextSecondaryDark
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactInlineBudgetInput(
    value: String,
    onValueChange: (String) -> Unit,
    readOnly: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = if (readOnly) Color(0xFFF1F5F9) else Color.White,
        border = BorderStroke(1.dp, BorderLight),
        modifier = modifier.height(32.dp)
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 7.dp)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = "0",
                    fontSize = 10.5.sp,
                    color = TextMuted
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                readOnly = readOnly,
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = WaterNavyDark
                ),
                cursorBrush = SolidColor(WaterNavyPrimary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// -------------------------------------------------------------
// FINANCIAL KPI CARD & REPORT ROW
// -------------------------------------------------------------
@Composable
fun FinancialKpiCard(
    title: String,
    urdu: String,
    amount: String,
    color: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(11.dp)) {
            Text(amount, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 9.8.sp, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(urdu, fontSize = 8.5.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ReportRow(
    label: String,
    value: String,
    isBold: Boolean = false,
    isPositive: Boolean = false,
    isAlert: Boolean = false
) {
    val color = when {
        isAlert -> ErrorRed
        isPositive -> SuccessGreen
        isBold -> WaterNavyPrimary
        else -> TextPrimaryDark
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = if (isBold) 11.sp else 10.sp,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium,
            color = if (isBold) WaterNavyPrimary else TextSecondaryDark,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Text(
            text = value,
            fontSize = if (isBold) 11.5.sp else 10.5.sp,
            fontWeight = if (isBold) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            softWrap = false
        )
    }
}

// -------------------------------------------------------------
// ACCESS DENIED VIEW
// -------------------------------------------------------------
@Composable
fun AccessDeniedCard() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = ErrorRedLight),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(48.dp))
                Spacer(modifier = Modifier.height(12.dp))
                Text("Access Denied (صرف ایڈمن کی رسائی)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = ErrorRed)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "The Costing module is restricted to Admin accounts.",
                    fontSize = 10.5.sp,
                    color = TextPrimaryDark,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun MonthPickerDialogComposable(
    initialMonth: String,
    onDismiss: () -> Unit,
    onMonthSelected: (String) -> Unit
) {
    val parts = initialMonth.split("-")
    var selectedYear by remember { mutableStateOf(parts.getOrNull(0)?.toIntOrNull() ?: 2026) }
    val currentSelectedMonthNum = parts.getOrNull(1)?.toIntOrNull() ?: 1

    val months = listOf(
        1 to "Jan", 2 to "Feb", 3 to "Mar", 4 to "Apr",
        5 to "May", 6 to "Jun", 7 to "Jul", 8 to "Aug",
        9 to "Sep", 10 to "Oct", 11 to "Nov", 12 to "Dec"
    )

    MobileFormDialog(
        title = "Select Month",
        subtitle = "ماہانہ اخراجات کا مہینہ منتخب کریں",
        onDismiss = onDismiss,
        footerContent = {
            TextButton(onClick = onDismiss) {
                Text("Close", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
            }
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { selectedYear-- }) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Year", tint = WaterNavyPrimary)
            }
            Text(
                text = "$selectedYear",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                color = WaterNavyPrimary
            )
            IconButton(onClick = { selectedYear++ }) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Next Year", tint = WaterNavyPrimary)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (chunk in months.chunked(3)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    chunk.forEach { (mNum, mName) ->
                        val isCurrentSelected = (selectedYear == (parts.getOrNull(0)?.toIntOrNull() ?: 2026) && mNum == currentSelectedMonthNum)
                        Button(
                            onClick = {
                                val formatted = String.format(Locale.US, "%04d-%02d", selectedYear, mNum)
                                onMonthSelected(formatted)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = if (isCurrentSelected) {
                                waterPrimaryButtonColors()
                            } else {
                                ButtonDefaults.buttonColors(
                                    containerColor = WaterSkyLight,
                                    contentColor = WaterNavyPrimary
                                )
                            },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(
                                text = mName,
                                fontSize = 10.5.sp,
                                fontWeight = if (isCurrentSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}
