package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.components.AdminSeenEyeBadge
import com.example.ui.components.AiAlertDetailDialog
import com.example.ui.components.BulkDeleteConfirmationDialog
import com.example.ui.components.CardSelectionIndicator
import com.example.ui.components.CompactFormTextField
import com.example.ui.components.DeliveryFilterDialog
import com.example.ui.components.EditMetadataBadge
import com.example.ui.components.EditableDateField
import com.example.ui.components.EditedItemBadge
import com.example.ui.components.FromToDateRangeDialog
import com.example.ui.components.InlineAiRowIndicators
import com.example.ui.components.MobileFormDialog
import com.example.ui.components.MultiSelectActionBar
import com.example.ui.components.NewItemBadge
import com.example.ui.components.PdfPreviewDialog
import com.example.ui.components.PdfPreviewRequest
import com.example.ui.components.QuickActionOption
import com.example.ui.components.StatusBadge
import com.example.ui.components.SwipeableTransactionCard
import com.example.ui.components.TransactionQuickActionSheet
import com.example.ui.components.TransactionViewersDialog
import com.example.ui.components.aiAuditCardBorder
import com.example.ui.components.aiAuditCardContainerColor
import com.example.ui.components.formatDateAndExactTime
import com.example.ui.theme.*
import com.example.util.DeliveryFilterLogic
import com.example.util.DeliveryPaymentFilter
import com.example.util.PdfGenerator
import com.example.viewmodel.WaterPlantViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class DeliveryDateFilter(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    LAST_7_DAYS("Last 7 Days"),
    THIS_MONTH("This Month"),
    CUSTOM("Custom Date"),
    ALL("All Deliveries")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeliveriesListScreen(
    viewModel: WaterPlantViewModel,
    onNewDeliveryClick: () -> Unit,
    onDeliverOrder: (CustomerOrder) -> Unit = {},
    tabReselectCounter: Int = 0
) {
    val listState = rememberLazyListState()
    LaunchedEffect(tabReselectCounter) {
        if (tabReselectCounter > 0) {
            listState.animateScrollToItem(0)
        }
    }
    val deliveries by viewModel.deliveries.collectAsState()
    val customerOrders by viewModel.customerOrders.collectAsState()
    val openOrdersCount = remember(customerOrders) { customerOrders.count { it.isOpen() } }
    val customers by viewModel.customers.collectAsState()
    val bottleSizes by viewModel.bottleSizes.collectAsState()
    val payments by viewModel.payments.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val userAccounts by viewModel.userAccounts.collectAsState()
    val seenRecordKeys by viewModel.seenRecordKeys.collectAsState()
    val transactionViews by viewModel.transactionViews.collectAsState()
    val aiSettings by viewModel.aiSettings.collectAsState()
    val gestureSettings by viewModel.gestureSettings.collectAsState()
    val allAiAlerts by viewModel.allAiAlerts.collectAsState()
    val canAddDelivery = viewModel.hasPermission(AppModule.DELIVERIES, PermissionAction.ADD)
    val canEditDelivery = viewModel.hasPermission(AppModule.DELIVERIES, PermissionAction.EDIT)
    val canDeleteDelivery = viewModel.hasPermission(AppModule.DELIVERIES, PermissionAction.DELETE)
    val canViewOrders = viewModel.hasPermission(AppModule.CUSTOMER_ORDERS, PermissionAction.VIEW)
    val canReceivePayment = viewModel.hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.ADD)
    val canApprovePayment = viewModel.hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.APPROVE)
    val isAdminUser = currentUser.role == UserRole.ADMIN || currentUser.isSuperAdmin
    val isViewOnly = !canAddDelivery && !canEditDelivery
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var searchQuery by remember { mutableStateOf("") }
    var isSearchOpen by remember { mutableStateOf(false) }
    var selectedDeliveryId by remember { mutableStateOf<String?>(null) }
    var deliveryToDelete by remember { mutableStateOf<Delivery?>(null) }
    var deliveryToEdit by remember { mutableStateOf<Delivery?>(null) }
    var deliveryForDirectPayment by remember { mutableStateOf<Delivery?>(null) }
    var deliveryToReschedulePayment by remember { mutableStateOf<Delivery?>(null) }
    var previewPdfRequest by remember { mutableStateOf<PdfPreviewRequest?>(null) }
    var activeAiAlert by remember { mutableStateOf<AiAlertItem?>(null) }
    var quickActionDelivery by remember { mutableStateOf<Delivery?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedDeliveryIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    var showOrdersDialog by remember { mutableStateOf(false) }

    val eligibleDeliveryViewersCount = remember(userAccounts) {
        userAccounts.count { acc ->
            if (!acc.active) return@count false
            if (acc.isSuperAdmin || acc.role == UserRole.ADMIN) return@count true
            val effectivePerms = if (!acc.hasExplicitPermissions && acc.permissions.isEmpty()) {
                PermissionDefaults.defaultPermissionsForRole(acc.role)
            } else {
                acc.permissions
            }
            PermissionAction.VIEW.name in effectivePerms[AppModule.DELIVERIES.name].orEmpty()
        }
    }

    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }
    val todayStr = remember { dateFormat.format(Date()) }
    val yesterdayStr = remember {
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.let { dateFormat.format(it.time) }
    }
    val last7StartStr = remember {
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }.let { dateFormat.format(it.time) }
    }
    val monthStartStr = remember {
        Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }.let { dateFormat.format(it.time) }
    }

    var selectedFilter by remember { mutableStateOf(DeliveryDateFilter.TODAY) }
    var customStartDate by remember { mutableStateOf(todayStr) }
    var customEndDate by remember { mutableStateOf(todayStr) }
    var showCustomDateDialog by remember { mutableStateOf(false) }

    // Customer (multi-select) + Payment Status (Paid / Unpaid / Partially Paid) Filter state
    var selectedCustomerKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedCustomerLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var selectedPaymentFilters by remember { mutableStateOf<Set<DeliveryPaymentFilter>>(emptySet()) }
    var showDeliveryFilterDialog by remember { mutableStateOf(false) }

    val hasCustomerFilter = selectedCustomerKeys.isNotEmpty()
    val activeExtraFilterCount = selectedCustomerKeys.size + selectedPaymentFilters.size
    val hasExtraFilter = activeExtraFilterCount > 0

    val (filterStart, filterEnd) = remember(selectedFilter, todayStr, yesterdayStr, last7StartStr, monthStartStr, customStartDate, customEndDate) {
        when (selectedFilter) {
            DeliveryDateFilter.TODAY -> todayStr to todayStr
            DeliveryDateFilter.YESTERDAY -> yesterdayStr to yesterdayStr
            DeliveryDateFilter.LAST_7_DAYS -> last7StartStr to todayStr
            DeliveryDateFilter.THIS_MONTH -> monthStartStr to todayStr
            DeliveryDateFilter.CUSTOM -> minOf(customStartDate, customEndDate) to maxOf(customStartDate, customEndDate)
            DeliveryDateFilter.ALL -> "" to "9999-12-31"
        }
    }

    val activeFilterTitle = remember(selectedFilter, filterStart, filterEnd) {
        if (selectedFilter == DeliveryDateFilter.CUSTOM) {
            if (filterStart == filterEnd) filterStart else "$filterStart → $filterEnd"
        } else {
            selectedFilter.label
        }
    }

    // Period-filtered deliveries
    val periodDeliveries = remember(deliveries, selectedFilter, filterStart, filterEnd) {
        val base = if (selectedFilter == DeliveryDateFilter.ALL) {
            deliveries
        } else {
            deliveries.filter { it.date in filterStart..filterEnd }
        }
        base.sortedWith(compareByDescending<Delivery> { it.date }.thenByDescending { it.createdAt }.thenByDescending { it.id })
    }

    // Fully filtered deliveries (Date + Multi-Customer + Paid/Unpaid/Partially Paid + Search) — drives BOTH Summary Dashboard and List
    val filteredDeliveries = remember(
        periodDeliveries,
        selectedCustomerKeys,
        selectedPaymentFilters,
        searchQuery
    ) {
        DeliveryFilterLogic.filterDeliveries(
            periodDeliveries = periodDeliveries,
            selectedCustomerKeys = selectedCustomerKeys,
            selectedPaymentFilters = selectedPaymentFilters,
            searchQuery = searchQuery
        )
    }

    val activeSizes = remember(bottleSizes) { bottleSizes.filter { it.active } }
    val summaryMetrics = remember(filteredDeliveries) { DeliveryFilterLogic.computeSummary(filteredDeliveries) }
    val totalFullDeliveredInSummary = summaryMetrics.totalFullDelivered
    val totalEmptyCollectedInSummary = summaryMetrics.totalEmptyCollected
    val totalAmountInSummary = summaryMetrics.totalAmount
    val totalCreditDueInSummary = summaryMetrics.totalCreditDue
    val creditCountInSummary = summaryMetrics.creditOrderCount

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(WaterSkySurface),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. TOP SINGLE-LINE FILTER TABS (Today, Yesterday, Last 7 Days, Last 30 Days, All Deliveries)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White, RoundedCornerShape(10.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(4.dp)
                    .testTag("delivery_period_tabs"),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DeliveryDateFilter.entries.forEach { filter ->
                    val isSelected = selectedFilter == filter
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) WaterNavyPrimary else Color.Transparent,
                        modifier = Modifier
                            .height(32.dp)
                            .clickable {
                                if (filter == DeliveryDateFilter.CUSTOM) {
                                    showCustomDateDialog = true
                                } else {
                                    selectedFilter = filter
                                }
                            }
                            .testTag("filter_${filter.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 10.dp)
                        ) {
                            Text(
                                text = if (filter == DeliveryDateFilter.CUSTOM && isSelected) {
                                    if (customStartDate == customEndDate) customStartDate else "$customStartDate..$customEndDate"
                                } else {
                                    filter.label
                                },
                                color = if (isSelected) Color.White else WaterNavyDark,
                                fontSize = 9.5.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // 2. COMPACT BOTTLE-WISE NUMBER BOARD (Unified height & alignment matching Expense Summary Board)
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = WaterNavyPrimary),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("delivery_summary_card")
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocalShipping,
                                contentDescription = null,
                                tint = WaterCyanBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$activeFilterTitle Summary",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Single-line aligned Orders & Credit/Due badges (matching Expense board compact height)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = WaterAqua.copy(alpha = 0.25f)
                            ) {
                                Text(
                                    text = "${filteredDeliveries.size} • Rs.${totalAmountInSummary.toInt()}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WaterMint,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (totalCreditDueInSummary > 0.01) {
                                    WarningAmber.copy(alpha = 0.22f)
                                } else {
                                    WaterMint.copy(alpha = 0.14f)
                                },
                                modifier = Modifier.testTag("delivery_summary_total_due")
                            ) {
                                Text(
                                    text = "Due: Rs.${totalCreditDueInSummary.toInt()}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (totalCreditDueInSummary > 0.01) WarningAmber else WaterMint,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Bottle-Wise Number Board (exact same tile padding & proportions as ExpenseSummaryBoardTile)
                    val badgeColors = listOf(WaterCyanBright, WaterMint, WarningAmber, Color(0xFF81D4FA), Color(0xFFA7FFEB))
                    val fitsSingleRow = activeSizes.size <= 5
                    Row(
                        modifier = if (fitsSingleRow) {
                            Modifier
                                .fillMaxWidth()
                                .testTag("delivery_bottle_number_boards")
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .testTag("delivery_bottle_number_boards")
                        },
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        activeSizes.forEachIndexed { idx, size ->
                            val qtyForSize = filteredDeliveries.sumOf { del ->
                                del.items.filter { it.bottleSizeId == size.id }.sumOf { it.quantity }
                            }
                            SmartSizeBadge(
                                label = shortBottleLabel(size),
                                value = "$qtyForSize",
                                accentColor = badgeColors[idx % badgeColors.size],
                                modifier = if (fitsSingleRow) Modifier.weight(1f) else Modifier.width(62.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3. + ADD NEW DELIVERY BUTTON & CORNER SEARCH ICON
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (canAddDelivery) {
                        Button(
                            onClick = onNewDeliveryClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WaterAqua,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .testTag("new_delivery_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddShoppingCart,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "+ Add New Delivery",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    // Compact Customer Orders Button (gated by CUSTOMER_ORDERS.VIEW permission)
                    if (canViewOrders) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (openOrdersCount > 0) Color(0xFF0D9488) else Color.White,
                            border = if (openOrdersCount > 0) null else BorderStroke(1.dp, BorderLight),
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .height(40.dp)
                                .clickable { showOrdersDialog = true }
                                .testTag("delivery_orders_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Assignment,
                                    contentDescription = "Customer Orders",
                                    tint = if (openOrdersCount > 0) Color.White else WaterNavyPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Orders",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (openOrdersCount > 0) Color.White else WaterNavyPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (openOrdersCount > 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = WarningAmber,
                                        modifier = Modifier.defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = "$openOrdersCount",
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = WaterNavyDark,
                                                lineHeight = 9.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Compact Filter Button (exact same 40.dp size in place of old multi-select button)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (hasExtraFilter) WaterNavyPrimary else Color.White,
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .size(40.dp)
                            .clickable { showDeliveryFilterDialog = true }
                            .testTag("delivery_filter_toggle_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.FilterList,
                                contentDescription = "Filter Deliveries",
                                tint = if (hasExtraFilter) Color.White else WaterNavyPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            if (activeExtraFilterCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 4.dp, end = 4.dp)
                                        .size(14.dp)
                                        .background(WarningAmber, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$activeExtraFilterCount",
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = WaterNavyDark,
                                        lineHeight = 8.sp
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSearchOpen || searchQuery.isNotEmpty()) WaterNavyPrimary else Color.White,
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .size(40.dp)
                            .clickable {
                                isSearchOpen = !isSearchOpen
                                if (!isSearchOpen) searchQuery = ""
                            }
                            .testTag("delivery_search_toggle_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isSearchOpen || searchQuery.isNotEmpty()) Icons.Default.SearchOff else Icons.Default.Search,
                                contentDescription = "Search Delivery",
                                tint = if (isSearchOpen || searchQuery.isNotEmpty()) Color.White else WaterNavyPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Active Customer / Payment Filter Chips Strip
                AnimatedVisibility(
                    visible = hasExtraFilter,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        selectedCustomerKeys.forEach { custKey ->
                            val custLabel = selectedCustomerLabels[custKey] ?: "Customer"
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = WaterNavyPrimary.copy(alpha = 0.1f),
                                border = BorderStroke(0.8.dp, WaterNavyPrimary.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .clickable {
                                        selectedCustomerKeys = selectedCustomerKeys - custKey
                                        selectedCustomerLabels = selectedCustomerLabels - custKey
                                    }
                                    .testTag("active_filter_chip_customer_$custKey")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        tint = WaterNavyPrimary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = custLabel,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = WaterNavyPrimary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Remove customer filter",
                                        tint = WaterNavyPrimary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }

                        if (selectedPaymentFilters.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = WarningOrangeLight,
                                border = BorderStroke(0.8.dp, WarningOrange.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .clickable { selectedPaymentFilters = emptySet() }
                                    .testTag("active_filter_chip_payment")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = DeliveryFilterLogic.formatActivePaymentFilterLabel(selectedPaymentFilters),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF9A3412),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Remove status filter",
                                        tint = Color(0xFF9A3412),
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Reset",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ErrorRed,
                            modifier = Modifier
                                .clickable {
                                    selectedCustomerKeys = emptySet()
                                    selectedCustomerLabels = emptyMap()
                                    selectedPaymentFilters = emptySet()
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("delivery_filter_reset_inline")
                        )
                    }
                }

                AnimatedVisibility(
                    visible = isSearchOpen || searchQuery.isNotEmpty(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    CompactFormTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "Search customer, voucher #, area...",
                        height = 38.dp,
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextSecondaryDark, modifier = Modifier.size(16.dp))
                                }
                            }
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delivery_search_input")
                    )
                }
            }
        }

        // 3.5 MULTI-SELECT CONTEXTUAL BULK ACTION BAR
        if (isSelectionMode) {
            item(key = "delivery_multiselect_bar") {
                val approvableSelectedCount = remember(selectedDeliveryIds, filteredDeliveries, payments) {
                    filteredDeliveries.count { d ->
                        d.id in selectedDeliveryIds &&
                            PdfGenerator.findRelatedPaymentsForDelivery(d, payments).any { !it.isAcknowledged }
                    }
                }
                MultiSelectActionBar(
                    visible = isSelectionMode,
                    selectedCount = selectedDeliveryIds.size,
                    totalCount = filteredDeliveries.size,
                    canApprove = canApprovePayment,
                    approvableCount = approvableSelectedCount,
                    canDelete = canDeleteDelivery,
                    onToggleSelectAll = {
                        val allIds = filteredDeliveries.map { it.id }.toSet()
                        selectedDeliveryIds = if (selectedDeliveryIds.size >= allIds.size && allIds.isNotEmpty()) emptySet() else allIds
                    },
                    onApproveSelected = {
                        viewModel.approveDeliveriesBulk(selectedDeliveryIds)
                        selectedDeliveryIds = emptySet()
                        isSelectionMode = false
                    },
                    onDeleteSelected = {
                        if (selectedDeliveryIds.isNotEmpty()) {
                            showBulkDeleteDialog = true
                        }
                    },
                    onClearSelection = {
                        selectedDeliveryIds = emptySet()
                        isSelectionMode = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 4. FILTERED DELIVERIES LIST (Clean aligned cards with Swipe + Long-Press + Multi-Select)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$activeFilterTitle Deliveries (${filteredDeliveries.size})",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = WaterNavyPrimary,
                    maxLines = 1,
                    softWrap = false
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isSelectionMode && filteredDeliveries.isNotEmpty()) {
                        Text(
                            text = "Hold for actions • Swipe",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextMuted,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (creditCountInSummary > 0) {
                        Text(
                            text = "Credit: $creditCountInSummary",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = WarningOrange,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        if (filteredDeliveries.isEmpty()) {
            item {
                EmptyDeliverySectionCard(
                    message = if (hasExtraFilter) {
                        "No deliveries match the active filter (منتخب فلٹر کے مطابق کوئی ڈیلیوری نہیں ملی)"
                    } else {
                        "No deliveries found for ${selectedFilter.label} (اس دوران کی کوئی ڈیلیوری نہیں)"
                    }
                )
            }
        } else {
            items(filteredDeliveries, key = { it.id }) { delivery ->
                val cardPayments = PdfGenerator.findRelatedPaymentsForDelivery(delivery, payments)
                val isNewDelivery = viewModel.isRecordNewForCurrentUser(
                    type = "delivery",
                    recordId = delivery.id,
                    createdByUid = delivery.createdByUid,
                    createdByName = delivery.createdBy,
                    createdAt = delivery.createdAt,
                    seenKeys = seenRecordKeys,
                    user = currentUser
                )
                val isEditedDelivery = viewModel.isRecordEditedUnseenForCurrentUser(
                    type = "delivery",
                    recordId = delivery.id,
                    lastEditedAt = delivery.lastEditedAt,
                    lastEditedByUid = delivery.lastEditedByUid,
                    lastEditedByName = delivery.lastEditedBy,
                    seenKeys = seenRecordKeys,
                    user = currentUser
                )
                val rowAiAlerts = remember(allAiAlerts, delivery.id) {
                    allAiAlerts.filter { it.targetType == AiTargetType.DELIVERY && it.targetId == delivery.id }
                }
                val isSelectedRow = delivery.id in selectedDeliveryIds
                val hasPendingDue = delivery.totalAmount > 0.0 && (delivery.totalAmount - delivery.paymentCollected) > 0.01
                val unsettledPaymentIdsForRow = cardPayments.filter { !it.isAcknowledged }.map { it.id }

                fun openDeliveryPdf(targetDel: Delivery, relPays: List<Payment>) {
                    viewModel.markRecordSeen("delivery", targetDel.id, targetDel.lastEditedAt)
                    try {
                        val pdfFile = PdfGenerator.generateDeliveryVoucherPdf(
                            context = context,
                            delivery = targetDel,
                            payments = relPays,
                            bottleSizes = bottleSizes
                        )
                        previewPdfRequest = PdfPreviewRequest(
                            file = pdfFile,
                            title = "Delivery Slip #${targetDel.deliveryNumber}",
                            chooserTitle = "Share Delivery Slip #${targetDel.deliveryNumber}",
                            whatsAppCaption = "Delivery Voucher #${targetDel.deliveryNumber} - ${targetDel.customerName}"
                        )
                    } catch (t: Throwable) {
                        Toast.makeText(context, "Unable to open PDF: ${t.message ?: "Error"}", Toast.LENGTH_SHORT).show()
                    }
                }

                fun canRunDeliverySwipe(action: SwipeShortcutAction): Boolean = when (action) {
                    SwipeShortcutAction.NONE -> false
                    SwipeShortcutAction.APPROVE -> canApprovePayment && unsettledPaymentIdsForRow.isNotEmpty()
                    SwipeShortcutAction.EDIT -> canEditDelivery
                    SwipeShortcutAction.PAY_NOW -> canReceivePayment && hasPendingDue
                    SwipeShortcutAction.SHARE_PDF -> true
                    SwipeShortcutAction.VIEW_DETAIL -> true
                    SwipeShortcutAction.DELETE -> canDeleteDelivery
                }

                fun runDeliverySwipe(action: SwipeShortcutAction) {
                    viewModel.markRecordSeen("delivery", delivery.id, delivery.lastEditedAt)
                    when (action) {
                        SwipeShortcutAction.NONE -> Unit
                        SwipeShortcutAction.APPROVE -> {
                            if (unsettledPaymentIdsForRow.isNotEmpty()) {
                                viewModel.acknowledgePayments(unsettledPaymentIdsForRow)
                            }
                        }
                        SwipeShortcutAction.EDIT -> deliveryToEdit = delivery
                        SwipeShortcutAction.PAY_NOW -> deliveryForDirectPayment = delivery
                        SwipeShortcutAction.SHARE_PDF -> openDeliveryPdf(delivery, cardPayments)
                        SwipeShortcutAction.VIEW_DETAIL -> selectedDeliveryId = delivery.id
                        SwipeShortcutAction.DELETE -> deliveryToDelete = delivery
                    }
                }

                SwipeableTransactionCard(
                    itemKey = delivery.id,
                    isSelectionMode = isSelectionMode,
                    rightAction = gestureSettings.deliverySwipeRight,
                    leftAction = gestureSettings.deliverySwipeLeft,
                    canExecuteRight = canRunDeliverySwipe(gestureSettings.deliverySwipeRight),
                    canExecuteLeft = canRunDeliverySwipe(gestureSettings.deliverySwipeLeft),
                    hapticEnabled = gestureSettings.hapticFeedbackEnabled,
                    onSwipeRight = { runDeliverySwipe(gestureSettings.deliverySwipeRight) },
                    onSwipeLeft = { runDeliverySwipe(gestureSettings.deliverySwipeLeft) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DeliveryCardItem(
                        delivery = delivery,
                        bottleSizes = bottleSizes,
                        relatedPayments = cardPayments,
                        isAdmin = canApprovePayment,
                        isViewOnly = isViewOnly,
                        isNew = isNewDelivery,
                        isEdited = isEditedDelivery,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelectedRow,
                        aiAlerts = rowAiAlerts,
                        aiSettings = aiSettings,
                        onOpenAiAlert = { activeAiAlert = it },
                        onDismissNew = { viewModel.markRecordSeen("delivery", delivery.id, delivery.lastEditedAt) },
                        onDismissEdited = { viewModel.markRecordEditSeen("delivery", delivery.id, delivery.lastEditedAt) },
                        onClick = {
                            if (isSelectionMode) {
                                selectedDeliveryIds = if (isSelectedRow) {
                                    selectedDeliveryIds - delivery.id
                                } else {
                                    selectedDeliveryIds + delivery.id
                                }
                                if (gestureSettings.hapticFeedbackEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            } else {
                                viewModel.markRecordSeen("delivery", delivery.id, delivery.lastEditedAt)
                                selectedDeliveryId = delivery.id
                            }
                        },
                        onLongClick = {
                            if (gestureSettings.hapticFeedbackEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            if (isSelectionMode) {
                                selectedDeliveryIds = if (isSelectedRow) {
                                    selectedDeliveryIds - delivery.id
                                } else {
                                    selectedDeliveryIds + delivery.id
                                }
                            } else {
                                quickActionDelivery = delivery
                            }
                        },
                        onSharePdf = { openDeliveryPdf(delivery, cardPayments) },
                        onMarkClear = {
                            viewModel.markRecordSeen("delivery", delivery.id, delivery.lastEditedAt)
                            if (unsettledPaymentIdsForRow.isNotEmpty()) {
                                viewModel.acknowledgePayments(unsettledPaymentIdsForRow)
                            }
                        },
                        onReceivePayment = {
                            viewModel.markRecordSeen("delivery", delivery.id, delivery.lastEditedAt)
                            deliveryForDirectPayment = it
                        },
                        onEdit = {
                            viewModel.markRecordSeen("delivery", delivery.id, delivery.lastEditedAt)
                            deliveryToEdit = it
                        },
                        onDelete = {
                            viewModel.markRecordSeen("delivery", delivery.id, delivery.lastEditedAt)
                            deliveryToDelete = it
                        },
                        todayIso = todayStr,
                        canReschedulePayment = isAdminUser || canEditDelivery || canReceivePayment,
                        onReschedulePayment = {
                            viewModel.markRecordSeen("delivery", delivery.id, delivery.lastEditedAt)
                            deliveryToReschedulePayment = it
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    // LONG-PRESS QUICK ACTION BOTTOM SHEET FOR DELIVERY
    quickActionDelivery?.let { qaDel ->
        val qaPayments = remember(qaDel, payments) {
            PdfGenerator.findRelatedPaymentsForDelivery(qaDel, payments)
        }
        val qaUnsettledIds = remember(qaPayments) { qaPayments.filter { !it.isAcknowledged }.map { it.id } }
        val qaOutstanding = (qaDel.totalAmount - qaDel.paymentCollected).coerceAtLeast(0.0)
        val qaExactTime = formatDateAndExactTime(qaDel.date, qaDel.createdAt, qaDel.time)

        TransactionQuickActionSheet(
            voucherBadge = qaDel.deliveryNumber,
            title = qaDel.customerName,
            subtitle = "$qaExactTime • ${qaDel.totalFullDelivered} Full",
            amountText = "Rs. ${qaDel.totalAmount.toInt()}",
            amountColor = if (qaOutstanding > 0.0) WarningOrange else WaterNavyPrimary,
            actions = listOf(
                QuickActionOption(
                    id = "delivery_view",
                    label = "View Details",
                    urduLabel = "مکمل تفصیل",
                    icon = Icons.Default.Visibility,
                    containerColor = WaterSkyLight.copy(alpha = 0.7f),
                    contentColor = WaterNavyPrimary,
                    onClick = {
                        viewModel.markRecordSeen("delivery", qaDel.id, qaDel.lastEditedAt)
                        selectedDeliveryId = qaDel.id
                    }
                ),
                QuickActionOption(
                    id = "delivery_pay",
                    label = "Pay Now",
                    urduLabel = "بقایا وصول",
                    icon = Icons.Default.Payments,
                    containerColor = SuccessGreenLight,
                    contentColor = SuccessGreen,
                    enabled = canReceivePayment && qaOutstanding > 0.01,
                    onClick = {
                        viewModel.markRecordSeen("delivery", qaDel.id, qaDel.lastEditedAt)
                        deliveryForDirectPayment = qaDel
                    }
                ),
                QuickActionOption(
                    id = "delivery_reschedule_pay",
                    label = if (qaDel.promisedPaymentDate.isNotBlank()) "Reschedule Pay" else "Schedule Pay",
                    urduLabel = "ادائیگی کی تاریخ",
                    icon = Icons.Default.CalendarMonth,
                    containerColor = WarningAmberLight,
                    contentColor = WarningOrange,
                    enabled = (isAdminUser || canEditDelivery || canReceivePayment) && qaOutstanding > 0.01,
                    onClick = {
                        viewModel.markRecordSeen("delivery", qaDel.id, qaDel.lastEditedAt)
                        deliveryToReschedulePayment = qaDel
                    }
                ),
                QuickActionOption(
                    id = "delivery_approve",
                    label = "Approve / Clear",
                    urduLabel = "منظور / کلیئر",
                    icon = Icons.Default.CheckCircle,
                    containerColor = SuccessGreenLight,
                    contentColor = SuccessGreen,
                    enabled = canApprovePayment && qaUnsettledIds.isNotEmpty(),
                    onClick = {
                        viewModel.markRecordSeen("delivery", qaDel.id, qaDel.lastEditedAt)
                        viewModel.acknowledgePayments(qaUnsettledIds)
                    }
                ),
                QuickActionOption(
                    id = "delivery_edit",
                    label = "Edit Delivery",
                    urduLabel = "ایڈٹ کریں",
                    icon = Icons.Default.Edit,
                    containerColor = Color(0xFFEFF6FF),
                    contentColor = WaterNavyPrimary,
                    enabled = canEditDelivery,
                    onClick = {
                        viewModel.markRecordSeen("delivery", qaDel.id, qaDel.lastEditedAt)
                        deliveryToEdit = qaDel
                    }
                ),
                QuickActionOption(
                    id = "delivery_pdf",
                    label = "Share PDF",
                    urduLabel = "رسید PDF",
                    icon = Icons.Default.PictureAsPdf,
                    containerColor = Color(0xFFEEF2FF),
                    contentColor = Color(0xFF4338CA),
                    onClick = {
                        viewModel.markRecordSeen("delivery", qaDel.id, qaDel.lastEditedAt)
                        try {
                            val pdfFile = PdfGenerator.generateDeliveryVoucherPdf(
                                context = context,
                                delivery = qaDel,
                                payments = qaPayments,
                                bottleSizes = bottleSizes
                            )
                            previewPdfRequest = PdfPreviewRequest(
                                file = pdfFile,
                                title = "Delivery Slip #${qaDel.deliveryNumber}",
                                chooserTitle = "Share Delivery Slip #${qaDel.deliveryNumber}",
                                whatsAppCaption = "Delivery Voucher #${qaDel.deliveryNumber} - ${qaDel.customerName}"
                            )
                        } catch (t: Throwable) {
                            Toast.makeText(context, "Unable to open PDF: ${t.message ?: "Error"}", Toast.LENGTH_SHORT).show()
                        }
                    }
                ),
                QuickActionOption(
                    id = "delivery_multiselect",
                    label = "Select Multiple",
                    urduLabel = "متعدد منتخب کریں",
                    icon = Icons.Default.Checklist,
                    containerColor = Color(0xFFF1F5F9),
                    contentColor = WaterNavyDark,
                    enabled = canApprovePayment || canDeleteDelivery,
                    onClick = {
                        isSelectionMode = true
                        selectedDeliveryIds = selectedDeliveryIds + qaDel.id
                    }
                ),
                QuickActionOption(
                    id = "delivery_delete",
                    label = "Delete",
                    urduLabel = "ڈیلیٹ کریں",
                    icon = Icons.Default.DeleteOutline,
                    containerColor = ErrorRedLight,
                    contentColor = ErrorRed,
                    enabled = canDeleteDelivery,
                    onClick = {
                        viewModel.markRecordSeen("delivery", qaDel.id, qaDel.lastEditedAt)
                        deliveryToDelete = qaDel
                    }
                )
            ),
            onDismiss = { quickActionDelivery = null }
        )
    }

    if (showBulkDeleteDialog) {
        val bulkTotal = remember(selectedDeliveryIds, deliveries) {
            deliveries.filter { it.id in selectedDeliveryIds }.sumOf { it.totalAmount }
        }
        BulkDeleteConfirmationDialog(
            entityLabel = "Deliveries",
            count = selectedDeliveryIds.size,
            totalAmount = bulkTotal,
            onConfirm = {
                viewModel.deleteDeliveriesBulk(selectedDeliveryIds)
                selectedDeliveryIds = emptySet()
                isSelectionMode = false
                showBulkDeleteDialog = false
            },
            onDismiss = { showBulkDeleteDialog = false }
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

    // LIVE DELIVERY DETAIL DIALOG (Auto-reflects edits & installment payments)
    val selectedDelivery = remember(selectedDeliveryId, deliveries) {
        selectedDeliveryId?.let { id -> deliveries.find { it.id == id } }
    }
    if (selectedDelivery != null) {
        val del = selectedDelivery
        LaunchedEffect(del.id, del.lastEditedAt, currentUser.id, currentUser.uid) {
            viewModel.recordTransactionViewed("delivery", del.id)
        }
        val mergedDeliveryViewers = remember(del.id, del.viewedBy, del.lastEditedAt, transactionViews) {
            viewModel.getMergedViewersForTransaction("delivery", del.id, del.viewedBy, transactionViews)
        }
        var showDeliveryViewers by remember(del.id) { mutableStateOf(false) }

        if (showDeliveryViewers && isAdminUser) {
            TransactionViewersDialog(
                title = "Delivery ${del.deliveryNumber} • ${del.customerName}",
                viewedBy = mergedDeliveryViewers,
                allUsers = userAccounts,
                requiredModule = AppModule.DELIVERIES,
                onDismiss = { showDeliveryViewers = false }
            )
        }

        val relatedPayments = remember(del, payments) {
            PdfGenerator.findRelatedPaymentsForDelivery(del, payments)
        }
        val allocatedTotal = relatedPayments.sumOf { p ->
            PdfGenerator.allocatedAmountForDelivery(del, p)
        }
        // Single source of truth: delivery.paymentCollected (matches Delivery List, Invoices, and Dues)
        val totalPaid = del.paymentCollected.coerceIn(0.0, del.totalAmount)
        val outstandingBal = (del.totalAmount - totalPaid).coerceAtLeast(0.0)
        val hasPaymentRecordMismatch = kotlin.math.abs(allocatedTotal - totalPaid) > 1.0
        val exactDateTimeStr = formatDateAndExactTime(del.date, del.createdAt, del.time)

        MobileFormDialog(
            title = "Delivery ${del.deliveryNumber}",
            subtitle = exactDateTimeStr,
            hasUnsavedChanges = false,
            onDismiss = { selectedDeliveryId = null },
            footerContent = {
                // Aligned Iconic Action Bar inside Delivery Detail
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DetailIconActionButton(
                            icon = Icons.Default.Chat,
                            label = "WhatsApp",
                            containerColor = SuccessGreen,
                            contentColor = Color.White,
                            onClick = {
                                val itemsStr = del.items.joinToString("\n") { item ->
                                    val size = bottleSizes.find { it.id == item.bottleSizeId }
                                    val isRet = size?.isReturnableBottle ?: (item.bottleSizeId in listOf("size_19l", "size_12l"))
                                    val retTxt = if (isRet) " (Empty Ret: ${item.emptyCollected})" else ""
                                    "• ${item.bottleName}: ${item.quantity} x Rs.${item.unitPrice.toInt()} = Rs.${item.lineTotal.toInt()}$retTxt"
                                }
                                val payStr = if (relatedPayments.isNotEmpty() && !hasPaymentRecordMismatch) {
                                    relatedPayments.mapIndexedNotNull { idx, p ->
                                        val matched = PdfGenerator.allocatedAmountForDelivery(del, p)
                                        if (matched <= 0.0) null
                                        else "${idx + 1}. ${p.date}: Rs.${matched.toInt()} (${p.paymentMethod.label})"
                                    }.joinToString("\n")
                                } else if (totalPaid > 0) {
                                    "Paid Rs.${totalPaid.toInt()} (${del.paymentMethod})"
                                } else {
                                    "Credit / Unpaid"
                                }
                                val chargesLine = if (del.deliveryCharges > 0.0) "\nDelivery Charges: Rs. ${del.deliveryCharges.toInt()}" else ""
                                val discountLine = if (del.discount > 0.0) "\nDiscount: - Rs. ${del.discount.toInt()}" else ""
                                val msg = """
                                    *AAB E BARAAN RO PLANT*
                                    Voucher: ${del.deliveryNumber}
                                    Customer: ${del.customerName}
                                    Date & Time: $exactDateTimeStr
                                    
                                    *Items:*
                                    $itemsStr$chargesLine$discountLine
                                    
                                    Total Bill: Rs. ${del.totalAmount.toInt()}
                                    Paid: Rs. ${totalPaid.toInt()}
                                    Due: Rs. ${outstandingBal.toInt()}
                                    
                                    *Payments:*
                                    $payStr
                                """.trimIndent()
                                val cleanNum = com.example.util.PhoneFormatUtil.normalizeWhatsAppNumber(del.customerPhone)
                                if (cleanNum.isNotBlank()) {
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$cleanNum?text=${Uri.encode(msg)}")))
                                    } catch (_: Exception) {
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            putExtra(Intent.EXTRA_TEXT, msg)
                                            type = "text/plain"
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Share via WhatsApp"))
                                    }
                                } else {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        putExtra(Intent.EXTRA_TEXT, msg)
                                        type = "text/plain"
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Share via WhatsApp"))
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("whatsapp_share_delivery_btn")
                        )

                        DetailIconActionButton(
                            icon = Icons.Default.PictureAsPdf,
                            label = "PDF",
                            containerColor = WaterSkyLight,
                            contentColor = WaterNavyPrimary,
                            onClick = {
                                try {
                                    val pdfFile = PdfGenerator.generateDeliveryVoucherPdf(
                                        context = context,
                                        delivery = del,
                                        payments = relatedPayments,
                                        bottleSizes = bottleSizes
                                    )
                                    previewPdfRequest = PdfPreviewRequest(
                                        file = pdfFile,
                                        title = "Delivery Slip #${del.deliveryNumber}",
                                        chooserTitle = "Share Delivery PDF #${del.deliveryNumber}",
                                        whatsAppCaption = "Delivery Voucher #${del.deliveryNumber} - ${del.customerName}"
                                    )
                                } catch (t: Throwable) {
                                    Toast.makeText(context, "Unable to open PDF: ${t.message ?: "Error"}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pdf_share_delivery_btn")
                        )

                        if (outstandingBal > 0.0 && canReceivePayment) {
                            DetailIconActionButton(
                                icon = Icons.Default.Payments,
                                label = "Pay Now",
                                containerColor = WaterSkyButton,
                                contentColor = WaterSkyButtonContent,
                                onClick = { deliveryForDirectPayment = del },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("direct_receive_payment_btn")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (canEditDelivery) {
                            DetailIconActionButton(
                                icon = Icons.Default.Edit,
                                label = "Edit",
                                containerColor = WaterSkyLight,
                                contentColor = WaterNavyPrimary,
                                onClick = {
                                    deliveryToEdit = del
                                    selectedDeliveryId = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_edit_delivery_btn")
                            )
                        }

                        if (canDeleteDelivery) {
                            DetailIconActionButton(
                                icon = Icons.Default.Delete,
                                label = "Delete",
                                containerColor = ErrorRedLight,
                                contentColor = ErrorRed,
                                onClick = {
                                    deliveryToDelete = del
                                    selectedDeliveryId = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_delete_delivery_btn")
                            )
                        }

                        DetailIconActionButton(
                            icon = Icons.Default.Close,
                            label = "Close",
                            containerColor = Color(0xFFE2E8F0),
                            contentColor = TextPrimaryDark,
                            onClick = { selectedDeliveryId = null },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_close_btn")
                        )
                    }
                }
            }
        ) {
            // Status Banner
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = del.customerName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = WaterNavyPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isAdminUser) {
                        AdminSeenEyeBadge(
                            viewedBy = mergedDeliveryViewers,
                            totalEligibleUsers = eligibleDeliveryViewersCount,
                            onClick = { showDeliveryViewers = true }
                        )
                    }
                    StatusBadge(
                        text = when {
                            del.totalAmount <= 0 -> "N/A"
                            outstandingBal <= 0 -> "Paid"
                            totalPaid > 0 -> "Partial Credit"
                            else -> "Credit"
                        },
                        backgroundColor = when {
                            del.totalAmount <= 0 -> Color(0xFFF1F5F9)
                            outstandingBal <= 0 -> SuccessGreenLight
                            totalPaid > 0 -> WarningOrangeLight
                            else -> ErrorRedLight
                        },
                        textColor = when {
                            del.totalAmount <= 0 -> TextMuted
                            outstandingBal <= 0 -> SuccessGreen
                            totalPaid > 0 -> WarningOrange
                            else -> ErrorRed
                        }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = WaterSkyLight.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Added: $exactDateTimeStr",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyPrimary
                    )
                    Text(
                        text = "Area: ${del.customerArea} • Phone: ${del.customerPhone.ifBlank { "N/A" }}",
                        fontSize = 10.sp,
                        color = TextPrimaryDark
                    )
                    Text(
                        text = "Staff: ${del.staffName.ifBlank { "Staff" }} • Mode: ${del.paymentMethod}",
                        fontSize = 10.sp,
                        color = TextSecondaryDark
                    )
                }
            }

            Text("Bottles Detail:", fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = WaterNavyDark)
            del.items.forEach { item ->
                val size = bottleSizes.find { it.id == item.bottleSizeId }
                val isRet = size?.isReturnableBottle ?: (item.bottleSizeId in listOf("size_19l", "size_12l"))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${item.bottleName} x${item.quantity}" + if (isRet) " (Ret ${item.emptyCollected})" else " (No Ret)",
                        fontSize = 9.8.sp,
                        color = TextPrimaryDark,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Rs. ${item.lineTotal.toInt()}",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            HorizontalDivider(color = DividerColor)

            if (del.deliveryCharges > 0) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Delivery Charges:", fontSize = 10.sp, color = TextSecondaryDark)
                    Text("Rs. ${del.deliveryCharges.toInt()}", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (del.discount > 0.0) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Discount:", fontSize = 10.sp, color = SuccessGreen, fontWeight = FontWeight.SemiBold)
                    Text("- Rs. ${del.discount.toInt()}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SuccessGreen)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Total Bill:", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = WaterNavyPrimary)
                Text("Rs. ${del.totalAmount.toInt()}", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = WaterNavyPrimary)
            }

            HorizontalDivider(color = DividerColor)

            // Payment Installments History (Full & Partial payments recorded later)
            val unsettledRelated = relatedPayments.filter { !it.isAcknowledged }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Payment Records (وصولی تفصیل):", fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = WaterNavyDark)
                if (unsettledRelated.isNotEmpty() && canApprovePayment) {
                    Surface(
                        onClick = { viewModel.acknowledgePayments(unsettledRelated.map { it.id }) },
                        shape = RoundedCornerShape(6.dp),
                        color = SuccessGreen,
                        modifier = Modifier.testTag("detail_mark_clear_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Mark Clear", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
            if (hasPaymentRecordMismatch) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = WarningOrangeLight,
                    border = androidx.compose.foundation.BorderStroke(1.dp, WarningOrange.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delivery_payment_mismatch_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = "Mismatch Warning",
                            tint = WarningOrange,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Payment records total Rs. ${allocatedTotal.toInt()} differs from Delivery Paid Rs. ${totalPaid.toInt()}.",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF9A3412),
                            lineHeight = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (canEditDelivery) {
                            Surface(
                                onClick = { viewModel.reconcileDeliveryPayments(del.id) },
                                shape = RoundedCornerShape(6.dp),
                                color = WarningOrange,
                                modifier = Modifier.testTag("btn_fix_payment_mismatch")
                            ) {
                                Text(
                                    text = "Fix",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (relatedPayments.isNotEmpty()) {
                relatedPayments.forEachIndexed { idx, p ->
                    val allocAmt = PdfGenerator.allocatedAmountForDelivery(del, p)
                    if (allocAmt <= 0.0) return@forEachIndexed
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${idx + 1}. ${p.receiptNumber} (${formatDateAndExactTime(p.date, p.createdAt)})",
                            fontSize = 9.5.sp,
                            color = TextSecondaryDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Rs. ${allocAmt.toInt()} (${p.paymentMethod.label.split(" ")[0]})",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = SuccessGreen,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (canApprovePayment) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (p.isAcknowledged) SuccessGreenLight else WarningOrangeLight
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (p.isAcknowledged) Icons.Default.CheckCircle else Icons.Default.HourglassTop,
                                            contentDescription = if (p.isAcknowledged) "Clear" else "Unsettle",
                                            tint = if (p.isAcknowledged) SuccessGreen else WarningOrange,
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text(
                                            text = if (p.isAcknowledged) "Clear" else "Unsettle",
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (p.isAcknowledged) SuccessGreen else WarningOrange
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (totalPaid > 0.0) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("On Delivery (${del.date}):", fontSize = 9.5.sp, color = TextSecondaryDark)
                    Text("Rs. ${totalPaid.toInt()} (${del.paymentMethod})", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = SuccessGreen)
                }
            } else {
                Text("No payment received yet (ادھار)", fontSize = 10.sp, color = ErrorRed, fontWeight = FontWeight.SemiBold)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Total Paid:", fontSize = 10.5.sp, color = SuccessGreen, fontWeight = FontWeight.Bold)
                Text("Rs. ${totalPaid.toInt()}", fontSize = 10.5.sp, color = SuccessGreen, fontWeight = FontWeight.ExtraBold)
            }
            if (outstandingBal > 0.0) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Remaining Due:", fontSize = 10.5.sp, color = ErrorRed, fontWeight = FontWeight.Bold)
                    Text("Rs. ${outstandingBal.toInt()}", fontSize = 11.sp, color = ErrorRed, fontWeight = FontWeight.ExtraBold)
                }

                val isPayDateDueOrOverdue = del.promisedPaymentDate.isNotBlank() && del.promisedPaymentDate <= todayStr
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isPayDateDueOrOverdue) ErrorRedLight else WarningAmberLight,
                    border = BorderStroke(
                        1.dp,
                        if (isPayDateDueOrOverdue) ErrorRed.copy(alpha = 0.45f) else WarningOrange.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = "Scheduled Payment Date",
                            tint = if (isPayDateDueOrOverdue) ErrorRed else WarningOrange,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (del.promisedPaymentDate.isNotBlank()) {
                                    if (isPayDateDueOrOverdue) "Payment Due: ${del.promisedPaymentDate}" else "Scheduled Pay: ${del.promisedPaymentDate}"
                                } else {
                                    "Payment Date Not Scheduled"
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isPayDateDueOrOverdue) ErrorRed else WaterNavyDark
                            )
                            Text(
                                text = if (isPayDateDueOrOverdue) {
                                    "Aaj payment due hai — receive karein ya new date set karein"
                                } else if (del.promisedPaymentDate.isNotBlank()) {
                                    "Reminder notification is date par aayegi"
                                } else {
                                    "Calendar se payment ki date schedule karein"
                                },
                                fontSize = 8.5.sp,
                                color = TextSecondaryDark
                            )
                        }
                        if (isAdminUser || canEditDelivery || canReceivePayment) {
                            Surface(
                                onClick = { deliveryToReschedulePayment = del },
                                shape = RoundedCornerShape(6.dp),
                                color = if (isPayDateDueOrOverdue) ErrorRed else WarningOrange,
                                modifier = Modifier.testTag("detail_reschedule_payment_btn")
                            ) {
                                Text(
                                    text = if (del.promisedPaymentDate.isNotBlank()) "Reschedule" else "Set Date",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (del.notes.isNotBlank()) {
                Text("Note: ${del.notes}", fontSize = 10.sp, color = TextSecondaryDark)
            }

            EditMetadataBadge(
                lastEditedAt = del.lastEditedAt,
                lastEditedBy = del.lastEditedBy,
                lastEditNote = del.lastEditNote,
                editHistory = del.editHistory,
                recordTitle = "${del.deliveryNumber} • ${del.customerName}"
            )
        }
    }

    // Admin Delete Confirmation
    if (deliveryToDelete != null) {
        val target = deliveryToDelete!!
        AlertDialog(
            onDismissRequest = { deliveryToDelete = null },
            containerColor = Color.White,
            titleContentColor = ErrorRed,
            textContentColor = TextPrimaryDark,
            icon = {
                Icon(Icons.Default.DeleteForever, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(34.dp))
            },
            title = {
                Text("Delete Delivery #${target.deliveryNumber}?", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ErrorRed)
            },
            text = {
                Text(
                    "Delete delivery for ${target.customerName}? Stock, invoice, and customer dues will be reverted.",
                    fontSize = 11.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteDelivery(target.id)
                        deliveryToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deliveryToDelete = null }) {
                    Text("Cancel", color = TextSecondaryDark)
                }
            }
        )
    }

    // Admin Full Edit Delivery Dialog (edits slip, date, bottle lines, charges, payment, notes)
    if (deliveryToEdit != null) {
        EditDeliveryDialog(
            delivery = deliveryToEdit!!,
            bottleSizes = bottleSizes,
            viewModel = viewModel,
            onDismiss = { deliveryToEdit = null },
            onSave = { updated ->
                viewModel.updateDelivery(updated)
                deliveryToEdit = null
            }
        )
    }

    // Pay Now Dialog for Credit / Partial Credit Deliveries (supports partial installments, discount, full payment & manual payment date)
    if (deliveryForDirectPayment != null) {
        val targetDel = deliveryForDirectPayment!!
        DirectReceivePaymentDialog(
            delivery = targetDel,
            onDismiss = { deliveryForDirectPayment = null },
            onConfirm = { amount, discount, method, paymentDate ->
                viewModel.markDeliveryAsPaid(targetDel.id, amount, method, paymentDate, discount)
                deliveryForDirectPayment = null
            }
        )
    }

    // Calendar DatePickerDialog to Schedule / Reschedule Credit Payment Date
    if (deliveryToReschedulePayment != null) {
        val targetDel = deliveryToReschedulePayment!!
        val initialMillis = remember(targetDel.id, targetDel.promisedPaymentDate) {
            try {
                if (targetDel.promisedPaymentDate.isNotBlank()) {
                    dateFormat.parse(targetDel.promisedPaymentDate)?.time ?: System.currentTimeMillis()
                } else {
                    System.currentTimeMillis() + 86_400_000L
                }
            } catch (_: Exception) {
                System.currentTimeMillis()
            }
        }
        val reschedulePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { deliveryToReschedulePayment = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        reschedulePickerState.selectedDateMillis?.let { millis ->
                            val newDate = dateFormat.format(Date(millis))
                            viewModel.rescheduleDeliveryPaymentDate(targetDel.id, newDate)
                        }
                        deliveryToReschedulePayment = null
                    },
                    modifier = Modifier.testTag("confirm_reschedule_payment_date_btn")
                ) {
                    Text("Save Date", fontWeight = FontWeight.Bold, color = WaterNavyPrimary)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (targetDel.promisedPaymentDate.isNotBlank()) {
                        TextButton(
                            onClick = {
                                viewModel.rescheduleDeliveryPaymentDate(targetDel.id, "")
                                deliveryToReschedulePayment = null
                            }
                        ) {
                            Text("Clear", color = ErrorRed, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    TextButton(onClick = { deliveryToReschedulePayment = null }) {
                        Text("Cancel", color = TextSecondaryDark)
                    }
                }
            }
        ) {
            DatePicker(state = reschedulePickerState)
        }
    }

    previewPdfRequest?.let { req ->
        PdfPreviewDialog(
            request = req,
            onDismiss = { previewPdfRequest = null }
        )
    }

    if (showCustomDateDialog) {
        FromToDateRangeDialog(
            initialFromDate = customStartDate,
            initialToDate = customEndDate,
            title = "Delivery Custom Date (تاریخ منتخب کریں)",
            onDismiss = { showCustomDateDialog = false },
            onConfirm = { from, to ->
                customStartDate = from
                customEndDate = to
                selectedFilter = DeliveryDateFilter.CUSTOM
                showCustomDateDialog = false
            }
        )
    }

    if (showDeliveryFilterDialog) {
        DeliveryFilterDialog(
            periodDeliveries = periodDeliveries,
            customers = customers,
            initialCustomerKeys = selectedCustomerKeys,
            initialPaymentFilters = selectedPaymentFilters,
            onApply = { custKeys, custLabels, payFilters ->
                selectedCustomerKeys = custKeys
                selectedCustomerLabels = custLabels
                selectedPaymentFilters = payFilters
                showDeliveryFilterDialog = false
            },
            onDismiss = { showDeliveryFilterDialog = false }
        )
    }

    if (showOrdersDialog) {
        CustomerOrdersDialog(
            viewModel = viewModel,
            onDeliverOrder = { order ->
                showOrdersDialog = false
                onDeliverOrder(order)
            },
            onDismiss = { showOrdersDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditDeliveryDialog(
    delivery: Delivery,
    bottleSizes: List<BottleSize>,
    viewModel: WaterPlantViewModel,
    onDismiss: () -> Unit,
    onSave: (Delivery) -> Unit
) {
    var editDate by remember { mutableStateOf(delivery.date) }
    var showDatePicker by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf(delivery.items) }
    val inventory by viewModel.inventory.collectAsState()
    val selectableOptions = remember(bottleSizes, inventory) {
        buildDeliverySelectableOptions(bottleSizes, inventory)
    }
    var deliveryChargesText by remember { mutableStateOf(delivery.deliveryCharges.toInt().toString()) }
    var discountText by remember { mutableStateOf(delivery.discount.toInt().toString()) }
    var paymentCollectedText by remember { mutableStateOf(delivery.paymentCollected.toInt().toString()) }
    var isOnlineMode by remember {
        mutableStateOf(
            delivery.paymentMethod.contains("Online", ignoreCase = true) ||
                delivery.paymentMethod.contains("Bank", ignoreCase = true)
        )
    }
    var notesText by remember { mutableStateOf(delivery.notes) }
    var editReasonText by remember { mutableStateOf("") }
    var showAddSizeDropdown by remember { mutableStateOf(false) }
    var pendingSaveConfirm by remember { mutableStateOf<Delivery?>(null) }
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

    val subtotal = remember(items) { items.sumOf { it.lineTotal } }
    val rawCharges = deliveryChargesText.toDoubleOrNull() ?: 0.0
    val rawDiscount = (discountText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, subtotal + rawCharges)
    val rawPaid = paymentCollectedText.toDoubleOrNull() ?: 0.0
    val currentTotal = remember(subtotal, rawCharges, rawDiscount) { (subtotal + rawCharges - rawDiscount).coerceAtLeast(0.0) }
    val totalDeliveredQty = remember(items) { items.sumOf { it.quantity } }
    val totalReturnedEmpty = remember(items, bottleSizes) {
        items.sumOf { item ->
            val s = bottleSizes.find { it.id == item.bottleSizeId }
            val isRet = if (item.variantId.isNotBlank()) false
            else s?.isReturnableBottle ?: (item.bottleSizeId in listOf("size_19l", "size_12l"))
            if (isRet) item.emptyCollected else 0
        }
    }

    // Abnormal logic checks: Blocking Errors (cannot save) & Non-blocking Warnings (must review)
    val isPaidExceedingBill = rawPaid > currentTotal + 0.01
    val blockingErrors = remember(totalDeliveredQty, rawCharges, rawPaid, currentTotal) {
        buildList {
            if (totalDeliveredQty <= 0) {
                add("Total bottle quantity must be at least 1 (کم از کم 1 بوتل ضروری ہے).")
            }
            if (rawCharges < 0.0 || rawPaid < 0.0) {
                add("Delivery charges and Paid amount cannot be negative.")
            }
            if (rawPaid > currentTotal + 0.01) {
                add("Abnormal: Paid amount (Rs. ${rawPaid.toInt()}) is greater than Updated Bill (Rs. ${currentTotal.toInt()})! Reduce Paid Amount or increase Bottle Qty.")
            }
        }
    }
    val abnormalWarnings = remember(delivery, items, currentTotal, rawPaid, totalDeliveredQty, totalReturnedEmpty, inventory) {
        buildList {
            if (rawPaid < delivery.paymentCollected - 0.01) {
                val diff = (delivery.paymentCollected - rawPaid).toInt()
                add("Paid amount reduced (Rs. ${delivery.paymentCollected.toInt()} → Rs. ${rawPaid.toInt()}): Linked payment records will be reconciled and customer due increases by Rs. $diff.")
            }
            if (delivery.totalAmount > 0.0 && kotlin.math.abs(currentTotal - delivery.totalAmount) >= delivery.totalAmount * 0.5) {
                add("Large bill change detected: Rs. ${delivery.totalAmount.toInt()} → Rs. ${currentTotal.toInt()} (Qty: ${delivery.totalFullDelivered} → $totalDeliveredQty). Verify before saving.")
            }
            if (totalReturnedEmpty > totalDeliveredQty && totalDeliveredQty > 0) {
                add("Returned empties ($totalReturnedEmpty) exceed delivered bottles ($totalDeliveredQty). Confirm customer returned previous empties.")
            }
            items.forEach { item ->
                val oldQty = delivery.items
                    .filter { it.bottleSizeId == item.bottleSizeId && it.variantId == item.variantId }
                    .sumOf { it.quantity }
                val delta = item.quantity - oldQty
                if (delta > 0 && item.variantId.isBlank()) {
                    val avail = inventory.find { it.bottleSizeId == item.bottleSizeId }?.atPlantFull ?: 0
                    if (delta > avail) {
                        add("Stock alert: ${item.bottleName} increase (+$delta) exceeds current full stock ($avail).")
                    }
                }
            }
        }
    }

    if (pendingSaveConfirm != null) {
        val candidate = pendingSaveConfirm!!
        AlertDialog(
            onDismissRequest = { pendingSaveConfirm = null },
            containerColor = Color.White,
            icon = {
                Icon(
                    imageVector = if (abnormalWarnings.isNotEmpty()) Icons.Default.Warning else Icons.Default.EditNote,
                    contentDescription = null,
                    tint = if (abnormalWarnings.isNotEmpty()) WarningOrange else WaterNavyPrimary,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text(
                    text = if (abnormalWarnings.isNotEmpty()) "Warning — Confirm Edit?" else "Confirm Edit Changes?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (abnormalWarnings.isNotEmpty()) WarningOrange else WaterNavyPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Save edited Delivery ${candidate.deliveryNumber} for ${candidate.customerName}\nBill: Rs. ${delivery.totalAmount.toInt()} → Rs. ${candidate.totalAmount.toInt()} | Paid: Rs. ${delivery.paymentCollected.toInt()} → Rs. ${candidate.paymentCollected.toInt()}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimaryDark
                    )
                    if (abnormalWarnings.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = WarningOrangeLight,
                            border = androidx.compose.foundation.BorderStroke(1.dp, WarningOrange.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                abnormalWarnings.forEach { w ->
                                    Text("• $w", fontSize = 9.5.sp, color = Color(0xFF9A3412), lineHeight = 13.sp)
                                }
                            }
                        }
                    }
                    Text(
                        text = "کیا آپ واقعی اس ڈیلیوری میں تبدیلی محفوظ کرنا چاہتے ہیں؟",
                        fontSize = 10.5.sp,
                        color = TextSecondaryDark
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingSaveConfirm = null
                        onSave(candidate)
                    },
                    colors = waterPrimaryButtonColors(),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("confirm_edit_delivery_dialog_btn")
                ) {
                    Text("Yes, Save Changes", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSaveConfirm = null }) {
                    Text("Cancel", color = TextSecondaryDark)
                }
            }
        )
    }

    MobileFormDialog(
        title = "Edit Delivery ${delivery.deliveryNumber}",
        subtitle = "${delivery.customerName} • Updates slip, payments & stock",
        hasUnsavedChanges = true,
        onDismiss = onDismiss,
        footerContent = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
            }
            Button(
                onClick = {
                    if (blockingErrors.isNotEmpty()) return@Button
                    val modeLabel = if (isOnlineMode) "Online" else "Cash"
                    val methodStr = when {
                        rawPaid <= 0.0 -> "Unpaid"
                        rawPaid >= currentTotal && currentTotal > 0 -> modeLabel
                        else -> "Partial ($modeLabel)"
                    }
                    val updated = delivery.copy(
                        date = editDate.ifBlank { delivery.date },
                        items = items.filter { it.quantity > 0 || it.emptyCollected > 0 },
                        totalFullDelivered = totalDeliveredQty,
                        totalEmptyCollected = totalReturnedEmpty,
                        deliveryCharges = rawCharges,
                        discount = rawDiscount,
                        subtotal = subtotal,
                        totalAmount = currentTotal,
                        paymentCollected = rawPaid,
                        paymentMethod = methodStr,
                        notes = notesText,
                        lastEditNote = editReasonText.trim()
                    )
                    pendingSaveConfirm = updated
                },
                enabled = blockingErrors.isEmpty(),
                colors = waterPrimaryButtonColors(),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("save_edit_delivery_btn")
            ) {
                Text("Save Changes", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    ) {
        // Date Row with Calendar Picker
        EditableDateField(
            label = "Delivery Date (ڈیلیوری کی تاریخ)*",
            dateValue = editDate,
            onDateSelected = { editDate = it }
        )

        // Bottle Items + Add Extra Size
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Bottles & Returns:", fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = WaterNavyDark)

            val remainingOptions = selectableOptions.filter { opt ->
                items.none { it.bottleSizeId == opt.bottleSizeId && it.variantId == opt.variantId }
            }
            if (remainingOptions.isNotEmpty()) {
                Box {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = WaterSkyLight,
                        modifier = Modifier
                            .height(26.dp)
                            .clickable { showAddSizeDropdown = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Add Size", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary)
                        }
                    }
                    DropdownMenu(
                        expanded = showAddSizeDropdown,
                        onDismissRequest = { showAddSizeDropdown = false },
                        modifier = Modifier.background(Color.White)
                    ) {
                        remainingOptions.forEach { opt ->
                            val rate = viewModel.getCustomerRateForDate(delivery.customerId, opt.rateKey, editDate)
                            DropdownMenuItem(
                                text = { Text("${opt.displayName} — Rs.${rate.toInt()}", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold) },
                                onClick = {
                                    items = items + DeliveryItem(
                                        bottleSizeId = opt.bottleSizeId,
                                        variantId = opt.variantId,
                                        packSize = opt.packSize,
                                        bottleName = opt.displayName,
                                        quantity = 0,
                                        unitPrice = rate,
                                        emptyCollected = 0,
                                        lineTotal = 0.0
                                    )
                                    showAddSizeDropdown = false
                                }
                            )
                        }
                    }
                }
            }
        }

        items.forEachIndexed { index, item ->
            val sizeObj = bottleSizes.find { it.id == item.bottleSizeId }
            val isRet = if (item.variantId.isNotBlank()) {
                false
            } else {
                sizeObj?.let {
                    it.usageType == BottleUsageType.MULTIPLE_TIME ||
                        (it.usageType == BottleUsageType.CUSTOM && it.isReturnableBottle)
                } ?: (item.bottleSizeId in listOf("size_19l", "size_12l"))
            }
            Surface(
                color = WaterSkyLight.copy(alpha = 0.5f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${item.bottleName} (Rs.${item.unitPrice.toInt()})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = WaterNavyDark,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Rs. ${item.lineTotal.toInt()}", fontWeight = FontWeight.Bold, fontSize = 10.sp, color = WaterNavyPrimary)
                            if (items.size > 1) {
                                Surface(
                                    shape = CircleShape,
                                    color = ErrorRedLight,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable { items = items.filterIndexed { i, _ -> i != index } }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove", tint = ErrorRed, modifier = Modifier.size(12.dp))
                                    }
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactFormTextField(
                            value = item.quantity.toString(),
                            onValueChange = { newQtyStr ->
                                val normalized = normalizeQtyDigits(newQtyStr)
                                val qty = normalized.toIntOrNull() ?: 0
                                items = items.toMutableList().also { list ->
                                    list[index] = item.copy(
                                        quantity = qty,
                                        lineTotal = qty * item.unitPrice,
                                        emptyCollected = if (isRet) item.emptyCollected else 0
                                    )
                                }
                            },
                            label = "Qty",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            height = 36.dp,
                            modifier = Modifier.weight(1f)
                        )
                        if (isRet) {
                            CompactFormTextField(
                                value = item.emptyCollected.toString(),
                                onValueChange = { newEmptyStr ->
                                    val normalized = normalizeQtyDigits(newEmptyStr)
                                    val empty = normalized.toIntOrNull() ?: 0
                                    items = items.toMutableList().also { list ->
                                        list[index] = item.copy(emptyCollected = empty)
                                    }
                                },
                                label = "Empty Ret",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                height = 36.dp,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFF1F5F9),
                                border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
                                modifier = Modifier.weight(1f).height(36.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = "Locked", tint = TextMuted, modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("0 (Locked)", fontSize = 9.sp, color = TextMuted, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactFormTextField(
                value = deliveryChargesText,
                onValueChange = { deliveryChargesText = it.filter { ch -> ch.isDigit() } },
                label = "Delivery Charges",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                height = 38.dp,
                modifier = Modifier.weight(1f)
            )
            CompactFormTextField(
                value = discountText,
                onValueChange = { discountText = it.filter { ch -> ch.isDigit() } },
                label = "Discount (Rs.)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                height = 38.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("edit_delivery_discount_input")
            )
        }

        CompactFormTextField(
            value = paymentCollectedText,
            onValueChange = { paymentCollectedText = it.filter { ch -> ch.isDigit() } },
            label = "Paid Amount",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            height = 38.dp,
            modifier = Modifier.fillMaxWidth()
        )

        // Payment Mode Toggle (Cash / Online)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (!isOnlineMode) WaterNavyPrimary else WaterSkyLight,
                modifier = Modifier.weight(1f).height(32.dp).clickable { isOnlineMode = false }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Cash", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (!isOnlineMode) Color.White else WaterNavyDark)
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isOnlineMode) WaterNavyPrimary else WaterSkyLight,
                modifier = Modifier.weight(1f).height(32.dp).clickable { isOnlineMode = true }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Online", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isOnlineMode) Color.White else WaterNavyDark)
                }
            }
        }

        CompactFormTextField(
            value = notesText,
            onValueChange = { notesText = it },
            label = "Delivery Notes",
            height = 38.dp,
            modifier = Modifier.fillMaxWidth()
        )

        CompactFormTextField(
            value = editReasonText,
            onValueChange = { editReasonText = it },
            label = "Edit Reason / Note (تبدیلی کی وجہ — Detail میں محفوظ ہوگا)",
            height = 38.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("edit_delivery_reason_input")
        )

        if (blockingErrors.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = ErrorRedLight,
                border = androidx.compose.foundation.BorderStroke(1.dp, ErrorRed.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_delivery_error_banner")
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    blockingErrors.forEach { err ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = "Error", tint = ErrorRed, modifier = Modifier.size(14.dp))
                            Text(err, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = ErrorRed, lineHeight = 13.sp)
                        }
                    }
                    if (isPaidExceedingBill && currentTotal >= 0.0) {
                        Surface(
                            onClick = { paymentCollectedText = currentTotal.toInt().toString() },
                            shape = RoundedCornerShape(6.dp),
                            color = ErrorRed,
                            modifier = Modifier.testTag("btn_match_paid_to_bill")
                        ) {
                            Text(
                                text = "Set Paid = Rs. ${currentTotal.toInt()}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        if (abnormalWarnings.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = WarningOrangeLight,
                border = androidx.compose.foundation.BorderStroke(1.dp, WarningOrange.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_delivery_warning_banner")
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    abnormalWarnings.forEach { warn ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = "Warning", tint = WarningOrange, modifier = Modifier.size(13.dp))
                            Text(warn, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF9A3412), lineHeight = 12.5.sp)
                        }
                    }
                }
            }
        }

        Surface(
            color = WaterNavyDark,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Updated Total Bill:", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Text("Rs. ${currentTotal.toInt()}", color = WaterCyanBright, fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
            }
        }
    }

    if (showDatePicker) {
        val initMillis = remember(editDate) {
            try {
                dateFormat.parse(editDate)?.time ?: System.currentTimeMillis()
            } catch (_: Exception) {
                System.currentTimeMillis()
            }
        }
        val state = rememberDatePickerState(initialSelectedDateMillis = initMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { editDate = dateFormat.format(Date(it)) }
                        showDatePicker = false
                    }
                ) {
                    Text("OK", fontWeight = FontWeight.Bold, color = WaterNavyPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = TextSecondaryDark)
                }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun SmartSizeBadge(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White.copy(alpha = 0.13f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = label,
                fontSize = 8.5.sp,
                color = WaterSkyLight.copy(alpha = 0.9f),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun EmptyDeliverySectionCard(message: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.75f),
        modifier = Modifier.fillMaxWidth(0.95f)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 18.dp, horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = message,
                color = TextSecondaryDark,
                fontSize = 10.5.sp
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeliveryCardItem(
    delivery: Delivery,
    bottleSizes: List<BottleSize>,
    relatedPayments: List<Payment> = emptyList(),
    isAdmin: Boolean,
    isViewOnly: Boolean,
    isNew: Boolean = false,
    onDismissNew: () -> Unit = {},
    isEdited: Boolean = false,
    onDismissEdited: () -> Unit = {},
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    aiAlerts: List<AiAlertItem> = emptyList(),
    aiSettings: AiSettings = AiSettings(),
    onOpenAiAlert: (AiAlertItem) -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onSharePdf: () -> Unit,
    onMarkClear: () -> Unit = {},
    onReceivePayment: (Delivery) -> Unit,
    onEdit: (Delivery) -> Unit,
    onDelete: (Delivery) -> Unit,
    todayIso: String = "",
    canReschedulePayment: Boolean = false,
    onReschedulePayment: (Delivery) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val remainingDue = (delivery.totalAmount - delivery.paymentCollected).coerceAtLeast(0.0)
    val isCredit = delivery.totalAmount > 0 && remainingDue > 0.0
    val isFullCredit = delivery.totalAmount > 0 && delivery.paymentCollected <= 0.0
    val hasUnsettledPayment = relatedPayments.any { !it.isAcknowledged }
    val allPaymentsCleared = relatedPayments.isNotEmpty() && relatedPayments.all { it.isAcknowledged }

    val itemsCompact = remember(delivery.items, bottleSizes) {
        delivery.items.joinToString(" • ") { item ->
            if (item.variantId.isNotBlank()) {
                "${item.quantity}x ${item.bottleName}"
            } else {
                val size = bottleSizes.find { it.id == item.bottleSizeId }
                val short = if (size != null) shortBottleLabel(size) else item.bottleName.take(6)
                "${item.quantity}x $short"
            }
        }
    }

    val defaultBorder = when {
        isSelected -> BorderStroke(1.8.dp, WaterNavyPrimary)
        isCredit -> BorderStroke(1.dp, WarningOrange.copy(alpha = 0.45f))
        else -> BorderStroke(0.6.dp, BorderLight.copy(alpha = 0.8f))
    }
    val baseContainer = if (isSelected) WaterSkyLight.copy(alpha = 0.65f) else Color.White
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) baseContainer else aiAuditCardContainerColor(aiAlerts, aiSettings, baseContainer)
        ),
        border = if (isSelected) defaultBorder else aiAuditCardBorder(aiAlerts, aiSettings, defaultBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 2.5.dp else 1.dp),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("delivery_card_${delivery.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Row 1: Selection Check + Voucher # + NEW Badge + Customer Name + Inline AI Indicators + Amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    CardSelectionIndicator(
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected
                    )
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = WaterSkyLight
                    ) {
                        Text(
                            text = delivery.deliveryNumber,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyPrimary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    if (delivery.linkedOrderNumber.isNotBlank()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = Color(0xFFCCFBF1)
                        ) {
                            Text(
                                text = delivery.linkedOrderNumber,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F766E),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (isNew) {
                        Spacer(modifier = Modifier.width(4.dp))
                        NewItemBadge(
                            onClick = onDismissNew,
                            modifier = Modifier.testTag("new_delivery_badge_${delivery.id}")
                        )
                    }
                    if (isEdited) {
                        Spacer(modifier = Modifier.width(4.dp))
                        EditedItemBadge(
                            onClick = onDismissEdited,
                            modifier = Modifier.testTag("edited_delivery_badge_${delivery.id}")
                        )
                    }
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = delivery.customerName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = WaterNavyPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    InlineAiRowIndicators(
                        alerts = aiAlerts,
                        settings = aiSettings,
                        onOpenAlert = onOpenAiAlert
                    )
                    Text(
                        text = "Rs. ${delivery.totalAmount.toInt()}",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.5.sp,
                        color = WaterNavyPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Row 2: Items + Empties + Area/Date | Status + Due
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$itemsCompact • Ret:${delivery.totalEmptyCollected} • ${delivery.date}",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondaryDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isCredit) {
                        Text(
                            text = "Due ${remainingDue.toInt()}",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = ErrorRed,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    val (statusLabel, statusBg, statusFg) = when {
                        delivery.totalAmount <= 0.0 -> Triple("N/A", Color(0xFFF1F5F9), TextMuted)
                        remainingDue <= 0.0 -> Triple("Paid", SuccessGreenLight, SuccessGreen)
                        isFullCredit -> Triple("Credit", ErrorRedLight, ErrorRed)
                        else -> Triple("Partial", WarningOrangeLight, WarningOrange)
                    }
                    StatusBadge(
                        text = statusLabel,
                        backgroundColor = statusBg,
                        textColor = statusFg
                    )
                }
            }

            // Row 3: Unsettle / Clear Badges ONLY visible to Admin / Payment Approver
            val showSettlementRow = isAdmin && (hasUnsettledPayment || allPaymentsCleared)
            if (showSettlementRow || isCredit) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isAdmin && hasUnsettledPayment) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = WarningOrangeLight,
                            modifier = Modifier.testTag("badge_delivery_unsettle_${delivery.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.HourglassTop,
                                    contentDescription = "Unsettle",
                                    tint = WarningOrange,
                                    modifier = Modifier.size(10.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Unsettle",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WarningOrange,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    } else if (isAdmin && allPaymentsCleared) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = SuccessGreenLight,
                            modifier = Modifier.testTag("badge_delivery_clear_${delivery.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Clear",
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(10.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Clear",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SuccessGreen,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    if (isCredit) {
                        val hasScheduled = delivery.promisedPaymentDate.isNotBlank()
                        val isDueNow = hasScheduled && todayIso.isNotBlank() && delivery.promisedPaymentDate <= todayIso
                        if (hasScheduled || canReschedulePayment) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = when {
                                    isDueNow -> ErrorRedLight
                                    hasScheduled -> WarningAmberLight
                                    else -> WaterSkyLight.copy(alpha = 0.7f)
                                },
                                modifier = Modifier
                                    .then(
                                        if (canReschedulePayment) {
                                            Modifier.clickable { onReschedulePayment(delivery) }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .testTag("badge_delivery_pay_schedule_${delivery.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = "Scheduled Payment",
                                        tint = when {
                                            isDueNow -> ErrorRed
                                            hasScheduled -> WarningOrange
                                            else -> WaterNavyPrimary
                                        },
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Text(
                                        text = when {
                                            isDueNow -> "Due ${delivery.promisedPaymentDate}"
                                            hasScheduled -> "Pay ${delivery.promisedPaymentDate}"
                                            else -> "Schedule Pay"
                                        },
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            isDueNow -> ErrorRed
                                            hasScheduled -> WarningOrange
                                            else -> WaterNavyPrimary
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Text(
                        text = "Tap for details ›",
                        fontSize = 8.sp,
                        color = TextMuted,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun CardSmallIconButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
        modifier = modifier
            .height(26.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(13.dp))
            Text(
                text = label,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun DetailIconActionButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        modifier = modifier
            .height(34.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class PendingDirectPayData(
    val amount: Double,
    val discount: Double,
    val method: PaymentMethod,
    val paymentDate: String
)

@Composable
fun DirectReceivePaymentDialog(
    delivery: Delivery,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, discount: Double, method: PaymentMethod, paymentDate: String) -> Unit
) {
    val remainingDue = (delivery.totalAmount - delivery.paymentCollected).coerceAtLeast(0.0)
    val todayDateStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var paymentDate by remember { mutableStateOf(todayDateStr) }
    var amountText by remember { mutableStateOf(remainingDue.toInt().toString()) }
    var discountText by remember { mutableStateOf("") }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var pendingPayConfirm by remember { mutableStateOf<PendingDirectPayData?>(null) }

    val parsedAmount = amountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedDiscount = discountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val totalSettled = parsedAmount + parsedDiscount
    val remainingAfterPay = (remainingDue - totalSettled).coerceAtLeast(0.0)

    if (pendingPayConfirm != null) {
        val confirm = pendingPayConfirm!!
        val discTextEn = if (confirm.discount > 0.0) " + Discount Rs. ${confirm.discount.toInt()}" else ""
        val discTextUr = if (confirm.discount > 0.0) " (رعایت Rs. ${confirm.discount.toInt()})" else ""
        AlertDialog(
            onDismissRequest = { pendingPayConfirm = null },
            containerColor = Color.White,
            icon = { Icon(Icons.Default.Payments, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(30.dp)) },
            title = { Text("Confirm Payment?", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = SuccessGreen) },
            text = {
                Text(
                    text = "Receive Rs. ${confirm.amount.toInt()}$discTextEn (${if (confirm.method == PaymentMethod.CASH) "Cash" else "Online"}) on ${confirm.paymentDate} from ${delivery.customerName} for Delivery ${delivery.deliveryNumber}?\n\nکیا آپ واقعی تاریخ ${confirm.paymentDate} کو Rs. ${confirm.amount.toInt()}$discTextUr وصولی کی تصدیق کرتے ہیں؟",
                    fontSize = 11.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!isSubmitting) {
                            isSubmitting = true
                            pendingPayConfirm = null
                            onConfirm(confirm.amount, confirm.discount, confirm.method, confirm.paymentDate)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("confirm_pay_now_dialog_btn")
                ) {
                    Text("Yes, Confirm Pay", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPayConfirm = null }) {
                    Text("Cancel", color = TextSecondaryDark)
                }
            }
        )
    }

    MobileFormDialog(
        title = "Pay Now (وصولی)",
        subtitle = "${delivery.customerName} • ${delivery.deliveryNumber}",
        hasUnsavedChanges = false,
        onDismiss = onDismiss,
        accentColor = SuccessGreen,
        footerContent = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
            }
            Button(
                onClick = {
                    if (isSubmitting) return@Button
                    val amt = amountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    val disc = discountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    val settled = amt + disc
                    if (settled <= 0.0) {
                        errorMsg = "Enter payment amount or discount greater than 0"
                    } else if (settled > remainingDue + 0.01) {
                        errorMsg = "Amount + Discount cannot exceed due Rs. ${remainingDue.toInt()}"
                    } else {
                        pendingPayConfirm = PendingDirectPayData(
                            amount = amt,
                            discount = disc,
                            method = selectedMethod,
                            paymentDate = paymentDate.ifBlank { todayDateStr }
                        )
                    }
                },
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("confirm_direct_payment_btn")
            ) {
                Text("Confirm Payment", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    ) {
        Surface(
            color = WaterSkySurface,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Total: Rs.${delivery.totalAmount.toInt()}", fontSize = 9.5.sp, color = TextPrimaryDark)
                Text("Paid: Rs.${delivery.paymentCollected.toInt()}", fontSize = 9.5.sp, color = SuccessGreen, fontWeight = FontWeight.SemiBold)
                Text("Due: Rs.${remainingDue.toInt()}", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = ErrorRed)
            }
        }

        // Manual Payment Date Selector (defaults to today; tap Calendar icon to pick another date)
        EditableDateField(
            label = "Payment Date (وصولی کی تاریخ)*",
            dateValue = paymentDate,
            onDateSelected = { paymentDate = it }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactFormTextField(
                value = amountText,
                onValueChange = {
                    amountText = it.filter { ch -> ch.isDigit() }
                    errorMsg = null
                },
                label = "Amount Received*",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                height = 40.dp,
                modifier = Modifier
                    .weight(1.2f)
                    .testTag("direct_payment_amount_input")
            )

            CompactFormTextField(
                value = discountText,
                onValueChange = { raw ->
                    val filtered = raw.filter { ch -> ch.isDigit() }
                    discountText = filtered
                    val newDisc = filtered.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    val curAmt = amountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    if (newDisc <= remainingDue && curAmt + newDisc > remainingDue) {
                        amountText = (remainingDue - newDisc).coerceAtLeast(0.0).toInt().toString()
                    }
                    errorMsg = null
                },
                label = "Discount (رعایت)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                height = 40.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("direct_payment_discount_input")
            )
        }

        if (parsedDiscount > 0.0) {
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = Color(0xFFFFF7ED),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Settled: Rs.${totalSettled.toInt()} (Disc: Rs.${parsedDiscount.toInt()})",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF9A3412)
                    )
                    Text(
                        text = if (remainingAfterPay <= 0.01) "Full Clear ✓" else "Rem: Rs.${remainingAfterPay.toInt()}",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (remainingAfterPay <= 0.01) SuccessGreen else ErrorRed
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = WaterSkyLight,
                modifier = Modifier.weight(1f).height(28.dp).clickable {
                    val disc = discountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    amountText = (remainingDue - disc).coerceAtLeast(0.0).toInt().toString()
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Full", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary)
                }
            }
            if (remainingDue >= 2) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = WaterSkyLight,
                    modifier = Modifier.weight(1f).height(28.dp).clickable {
                        val disc = discountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                        amountText = ((remainingDue - disc).coerceAtLeast(0.0) / 2).toInt().toString()
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("50%", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary)
                    }
                }
            }
        }

        Text("Payment Mode:", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val isCash = selectedMethod == PaymentMethod.CASH
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isCash) WaterNavyPrimary else WaterSkyLight,
                modifier = Modifier.weight(1f).height(34.dp).clickable { selectedMethod = PaymentMethod.CASH }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Cash", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isCash) Color.White else WaterNavyDark, maxLines = 1, softWrap = false)
                }
            }
            val isOnline = selectedMethod != PaymentMethod.CASH
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isOnline) WaterNavyPrimary else WaterSkyLight,
                modifier = Modifier.weight(1f).height(34.dp).clickable { selectedMethod = PaymentMethod.BANK_TRANSFER }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Online", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isOnline) Color.White else WaterNavyDark, maxLines = 1, softWrap = false)
                }
            }
        }

        if (errorMsg != null) {
            Text(errorMsg!!, color = ErrorRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}
