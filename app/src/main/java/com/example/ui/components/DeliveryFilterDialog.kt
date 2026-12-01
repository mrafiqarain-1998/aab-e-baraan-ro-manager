package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Customer
import com.example.model.Delivery
import com.example.ui.theme.*
import com.example.util.DeliveryFilterLogic
import com.example.util.DeliveryPaymentFilter

private data class CustomerFilterOption(
    val id: String,
    val name: String,
    val area: String,
    val periodOrderCount: Int,
    val periodDueAmount: Double
)

@Composable
fun DeliveryFilterDialog(
    periodDeliveries: List<Delivery>,
    customers: List<Customer>,
    initialCustomerId: String?,
    initialCustomerName: String?,
    initialPaymentFilters: Set<DeliveryPaymentFilter>,
    onApply: (customerId: String?, customerName: String?, paymentFilters: Set<DeliveryPaymentFilter>) -> Unit,
    onDismiss: () -> Unit
) {
    var tempCustomerId by remember { mutableStateOf(initialCustomerId) }
    var tempCustomerName by remember { mutableStateOf(initialCustomerName) }
    var tempPaymentFilters by remember { mutableStateOf(initialPaymentFilters) }
    var customerSearch by remember { mutableStateOf("") }

    // Counts inside the selected date period (respecting currently selected customer if chosen)
    val baseForStatusCounts = remember(periodDeliveries, tempCustomerId, tempCustomerName) {
        DeliveryFilterLogic.filterDeliveries(
            periodDeliveries = periodDeliveries,
            selectedCustomerId = tempCustomerId,
            selectedCustomerName = tempCustomerName
        )
    }
    val paidCount = remember(baseForStatusCounts) {
        baseForStatusCounts.count { DeliveryFilterLogic.classifyPaymentStatus(it) == DeliveryPaymentFilter.PAID }
    }
    val unpaidCount = remember(baseForStatusCounts) {
        baseForStatusCounts.count { DeliveryFilterLogic.classifyPaymentStatus(it) == DeliveryPaymentFilter.UNPAID }
    }
    val partialDueCount = remember(baseForStatusCounts) {
        baseForStatusCounts.count { DeliveryFilterLogic.classifyPaymentStatus(it) == DeliveryPaymentFilter.PARTIAL_DUE }
    }
    val allCreditDeliveries = remember(baseForStatusCounts) {
        baseForStatusCounts.filter {
            val st = DeliveryFilterLogic.classifyPaymentStatus(it)
            st == DeliveryPaymentFilter.UNPAID || st == DeliveryPaymentFilter.PARTIAL_DUE
        }
    }
    val allCreditDueTotal = remember(allCreditDeliveries) {
        allCreditDeliveries.sumOf { DeliveryFilterLogic.remainingDue(it) }
    }

    // Build unified customer list (all registered customers + any delivery-only customer names)
    val customerOptions = remember(customers, periodDeliveries) {
        val byKey = linkedMapOf<String, CustomerFilterOption>()
        customers.forEach { c ->
            val key = c.id.ifBlank { c.name.trim().lowercase() }
            val matching = periodDeliveries.filter { DeliveryFilterLogic.matchesCustomer(it, c.id, c.name) }
            byKey[key] = CustomerFilterOption(
                id = c.id,
                name = c.name,
                area = c.area,
                periodOrderCount = matching.size,
                periodDueAmount = matching.sumOf { DeliveryFilterLogic.remainingDue(it) }
            )
        }
        periodDeliveries.forEach { del ->
            val key = del.customerId.ifBlank { del.customerName.trim().lowercase() }
            if (key.isNotBlank() && key !in byKey) {
                val matching = periodDeliveries.filter {
                    DeliveryFilterLogic.matchesCustomer(it, del.customerId, del.customerName)
                }
                byKey[key] = CustomerFilterOption(
                    id = del.customerId,
                    name = del.customerName.ifBlank { "Customer" },
                    area = del.customerArea,
                    periodOrderCount = matching.size,
                    periodDueAmount = matching.sumOf { DeliveryFilterLogic.remainingDue(it) }
                )
            }
        }
        byKey.values.sortedWith(
            compareByDescending<CustomerFilterOption> { it.periodOrderCount }
                .thenBy { it.name.lowercase() }
        )
    }

    val visibleCustomers = remember(customerOptions, customerSearch) {
        val q = customerSearch.trim().lowercase()
        if (q.isEmpty()) customerOptions
        else customerOptions.filter {
            it.name.lowercase().contains(q) || it.area.lowercase().contains(q)
        }
    }

    val isUnpaidAndDueSelected = tempPaymentFilters == DeliveryFilterLogic.UNPAID_AND_DUE_SET

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        titleContentColor = WaterNavyDark,
        textContentColor = TextPrimaryDark,
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .testTag("delivery_filter_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterList,
                        contentDescription = null,
                        tint = WaterNavyPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Filter Deliveries",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = WaterNavyDark
                    )
                }
                TextButton(
                    onClick = {
                        tempCustomerId = null
                        tempCustomerName = null
                        tempPaymentFilters = emptySet()
                        customerSearch = ""
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("delivery_filter_clear_all_btn")
                ) {
                    Text(
                        text = "Clear All",
                        fontSize = 10.sp,
                        color = ErrorRed,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. PAYMENT STATUS MULTI-FILTER
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Payment Status (ادائیگی حالت):",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyPrimary
                        )
                        Text(
                            text = "Multi-select",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextMuted
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val isAll = tempPaymentFilters.isEmpty()
                        StatusFilterChip(
                            label = "All",
                            count = baseForStatusCounts.size,
                            selected = isAll,
                            activeColor = WaterNavyPrimary,
                            onClick = { tempPaymentFilters = emptySet() },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("filter_status_all")
                        )
                        StatusFilterChip(
                            label = "Paid",
                            count = paidCount,
                            selected = DeliveryPaymentFilter.PAID in tempPaymentFilters,
                            activeColor = SuccessGreen,
                            onClick = {
                                tempPaymentFilters = if (DeliveryPaymentFilter.PAID in tempPaymentFilters) {
                                    tempPaymentFilters - DeliveryPaymentFilter.PAID
                                } else {
                                    tempPaymentFilters + DeliveryPaymentFilter.PAID
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("filter_status_paid")
                        )
                        StatusFilterChip(
                            label = "Unpaid",
                            count = unpaidCount,
                            selected = DeliveryPaymentFilter.UNPAID in tempPaymentFilters,
                            activeColor = ErrorRed,
                            onClick = {
                                tempPaymentFilters = if (DeliveryPaymentFilter.UNPAID in tempPaymentFilters) {
                                    tempPaymentFilters - DeliveryPaymentFilter.UNPAID
                                } else {
                                    tempPaymentFilters + DeliveryPaymentFilter.UNPAID
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("filter_status_unpaid")
                        )
                        StatusFilterChip(
                            label = "Due",
                            count = partialDueCount,
                            selected = DeliveryPaymentFilter.PARTIAL_DUE in tempPaymentFilters,
                            activeColor = WarningOrange,
                            onClick = {
                                tempPaymentFilters = if (DeliveryPaymentFilter.PARTIAL_DUE in tempPaymentFilters) {
                                    tempPaymentFilters - DeliveryPaymentFilter.PARTIAL_DUE
                                } else {
                                    tempPaymentFilters + DeliveryPaymentFilter.PARTIAL_DUE
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("filter_status_due")
                        )
                    }

                    // One-tap combined "Unpaid + Due" toggle
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isUnpaidAndDueSelected) WarningOrange else WarningOrangeLight.copy(alpha = 0.7f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isUnpaidAndDueSelected) WarningOrange else WarningOrange.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clickable {
                                tempPaymentFilters = if (isUnpaidAndDueSelected) {
                                    emptySet()
                                } else {
                                    DeliveryFilterLogic.UNPAID_AND_DUE_SET
                                }
                            }
                            .testTag("filter_status_unpaid_and_due")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (isUnpaidAndDueSelected) Icons.Default.CheckCircle else Icons.Default.FilterList,
                                    contentDescription = null,
                                    tint = if (isUnpaidAndDueSelected) Color.White else WarningOrange,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Unpaid + Due (${allCreditDeliveries.size})",
                                    fontSize = 9.8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isUnpaidAndDueSelected) Color.White else Color(0xFF9A3412),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Text(
                                text = "Rs. ${allCreditDueTotal.toInt()}",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isUnpaidAndDueSelected) Color.White else ErrorRed,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                HorizontalDivider(color = DividerColor)

                // 2. CUSTOMER FILTER
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Customer (کسٹمر فلٹر):",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyPrimary
                        )
                        if (!tempCustomerName.isNullOrBlank()) {
                            Text(
                                text = tempCustomerName!!,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = WaterAqua,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    CompactFormTextField(
                        value = customerSearch,
                        onValueChange = { customerSearch = it },
                        placeholder = "Search customer name or area...",
                        height = 36.dp,
                        trailingIcon = if (customerSearch.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { customerSearch = "" },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Clear,
                                        contentDescription = "Clear customer search",
                                        tint = TextSecondaryDark,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("filter_customer_search_input")
                    )

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = WaterSkySurface.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 195.dp)
                    ) {
                        LazyColumn(
                            contentPadding = PaddingValues(4.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            item(key = "all_customers") {
                                val isAllCust = tempCustomerId.isNullOrBlank() && tempCustomerName.isNullOrBlank()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (isAllCust) WaterNavyPrimary else Color.White,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable {
                                            tempCustomerId = null
                                            tempCustomerName = null
                                        }
                                        .padding(horizontal = 8.dp, vertical = 7.dp)
                                        .testTag("filter_customer_all"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "All Customers (سب کسٹمرز)",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isAllCust) Color.White else WaterNavyDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${periodDeliveries.size} orders",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isAllCust) WaterMint else TextSecondaryDark
                                    )
                                }
                            }

                            items(visibleCustomers, key = { "${it.id}_${it.name}" }) { opt ->
                                val isSelected = (!tempCustomerId.isNullOrBlank() && opt.id == tempCustomerId) ||
                                    (tempCustomerId.isNullOrBlank() && !tempCustomerName.isNullOrBlank() &&
                                        opt.name.equals(tempCustomerName, ignoreCase = true))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (isSelected) WaterNavyPrimary else Color.White,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable {
                                            if (isSelected) {
                                                tempCustomerId = null
                                                tempCustomerName = null
                                            } else {
                                                tempCustomerId = opt.id.ifBlank { null }
                                                tempCustomerName = opt.name
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .background(
                                                    if (isSelected) Color.White.copy(alpha = 0.2f) else WaterSkyLight,
                                                    CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Default.Check else Icons.Default.Person,
                                                contentDescription = null,
                                                tint = if (isSelected) Color.White else WaterNavyPrimary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = opt.name,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) Color.White else WaterNavyDark,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (opt.area.isNotBlank()) {
                                                Text(
                                                    text = opt.area,
                                                    fontSize = 8.5.sp,
                                                    color = if (isSelected) WaterSkyLight else TextMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "${opt.periodOrderCount} ord",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) WaterMint else WaterNavyPrimary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        if (opt.periodDueAmount > 0.01) {
                                            Text(
                                                text = "Due ${opt.periodDueAmount.toInt()}",
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) WarningAmber else ErrorRed,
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
        },
        confirmButton = {
            Button(
                onClick = { onApply(tempCustomerId, tempCustomerName, tempPaymentFilters) },
                colors = waterPrimaryButtonColors(),
                modifier = Modifier.testTag("delivery_filter_apply_btn")
            ) {
                Text("Apply Filter", fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", fontSize = 10.5.sp, color = TextSecondaryDark)
            }
        }
    )
}

@Composable
private fun StatusFilterChip(
    label: String,
    count: Int,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = if (selected) activeColor else WaterSkyLight.copy(alpha = 0.65f),
        modifier = modifier
            .height(34.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else WaterNavyDark,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "($count)",
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) Color.White.copy(alpha = 0.9f) else TextSecondaryDark,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
