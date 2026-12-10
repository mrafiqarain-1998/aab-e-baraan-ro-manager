package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppModule
import com.example.model.Delivery
import com.example.model.DeliveryStatus
import com.example.model.Expense
import com.example.model.Payment
import com.example.model.PaymentMethod
import com.example.model.PermissionAction
import com.example.model.SyncQueueStatus
import com.example.model.UserRole
import com.example.model.aggregateDeliveredBottlesBySize
import com.example.ui.components.DuplicatePaymentCleanupBanner
import com.example.ui.components.EditedItemBadge
import com.example.ui.components.FromToDateRangeDialog
import com.example.ui.components.MetricStatCard
import com.example.ui.components.NewItemBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.*
import com.example.viewmodel.DashboardStats
import com.example.viewmodel.WaterPlantViewModel

enum class DashboardPeriod(val label: String, val urduLabel: String) {
    TODAY("Today", "آج"),
    YESTERDAY("Yesterday", "گزشتہ کل"),
    WEEKLY("Weekly", "ہفتہ وار"),
    MONTHLY("Monthly", "ماہانہ"),
    CUSTOM("Custom Date", "منتخب تاریخ")
}

data class DashboardPeriodMetrics(
    val periodOrderCount: Int,
    val periodSales: Double,
    val periodOwnCollected: Double,
    val allCollectedInPeriod: Double,
    val periodOutstanding: Double,
    val marketOutstandingAsOfEndDate: Double,
    val periodActualExpenses: Double,
    val periodTotalPaidExpenses: Double
)

internal fun isFullMonthRange(startDate: String, endDate: String): Boolean {
    if (startDate.length < 10 || endDate.length < 10) return false
    val startMonth = startDate.take(7)
    val endMonth = endDate.take(7)
    if (startMonth != endMonth) return true
    val startDay = startDate.substring(8, 10).toIntOrNull() ?: return false
    val endDay = endDate.substring(8, 10).toIntOrNull() ?: return false
    return startDay == 1 && endDay >= 25
}

fun computeDashboardPeriodMetrics(
    deliveries: List<Delivery>,
    payments: List<Payment>,
    expenses: List<Expense>,
    startDate: String,
    endDate: String,
    isMonthlySpan: Boolean = false,
    currentTotalReceivables: Double = 0.0
): DashboardPeriodMetrics {
    val activePeriodDeliveries = deliveries.filter {
        it.status != DeliveryStatus.CANCELLED && it.date in startDate..endDate
    }
    val periodPayments = payments.filter {
        it.date in startDate..endDate && it.paymentMethod != PaymentMethod.ADVANCE_ADJUSTMENT
    }

    val periodSales = activePeriodDeliveries.sumOf { it.totalAmount }

    // Cash/payments collected strictly against THIS period's own deliveries
    val periodOwnCollected = activePeriodDeliveries.sumOf { d ->
        val linkedPaidInPeriod = periodPayments.sumOf { p ->
            p.allocations.filter { alloc ->
                (d.invoiceId.isNotBlank() && alloc.invoiceId == d.invoiceId) ||
                    alloc.invoiceId == d.id ||
                    alloc.invoiceId == "inv_${d.id}"
            }.sumOf { it.allocatedAmount }
        }
        maxOf(d.paymentCollected, linkedPaidInPeriod).coerceIn(0.0, d.totalAmount)
    }

    // Unpaid balance remaining specifically from THIS period's own deliveries
    val periodOutstanding = (periodSales - periodOwnCollected).coerceAtLeast(0.0)

    // Total payments received during [startDate..endDate], including recoveries for older deliveries
    val directPaymentsTotal = periodPayments.sumOf { it.amount }
    val nonDuplicatedDeliverySpot = activePeriodDeliveries
        .filter { del ->
            del.paymentCollected > 0.0 &&
                !del.paymentMethod.equals("Unpaid", ignoreCase = true) &&
                periodPayments.none { p ->
                    (del.deliveryNumber.isNotBlank() && p.notes.contains(del.deliveryNumber)) ||
                        (del.invoiceId.isNotBlank() && p.allocations.any { it.invoiceId == del.invoiceId }) ||
                        p.allocations.any { it.invoiceId == del.id || it.invoiceId == "inv_${del.id}" }
                }
        }
        .sumOf { it.paymentCollected }
    val allCollectedInPeriod = directPaymentsTotal + nonDuplicatedDeliverySpot

    // Historical Market Outstanding as of [endDate]:
    // Roll back sales & settlements that occurred strictly AFTER endDate so past filters reflect their date range
    val activeAfterEndDeliveries = deliveries.filter {
        it.status != DeliveryStatus.CANCELLED && it.date > endDate
    }
    val salesAfterEnd = activeAfterEndDeliveries.sumOf { it.totalAmount }
    val paymentsAfterEnd = payments.filter {
        it.date > endDate && it.paymentMethod != PaymentMethod.ADVANCE_ADJUSTMENT
    }
    val nonDuplicatedSpotAfterEnd = activeAfterEndDeliveries
        .filter { del ->
            del.paymentCollected > 0.0 &&
                !del.paymentMethod.equals("Unpaid", ignoreCase = true) &&
                paymentsAfterEnd.none { p ->
                    (del.deliveryNumber.isNotBlank() && p.notes.contains(del.deliveryNumber)) ||
                        (del.invoiceId.isNotBlank() && p.allocations.any { it.invoiceId == del.invoiceId }) ||
                        p.allocations.any { it.invoiceId == del.id || it.invoiceId == "inv_${del.id}" }
                }
        }
        .sumOf { it.paymentCollected }
    val settledAfterEnd = paymentsAfterEnd.sumOf { it.totalSettled } + nonDuplicatedSpotAfterEnd
    val marketOutstandingAsOfEndDate =
        (currentTotalReceivables - salesAfterEnd + settledAfterEnd).coerceAtLeast(0.0)

    // Total expenses paid during [startDate..endDate] (including previous-month salary/maintenance paid on these dates)
    val paidInPeriodExpenses = expenses.filter { it.date in startDate..endDate }
    val periodTotalPaidExpenses = paidInPeriodExpenses.sumOf { it.amount }

    // Actual expenses belonging to this period:
    // Exclude expenses explicitly tagged for another accounting month (salaryMonth / expenseTargetMonth).
    // When viewing a full monthly span, also pull in deferred expenses paid outside the range that target this month.
    val startMonth = startDate.take(7)
    val endMonth = endDate.take(7)

    fun Expense.explicitTargetMonth(): String =
        expenseTargetMonth.trim().take(7).ifBlank { salaryMonth.trim().take(7) }

    val actualInDateRange = paidInPeriodExpenses.filter { e ->
        val target = e.explicitTargetMonth()
        target.isBlank() || target in startMonth..endMonth
    }.sumOf { it.amount }

    val deferredForThisMonth = if (isMonthlySpan && startMonth.length == 7 && endMonth.length == 7) {
        expenses.filter { e ->
            e.date !in startDate..endDate &&
                e.explicitTargetMonth().let { it.length == 7 && it in startMonth..endMonth }
        }.sumOf { it.amount }
    } else {
        0.0
    }
    val periodActualExpenses = actualInDateRange + deferredForThisMonth

    return DashboardPeriodMetrics(
        periodOrderCount = activePeriodDeliveries.size,
        periodSales = periodSales,
        periodOwnCollected = periodOwnCollected,
        allCollectedInPeriod = allCollectedInPeriod,
        periodOutstanding = periodOutstanding,
        marketOutstandingAsOfEndDate = marketOutstandingAsOfEndDate,
        periodActualExpenses = periodActualExpenses,
        periodTotalPaidExpenses = periodTotalPaidExpenses
    )
}

@Composable
fun DashboardScreen(
    viewModel: WaterPlantViewModel,
    onNavigateToNewDelivery: () -> Unit,
    onNavigateToCustomers: () -> Unit,
    onNavigateToReceivePayment: () -> Unit,
    onNavigateToExpenses: () -> Unit,
    onNavigateToCashClosing: () -> Unit,
    onNavigateToInventory: () -> Unit,
    onNavigateToSizes: () -> Unit,
    onNavigateToUserManagement: () -> Unit,
    onNavigateToReports: () -> Unit,
    onNavigateToBackupRestore: () -> Unit = {},
    onNavigateToApprovals: () -> Unit = {},
    tabReselectCounter: Int = 0
) {
    val listState = rememberLazyListState()
    LaunchedEffect(tabReselectCounter) {
        if (tabReselectCounter > 0) {
            listState.animateScrollToItem(0)
        }
    }
    val user by viewModel.currentUser.collectAsState()
    val stats by viewModel.dashboardStats.collectAsState()
    val deliveries by viewModel.deliveries.collectAsState()
    val inventory by viewModel.inventory.collectAsState()
    val expenses by viewModel.expenses.collectAsState()
    val payments by viewModel.payments.collectAsState()
    val cashClosings by viewModel.cashClosings.collectAsState()
    val passwordResetRequests by viewModel.passwordResetRequests.collectAsState()
    val expenseCategories by viewModel.expenseCategories.collectAsState()
    val seenRecordKeys by viewModel.seenRecordKeys.collectAsState()
    val isDeviceOnline by viewModel.isDeviceOnline.collectAsState()
    val isCloudConnected by viewModel.isCloudConnected.collectAsState()
    val isSyncFlushing by viewModel.isSyncFlushing.collectAsState()
    val syncQueueItems by viewModel.syncQueueItems.collectAsState()
    val factoryMaterials by viewModel.factoryMaterials.collectAsState()
    val bottleSizes by viewModel.bottleSizes.collectAsState()
    val plantWorkers by viewModel.plantWorkers.collectAsState()

    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showPasswordResetRequestsDialog by remember { mutableStateOf(false) }
    var selectedPeriod by remember { mutableStateOf(DashboardPeriod.TODAY) }
    var showPeriodDropdown by remember { mutableStateOf(false) }

    val sdf = remember { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()) }
    val todayCal = remember { java.util.Calendar.getInstance() }
    val todayStr = remember { sdf.format(todayCal.time) }

    var customStartDate by remember { mutableStateOf(todayStr) }
    var customEndDate by remember { mutableStateOf(todayStr) }
    var showCustomDateDialog by remember { mutableStateOf(false) }

    val yesterdayStr = remember {
        val c = java.util.Calendar.getInstance()
        c.add(java.util.Calendar.DAY_OF_YEAR, -1)
        sdf.format(c.time)
    }

    val weekStartStr = remember {
        val c = java.util.Calendar.getInstance()
        c.add(java.util.Calendar.DAY_OF_YEAR, -6)
        sdf.format(c.time)
    }

    val monthStartStr = remember {
        val c = java.util.Calendar.getInstance()
        c.set(java.util.Calendar.DAY_OF_MONTH, 1)
        sdf.format(c.time)
    }

    val sdfDisplay = remember { java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()) }
    val todayDisplay = remember { sdfDisplay.format(todayCal.time) }
    val yesterdayDisplay = remember {
        val c = java.util.Calendar.getInstance()
        c.add(java.util.Calendar.DAY_OF_YEAR, -1)
        sdfDisplay.format(c.time)
    }
    val weekStartDisplay = remember {
        val c = java.util.Calendar.getInstance()
        c.add(java.util.Calendar.DAY_OF_YEAR, -6)
        sdfDisplay.format(c.time)
    }
    val monthStartDisplay = remember {
        val c = java.util.Calendar.getInstance()
        c.set(java.util.Calendar.DAY_OF_MONTH, 1)
        sdfDisplay.format(c.time)
    }

    // Active filter date bounds
    val (filterStartDate, filterEndDate) = remember(selectedPeriod, customStartDate, customEndDate, todayStr, yesterdayStr, weekStartStr, monthStartStr) {
        when (selectedPeriod) {
            DashboardPeriod.TODAY -> todayStr to todayStr
            DashboardPeriod.YESTERDAY -> yesterdayStr to yesterdayStr
            DashboardPeriod.WEEKLY -> weekStartStr to todayStr
            DashboardPeriod.MONTHLY -> monthStartStr to todayStr
            DashboardPeriod.CUSTOM -> minOf(customStartDate, customEndDate) to maxOf(customStartDate, customEndDate)
        }
    }
    val isMonthlySpan = remember(selectedPeriod, filterStartDate, filterEndDate) {
        selectedPeriod == DashboardPeriod.MONTHLY ||
            (selectedPeriod == DashboardPeriod.CUSTOM && isFullMonthRange(filterStartDate, filterEndDate))
    }

    // Filter items dynamically based on selected period
    val periodDeliveries = remember(deliveries, filterStartDate, filterEndDate) {
        deliveries.filter { it.date in filterStartDate..filterEndDate }
    }

    val periodMetrics = remember(deliveries, payments, expenses, filterStartDate, filterEndDate, isMonthlySpan, stats.totalReceivables) {
        computeDashboardPeriodMetrics(
            deliveries = deliveries,
            payments = payments,
            expenses = expenses,
            startDate = filterStartDate,
            endDate = filterEndDate,
            isMonthlySpan = isMonthlySpan,
            currentTotalReceivables = stats.totalReceivables
        )
    }

    // Current-month metrics used for the Today filter's top-right mini number boards
    val currentMonthMetrics = remember(deliveries, payments, expenses, monthStartStr, todayStr, stats.totalReceivables) {
        computeDashboardPeriodMetrics(
            deliveries = deliveries,
            payments = payments,
            expenses = expenses,
            startDate = monthStartStr,
            endDate = todayStr,
            isMonthlySpan = true,
            currentTotalReceivables = stats.totalReceivables
        )
    }

    val count19L = remember(periodDeliveries) {
        periodDeliveries.flatMap { it.items }
            .filter { it.bottleSizeId.contains("19", ignoreCase = true) || it.bottleName.contains("19", ignoreCase = true) }
            .sumOf { it.quantity }
    }
    val countOther = remember(periodDeliveries) {
        periodDeliveries.flatMap { it.items }
            .filter { !it.bottleSizeId.contains("19", ignoreCase = true) && !it.bottleName.contains("19", ignoreCase = true) }
            .sumOf { it.quantity }
    }
    val emptyCollected = remember(periodDeliveries) {
        periodDeliveries.sumOf { it.totalEmptyCollected }
    }
    val canCleanDuplicatePayments = user.role == UserRole.ADMIN ||
        user.isSuperAdmin ||
        viewModel.hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.DELETE)
    val duplicatePaymentClusters = remember(payments, canCleanDuplicatePayments) {
        if (canCleanDuplicatePayments) viewModel.findDuplicatePaymentClusters(payments) else emptyList()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(WaterSkySurface),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Hero Plant Status Banner
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = WaterNavyPrimary),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.water_hero_banner_1791537621996),
                        contentDescription = "RO Plant Banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )

                    // Scrim
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        WaterNavyPrimary.copy(alpha = 0.82f),
                                        WaterNavyDark.copy(alpha = 0.94f)
                                    )
                                )
                            )
                    )

                    // Content over banner
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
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
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.White,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.aab_e_baraan_logo),
                                        contentDescription = "Aab e Baraan Logo",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.padding(2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Aab e Baraan RO Plant",
                                    color = Color.White,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            val pendingSyncCount = remember(syncQueueItems) {
                                syncQueueItems.count { it.status == SyncQueueStatus.PENDING || it.status == SyncQueueStatus.SYNCING }
                            }
                            val failedSyncCount = remember(syncQueueItems) {
                                syncQueueItems.count { it.status == SyncQueueStatus.FAILED }
                            }
                            val (syncLabel, syncColor) = when {
                                !isDeviceOnline -> "OFFLINE" to ErrorRed
                                failedSyncCount > 0 -> "SYNC ERROR" to ErrorRed
                                isSyncFlushing || pendingSyncCount > 0 ->
                                    (if (pendingSyncCount > 0) "SYNCING ($pendingSyncCount)" else "SYNCING") to WarningAmber
                                isCloudConnected -> "LIVE SYNC" to SuccessGreen
                                else -> "LOCAL ONLY" to WarningAmber
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = syncColor.copy(alpha = 0.22f),
                                modifier = Modifier.testTag("dashboard_live_sync_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(syncColor)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = syncLabel,
                                        color = syncColor,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Logged In As",
                                    color = WaterSkyLight.copy(alpha = 0.75f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = user.name,
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Role",
                                    color = WaterSkyLight.copy(alpha = 0.75f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = user.role.displayName,
                                    color = WaterMint,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Approval counts used by the Approvals quick action button
        val canApproveAnything = user.role == UserRole.ADMIN ||
            viewModel.hasPermission(AppModule.EXPENSES, PermissionAction.APPROVE) ||
            viewModel.hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.APPROVE) ||
            viewModel.hasPermission(AppModule.STAFF_MANAGEMENT, PermissionAction.MANAGE)
        val pendingPaymentsCount = payments.count { !it.isAcknowledged }
        val pendingExpensesCount = expenses.count { !it.isAcknowledged }
        val pendingClosingDiffsCount = cashClosings.count { it.isDifferencePendingApproval }
        val pendingPasswordResetsCount = passwordResetRequests.count { !it.isResolved }
        val totalPendingApprovals = pendingPaymentsCount + pendingExpensesCount + pendingClosingDiffsCount + pendingPasswordResetsCount

        if (duplicatePaymentClusters.isNotEmpty()) {
            item {
                DuplicatePaymentCleanupBanner(
                    clusters = duplicatePaymentClusters,
                    onCleanupCluster = { viewModel.cleanupDuplicatePaymentCluster(it) },
                    onCleanupAll = { viewModel.cleanupAllDuplicatePaymentClusters(it) }
                )
            }
        }

        // 2. Primary Financial Cards with Corner Period Filter Button (Tightly aligned upward, preserving card shape)
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedPeriod.label}'s Business Summary",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyPrimary
                        )
                        Text(
                            text = "${selectedPeriod.urduLabel} کا ریکارڈ اور کارکردگی",
                            fontSize = 10.sp,
                            color = TextSecondaryDark
                        )
                    }

                    // Corner Period Selector Button + Date Range below
                    Column(horizontalAlignment = Alignment.End) {
                        Box {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = WaterNavyPrimary,
                                modifier = Modifier
                                    .clickable { showPeriodDropdown = true }
                                    .testTag("dashboard_period_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        tint = WaterSkyLight,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${selectedPeriod.label} (${selectedPeriod.urduLabel})",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Icon(
                                        Icons.Default.ArrowDropDown,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showPeriodDropdown,
                                onDismissRequest = { showPeriodDropdown = false }
                            ) {
                                DashboardPeriod.values().forEach { period ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = period.label,
                                                    fontWeight = if (selectedPeriod == period) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (selectedPeriod == period) WaterNavyPrimary else TextPrimaryDark
                                                )
                                                Spacer(modifier = Modifier.width(14.dp))
                                                Text(
                                                    text = period.urduLabel,
                                                    fontSize = 10.5.sp,
                                                    color = if (selectedPeriod == period) WaterAqua else TextMuted
                                                )
                                            }
                                        },
                                        leadingIcon = {
                                            if (selectedPeriod == period) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = WaterNavyPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        },
                                        onClick = {
                                            selectedPeriod = period
                                            showPeriodDropdown = false
                                            if (period == DashboardPeriod.CUSTOM) {
                                                showCustomDateDialog = true
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // Date range subtitle directly under button
                        val dateRangeSubtitle = when (selectedPeriod) {
                            DashboardPeriod.WEEKLY -> "$weekStartDisplay — $todayDisplay"
                            DashboardPeriod.MONTHLY -> "$monthStartDisplay — $todayDisplay"
                            DashboardPeriod.YESTERDAY -> yesterdayDisplay
                            DashboardPeriod.TODAY -> todayDisplay
                            DashboardPeriod.CUSTOM -> {
                                if (customStartDate == customEndDate) customStartDate else "$customStartDate — $customEndDate"
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable(enabled = selectedPeriod == DashboardPeriod.CUSTOM) {
                                    showCustomDateDialog = true
                                }
                                .padding(top = 2.dp, end = 2.dp)
                        ) {
                            if (selectedPeriod == DashboardPeriod.CUSTOM) {
                                Icon(
                                    Icons.Default.EditCalendar,
                                    contentDescription = "Edit Date",
                                    tint = WaterNavyPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                            }
                            Text(
                                text = dateRangeSubtitle,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selectedPeriod == DashboardPeriod.CUSTOM) WaterNavyPrimary else if (selectedPeriod == DashboardPeriod.WEEKLY || selectedPeriod == DashboardPeriod.MONTHLY) WaterBlueMedium else TextSecondaryDark
                            )
                        }
                    }
                }

                val isTodayFilter = selectedPeriod == DashboardPeriod.TODAY
                val cashMiniLabel = if (isTodayFilter) "This Month" else "All Collected"
                val cashMiniValue = if (isTodayFilter) {
                    "Rs. ${currentMonthMetrics.allCollectedInPeriod.toInt()}"
                } else {
                    "Rs. ${periodMetrics.allCollectedInPeriod.toInt()}"
                }
                val outstandingMiniLabel = when {
                    isTodayFilter -> "Market Total"
                    filterEndDate < todayStr -> "As of Date"
                    else -> "Market Total"
                }
                val outstandingMiniValue = if (isTodayFilter) {
                    "Rs. ${stats.totalReceivables.toInt()}"
                } else {
                    "Rs. ${periodMetrics.marketOutstandingAsOfEndDate.toInt()}"
                }
                val expenseMiniLabel = if (isTodayFilter) "This Month" else "Total Paid"
                val expenseMiniValue = if (isTodayFilter) {
                    "Rs. ${currentMonthMetrics.periodActualExpenses.toInt()}"
                } else {
                    "Rs. ${periodMetrics.periodTotalPaidExpenses.toInt()}"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricStatCard(
                        title = "Total Sales",
                        urduTitle = "",
                        value = "Rs. ${periodMetrics.periodSales.toInt()}",
                        icon = Icons.Default.TrendingUp,
                        iconTint = WaterCyanBright,
                        badgeLabel = "Orders",
                        badgeText = "${periodMetrics.periodOrderCount}",
                        badgeContainerColor = WaterSkyLight,
                        badgeContentColor = WaterNavyPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_kpi_sales"),
                        onClick = null
                    )

                    MetricStatCard(
                        title = "Cash Collected",
                        urduTitle = "",
                        value = "Rs. ${periodMetrics.periodOwnCollected.toInt()}",
                        icon = Icons.Default.Payments,
                        iconTint = SuccessGreen,
                        badgeLabel = cashMiniLabel,
                        badgeText = cashMiniValue,
                        badgeContainerColor = SuccessGreenLight,
                        badgeContentColor = SuccessGreen,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_kpi_cash"),
                        onClick = null
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricStatCard(
                        title = "Outstanding",
                        urduTitle = "",
                        value = "Rs. ${periodMetrics.periodOutstanding.toInt()}",
                        icon = Icons.Default.AccountBalanceWallet,
                        iconTint = WarningAmber,
                        badgeLabel = outstandingMiniLabel,
                        badgeText = outstandingMiniValue,
                        badgeContainerColor = WarningAmberLight,
                        badgeContentColor = WarningOrange,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_kpi_outstanding"),
                        onClick = null
                    )

                    MetricStatCard(
                        title = "Expenses",
                        urduTitle = "",
                        value = "Rs. ${periodMetrics.periodActualExpenses.toInt()}",
                        icon = Icons.Default.ReceiptLong,
                        iconTint = ErrorRed,
                        badgeLabel = expenseMiniLabel,
                        badgeText = expenseMiniValue,
                        badgeContainerColor = ErrorRedLight,
                        badgeContentColor = ErrorRed,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_kpi_expenses"),
                        onClick = null
                    )
                }
            }
        }

        // 2.5 Quick Action Grid (Filtered by RBAC permissions — placed cleanly right below KPI boards)
        val canQuickDelivery = viewModel.hasPermission(AppModule.DELIVERIES, PermissionAction.ADD)
        val canQuickPayment = viewModel.hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.ADD)
        val canQuickExpense = viewModel.hasPermission(AppModule.EXPENSES, PermissionAction.ADD)
        val canQuickClosing = viewModel.hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.MANAGE) || canQuickPayment
        val canQuickApprovals = canApproveAnything
        if (canQuickDelivery || canQuickPayment || canQuickExpense || canQuickClosing || canQuickApprovals) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Quick Actions",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyPrimary
                    )

                    Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_quick_actions_row"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (canQuickDelivery) {
                        QuickActionButton(
                            icon = Icons.Default.LocalShipping,
                            title = "Delivery",
                            urdu = "ڈیلیوری",
                            color = WaterNavyPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_delivery"),
                            onClick = onNavigateToNewDelivery
                        )
                    }
                    if (canQuickPayment) {
                        QuickActionButton(
                            icon = Icons.Default.PriceCheck,
                            title = "Receive",
                            urdu = "وصولی",
                            color = SuccessGreen,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_payment"),
                            onClick = onNavigateToReceivePayment
                        )
                    }
                    if (canQuickExpense) {
                        QuickActionButton(
                            icon = Icons.Default.ReceiptLong,
                            title = "Expense",
                            urdu = "اخراجات",
                            color = ErrorRed,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_expense"),
                            onClick = { showAddExpenseDialog = true }
                        )
                    }
                    if (canQuickClosing) {
                        QuickActionButton(
                            icon = Icons.Default.PointOfSale,
                            title = "Closing",
                            urdu = "بندش",
                            color = WaterAqua,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_closing"),
                            onClick = onNavigateToCashClosing
                        )
                    }
                    if (canQuickApprovals) {
                        QuickActionButton(
                            icon = Icons.Default.FactCheck,
                            title = "Approvals",
                            urdu = "منظوریاں",
                            color = WarningOrange,
                            badgeCount = totalPendingApprovals,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_approvals"),
                            onClick = onNavigateToApprovals
                        )
                    }
                }
                }
            }
        }

        // 3. Bottle Delivery Total by Size for Selected Period (e.g. 19L: 50 bottles, 6L: 50 bottles, 500ml: 10 packets)
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    val breakdownRows = remember(periodDeliveries, bottleSizes) {
                        aggregateDeliveredBottlesBySize(periodDeliveries, bottleSizes)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Delivered Bottles by Size (${selectedPeriod.label})",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = WaterNavyDark
                            )
                            Text(
                                text = "سائز کے حساب سے کل ترسیل",
                                fontSize = 10.sp,
                                color = TextSecondaryDark
                            )
                        }

                        val totalDeliveredUnits = remember(breakdownRows, periodDeliveries) {
                            if (breakdownRows.isNotEmpty()) breakdownRows.sumOf { it.quantity }
                            else periodDeliveries.sumOf { it.totalFullDelivered }
                        }
                        val totalHeaderSuffix = remember(breakdownRows, totalDeliveredUnits) {
                            val distinctUnits = breakdownRows.map { it.unit }.distinct()
                            if (distinctUnits.size == 1) {
                                val u = distinctUnits.first()
                                "Total ${if (totalDeliveredUnits == 1) u.singular else u.plural}"
                            } else {
                                "Total Units"
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = WaterSkyLight
                        ) {
                            Text(
                                text = "$totalDeliveredUnits $totalHeaderSuffix",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = WaterNavyPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (breakdownRows.isEmpty()) {
                        Text(
                            text = "No bottles delivered in this period (اس دورانیہ میں ترسیل موجود نہیں)",
                            fontSize = 10.5.sp,
                            color = TextMuted,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            breakdownRows.forEach { row ->
                                val unitLabel = row.unit.labelFor(row.quantity)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = WaterSkyLight.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(WaterNavyPrimary.copy(alpha = 0.15f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Default.WaterDrop,
                                                    contentDescription = null,
                                                    tint = WaterNavyPrimary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = row.displayLabel,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = WaterNavyDark
                                            )
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = WaterNavyPrimary
                                        ) {
                                            Text(
                                                text = "${row.quantity} $unitLabel",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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


        // 4. Period Deliveries List (Auto Today or Selected Period)
        item {
            SectionHeader(
                title = if (selectedPeriod == DashboardPeriod.TODAY) "Today's Deliveries (آج کی ترسیلات)" else "${selectedPeriod.label}'s Deliveries (${periodDeliveries.size})",
                urduTitle = "${selectedPeriod.urduLabel} کے آرڈرز اور ترسیل"
            )
        }

        if (periodDeliveries.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No deliveries recorded for ${selectedPeriod.label.lowercase()}. Tap 'New Delivery' to record.",
                            color = TextMuted,
                            fontSize = 11.5.sp
                        )
                    }
                }
            }
        } else {
            items(periodDeliveries, key = { it.id }) { delivery ->
                val isDeliveryNew = viewModel.isRecordNewForCurrentUser(
                    type = "delivery",
                    recordId = delivery.id,
                    createdByUid = delivery.createdByUid,
                    createdByName = delivery.createdBy,
                    createdAt = delivery.createdAt,
                    seenKeys = seenRecordKeys,
                    user = user
                )
                val isDeliveryEdited = viewModel.isRecordEditedUnseenForCurrentUser(
                    type = "delivery",
                    recordId = delivery.id,
                    lastEditedAt = delivery.lastEditedAt,
                    lastEditedByUid = delivery.lastEditedByUid,
                    lastEditedByName = delivery.lastEditedBy,
                    seenKeys = seenRecordKeys,
                    user = user
                )
                DeliveryItemCard(
                    delivery = delivery,
                    isNew = isDeliveryNew,
                    isEdited = isDeliveryEdited,
                    onClick = { viewModel.markRecordSeen("delivery", delivery.id, delivery.lastEditedAt) }
                )
            }
        }
    }

    if (showCustomDateDialog) {
        FromToDateRangeDialog(
            initialFromDate = customStartDate,
            initialToDate = customEndDate,
            onDismiss = { showCustomDateDialog = false },
            onConfirm = { s, e ->
                customStartDate = s
                customEndDate = e
                selectedPeriod = DashboardPeriod.CUSTOM
                showCustomDateDialog = false
            }
        )
    }

    // Password Reset Requests Dialog for Admin
    if (showPasswordResetRequestsDialog) {
        val unresolvedRequests = passwordResetRequests.filter { !it.isResolved }
        var selectedReqForReset by remember { mutableStateOf<com.example.model.PasswordResetRequest?>(null) }
        var newPasswordInput by remember { mutableStateOf("") }
        var resetSuccessMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showPasswordResetRequestsDialog = false },
            containerColor = Color.White,
            titleContentColor = WaterNavyDark,
            textContentColor = TextPrimaryDark,
            icon = {
                Icon(
                    Icons.Default.LockReset,
                    contentDescription = null,
                    tint = WaterNavyPrimary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = "Password Reset Requests (پاس ورڈ درخواستیں)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = WaterNavyDark,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (unresolvedRequests.isEmpty()) {
                        Text(
                            text = "کوئی زیر التواء پاس ورڈ درخواست نہیں ہے۔ تمام حل شدہ ہیں۔",
                            color = SuccessGreen,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        Text(
                            text = "سٹاف نے لاگ ان پاس ورڈ ری سیٹ کرنے کی درخواست کی ہے:",
                            fontSize = 10.5.sp,
                            color = TextSecondaryDark
                        )

                        unresolvedRequests.forEach { req ->
                            Card(
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = WaterSkyLight),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "${req.fullName} (@${req.username})",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.5.sp,
                                                color = WaterNavyPrimary
                                            )
                                            Text(
                                                text = "${req.role.displayName} • ${req.requestTime}",
                                                fontSize = 10.sp,
                                                color = TextSecondaryDark
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = WarningOrange.copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = "Pending",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = WarningOrange,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    if (selectedReqForReset?.id == req.id) {
                                        OutlinedTextField(
                                            value = newPasswordInput,
                                            onValueChange = { newPasswordInput = it },
                                            label = { Text("Set New Password (نیا پاس ورڈ)") },
                                            placeholder = { Text("e.g. 123456") },
                                            singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = TextPrimaryDark,
                                                unfocusedTextColor = TextPrimaryDark,
                                                focusedBorderColor = WaterNavyPrimary,
                                                unfocusedBorderColor = BorderLight
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        Spacer(modifier = Modifier.height(6.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TextButton(onClick = { selectedReqForReset = null }) {
                                                Text("Cancel", fontSize = 10.5.sp)
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Button(
                                                onClick = {
                                                    val pass = if (newPasswordInput.isBlank()) "123456" else newPasswordInput.trim()
                                                    viewModel.resolvePasswordReset(req.id, pass)
                                                    resetSuccessMsg = "پاس ورڈ '$pass' سیٹ کر دیا گیا!"
                                                    selectedReqForReset = null
                                                    newPasswordInput = ""
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text("Confirm & Set (منظور)", fontSize = 10.5.sp, color = Color.White)
                                            }
                                        }
                                    } else {
                                        Button(
                                            onClick = {
                                                selectedReqForReset = req
                                                newPasswordInput = "123456"
                                            },
                                            colors = waterPrimaryButtonColors(),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                            contentPadding = PaddingValues(vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Reset & Approve Password", fontSize = 10.5.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (resetSuccessMsg != null) {
                        Text(
                            text = resetSuccessMsg!!,
                            color = SuccessGreen,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showPasswordResetRequestsDialog = false },
                    colors = waterPrimaryButtonColors()
                ) {
                    Text("Close (بند کریں)")
                }
            }
        )
    }

    if (showAddExpenseDialog) {
        AddExpenseDialog(
            categories = expenseCategories,
            isAdmin = viewModel.hasPermission(AppModule.EXPENSES, PermissionAction.APPROVE),
            factoryMaterials = factoryMaterials,
            bottleSizes = bottleSizes,
            plantWorkers = plantWorkers,
            onGetWorkerSalarySummary = { workerId, month ->
                viewModel.getWorkerMonthlySalarySummary(workerId, month)
            },
            onDismiss = { showAddExpenseDialog = false },
            onSave = { catId, catName, desc, amt, method, payee, notes, type, date ->
                viewModel.addExpense(catId, catName, desc, amt, method, payee, notes, type, date)
                showAddExpenseDialog = false
            },
            onSaveWithSource = { catId, catName, desc, amt, method, payee, notes, type, date, source ->
                viewModel.addExpense(catId, catName, desc, amt, method, payee, notes, type, date, source)
                showAddExpenseDialog = false
            },
            onSaveWithSourceAndStaff = { catId, catName, desc, amt, method, payee, notes, type, date, source, invoiceNo, staffId, staffName ->
                viewModel.addExpense(
                    categoryId = catId,
                    categoryName = catName,
                    description = desc,
                    amount = amt,
                    method = method,
                    payee = payee,
                    notes = notes,
                    type = type,
                    expenseDate = date,
                    paymentSource = source,
                    invoiceNumber = invoiceNo,
                    staffMemberId = staffId,
                    staffMemberName = staffName
                )
                showAddExpenseDialog = false
            },
            onSaveWithSalaryMonth = { catId, catName, desc, amt, method, payee, notes, type, date, source, invoiceNo, staffId, staffName, salMonth ->
                viewModel.addExpense(
                    categoryId = catId,
                    categoryName = catName,
                    description = desc,
                    amount = amt,
                    method = method,
                    payee = payee,
                    notes = notes,
                    type = type,
                    expenseDate = date,
                    paymentSource = source,
                    invoiceNumber = invoiceNo,
                    staffMemberId = staffId,
                    staffMemberName = staffName,
                    salaryMonth = salMonth
                )
                showAddExpenseDialog = false
            },
            onSaveWithMaterialRefill = { matId, qty, unitCost, catId, catName, expType, desc, supplier, invoiceNo, notes, date, source, method ->
                viewModel.recordExpenseWithMaterialRefill(
                    materialId = matId,
                    quantity = qty,
                    unitCost = unitCost,
                    categoryId = catId,
                    categoryName = catName,
                    expenseType = expType,
                    description = desc,
                    supplierName = supplier,
                    invoiceNo = invoiceNo,
                    notes = notes,
                    expenseDate = date,
                    paymentSource = source,
                    paymentMethod = method
                )
                showAddExpenseDialog = false
            },
            onSaveWithBottlePurchase = { sizeId, qty, unitCost, catId, catName, expType, desc, supplier, invoiceNo, notes, date, source, method ->
                viewModel.recordExpenseWithBottlePurchase(
                    bottleSizeId = sizeId,
                    quantity = qty,
                    unitCost = unitCost,
                    categoryId = catId,
                    categoryName = catName,
                    expenseType = expType,
                    description = desc,
                    supplierName = supplier,
                    invoiceNo = invoiceNo,
                    notes = notes,
                    expenseDate = date,
                    paymentSource = source,
                    paymentMethod = method
                )
                showAddExpenseDialog = false
            },
            onSaveMultiItemInventory = { items, expType, supplier, invoiceNo, notes, date, source, method ->
                viewModel.recordMultiItemInventoryExpense(
                    items = items,
                    expenseType = expType,
                    supplierName = supplier,
                    invoiceNo = invoiceNo,
                    notes = notes,
                    expenseDate = date,
                    paymentSource = source,
                    paymentMethod = method
                )
                showAddExpenseDialog = false
            },
            onAddCategory = { name, urdu, type ->
                viewModel.addExpenseCategory(name, urdu, type, false)
            },
            onAddCategoryWithType = { name, urdu, type, isInv ->
                viewModel.addExpenseCategory(name, urdu, type, isInv)
            },
            onAddNewMaterial = { mat ->
                viewModel.addFactoryMaterial(mat)
            },
            onAddNewBottleSize = { name, cap, usage, refill, cost, uom, catName ->
                viewModel.addNewBottleSize(
                    name = name,
                    purchaseRate = cost,
                    packQty = 1,
                    uom = uom,
                    openingStock = 0,
                    usageType = usage,
                    defaultRefillPrice = refill,
                    salePrice = refill,
                    capacityLitres = cap,
                    depositAmount = 0.0,
                    categoryName = catName
                )
            }
        )
    }
}

@Composable
fun QuickActionButton(
    icon: ImageVector,
    title: String,
    urdu: String,
    color: Color,
    badgeCount: Int = 0,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(11.dp),
        color = Color.White,
        shadowElevation = 2.dp,
        modifier = modifier
            .defaultMinSize(minHeight = 76.dp)
            .clickable { onClick() }
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(color.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = color,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Spacer(modifier = Modifier.height(5.dp))

                Text(
                    text = title,
                    fontSize = 8.8.sp,
                    fontWeight = FontWeight.Bold,
                    color = WaterNavyPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = urdu,
                    fontSize = 8.sp,
                    color = TextSecondaryDark,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (badgeCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = ErrorRed,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, end = 4.dp)
                        .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Text(
                            text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                            color = Color.White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BottleStatBadge(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = WaterSkyLight.copy(alpha = 0.5f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = label,
                fontSize = 9.sp,
                color = TextSecondaryDark,
                maxLines = 1
            )
        }
    }
}

@Composable
fun DeliveryItemCard(
    delivery: Delivery,
    isNew: Boolean = false,
    isEdited: Boolean = false,
    onClick: () -> Unit = {}
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(WaterSkyLight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.WaterDrop,
                        contentDescription = null,
                        tint = WaterCyanBright,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = delivery.customerName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = WaterNavyPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isNew) {
                            NewItemBadge(onClick = onClick)
                        }
                        if (isEdited) {
                            EditedItemBadge(onClick = onClick)
                        }
                    }
                    Text(
                        text = "${delivery.customerArea} • ${delivery.time}",
                        fontSize = 10.sp,
                        color = TextSecondaryDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Delivered: ${delivery.totalFullDelivered} | Empty: ${delivery.totalEmptyCollected}",
                        fontSize = 10.sp,
                        color = WaterAqua,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Rs. ${delivery.totalAmount.toInt()}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = TextPrimaryDark
                )

                StatusBadge(
                    text = if (delivery.paymentCollected > 0) "Paid" else "Unpaid",
                    backgroundColor = if (delivery.paymentCollected > 0) SuccessGreenLight else WarningAmberLight,
                    textColor = if (delivery.paymentCollected > 0) SuccessGreen else WarningAmber
                )
            }
        }
    }
}


