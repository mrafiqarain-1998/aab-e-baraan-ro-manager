package com.example.ui.screens

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.*
import com.example.ui.components.CompactDropdownField
import com.example.ui.components.CompactFormTextField
import com.example.ui.theme.*
import com.example.viewmodel.WaterPlantViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class OrderLineDraft(
    val id: Int,
    val option: DeliverySelectableOption,
    val qtyText: String = "1"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerOrdersDialog(
    viewModel: WaterPlantViewModel,
    onDeliverOrder: (CustomerOrder) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val orders by viewModel.customerOrders.collectAsState()
    val customers by viewModel.customers.collectAsState()
    val bottleSizes by viewModel.bottleSizes.collectAsState()
    val inventory by viewModel.inventory.collectAsState()

    val currentUser by viewModel.currentUser.collectAsState()
    val isAdminUser = currentUser.role == UserRole.ADMIN || currentUser.isSuperAdmin
    val canAddOrder = isAdminUser || viewModel.hasPermission(AppModule.CUSTOMER_ORDERS, PermissionAction.ADD)
    val canEditOrder = isAdminUser || viewModel.hasPermission(AppModule.CUSTOMER_ORDERS, PermissionAction.EDIT)
    val canCancelOrder = isAdminUser || viewModel.hasPermission(AppModule.CUSTOMER_ORDERS, PermissionAction.DELETE)
    val canDeliverOrder = isAdminUser || viewModel.hasPermission(AppModule.DELIVERIES, PermissionAction.ADD)

    val selectableOptions = remember(bottleSizes, inventory) {
        buildDeliverySelectableOptions(bottleSizes, inventory)
    }
    val activeCustomers = remember(customers) { customers.filter { it.active } }
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }
    val todayStr = remember { dateFormat.format(Date()) }

    val openOrders = remember(orders) {
        orders.filter { it.isOpen() }
            .sortedWith(compareBy<CustomerOrder> { it.deliveryDate }.thenByDescending { it.createdAt })
    }
    val cancelledOrders = remember(orders) {
        orders.filter { it.status == CustomerOrderStatus.CANCELLED }
            .sortedByDescending { it.updatedAt }
    }

    var showForm by remember { mutableStateOf(openOrders.isEmpty() && canAddOrder) }
    var editingOrder by remember { mutableStateOf<CustomerOrder?>(null) }
    var orderNumberText by remember(orders, editingOrder) {
        mutableStateOf(editingOrder?.orderNumber ?: viewModel.nextCustomerOrderNumber())
    }
    var selectedCustomer by remember { mutableStateOf<Customer?>(null) }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var deliveryDate by remember { mutableStateOf(todayStr) }
    var deliveryInstruction by remember { mutableStateOf("") }
    var nextLineId by remember { mutableIntStateOf(1) }
    var lineDrafts by remember(selectableOptions) {
        mutableStateOf(
            selectableOptions.firstOrNull()?.let { listOf(OrderLineDraft(0, it, "1")) } ?: emptyList()
        )
    }
    var formError by remember { mutableStateOf<String?>(null) }

    var showCancelledTab by remember { mutableStateOf(false) }
    var orderToCancel by remember { mutableStateOf<CustomerOrder?>(null) }

    fun resetFormForNewOrder() {
        editingOrder = null
        orderNumberText = viewModel.nextCustomerOrderNumber()
        selectedCustomer = null
        deliveryDate = todayStr
        deliveryInstruction = ""
        nextLineId = 1
        lineDrafts = selectableOptions.firstOrNull()?.let { listOf(OrderLineDraft(0, it, "1")) } ?: emptyList()
        formError = null
        showForm = true
    }

    fun loadOrderForEdit(order: CustomerOrder) {
        editingOrder = order
        orderNumberText = order.orderNumber
        selectedCustomer = customers.firstOrNull { it.id == order.customerId }
        deliveryDate = order.deliveryDate.ifBlank { todayStr }
        deliveryInstruction = order.deliveryInstruction
        var seq = 0
        val mapped = order.items.mapNotNull { item ->
            val opt = selectableOptions.firstOrNull {
                (item.rateKey.isNotBlank() && it.rateKey == item.rateKey) ||
                    (it.bottleSizeId == item.bottleSizeId && it.variantId == item.variantId)
            } ?: selectableOptions.firstOrNull { it.bottleSizeId == item.bottleSizeId }
            opt?.let { OrderLineDraft(seq++, it, item.orderedQty.toString()) }
        }
        nextLineId = seq + 1
        lineDrafts = if (mapped.isNotEmpty()) mapped else (selectableOptions.firstOrNull()?.let { listOf(OrderLineDraft(0, it, "1")) } ?: emptyList())
        formError = null
        showForm = true
    }

    fun openDatePicker(initialDate: String, onPicked: (String) -> Unit) {
        val cal = Calendar.getInstance()
        try {
            dateFormat.parse(initialDate)?.let { cal.time = it }
        } catch (_: Exception) {}
        DatePickerDialog(
            context,
            { _, y, m, d ->
                val picked = Calendar.getInstance().apply { set(y, m, d) }
                onPicked(dateFormat.format(picked.time))
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true
        )
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = WaterSkySurface),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .imePadding()
                .testTag("customer_orders_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Compact Navy Header with + Add New Order button
                Surface(
                    color = WaterNavyPrimary,
                    modifier = Modifier.fillMaxWidth()
                ) {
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
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Assignment,
                                    contentDescription = null,
                                    tint = WaterMint,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Customer Orders",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = WaterMint.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = "${openOrders.size} Open",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = WaterMint,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "کسٹمر آرڈرز • شیڈول اور جزوی ڈیلیوری",
                                    fontSize = 9.sp,
                                    color = WaterSkyLight.copy(alpha = 0.85f),
                                    maxLines = 1
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (canAddOrder) {
                                Surface(
                                    onClick = {
                                        if (showForm && editingOrder == null) {
                                            showForm = false
                                        } else {
                                            resetFormForNewOrder()
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (showForm && editingOrder == null) Color.White.copy(alpha = 0.18f) else WaterAqua,
                                    modifier = Modifier.testTag("btn_add_new_order_toggle")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (showForm && editingOrder == null) Icons.Default.ExpandLess else Icons.Default.Add,
                                            contentDescription = "Add New Order",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (showForm && editingOrder == null) "Hide" else "Add New Order",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Close Orders",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 1. NEW-DELIVERY-STYLE ADD / EDIT ORDER FORM
                    item(key = "order_form_section") {
                        AnimatedVisibility(visible = showForm) {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(
                                    1.dp,
                                    if (editingOrder != null) WarningOrange.copy(alpha = 0.5f) else WaterNavyPrimary.copy(alpha = 0.25f)
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    // Navy Top Strip matching NewDeliveryScreen: Order # + Calendar Date Button
                                    Surface(
                                        color = if (editingOrder != null) Color(0xFFB45309) else WaterNavyPrimary,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = if (editingOrder != null) "Edit Order" else "Add New Order",
                                                        color = Color.White,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                    Surface(
                                                        shape = RoundedCornerShape(5.dp),
                                                        color = Color.White.copy(alpha = 0.18f),
                                                        modifier = Modifier.testTag("order_number_field")
                                                    ) {
                                                        Text(
                                                            text = orderNumberText,
                                                            color = WaterCyanBright,
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = if (deliveryDate == todayStr) "Delivery Date: $deliveryDate (Today)" else "Delivery Date: $deliveryDate",
                                                    color = WaterSkyLight.copy(alpha = 0.9f),
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                            }

                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                // Calendar Icon Date Selector (same style as NewDeliveryScreen)
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = Color.White.copy(alpha = 0.16f),
                                                    modifier = Modifier
                                                        .clickable {
                                                            openDatePicker(deliveryDate) { picked -> deliveryDate = picked }
                                                        }
                                                        .testTag("order_date_field")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.CalendarMonth,
                                                            contentDescription = "Select Delivery Date",
                                                            tint = WaterCyanBright,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Text(
                                                            text = deliveryDate,
                                                            color = Color.White,
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = {
                                                        editingOrder = null
                                                        showForm = false
                                                        formError = null
                                                    },
                                                    modifier = Modifier.size(26.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = "Close Order Form",
                                                        tint = Color.White.copy(alpha = 0.85f),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.padding(11.dp),
                                        verticalArrangement = Arrangement.spacedBy(9.dp)
                                    ) {
                                        // Section 1: Select Customer (matching NewDeliveryScreen)
                                        Text(
                                            text = "Select Customer",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = WaterNavyPrimary
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFFF8FAFC),
                                            border = BorderStroke(
                                                1.dp,
                                                if (selectedCustomer != null) WaterNavyPrimary else BorderLight
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 46.dp)
                                                .clickable { showCustomerPicker = true }
                                                .testTag("order_customer_dropdown")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 11.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(
                                                        Icons.Default.Person,
                                                        contentDescription = null,
                                                        tint = WaterNavyPrimary,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(7.dp))
                                                    Text(
                                                        text = selectedCustomer?.let { "${it.name} (${it.area})" }
                                                            ?: "Tap to select customer...",
                                                        fontSize = 11.sp,
                                                        fontWeight = if (selectedCustomer != null) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (selectedCustomer != null) TextPrimaryDark else TextMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Icon(
                                                    Icons.Default.ArrowDropDown,
                                                    contentDescription = "Select Customer",
                                                    tint = WaterNavyPrimary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }

                                        selectedCustomer?.let { cust ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = WaterSkyLight.copy(alpha = 0.6f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "${cust.phone} • ${cust.area}",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = WaterNavyPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Text(
                                                        text = if (cust.currentBalance > 0) "Due Rs. ${cust.currentBalance.toInt()}" else "Clear",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (cust.currentBalance > 0) ErrorRed else SuccessGreen
                                                    )
                                                }
                                            }
                                        }

                                        // Section 2: Quick Bottle Size Selector (identical to NewDeliveryScreen)
                                        Text(
                                            text = "Select Bottle Size (بوتل سائز منتخب کریں)",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = WaterNavyPrimary
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            selectableOptions.forEach { option ->
                                                val isAdded = lineDrafts.any { it.option.rateKey == option.rateKey }
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = if (isAdded) SuccessGreen else WaterNavyPrimary,
                                                    modifier = Modifier
                                                        .height(34.dp)
                                                        .clickable {
                                                            if (!isAdded) {
                                                                lineDrafts = lineDrafts + OrderLineDraft(nextLineId++, option, "1")
                                                                formError = null
                                                            }
                                                        }
                                                        .testTag("order_size_btn_${option.rateKey}")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = if (isAdded) Icons.Default.Check else Icons.Default.Add,
                                                            contentDescription = if (isAdded) "Added" else "Add Size",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Text(
                                                            text = option.shortName,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color.White,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (lineDrafts.isEmpty()) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = WaterSkySurface,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = "Tap any bottle size button above to add quantity.",
                                                    fontSize = 9.5.sp,
                                                    color = TextSecondaryDark,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                                                )
                                            }
                                        } else {
                                            lineDrafts.forEachIndexed { idx, draft ->
                                                val qtyInt = draft.qtyText.toIntOrNull() ?: 0
                                                Surface(
                                                    shape = RoundedCornerShape(9.dp),
                                                    color = WaterSkySurface,
                                                    border = BorderStroke(0.8.dp, BorderLight),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = draft.option.displayName,
                                                                fontSize = 10.5.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = WaterNavyPrimary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = "Order Quantity",
                                                                fontSize = 8.5.sp,
                                                                color = TextSecondaryDark
                                                            )
                                                        }

                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                        ) {
                                                            Surface(
                                                                onClick = {
                                                                    val next = (qtyInt - 1).coerceAtLeast(1)
                                                                    lineDrafts = lineDrafts.mapIndexed { i, d ->
                                                                        if (i == idx) d.copy(qtyText = next.toString()) else d
                                                                    }
                                                                },
                                                                shape = RoundedCornerShape(7.dp),
                                                                color = Color.White,
                                                                border = BorderStroke(1.dp, BorderLight),
                                                                modifier = Modifier.size(30.dp)
                                                            ) {
                                                                Box(contentAlignment = Alignment.Center) {
                                                                    Icon(Icons.Default.Remove, contentDescription = "Decrease", tint = WaterNavyPrimary, modifier = Modifier.size(15.dp))
                                                                }
                                                            }

                                                            CompactFormTextField(
                                                                value = draft.qtyText,
                                                                onValueChange = { txt ->
                                                                    val clean = normalizeQtyDigits(txt)
                                                                    lineDrafts = lineDrafts.mapIndexed { i, d ->
                                                                        if (i == idx) d.copy(qtyText = clean) else d
                                                                    }
                                                                    formError = null
                                                                },
                                                                label = "",
                                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                                height = 34.dp,
                                                                modifier = Modifier
                                                                    .width(54.dp)
                                                                    .testTag("order_line_qty_$idx")
                                                            )

                                                            Surface(
                                                                onClick = {
                                                                    val next = (qtyInt + 1).coerceAtMost(9999)
                                                                    lineDrafts = lineDrafts.mapIndexed { i, d ->
                                                                        if (i == idx) d.copy(qtyText = next.toString()) else d
                                                                    }
                                                                },
                                                                shape = RoundedCornerShape(7.dp),
                                                                color = WaterNavyPrimary,
                                                                modifier = Modifier.size(30.dp)
                                                            ) {
                                                                Box(contentAlignment = Alignment.Center) {
                                                                    Icon(Icons.Default.Add, contentDescription = "Increase", tint = Color.White, modifier = Modifier.size(15.dp))
                                                                }
                                                            }

                                                            IconButton(
                                                                onClick = {
                                                                    lineDrafts = lineDrafts.filterIndexed { i, _ -> i != idx }
                                                                },
                                                                modifier = Modifier.size(28.dp)
                                                            ) {
                                                                Icon(
                                                                    Icons.Default.DeleteOutline,
                                                                    contentDescription = "Remove Size",
                                                                    tint = ErrorRed,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        // Section 3: Delivery Instruction
                                        CompactFormTextField(
                                            value = deliveryInstruction,
                                            onValueChange = { deliveryInstruction = it },
                                            label = "Delivery Instruction (ہدایات)",
                                            placeholder = "e.g. Gate par rakh dena / 11 baje se pehle",
                                            height = 40.dp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("order_instruction_field")
                                        )

                                        if (formError != null) {
                                            Text(
                                                text = formError!!,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ErrorRed
                                            )
                                        }

                                        // Submit Button
                                        Button(
                                            onClick = {
                                                val cust = selectedCustomer
                                                val groupedItems = linkedMapOf<String, CustomerOrderItem>()
                                                lineDrafts.forEach { d ->
                                                    val q = d.qtyText.toIntOrNull() ?: 0
                                                    if (q > 0) {
                                                        val key = d.option.rateKey
                                                        val prev = groupedItems[key]
                                                        groupedItems[key] = if (prev != null) {
                                                            prev.copy(orderedQty = prev.orderedQty + q)
                                                        } else {
                                                            CustomerOrderItem(
                                                                bottleSizeId = d.option.bottleSizeId,
                                                                variantId = d.option.variantId,
                                                                packSize = d.option.packSize,
                                                                rateKey = d.option.rateKey,
                                                                bottleName = d.option.displayName,
                                                                orderedQty = q,
                                                                deliveredQty = 0
                                                            )
                                                        }
                                                    }
                                                }
                                                val validItems = groupedItems.values.toList()
                                                when {
                                                    cust == null -> formError = "Please select a customer."
                                                    validItems.isEmpty() -> formError = "Enter quantity > 0 for at least one bottle size."
                                                    else -> {
                                                        val editTarget = editingOrder
                                                        if (editTarget == null) {
                                                            viewModel.addCustomerOrder(
                                                                customerId = cust.id,
                                                                deliveryDate = deliveryDate,
                                                                items = validItems,
                                                                deliveryInstruction = deliveryInstruction,
                                                                explicitOrderNumber = orderNumberText
                                                            ) { ok, msg ->
                                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                                if (ok) {
                                                                    editingOrder = null
                                                                    showForm = false
                                                                    selectedCustomer = null
                                                                    deliveryInstruction = ""
                                                                    formError = null
                                                                }
                                                            }
                                                        } else {
                                                            viewModel.updateCustomerOrder(
                                                                orderId = editTarget.id,
                                                                customerId = cust.id,
                                                                deliveryDate = deliveryDate,
                                                                items = validItems,
                                                                deliveryInstruction = deliveryInstruction
                                                            ) { ok, msg ->
                                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                                if (ok) {
                                                                    editingOrder = null
                                                                    showForm = false
                                                                    formError = null
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            colors = waterPrimaryButtonColors(),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(42.dp)
                                                .testTag("btn_submit_customer_order")
                                        ) {
                                            Icon(
                                                imageVector = if (editingOrder != null) Icons.Default.Save else Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = WaterSkyButtonContent,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (editingOrder != null) "Update Order" else "Submit Order",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. ORDERS LIST FILTER STRIP (Open / Half Delivered vs Cancelled)
                    item(key = "orders_list_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    onClick = { showCancelledTab = false },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (!showCancelledTab) WaterNavyPrimary else Color.White,
                                    border = BorderStroke(0.8.dp, if (!showCancelledTab) WaterNavyPrimary else BorderLight)
                                ) {
                                    Text(
                                        text = "Active Orders (${openOrders.size})",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (!showCancelledTab) Color.White else WaterNavyPrimary,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                                if (cancelledOrders.isNotEmpty()) {
                                    Surface(
                                        onClick = { showCancelledTab = true },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (showCancelledTab) ErrorRed else Color.White,
                                        border = BorderStroke(0.8.dp, if (showCancelledTab) ErrorRed else BorderLight)
                                    ) {
                                        Text(
                                            text = "Cancelled (${cancelledOrders.size})",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (showCancelledTab) Color.White else ErrorRed,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Completed -> Deliveries",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextSecondaryDark
                            )
                        }
                    }

                    // 3. ORDERS LIST CARDS
                    val displayedOrders = if (showCancelledTab) cancelledOrders else openOrders
                    if (displayedOrders.isEmpty()) {
                        item(key = "orders_empty") {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AssignmentTurnedIn,
                                        contentDescription = null,
                                        tint = TextMuted,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = if (showCancelledTab) "No cancelled orders." else "No pending orders.",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimaryDark
                                    )
                                    if (!showCancelledTab) {
                                        Text(
                                            text = "نیا آرڈر درج کرنے کے لیے Add New Order دبائیں",
                                            fontSize = 9.5.sp,
                                            color = TextMuted
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        items(displayedOrders, key = { it.id }) { order ->
                            CustomerOrderCard(
                                order = order,
                                canDeliver = canDeliverOrder && order.isOpen(),
                                canEdit = canEditOrder && order.isOpen(),
                                canCancel = canCancelOrder && order.isOpen(),
                                onDeliver = { onDeliverOrder(order) },
                                onReschedule = {
                                    openDatePicker(order.deliveryDate) { newDate ->
                                        viewModel.rescheduleCustomerOrder(order.id, newDate) { _, msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onEdit = { loadOrderForEdit(order) },
                                onCancel = { orderToCancel = order }
                            )
                        }
                    }
                }
            }
        }
    }

    // Searchable Customer Picker Dialog
    if (showCustomerPicker) {
        OrderCustomerSearchPickerDialog(
            customers = activeCustomers,
            onSelect = { cust ->
                selectedCustomer = cust
                formError = null
                showCustomerPicker = false
            },
            onDismiss = { showCustomerPicker = false }
        )
    }

    // Cancel Order Confirmation Dialog
    orderToCancel?.let { ord ->
        AlertDialog(
            onDismissRequest = { orderToCancel = null },
            containerColor = Color.White,
            title = {
                Text(
                    "Cancel Order ${ord.orderNumber}?",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ErrorRed
                )
            },
            text = {
                Text(
                    "Cancel order for ${ord.customerName} (${ord.totalRemainingQty()} bottles remaining)?",
                    fontSize = 11.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.cancelCustomerOrder(ord.id) { _, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            orderToCancel = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White)
                ) {
                    Text("Cancel Order", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { orderToCancel = null }) {
                    Text("Back", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                }
            }
        )
    }
}

@Composable
private fun CustomerOrderCard(
    order: CustomerOrder,
    canDeliver: Boolean,
    canEdit: Boolean,
    canCancel: Boolean,
    onDeliver: () -> Unit,
    onReschedule: () -> Unit,
    onEdit: () -> Unit,
    onCancel: () -> Unit
) {
    val isPartial = order.status == CustomerOrderStatus.PARTIAL
    val isCancelled = order.status == CustomerOrderStatus.CANCELLED
    val statusBg = when {
        isCancelled -> ErrorRedLight
        isPartial -> WarningOrangeLight
        else -> WaterSkyLight
    }
    val statusFg = when {
        isCancelled -> ErrorRed
        isPartial -> WarningOrange
        else -> WaterBlueDeep
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(
            0.8.dp,
            when {
                isPartial -> WarningOrange.copy(alpha = 0.45f)
                isCancelled -> ErrorRed.copy(alpha = 0.25f)
                else -> BorderLight
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("order_card_${order.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top Row: Order # + Status Badge + Delivery Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = WaterNavyPrimary
                    ) {
                        Text(
                            text = order.orderNumber,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = statusBg
                    ) {
                        Text(
                            text = if (isPartial) {
                                "Half Delivered (${order.totalDeliveredQty()}/${order.totalOrderedQty()})"
                            } else {
                                order.status.label
                            },
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = statusFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        Icons.Default.CalendarToday,
                        contentDescription = null,
                        tint = TextSecondaryDark,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = order.deliveryDate,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyPrimary
                    )
                }
            }

            // Customer Info
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = order.customerName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = WaterNavyPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = listOfNotNull(
                        order.customerArea.takeIf { it.isNotBlank() },
                        order.customerPhone.takeIf { it.isNotBlank() }
                    ).joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            fontSize = 9.sp,
                            color = TextSecondaryDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (isPartial) WarningOrangeLight else SuccessGreenLight
                ) {
                    Text(
                        text = if (isPartial) "Left: ${order.totalRemainingQty()}" else "Qty: ${order.totalOrderedQty()}",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isPartial) WarningOrange else SuccessGreen,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            // Bottle Size Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                order.items.take(4).forEach { item ->
                    val left = item.remainingQty()
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFF1F5F9),
                        border = BorderStroke(0.5.dp, BorderLight)
                    ) {
                        Text(
                            text = if (item.deliveredQty > 0) {
                                "${item.bottleName}: ${item.deliveredQty}/${item.orderedQty} ($left left)"
                            } else {
                                "${item.bottleName}: ${item.orderedQty}"
                            },
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyPrimary,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                        )
                    }
                }
            }

            // Delivery Instruction
            if (order.deliveryInstruction.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFFFFFBEB),
                    border = BorderStroke(0.5.dp, WarningAmber.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = WarningOrange,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = order.deliveryInstruction,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimaryDark,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Action Buttons: strictly gated by Deliver, Edit, and Cancel permissions
            if (order.isOpen() && (canDeliver || canEdit || canCancel)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (canDeliver) {
                        OrderActionPillButton(
                            label = "Deliver",
                            icon = Icons.Default.LocalShipping,
                            bgColor = SuccessGreen,
                            fgColor = Color.White,
                            enabled = true,
                            onClick = onDeliver,
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("btn_order_deliver_${order.id}")
                        )
                    }
                    if (canEdit) {
                        OrderActionPillButton(
                            label = "Reschedule",
                            icon = Icons.Default.EventRepeat,
                            bgColor = WaterSkyLight,
                            fgColor = WaterBlueDeep,
                            enabled = true,
                            onClick = onReschedule,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("btn_order_reschedule_${order.id}")
                        )
                        OrderActionPillButton(
                            label = "Edit",
                            icon = Icons.Default.Edit,
                            bgColor = Color(0xFFF1F5F9),
                            fgColor = WaterNavyPrimary,
                            enabled = true,
                            onClick = onEdit,
                            modifier = Modifier
                                .weight(0.85f)
                                .testTag("btn_order_edit_${order.id}")
                        )
                    }
                    if (canCancel) {
                        OrderActionPillButton(
                            label = "Cancel",
                            icon = Icons.Default.Cancel,
                            bgColor = ErrorRedLight,
                            fgColor = ErrorRed,
                            enabled = true,
                            onClick = onCancel,
                            modifier = Modifier
                                .weight(0.95f)
                                .testTag("btn_order_cancel_${order.id}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderActionPillButton(
    label: String,
    icon: ImageVector,
    bgColor: Color,
    fgColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(7.dp),
        color = if (enabled) bgColor else Color(0xFFF1F5F9),
        modifier = modifier.height(30.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) fgColor else TextMuted,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(2.5.dp))
            Text(
                text = label,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (enabled) fgColor else TextMuted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OrderCustomerSearchPickerDialog(
    customers: List<Customer>,
    onSelect: (Customer) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(100)
        try {
            focusRequester.requestFocus()
            keyboardController?.show()
        } catch (_: Exception) {}
    }

    val filtered = remember(customers, query) {
        if (query.isBlank()) customers
        else customers.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.phone.contains(query) ||
                it.area.contains(query, ignoreCase = true)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 480.dp)
                .imePadding()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select Customer (گاہک منتخب کریں)",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = WaterNavyPrimary
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondaryDark, modifier = Modifier.size(18.dp))
                    }
                }

                CompactFormTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Search name, phone, area...",
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(16.dp)) },
                    height = 40.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No customers found", fontSize = 11.sp, color = TextMuted)
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        items(filtered, key = { it.id }) { cust ->
                            Surface(
                                onClick = { onSelect(cust) },
                                shape = RoundedCornerShape(9.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(0.6.dp, BorderLight),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cust.name,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = WaterNavyPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = listOfNotNull(
                                                cust.area.takeIf { it.isNotBlank() },
                                                cust.phone.takeIf { it.isNotBlank() }
                                            ).joinToString(" • "),
                                            fontSize = 9.5.sp,
                                            color = TextSecondaryDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = WaterBlueDeep,
                                        modifier = Modifier.size(16.dp)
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

/**
 * Compact picker dialog triggered from the "Order Delivery" button inside Add New Delivery.
 * Lets staff pick any pending or half-delivered order to auto-fill customer, bottles & note.
 */
@Composable
fun SelectOrderForDeliveryDialog(
    openOrders: List<CustomerOrder>,
    onSelectOrder: (CustomerOrder) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 500.dp)
                .testTag("select_order_for_delivery_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Surface(color = WaterNavyPrimary, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Select Customer Order",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "آرڈر منتخب کریں — بوتل مقدار خود بخود بھر جائے گی",
                                fontSize = 9.sp,
                                color = WaterSkyLight
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                if (openOrders.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.AssignmentTurnedIn,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "No open orders available.",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimaryDark
                        )
                        Text(
                            text = "Deliveries ٹیب کے Orders بٹن سے نیا آرڈر شامل کریں",
                            fontSize = 9.5.sp,
                            color = TextSecondaryDark,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(openOrders, key = { it.id }) { order ->
                            val isPartial = order.status == CustomerOrderStatus.PARTIAL
                            Surface(
                                onClick = { onSelectOrder(order) },
                                shape = RoundedCornerShape(11.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(
                                    1.dp,
                                    if (isPartial) WarningOrange.copy(alpha = 0.5f) else WaterAqua.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pick_order_item_${order.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Surface(shape = RoundedCornerShape(5.dp), color = WaterNavyPrimary) {
                                                Text(
                                                    text = order.orderNumber,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                )
                                            }
                                            if (isPartial) {
                                                Surface(shape = RoundedCornerShape(5.dp), color = WarningOrangeLight) {
                                                    Text(
                                                        text = "Half Delivered",
                                                        fontSize = 8.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = WarningOrange,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = order.deliveryDate,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextSecondaryDark
                                        )
                                    }

                                    Text(
                                        text = "${order.customerName} (${order.customerArea.ifBlank { "Customer" }})",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = WaterNavyPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    val summaryItems = order.items
                                        .filter { it.remainingQty() > 0 }
                                        .joinToString(" • ") { "${it.bottleName}: ${it.remainingQty()}" }
                                    Text(
                                        text = "To Deliver: $summaryItems",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = SuccessGreen,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    if (order.deliveryInstruction.isNotBlank()) {
                                        Text(
                                            text = "Note: ${order.deliveryInstruction}",
                                            fontSize = 9.sp,
                                            color = TextSecondaryDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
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
