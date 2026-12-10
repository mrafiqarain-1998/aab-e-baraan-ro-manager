package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.horizontalScroll
import com.example.model.*
import com.example.ui.components.AiAlertDetailDialog
import com.example.ui.components.BlinkingOrangeDot
import com.example.ui.components.CompactFormTextField
import com.example.ui.components.CustomerBottleHoldFilter
import com.example.ui.components.CustomerDueFilter
import com.example.ui.components.CustomerFilterDialog
import com.example.ui.components.EditedItemBadge
import com.example.ui.components.InlineAiRowIndicators
import com.example.ui.components.NewItemBadge
import com.example.ui.components.StatusBadge
import com.example.ui.components.aiAuditCardBorder
import com.example.ui.components.aiAuditCardContainerColor
import com.example.ui.theme.*
import com.example.viewmodel.WaterPlantViewModel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerListScreen(
    viewModel: WaterPlantViewModel,
    onCustomerClick: (Customer) -> Unit,
    onNavigateToNewDelivery: (Customer) -> Unit,
    onNavigateToReceivePayment: (Customer) -> Unit,
    tabReselectCounter: Int = 0
) {
    val listState = rememberLazyListState()
    LaunchedEffect(tabReselectCounter) {
        if (tabReselectCounter > 0) {
            listState.animateScrollToItem(0)
        }
    }
    val customers by viewModel.customers.collectAsState()
    val customerAllocations by viewModel.customerAllocations.collectAsState()
    val bottleSizes by viewModel.bottleSizes.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val seenRecordKeys by viewModel.seenRecordKeys.collectAsState()
    val aiSettings by viewModel.aiSettings.collectAsState()
    val allAiAlerts by viewModel.allAiAlerts.collectAsState()
    val canAddCustomer = viewModel.hasPermission(AppModule.CUSTOMERS, PermissionAction.ADD)
    val canEditCustomer = viewModel.hasPermission(AppModule.CUSTOMERS, PermissionAction.EDIT)
    val canDeleteCustomer = viewModel.hasPermission(AppModule.CUSTOMERS, PermissionAction.DELETE)
    val canAddDelivery = viewModel.hasPermission(AppModule.DELIVERIES, PermissionAction.ADD)
    val isViewOnly = !canAddDelivery

    var searchQuery by remember { mutableStateOf("") }
    var isSearchOpen by remember { mutableStateOf(false) }

    var selectedTypeFilter by remember { mutableStateOf<CustomerType?>(null) }
    var statusFilter by remember { mutableStateOf<Boolean?>(null) }

    // Multi-Criteria Filter State (Area-wise, Due/Clear, Bottles Held)
    var selectedAreas by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedDueFilter by remember { mutableStateOf(CustomerDueFilter.ALL) }
    var selectedHoldFilter by remember { mutableStateOf(CustomerBottleHoldFilter.ALL) }
    var selectedHeldSizeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showCustomerFilterDialog by remember { mutableStateOf(false) }

    var showAddDialog by remember { mutableStateOf(false) }
    var customerToEdit by remember { mutableStateOf<Customer?>(null) }
    var customerToDelete by remember { mutableStateOf<Customer?>(null) }
    var customerToToggleActive by remember { mutableStateOf<Customer?>(null) }
    var customerForBottleRate by remember { mutableStateOf<Customer?>(null) }
    var customerForSecurityDeposit by remember { mutableStateOf<Customer?>(null) }
    var activeAiAlert by remember { mutableStateOf<AiAlertItem?>(null) }

    val allocationsByCustomer = remember(customerAllocations) {
        customerAllocations.groupBy { it.customerId }
    }
    val bottleSizeLabelById = remember(bottleSizes) {
        bottleSizes.associate { it.id to shortBottleLabel(it) }
    }

    val activeExtraFilterCount = selectedAreas.size +
        (if (selectedDueFilter != CustomerDueFilter.ALL) 1 else 0) +
        (if (selectedHoldFilter != CustomerBottleHoldFilter.ALL) 1 else 0) +
        selectedHeldSizeIds.size
    val hasExtraFilter = activeExtraFilterCount > 0

    val filteredCustomers = remember(
        customers,
        allocationsByCustomer,
        searchQuery,
        selectedTypeFilter,
        statusFilter,
        selectedAreas,
        selectedDueFilter,
        selectedHoldFilter,
        selectedHeldSizeIds
    ) {
        val q = searchQuery.trim().lowercase()
        val list = customers.filter { cust ->
            val matchesSearch = q.isEmpty() ||
                    cust.name.lowercase().contains(q) ||
                    cust.phone.replace("-", "").contains(q) ||
                    cust.phone.contains(q) ||
                    cust.customerCode.lowercase().contains(q) ||
                    cust.area.lowercase().contains(q) ||
                    cust.address.lowercase().contains(q)

            val matchesType = selectedTypeFilter == null || cust.type == selectedTypeFilter
            val matchesStatus = statusFilter == null || cust.active == statusFilter

            val custAreaKey = cust.area.trim().ifBlank { "No Area" }
            val matchesArea = selectedAreas.isEmpty() || custAreaKey in selectedAreas

            val effectiveDue = viewModel.getCustomerTotalDue(cust)
            val matchesDue = when (selectedDueFilter) {
                CustomerDueFilter.ALL -> true
                CustomerDueFilter.DUE -> effectiveDue > 0.01
                CustomerDueFilter.CLEAR -> effectiveDue <= 0.01
            }

            val custAllocs = allocationsByCustomer[cust.id].orEmpty()
            val allocHeldTotal = custAllocs.sumOf { it.emptyHeld.coerceAtLeast(0) }
            val totalHeld = maxOf(cust.emptyBottlesOwed.coerceAtLeast(0), allocHeldTotal)
            val matchesHoldCount = when (selectedHoldFilter) {
                CustomerBottleHoldFilter.ALL -> true
                CustomerBottleHoldFilter.HOLDING_ANY -> totalHeld > 0
                CustomerBottleHoldFilter.HOLDING_1_TO_5 -> totalHeld in 1..5
                CustomerBottleHoldFilter.HOLDING_6_PLUS -> totalHeld >= 6
                CustomerBottleHoldFilter.ZERO_HELD -> totalHeld == 0
            }
            val matchesHeldSize = selectedHeldSizeIds.isEmpty() || selectedHeldSizeIds.any { reqSizeId ->
                custAllocs.any { it.bottleSizeId == reqSizeId && it.emptyHeld > 0 }
            }

            matchesSearch && matchesType && matchesStatus && matchesArea && matchesDue && matchesHoldCount && matchesHeldSize
        }
        list.reversed()
    }

    val totalCount = customers.size
    val activeCount = remember(customers) { customers.count { it.active } }
    val inactiveCount = remember(customers) { customers.count { !it.active } }
    val totalMarketDue = remember(filteredCustomers, customers) {
        filteredCustomers.sumOf { cust ->
            val due = viewModel.getCustomerTotalDue(cust)
            if (due > 0.0) due else 0.0
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(WaterSkySurface),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
            // 1. NAVY SUMMARY NUMBER BOARD (Total | Active | Inactive — Matching Delivery Tab)
            item(key = "customer_summary_board") {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = WaterNavyPrimary),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customer_summary_card")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.People,
                                    contentDescription = null,
                                    tint = WaterCyanBright,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Customers Summary",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.White.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "Due: Rs. ${totalMarketDue.toInt()}",
                                    color = WarningAmber,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Interactive Number Board Boxes: Total | Active | Inactive
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("customer_number_boards"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CustomerBoardTile(
                                label = "Total",
                                value = "$totalCount",
                                accentColor = WaterCyanBright,
                                selected = statusFilter == null,
                                onClick = {
                                    selectedTypeFilter = null
                                    statusFilter = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("customer_board_total")
                            )
                            CustomerBoardTile(
                                label = "Active",
                                value = "$activeCount",
                                accentColor = WaterMint,
                                selected = statusFilter == true,
                                onClick = {
                                    statusFilter = if (statusFilter == true) null else true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("customer_board_active")
                            )
                            CustomerBoardTile(
                                label = "Inactive",
                                value = "$inactiveCount",
                                accentColor = WarningAmber,
                                selected = statusFilter == false,
                                onClick = {
                                    statusFilter = if (statusFilter == false) null else false
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("customer_board_inactive")
                            )
                        }
                    }
                }
            }

            // 2. ACTION ROW: [+ Add New Customer] [Filter 40dp] [Search 40dp] — Matching Delivery & Expense Tabs
            item(key = "customer_action_row") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (canAddCustomer) {
                            Button(
                                onClick = { showAddDialog = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = WaterAqua,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .testTag("add_customer_top_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PersonAdd,
                                    contentDescription = "Add New Customer",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "+ Add New Customer",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        // Compact Square Filter Button (40.dp — matching Delivery & Expense tabs)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasExtraFilter) WaterNavyPrimary else Color.White,
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .size(40.dp)
                                .clickable { showCustomerFilterDialog = true }
                                .testTag("customer_filter_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = "Filter Customers",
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

                        // Compact Search Button (40.dp — same size as Delivery & Expense tabs)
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
                                .testTag("search_customer_toggle_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isSearchOpen || searchQuery.isNotEmpty()) Icons.Default.SearchOff else Icons.Default.Search,
                                    contentDescription = "Search Customer",
                                    tint = if (isSearchOpen || searchQuery.isNotEmpty()) Color.White else WaterNavyPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Active Filter Chips Strip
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
                            if (selectedDueFilter != CustomerDueFilter.ALL) {
                                CustomerActiveFilterChip(
                                    label = selectedDueFilter.label,
                                    tintColor = if (selectedDueFilter == CustomerDueFilter.DUE) ErrorRed else SuccessGreen,
                                    onRemove = { selectedDueFilter = CustomerDueFilter.ALL }
                                )
                            }
                            if (selectedHoldFilter != CustomerBottleHoldFilter.ALL) {
                                CustomerActiveFilterChip(
                                    label = "Hold: ${selectedHoldFilter.label}",
                                    tintColor = Color(0xFF0D9488),
                                    onRemove = { selectedHoldFilter = CustomerBottleHoldFilter.ALL }
                                )
                            }
                            selectedHeldSizeIds.forEach { sizeId ->
                                val lbl = bottleSizeLabelById[sizeId] ?: "Bottle"
                                CustomerActiveFilterChip(
                                    label = "$lbl Held",
                                    tintColor = WaterNavyPrimary,
                                    onRemove = { selectedHeldSizeIds = selectedHeldSizeIds - sizeId }
                                )
                            }
                            selectedAreas.forEach { area ->
                                CustomerActiveFilterChip(
                                    label = area,
                                    tintColor = Color(0xFF7C3AED),
                                    onRemove = { selectedAreas = selectedAreas - area }
                                )
                            }
                            Text(
                                text = "Reset",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ErrorRed,
                                modifier = Modifier
                                    .clickable {
                                        selectedAreas = emptySet()
                                        selectedDueFilter = CustomerDueFilter.ALL
                                        selectedHoldFilter = CustomerBottleHoldFilter.ALL
                                        selectedHeldSizeIds = emptySet()
                                    }
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                                    .testTag("customer_filter_reset_inline")
                            )
                        }
                    }

                    // Expandable Search Field
                    AnimatedVisibility(
                        visible = isSearchOpen || searchQuery.isNotEmpty(),
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        CompactFormTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = "Search name, mobile, ID, area...",
                            height = 38.dp,
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Clear,
                                            contentDescription = "Clear",
                                            tint = TextSecondaryDark,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("customer_search_input")
                        )
                    }
                }
            }

            // 3. LIST COUNT STRIP
            item(key = "customer_list_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 1.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val filterLabel = when (statusFilter) {
                        true -> "Active Customers"
                        false -> "Inactive Customers"
                        null -> "All Customers"
                    }
                    Text(
                        text = "$filterLabel (${filteredCustomers.size})",
                        fontSize = 10.5.sp,
                        color = WaterNavyPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (statusFilter != null) {
                        Text(
                            text = "Show All",
                            fontSize = 9.5.sp,
                            color = WaterAqua,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { statusFilter = null }
                        )
                    }
                }
            }

            if (filteredCustomers.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.PersonSearch,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (hasExtraFilter) {
                                        "No customers match the active filter"
                                    } else {
                                        "No customers matched your search query"
                                    },
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            } else {
                // Staff-style Table Header Bar
                item(key = "customer_table_header") {
                    Surface(
                        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                        color = WaterNavyPrimary.copy(alpha = 0.08f),
                        border = BorderStroke(0.7.dp, BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Customer & Mobile",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Status / Due",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyPrimary,
                                modifier = Modifier.width(64.dp)
                            )
                            Text(
                                text = "Actions",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyPrimary,
                                modifier = Modifier.width(if (isViewOnly) 78.dp else 104.dp)
                            )
                        }
                    }
                }

                items(filteredCustomers, key = { it.id }) { customer ->
                    val isNewCustomer = viewModel.isRecordNewForCurrentUser(
                        type = "customer",
                        recordId = customer.id,
                        createdByUid = customer.createdByUid,
                        createdByName = customer.createdBy,
                        createdAt = customer.createdAt,
                        seenKeys = seenRecordKeys,
                        user = currentUser
                    )
                    val isEditedCustomer = viewModel.isRecordEditedUnseenForCurrentUser(
                        type = "customer",
                        recordId = customer.id,
                        lastEditedAt = customer.lastEditedAt,
                        lastEditedByUid = customer.lastEditedByUid,
                        lastEditedByName = customer.lastEditedBy,
                        seenKeys = seenRecordKeys,
                        user = currentUser
                    )
                    val custAiAlerts = remember(allAiAlerts, customer.id) {
                        allAiAlerts.filter { it.targetType == AiTargetType.CUSTOMER && it.targetId == customer.id }
                    }
                    CustomerCard(
                        customer = customer,
                        effectiveDue = viewModel.getCustomerTotalDue(customer),
                        isNew = isNewCustomer,
                        isEdited = isEditedCustomer,
                        aiAlerts = custAiAlerts,
                        aiSettings = aiSettings,
                        onOpenAiAlert = { activeAiAlert = it },
                        onDismissNew = { viewModel.markRecordSeen("customer", customer.id, customer.lastEditedAt) },
                        onDismissEdited = { viewModel.markRecordEditSeen("customer", customer.id, customer.lastEditedAt) },
                        onClick = {
                            viewModel.markRecordSeen("customer", customer.id, customer.lastEditedAt)
                            onCustomerClick(customer)
                        },
                        onEdit = {
                            viewModel.markRecordSeen("customer", customer.id, customer.lastEditedAt)
                            customerToEdit = customer
                        },
                        onToggleActive = {
                            viewModel.markRecordSeen("customer", customer.id, customer.lastEditedAt)
                            customerToToggleActive = customer
                        },
                        onDelete = {
                            viewModel.markRecordSeen("customer", customer.id, customer.lastEditedAt)
                            customerToDelete = customer
                        },
                        onOpenBottleRates = {
                            viewModel.markRecordSeen("customer", customer.id, customer.lastEditedAt)
                            customerForBottleRate = customer
                        },
                        onOpenSecurityDeposit = {
                            viewModel.markRecordSeen("customer", customer.id, customer.lastEditedAt)
                            customerForSecurityDeposit = customer
                        },
                        onDeliver = {
                            viewModel.markRecordSeen("customer", customer.id, customer.lastEditedAt)
                            onNavigateToNewDelivery(customer)
                        },
                        onReceivePayment = {
                            viewModel.markRecordSeen("customer", customer.id, customer.lastEditedAt)
                            onNavigateToReceivePayment(customer)
                        },
                        isViewOnly = isViewOnly,
                        canEdit = canEditCustomer,
                        canDelete = canDeleteCustomer
                    )
                }
            }
    }

    if (showCustomerFilterDialog) {
        CustomerFilterDialog(
            customers = customers,
            bottleSizes = bottleSizes,
            initialAreas = selectedAreas,
            initialDueFilter = selectedDueFilter,
            initialHoldFilter = selectedHoldFilter,
            initialHeldSizeIds = selectedHeldSizeIds,
            onApply = { areas, dueFilter, holdFilter, heldSizeIds ->
                selectedAreas = areas
                selectedDueFilter = dueFilter
                selectedHoldFilter = holdFilter
                selectedHeldSizeIds = heldSizeIds
                showCustomerFilterDialog = false
            },
            onDismiss = { showCustomerFilterDialog = false }
        )
    }

    customerToToggleActive?.let { target ->
        AlertDialog(
            onDismissRequest = { customerToToggleActive = null },
            containerColor = Color.White,
            icon = {
                Icon(
                    imageVector = if (target.active) Icons.Default.Block else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = if (target.active) WarningOrange else SuccessGreen,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text(
                    text = if (target.active) "Mark Customer Inactive?" else "Mark Customer Active?",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = WaterNavyPrimary
                )
            },
            text = {
                Text(
                    text = if (target.active) {
                        "Are you sure you want to mark ${target.name} as Inactive?"
                    } else {
                        "Restore ${target.name} back to Active status?"
                    },
                    fontSize = 11.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.toggleCustomerActive(target.id)
                        customerToToggleActive = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (target.active) WarningOrange else SuccessGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(if (target.active) "Mark Inactive" else "Mark Active", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { customerToToggleActive = null }) {
                    Text("Cancel", color = TextSecondaryDark)
                }
            }
        )
    }

    customerToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { customerToDelete = null },
            containerColor = Color.White,
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = ErrorRed,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text(
                    text = "Delete Customer?",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = ErrorRed
                )
            },
            text = {
                Text(
                    text = "Delete ${target.name} (${target.customerCode})? Customers with pending dues or held bottles cannot be deleted.",
                    fontSize = 11.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCustomer(target.id)
                        customerToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Delete", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { customerToDelete = null }) {
                    Text("Cancel", color = TextSecondaryDark)
                }
            }
        )
    }

    if (activeAiAlert != null) {
        AiAlertDetailDialog(
            alert = activeAiAlert!!,
            settings = aiSettings,
            onToggleLanguage = { viewModel.toggleAiLanguage() },
            onApplyFix = { alert ->
                if (alert.fixActionType == AiFixActionType.OPEN_RECEIVE_PAYMENT) {
                    val target = customers.find { it.id == alert.fixPayload || it.id == alert.targetId }
                    if (target != null) onNavigateToReceivePayment(target)
                } else {
                    viewModel.applyAiAlertFix(alert)
                }
            },
            onAllowOnce = { alert -> viewModel.ignoreAiAlertException(alert, AiExceptionScope.ONE_TIME) },
            onAlwaysAllowRule = { alert -> viewModel.ignoreAiAlertException(alert, AiExceptionScope.ALWAYS_RULE) },
            onMarkAsLearned = { alert -> viewModel.ignoreAiAlertException(alert, AiExceptionScope.ONE_TIME) },
            onDismiss = { activeAiAlert = null }
        )
    }

    if (showAddDialog) {
        CustomerFormDialog(
            customer = null,
            onDismiss = { showAddDialog = false },
            onConfirmWithRate = { newCust, agreedRate ->
                val newId = viewModel.addCustomer(newCust)
                if (newId.isNotBlank() && agreedRate > 0) {
                    viewModel.setCustomerPrice(newId, "size_19l", agreedRate)
                }
                showAddDialog = false
            }
        )
    }

    if (customerToEdit != null) {
        val currentRate = viewModel.getCustomerPrice(customerToEdit!!.id, "size_19l")
        CustomerFormDialog(
            customer = customerToEdit,
            initialAgreedRate = currentRate,
            onDismiss = { customerToEdit = null },
            onConfirmWithRate = { updatedCust, agreedRate ->
                viewModel.updateCustomer(updatedCust)
                if (agreedRate > 0) {
                    viewModel.setCustomerPrice(updatedCust.id, "size_19l", agreedRate)
                }
                customerToEdit = null
            }
        )
    }

    if (customerForBottleRate != null) {
        CustomerBottleRateDialog(
            customer = customerForBottleRate!!,
            viewModel = viewModel,
            onDismiss = { customerForBottleRate = null }
        )
    }

    if (customerForSecurityDeposit != null) {
        CustomerSecurityDepositDialog(
            customer = customerForSecurityDeposit!!,
            viewModel = viewModel,
            onDismiss = { customerForSecurityDeposit = null }
        )
    }
}

@Composable
private fun CustomerActiveFilterChip(
    label: String,
    tintColor: Color,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = tintColor.copy(alpha = 0.10f),
        border = BorderStroke(0.8.dp, tintColor.copy(alpha = 0.35f)),
        modifier = Modifier.clickable(onClick = onRemove)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = tintColor,
                maxLines = 1,
                softWrap = false
            )
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Remove filter",
                tint = tintColor,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
fun CustomerCard(
    customer: Customer,
    effectiveDue: Double = customer.currentBalance,
    isNew: Boolean = false,
    onDismissNew: () -> Unit = {},
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit = {},
    onDelete: () -> Unit = {},
    onOpenBottleRates: () -> Unit,
    onOpenSecurityDeposit: () -> Unit,
    onDeliver: () -> Unit,
    onReceivePayment: () -> Unit,
    isViewOnly: Boolean = false,
    canEdit: Boolean = true,
    canDelete: Boolean = true,
    isEdited: Boolean = false,
    onDismissEdited: () -> Unit = {},
    aiAlerts: List<AiAlertItem> = emptyList(),
    aiSettings: AiSettings = AiSettings(),
    onOpenAiAlert: (AiAlertItem) -> Unit = {}
) {
    val context = LocalContext.current
    var showRowMenu by remember(customer.id) { mutableStateOf(false) }

    val missingDetails = remember(customer.name, customer.phone, customer.whatsapp, customer.area, customer.address) {
        customer.missingDetailLabels()
    }
    val hasMissingDetails = missingDetails.isNotEmpty()

    val initialLetter = remember(customer.name) {
        customer.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "C"
    }
    val missingPulseAlpha = if (hasMissingDetails) {
        val infiniteTransition = rememberInfiniteTransition(label = "missing_avatar_pulse_${customer.id}")
        infiniteTransition.animateFloat(
            initialValue = 0.30f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750),
                repeatMode = RepeatMode.Reverse
            ),
            label = "missing_avatar_alpha"
        ).value
    } else {
        1f
    }
    val avatarBg = when {
        hasMissingDetails -> WarningOrange.copy(alpha = missingPulseAlpha)
        customer.active -> Color(0xFFE0F2FE)
        else -> Color(0xFFF1F5F9)
    }
    val avatarFg = when {
        hasMissingDetails -> Color.White
        customer.active -> WaterNavyPrimary
        else -> TextSecondaryDark
    }
    val primaryAiAlert = remember(aiAlerts, aiSettings.enabled) {
        if (aiSettings.enabled) aiAlerts.firstOrNull() else null
    }

    // Strict uniform height (60.dp) — clean white card (no red border for Inactive; uses crisp "INACTIVE" badge instead)
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = aiAuditCardContainerColor(
            aiAlerts,
            aiSettings,
            Color.White
        ),
        border = aiAuditCardBorder(aiAlerts, aiSettings, BorderStroke(0.6.dp, BorderLight.copy(alpha = 0.85f))),
        shadowElevation = 0.5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable { onClick() }
            .testTag("customer_card_${customer.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Initial Circle Avatar (blinks orange directly when customer details are missing)
            Box(
                modifier = Modifier.size(34.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(31.dp)
                        .clip(CircleShape)
                        .background(avatarBg)
                        .then(
                            if (hasMissingDetails) {
                                Modifier.testTag("customer_missing_avatar_${customer.id}")
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initialLetter,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = avatarFg
                    )
                }

                // AI suggestion micro-badge tucked on bottom-right of avatar (zero height impact)
                if (primaryAiAlert != null) {
                    val hasAudit = aiAlerts.any { it.isAuditHighlight }
                    Surface(
                        shape = CircleShape,
                        color = if (hasAudit) ErrorRed else Color(0xFF7C3AED),
                        border = BorderStroke(1.dp, Color.White),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(14.dp)
                            .clickable { onOpenAiAlert(primaryAiAlert) }
                            .testTag("ai_customer_badge_${customer.id}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "AI Suggestion",
                                tint = Color.White,
                                modifier = Modifier.size(8.5.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(7.dp))

            // 2. Main 2-Line Block:
            //    Line 1: Customer Name + NEW / EDITED / INACTIVE badge
            //    Line 2: Mobile Number + Status + Clear/Dues + Call/WhatsApp/Delivery buttons on ONE single horizontal line
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 2.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = customer.name,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (customer.active) WaterNavyDark else TextSecondaryDark,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!customer.active) {
                        // Crisp "INACTIVE" pill badge styled identically to the "NEW" badge (no red card border)
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = ErrorRed,
                            modifier = Modifier.testTag("inactive_customer_badge_${customer.id}")
                        ) {
                            Text(
                                text = "INACTIVE",
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (isNew) {
                        NewItemBadge(
                            onClick = onDismissNew,
                            modifier = Modifier.testTag("new_customer_badge_${customer.id}")
                        )
                    } else if (isEdited) {
                        EditedItemBadge(
                            onClick = onDismissEdited,
                            modifier = Modifier.testTag("edited_customer_badge_${customer.id}")
                        )
                    }
                }

                // Bottom single horizontal line: Phone + Active/Inactive + Clear/Due + Call/WhatsApp/Delivery buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = customer.phone.ifBlank { "-" },
                        fontSize = 8.8.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextSecondaryDark,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (customer.active) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = SuccessGreenLight
                        ) {
                            Text(
                                text = "Active",
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = SuccessGreen,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }

                    Text(
                        text = if (effectiveDue > 0.01) "Rs.${effectiveDue.toInt()}" else "Clear",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (effectiveDue > 0.01) ErrorRed else SuccessGreen,
                        maxLines = 1,
                        softWrap = false
                    )

                    // Compact Square Quick Action Buttons: Call, WhatsApp, Delivery
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        // Call square button
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = WaterSkyLight,
                            modifier = Modifier
                                .size(23.dp)
                                .clickable {
                                    val phoneNum = com.example.util.PhoneFormatUtil.normalizeDialNumber(customer.phone)
                                    if (phoneNum.isNotBlank()) {
                                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNum"))
                                        try { context.startActivity(intent) } catch (_: Exception) {}
                                    } else {
                                        Toast.makeText(context, "No phone number saved", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .testTag("customer_call_${customer.id}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Call,
                                    contentDescription = "Call Customer",
                                    tint = WaterNavyPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }

                        // WhatsApp square button
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = SuccessGreenLight,
                            modifier = Modifier
                                .size(23.dp)
                                .clickable {
                                    val rawNum = if (customer.whatsapp.isNotBlank()) customer.whatsapp else customer.phone
                                    val targetNum = com.example.util.PhoneFormatUtil.normalizeWhatsAppNumber(rawNum)
                                    if (targetNum.isNotBlank()) {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$targetNum"))
                                        try { context.startActivity(intent) } catch (_: Exception) {
                                            Toast.makeText(context, "WhatsApp not available", Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        Toast.makeText(context, "No WhatsApp/phone number saved", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .testTag("customer_whatsapp_${customer.id}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Chat,
                                    contentDescription = "WhatsApp",
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }

                        // Delivery square button
                        if (!isViewOnly) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = WaterNavyPrimary,
                                modifier = Modifier
                                    .size(23.dp)
                                    .clickable(onClick = onDeliver)
                                    .testTag("customer_deliver_${customer.id}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.LocalShipping,
                                        contentDescription = "Deliver",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. 3-Dots Action Menu (View Detail, Edit, Mark Active/Inactive, Delete)
            Box {
                IconButton(
                    onClick = { showRowMenu = true },
                    modifier = Modifier
                        .size(26.dp)
                        .testTag("customer_menu_${customer.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Customer Actions",
                        tint = TextSecondaryDark,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = showRowMenu,
                    onDismissRequest = { showRowMenu = false }
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "View Detail",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WaterNavyPrimary
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Visibility,
                                contentDescription = null,
                                tint = WaterNavyPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                        },
                        onClick = {
                            showRowMenu = false
                            onClick()
                        }
                    )
                    if (canEdit) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Edit",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WaterNavyDark
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = null,
                                    tint = WaterAqua,
                                    modifier = Modifier.size(17.dp)
                                )
                            },
                            onClick = {
                                showRowMenu = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (customer.active) "Mark Inactive" else "Mark Active",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (customer.active) WarningOrange else SuccessGreen
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (customer.active) Icons.Default.Block else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (customer.active) WarningOrange else SuccessGreen,
                                    modifier = Modifier.size(17.dp)
                                )
                            },
                            onClick = {
                                showRowMenu = false
                                onToggleActive()
                            }
                        )
                    }
                    if (canDelete) {
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Delete",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ErrorRed
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = ErrorRed,
                                    modifier = Modifier.size(17.dp)
                                )
                            },
                            onClick = {
                                showRowMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerBoardTile(
    label: String,
    value: String,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.11f),
        border = if (selected) BorderStroke(1.2.dp, accentColor) else null,
        modifier = modifier.clickable(onClick = onClick)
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
                color = accentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Customer Bottle & Rate Management Dialog
 * Handles Predefined 5 bottle sizes:
 * 19 Liter, 12.5 Liter, 6 Liter, 1.5 Liter, 500 ml.
 * Allows user to:
 * - Assign/deactivate bottle sizes
 * - Enter custom rate
 * - Specify "Applied From Date"
 * - View rate history
 * - Reactivate previously deactivated size
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerBottleRateDialog(
    customer: Customer,
    viewModel: WaterPlantViewModel,
    onDismiss: () -> Unit
) {
    val predefinedSizes by viewModel.bottleSizes.collectAsState()
    val inventory by viewModel.inventory.collectAsState()
    val allCustomerRates by viewModel.customerRates.collectAsState()
    val canEditCustomerRates = viewModel.hasPermission(AppModule.CUSTOMER_RATES, PermissionAction.EDIT)
    val rateOptions = remember(predefinedSizes, inventory) {
        buildDeliverySelectableOptions(predefinedSizes, inventory)
    }

    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }
    val todayStr = remember { dateFormat.format(Date()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        titleContentColor = WaterNavyDark,
        textContentColor = TextPrimaryDark,
        modifier = Modifier.fillMaxWidth(0.95f),
        title = {
            Column {
                Text(
                    text = "Bottle Sizes & Rates (${customer.name})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = WaterNavyDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "گاہک کے لیے مخصوص ریٹ اور بوتل سائز مقرر کریں",
                    fontSize = 10.sp,
                    color = TextSecondaryDark
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(rateOptions, key = { it.rateKey }) { opt ->
                    val customRate = remember(allCustomerRates, customer.id, opt.rateKey) {
                        viewModel.findCustomerRate(customer.id, opt.rateKey, assignedOnly = false)
                    }
                    val isAssigned = customRate?.isAssigned == true

                    var inputPrice by remember(customRate) {
                        mutableStateOf(customRate?.customPrice?.toInt()?.toString() ?: "0")
                    }
                    var appliedDate by remember(customRate) {
                        mutableStateOf(customRate?.appliedDate?.takeIf { it.isNotEmpty() } ?: todayStr)
                    }
                    var showHistory by remember { mutableStateOf(false) }
                    var showCalendarPicker by remember { mutableStateOf(false) }

                    if (showCalendarPicker) {
                        val initialMillis = remember(appliedDate) {
                            try {
                                dateFormat.parse(appliedDate)?.time ?: System.currentTimeMillis()
                            } catch (_: Exception) {
                                System.currentTimeMillis()
                            }
                        }
                        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
                        DatePickerDialog(
                            onDismissRequest = { showCalendarPicker = false },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        pickerState.selectedDateMillis?.let { millis ->
                                            appliedDate = dateFormat.format(Date(millis))
                                        }
                                        showCalendarPicker = false
                                    }
                                ) {
                                    Text("OK", fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showCalendarPicker = false }) {
                                    Text("Cancel")
                                }
                            }
                        ) {
                            DatePicker(state = pickerState)
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isAssigned) WaterSkyLight else Color(0xFFF8FAFC)
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isAssigned) WaterAqua.copy(alpha = 0.5f) else BorderLight
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = opt.shortName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        color = WaterNavyDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Std Refill: Rs. ${opt.stdRefillPrice.toInt()}",
                                        fontSize = 9.5.sp,
                                        color = TextSecondaryDark,
                                        maxLines = 1
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (isAssigned) SuccessGreen.copy(alpha = 0.15f) else WarningOrange.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = if (isAssigned) "Active" else "Not Set",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isAssigned) SuccessGreen else WarningOrange,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Rate and Applied Date Inputs
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CompactFormTextField(
                                    value = inputPrice,
                                    onValueChange = { inputPrice = it },
                                    label = "Rate (PKR)*",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(0.95f)
                                )

                                CompactFormTextField(
                                    value = appliedDate,
                                    onValueChange = { appliedDate = it },
                                    label = "Effective Date*",
                                    placeholder = "YYYY-MM-DD",
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { showCalendarPicker = true },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.CalendarToday,
                                                contentDescription = "Select Date",
                                                tint = WaterNavyPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1.35f)
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Action Buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { showHistory = !showHistory },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = if (showHistory) Icons.Default.ExpandLess else Icons.Default.History,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = if (showHistory) "Hide" else "History (${customRate?.rateHistory?.size ?: 0})",
                                        fontSize = 9.5.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (canEditCustomerRates) {
                                        if (isAssigned) {
                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.removeCustomerBottleSize(customer.id, opt.rateKey)
                                                },
                                                shape = RoundedCornerShape(6.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Text(
                                                    "Deactivate",
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }

                                        Button(
                                            onClick = {
                                                val p = inputPrice.toDoubleOrNull() ?: opt.stdRefillPrice
                                                viewModel.assignCustomerBottleRate(
                                                    customerId = customer.id,
                                                    bottleSizeId = opt.rateKey,
                                                    bottleSizeName = opt.shortName,
                                                    rate = p,
                                                    appliedDate = appliedDate
                                                )
                                            },
                                            shape = RoundedCornerShape(6.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            colors = waterPrimaryButtonColors(),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Text(
                                                if (isAssigned) "Update Rate" else "Fix Rate",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            // Rate History Section
                            if (showHistory) {
                                val history = customRate?.rateHistory ?: emptyList()
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.White,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("Rate History (سابقہ ریٹس ریکارڈ):", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary)
                                        if (history.isEmpty()) {
                                            Text("No past rate changes logged yet.", fontSize = 9.5.sp, color = TextMuted)
                                        } else {
                                            history.reversed().forEach { h ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text("Rs. ${h.rate.toInt()} (From: ${h.appliedFromDate})", fontSize = 9.5.sp, fontWeight = FontWeight.Medium)
                                                    Text("by ${h.updatedBy}", fontSize = 9.5.sp, color = TextMuted)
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
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = waterPrimaryButtonColors()
            ) {
                Text("Done (مکمل)", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    )
}

/**
 * Customer Security Deposit Management Dialog
 * Tracks initial deposits, additional deposits, partial/full refunds, adjustments.
 */
@Composable
fun CustomerSecurityDepositDialog(
    customer: Customer,
    viewModel: WaterPlantViewModel,
    onDismiss: () -> Unit
) {
    val allDeposits by viewModel.securityDeposits.collectAsState()
    val thisCustDeposits = allDeposits.filter { it.customerId == customer.id }
    val currentBalance = viewModel.getCustomerSecurityDepositBalance(customer.id)

    var showAddTx by remember { mutableStateOf(false) }
    var txAmount by remember { mutableStateOf("") }
    var txType by remember { mutableStateOf(SecurityDepositTransactionType.ADDITIONAL_DEPOSIT) }
    var txMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var txRef by remember { mutableStateOf("") }
    var txNotes by remember { mutableStateOf("") }
    var showRefundConfirm by remember { mutableStateOf(false) }

    val todayStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        titleContentColor = WaterNavyDark,
        textContentColor = TextPrimaryDark,
        title = {
            Column {
                Text(
                    text = "Security Deposit Ledger (${customer.name})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = WaterNavyDark
                )
                Text(
                    text = "سیکیورٹی ڈپازٹ اور واپسی کا کھاتہ",
                    fontSize = 10.sp,
                    color = TextSecondaryDark
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Balance Banner
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = SuccessGreenLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Current Deposit Balance:", fontSize = 10.sp, color = TextSecondaryDark)
                            Text("Rs. ${currentBalance.toInt()}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = SuccessGreen)
                        }

                        Button(
                            onClick = { showAddTx = !showAddTx },
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(if (showAddTx) Icons.Default.Close else Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (showAddTx) "Close Form" else "+ Record Entry", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Add Transaction Form
                if (showAddTx) {
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Record Deposit / Refund Transaction:", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary)

                            // Type Selection Chips
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(
                                    SecurityDepositTransactionType.ADDITIONAL_DEPOSIT,
                                    SecurityDepositTransactionType.PARTIAL_REFUND,
                                    SecurityDepositTransactionType.FULL_REFUND
                                ).forEach { type ->
                                    FilterChip(
                                        selected = txType == type,
                                        onClick = { txType = type },
                                        colors = waterFilterChipColors(),
                                        label = { Text(type.label.split(" ")[0], fontSize = 9.5.sp) }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = txAmount,
                                    onValueChange = { txAmount = it },
                                    label = { Text("Amount (PKR)*", fontSize = 10.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).height(50.dp)
                                )

                                OutlinedTextField(
                                    value = txRef,
                                    onValueChange = { txRef = it },
                                    label = { Text("Ref / Receipt #", fontSize = 10.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).height(50.dp)
                                )
                            }

                            OutlinedTextField(
                                value = txNotes,
                                onValueChange = { txNotes = it },
                                label = { Text("Notes / Reason", fontSize = 10.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            )

                            Button(
                                onClick = {
                                    val amt = txAmount.toDoubleOrNull() ?: 0.0
                                    if (amt > 0) {
                                        if (txType == SecurityDepositTransactionType.PARTIAL_REFUND || txType == SecurityDepositTransactionType.FULL_REFUND) {
                                            showRefundConfirm = true
                                        } else {
                                            viewModel.recordSecurityDepositTransaction(
                                                SecurityDepositTransaction(
                                                    id = "sec_${System.currentTimeMillis()}",
                                                    customerId = customer.id,
                                                    customerName = customer.name,
                                                    amount = amt,
                                                    type = txType,
                                                    date = todayStr,
                                                    paymentMethod = txMethod,
                                                    reference = txRef,
                                                    notes = txNotes
                                                )
                                            )
                                            txAmount = ""
                                            txRef = ""
                                            txNotes = ""
                                            showAddTx = false
                                        }
                                    }
                                },
                                colors = waterPrimaryButtonColors(),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().height(36.dp)
                            ) {
                                Text("Submit Transaction", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Ledger Transaction List
                Text("Transaction Ledger (کھاتہ تفصیل):", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary)

                if (thisCustDeposits.isEmpty()) {
                    Text("No deposit records logged yet.", fontSize = 10.sp, color = TextMuted)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(thisCustDeposits.reversed()) { tx ->
                            Card(
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(tx.type.label, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = WaterNavyDark)
                                        Text("${tx.date} • ${tx.paymentMethod.label}" + if (tx.reference.isNotEmpty()) " • Ref: ${tx.reference}" else "", fontSize = 9.5.sp, color = TextSecondaryDark)
                                        if (tx.notes.isNotEmpty()) {
                                            Text(tx.notes, fontSize = 9.sp, color = TextMuted)
                                        }
                                    }

                                    val isDeposit = tx.type == SecurityDepositTransactionType.INITIAL_DEPOSIT || tx.type == SecurityDepositTransactionType.ADDITIONAL_DEPOSIT
                                    Text(
                                        text = (if (isDeposit) "+ Rs. " else "- Rs. ") + tx.amount.toInt(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp,
                                        color = if (isDeposit) SuccessGreen else ErrorRed
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showRefundConfirm) {
                AlertDialog(
                    onDismissRequest = { showRefundConfirm = false },
                    containerColor = Color.White,
                    titleContentColor = WaterNavyDark,
                    textContentColor = TextPrimaryDark,
                    title = { Text("Confirm Refund", fontWeight = FontWeight.Bold, color = WaterNavyDark) },
                    text = { Text("Are you sure you want to refund Rs. $txAmount to ${customer.name}?", color = TextPrimaryDark) },
                    confirmButton = {
                        Button(
                            onClick = {
                                val amt = txAmount.toDoubleOrNull() ?: 0.0
                                viewModel.recordSecurityDepositTransaction(
                                    SecurityDepositTransaction(
                                        id = "sec_${System.currentTimeMillis()}",
                                        customerId = customer.id,
                                        customerName = customer.name,
                                        amount = amt,
                                        type = txType,
                                        date = todayStr,
                                        paymentMethod = txMethod,
                                        reference = txRef,
                                        notes = txNotes
                                    )
                                )
                                txAmount = ""
                                txRef = ""
                                txNotes = ""
                                showAddTx = false
                                showRefundConfirm = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White)
                        ) {
                            Text("Confirm Refund")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showRefundConfirm = false }) { Text("Cancel", color = TextSecondaryDark) }
                    }
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = waterPrimaryButtonColors()) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}

/**
 * Compact No-Scroll Universal Dialog for Adding and Editing Customers
 */
@Composable
fun CustomerFormDialog(
    customer: Customer? = null,
    initialAgreedRate: Double = 0.0,
    onDismiss: () -> Unit,
    onConfirm: (Customer) -> Unit = {},
    onConfirmWithRate: ((Customer, Double) -> Unit)? = null
) {
    val isEditMode = customer != null
    val context = LocalContext.current

    var name by remember { mutableStateOf(customer?.name ?: "") }
    var phone by remember { mutableStateOf(customer?.phone ?: "") }
    var whatsapp by remember { mutableStateOf(customer?.whatsapp ?: (customer?.phone ?: "")) }
    var address by remember { mutableStateOf(customer?.address ?: "") }
    var area by remember { mutableStateOf(customer?.area ?: "") }
    var distanceKm by remember {
        mutableStateOf(
            if (isEditMode && (customer?.distanceKm ?: 0.0) > 0.0) {
                val km = customer!!.distanceKm
                if (km % 1.0 == 0.0) km.toInt().toString() else km.toString()
            } else ""
        )
    }
    var selectedType by remember { mutableStateOf(customer?.type ?: CustomerType.HOME) }
    var selectedCycle by remember { mutableStateOf(customer?.paymentCycle ?: PaymentCycle.PAY_ON_DELIVERY) }
    var securityDeposit by remember {
        mutableStateOf(
            if (isEditMode && (customer?.securityDeposit ?: 0.0) > 0.0) customer!!.securityDeposit.toInt().toString()
            else if (isEditMode && (customer?.bottleDeposit ?: 0.0) > 0.0) customer!!.bottleDeposit.toInt().toString()
            else ""
        )
    }
    var openingBalance by remember {
        mutableStateOf(
            if (isEditMode && (customer?.currentBalance ?: 0.0) != 0.0) customer!!.currentBalance.toInt().toString()
            else ""
        )
    }
    var initialBottleBalance by remember {
        mutableStateOf(
            if (isEditMode && (customer?.emptyBottlesOwed ?: 0) > 0) customer!!.emptyBottlesOwed.toString()
            else ""
        )
    }
    var notes by remember { mutableStateOf(customer?.notes ?: "") }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri: Uri? ->
        uri?.let { contactUri ->
            try {
                val cursor = context.contentResolver.query(contactUri, null, null, null, null)
                cursor?.use { c ->
                    if (c.moveToFirst()) {
                        val idIndex = c.getColumnIndex(ContactsContract.Contacts._ID)
                        val hasPhoneIndex = c.getColumnIndex(ContactsContract.Contacts.HAS_PHONE_NUMBER)
                        val nameIndex = c.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                        if (name.isBlank() && nameIndex >= 0) {
                            val pickedName = c.getString(nameIndex)
                            if (!pickedName.isNullOrBlank()) {
                                name = pickedName
                            }
                        }
                        if (idIndex >= 0 && hasPhoneIndex >= 0) {
                            val contactId = c.getString(idIndex)
                            val hasPhone = c.getString(hasPhoneIndex)
                            if (hasPhone == "1") {
                                val phonesCursor = context.contentResolver.query(
                                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                                    null,
                                    "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                                    arrayOf(contactId),
                                    null
                                )
                                phonesCursor?.use { pc ->
                                    if (pc.moveToFirst()) {
                                        val numberIndex = pc.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                                        if (numberIndex >= 0) {
                                            val rawNum = pc.getString(numberIndex) ?: ""
                                            val cleanNum = rawNum.replace(" ", "").replace("-", "")
                                            phone = cleanNum
                                            if (whatsapp.isBlank() || whatsapp == phone) {
                                                whatsapp = cleanNum
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("CustomerForm", "Failed to pick contact", e)
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            contactPickerLauncher.launch(null)
        }
    }

    var errorMessage by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            tonalElevation = 4.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .widthIn(max = 390.dp)
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Compact Header with (X) Close Button
                Surface(
                    color = WaterNavyPrimary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (isEditMode) Icons.Default.Edit else Icons.Default.PersonAdd,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isEditMode) "Edit Customer Profile" else "Add New Customer",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("dialog_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                // Compact Body — Fits ENTIRELY without scrolling on standard phones
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ErrorRedLight,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage!!,
                                color = ErrorRed,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // 1. Customer Name
                    CompactFormTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            errorMessage = null
                        },
                        label = "Customer Name*",
                        placeholder = "e.g. Tariq Mehmood",
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(14.dp)) },
                        height = 38.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("customer_form_name")
                    )

                    // 2. Mobile Number + Contact Picker
                    CompactFormTextField(
                        value = phone,
                        onValueChange = {
                            phone = it
                            if (whatsapp.isEmpty() || whatsapp == phone) {
                                whatsapp = it
                            }
                            errorMessage = null
                        },
                        label = "Mobile Number*",
                        placeholder = "0300-1234567",
                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(14.dp)) },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                                        contactPickerLauncher.launch(null)
                                    } else {
                                        permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                    }
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Contacts,
                                    contentDescription = "Pick Contact",
                                    tint = WaterNavyPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        height = 38.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("customer_form_phone")
                    )

                    // 3. WhatsApp & Area in compact side-by-side row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactFormTextField(
                            value = whatsapp,
                            onValueChange = { whatsapp = it },
                            label = "WhatsApp",
                            placeholder = "0300-1234567",
                            leadingIcon = { Icon(Icons.Default.Chat, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(13.dp)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            height = 38.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("customer_form_whatsapp")
                        )

                        CompactFormTextField(
                            value = area,
                            onValueChange = { area = it },
                            label = "Area / Sector*",
                            placeholder = "e.g. G-10/2",
                            leadingIcon = { Icon(Icons.Default.Map, contentDescription = null, tint = WaterBlueDeep, modifier = Modifier.size(13.dp)) },
                            height = 38.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("customer_form_area")
                        )
                    }

                    // 4. Complete Address & Distance (KM)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactFormTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = "Complete Address*",
                            placeholder = "House / Shop #, Street #",
                            leadingIcon = { Icon(Icons.Default.Home, contentDescription = null, tint = WaterBlueDeep, modifier = Modifier.size(14.dp)) },
                            height = 38.dp,
                            modifier = Modifier
                                .weight(1.35f)
                                .testTag("customer_form_address")
                        )

                        CompactFormTextField(
                            value = distanceKm,
                            onValueChange = { raw ->
                                val sb = StringBuilder()
                                var dotSeen = false
                                for (ch in raw) {
                                    when {
                                        ch.isDigit() -> sb.append(ch)
                                        ch == '.' && !dotSeen -> {
                                            dotSeen = true
                                            sb.append(ch)
                                        }
                                    }
                                }
                                distanceKm = sb.toString()
                            },
                            label = "Distance (KM)",
                            placeholder = "e.g. 5.5",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            height = 38.dp,
                            modifier = Modifier
                                .weight(0.65f)
                                .testTag("customer_form_distance_km")
                        )
                    }

                    // 5. Security Deposit & Opening Due
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactFormTextField(
                            value = securityDeposit,
                            onValueChange = { securityDeposit = it.filter { ch -> ch.isDigit() } },
                            label = "Security Deposit",
                            placeholder = "0",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            height = 38.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("customer_form_security_deposit")
                        )

                        CompactFormTextField(
                            value = openingBalance,
                            onValueChange = { openingBalance = it.filter { ch -> ch.isDigit() || ch == '-' } },
                            label = "Opening Due",
                            placeholder = "0",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            height = 38.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("customer_form_balance")
                        )
                    }

                    // 6. Empty Held Bottles (Watermark inside field) & Notes
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactFormTextField(
                            value = initialBottleBalance,
                            onValueChange = { initialBottleBalance = it.filter { ch -> ch.isDigit() } },
                            label = null,
                            placeholder = "Empty Held Bottles",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            height = 38.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("customer_form_bottles")
                        )

                        CompactFormTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = "Notes",
                            placeholder = "Instructions...",
                            height = 38.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // 7. Customer Type (Single-line non-wrapping pills)
                    Text(
                        text = "Customer Type:",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyDark,
                        maxLines = 1,
                        softWrap = false
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            CustomerType.HOME to "Home",
                            CustomerType.SHOP to "Shop",
                            CustomerType.OFFICE to "Office",
                            CustomerType.RESTAURANT to "Hotel"
                        ).forEach { (type, chipLabel) ->
                            val isSel = selectedType == type
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isSel) WaterNavyPrimary else WaterSkyLight.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(27.dp)
                                    .clickable { selectedType = type }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 2.dp)
                                ) {
                                    Text(
                                        text = chipLabel,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSel) Color.White else WaterNavyDark,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    // 8. Payment Cycle (Single-line non-wrapping pills: COD, Daily, Weekly, Monthly)
                    Text(
                        text = "Payment Cycle:",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyDark,
                        maxLines = 1,
                        softWrap = false
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            PaymentCycle.PAY_ON_DELIVERY to "COD",
                            PaymentCycle.DAILY to "Daily",
                            PaymentCycle.WEEKLY to "Weekly",
                            PaymentCycle.MONTHLY to "Monthly"
                        ).forEach { (cycle, cycleLabel) ->
                            val isSel = selectedCycle == cycle
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isSel) WaterNavyPrimary else WaterSkyLight.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(27.dp)
                                    .clickable { selectedCycle = cycle }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 2.dp)
                                ) {
                                    Text(
                                        text = cycleLabel,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSel) Color.White else WaterNavyDark,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                // Compact Footer
                HorizontalDivider(color = BorderLight)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = "Cancel",
                            color = TextSecondaryDark,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    var pendingEditCustomerConfirm by remember { mutableStateOf<Pair<Customer, Double>?>(null) }

                    if (pendingEditCustomerConfirm != null) {
                        val (candCust, candRate) = pendingEditCustomerConfirm!!
                        AlertDialog(
                            onDismissRequest = { pendingEditCustomerConfirm = null },
                            containerColor = Color.White,
                            icon = { Icon(Icons.Default.EditNote, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(30.dp)) },
                            title = { Text("Confirm Edit Customer?", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = WaterNavyPrimary) },
                            text = {
                                Text(
                                    text = "Save updated details for ${candCust.name} (${candCust.phone})?\n\nکیا آپ واقعی گاہک کی تفصیل میں تبدیلی محفوظ کرنا چاہتے ہیں؟",
                                    fontSize = 11.sp,
                                    color = TextPrimaryDark
                                )
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        pendingEditCustomerConfirm = null
                                        onConfirm(candCust)
                                        onConfirmWithRate?.invoke(candCust, candRate)
                                    },
                                    colors = waterPrimaryButtonColors(),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("confirm_edit_customer_dialog_btn")
                                ) {
                                    Text("Yes, Save Changes", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingEditCustomerConfirm = null }) {
                                    Text("Cancel", color = TextSecondaryDark)
                                }
                            }
                        )
                    }

                    Button(
                        onClick = {
                            val cleanName = name.trim()
                            val cleanPhone = phone.trim()
                            if (cleanName.isEmpty()) {
                                errorMessage = "Please enter customer name"
                                return@Button
                            }
                            if (cleanPhone.isEmpty()) {
                                errorMessage = "Please enter mobile number"
                                return@Button
                            }

                            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                            val depositAmount = securityDeposit.toDoubleOrNull() ?: 0.0
                            val rate = initialAgreedRate
                            val updatedOrNew = Customer(
                                id = customer?.id ?: "",
                                customerCode = customer?.customerCode ?: "",
                                name = cleanName,
                                phone = cleanPhone,
                                whatsapp = if (whatsapp.isNotEmpty()) whatsapp.trim() else cleanPhone,
                                address = address.trim(),
                                area = area.trim(),
                                distanceKm = (distanceKm.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                                type = selectedType,
                                paymentCycle = selectedCycle,
                                registrationDate = customer?.registrationDate?.takeIf { it.isNotEmpty() } ?: todayStr,
                                openingBalance = openingBalance.toDoubleOrNull() ?: 0.0,
                                currentBalance = openingBalance.toDoubleOrNull() ?: (customer?.currentBalance ?: 0.0),
                                emptyBottlesOwed = initialBottleBalance.toIntOrNull() ?: (customer?.emptyBottlesOwed ?: 0),
                                creditLimit = customer?.creditLimit ?: 5000.0,
                                securityDeposit = depositAmount,
                                bottleDeposit = depositAmount,
                                notes = notes.trim(),
                                active = customer?.active ?: true,
                                createdBy = customer?.createdBy ?: "",
                                createdByUid = customer?.createdByUid ?: "",
                                createdAt = customer?.createdAt ?: 0L
                            )
                            if (isEditMode) {
                                pendingEditCustomerConfirm = updatedOrNew to rate
                            } else {
                                onConfirm(updatedOrNew)
                                onConfirmWithRate?.invoke(updatedOrNew, rate)
                            }
                        },
                        colors = waterPrimaryButtonColors(),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(32.dp)
                            .testTag("save_customer_submit_btn")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isEditMode) "Save Changes" else "Add Customer",
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
