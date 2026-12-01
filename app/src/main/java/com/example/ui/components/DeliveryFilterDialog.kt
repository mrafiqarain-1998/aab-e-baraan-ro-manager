package com.example.ui.components

import androidx.compose.runtime.*
import com.example.model.Customer
import com.example.model.Delivery
import com.example.ui.theme.*
import com.example.util.DeliveryFilterLogic
import com.example.util.DeliveryPaymentFilter

@Composable
fun DeliveryFilterDialog(
    periodDeliveries: List<Delivery>,
    customers: List<Customer>,
    initialCustomerKeys: Set<String>,
    initialPaymentFilters: Set<DeliveryPaymentFilter>,
    onApply: (
        customerKeys: Set<String>,
        customerLabels: Map<String, String>,
        paymentFilters: Set<DeliveryPaymentFilter>
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var tempPaymentFilters by remember { mutableStateOf(initialPaymentFilters) }
    var tempCustomerKeys by remember { mutableStateOf(initialCustomerKeys) }

    val paymentItems = remember {
        listOf(
            MultiSelectDropdownItem(DeliveryPaymentFilter.PAID, "Paid", SuccessGreen),
            MultiSelectDropdownItem(DeliveryPaymentFilter.UNPAID, "Unpaid", ErrorRed),
            MultiSelectDropdownItem(DeliveryPaymentFilter.PARTIAL_DUE, "Partially Paid", WarningOrange)
        )
    }

    val customerItems = remember(customers, periodDeliveries) {
        val byKey = linkedMapOf<String, String>()
        customers.forEach { c ->
            val key = DeliveryFilterLogic.customerKey(c.id, c.name)
            if (key.isNotBlank() && c.name.isNotBlank()) {
                byKey[key] = c.name.trim()
            }
        }
        periodDeliveries.forEach { del ->
            val key = DeliveryFilterLogic.customerKey(del.customerId, del.customerName)
            if (key.isNotBlank() && key !in byKey && del.customerName.isNotBlank()) {
                byKey[key] = del.customerName.trim()
            }
        }
        byKey.entries
            .sortedBy { it.value.lowercase() }
            .map { (k, name) ->
                MultiSelectDropdownItem(
                    value = k,
                    label = name,
                    badgeColor = WaterNavyPrimary
                )
            }
    }

    val labelMap = remember(customerItems) {
        customerItems.associate { it.value to it.label }
    }

    CompactFilterDialogContainer(
        title = "Filter Deliveries",
        hasActiveFilters = tempPaymentFilters.isNotEmpty() || tempCustomerKeys.isNotEmpty(),
        onClearAll = {
            tempPaymentFilters = emptySet()
            tempCustomerKeys = emptySet()
        },
        onApply = {
            val selectedLabels = tempCustomerKeys.associateWith { key -> labelMap[key] ?: "Customer" }
            onApply(tempCustomerKeys, selectedLabels, tempPaymentFilters)
        },
        onDismiss = onDismiss,
        testTag = "delivery_filter_dialog"
    ) {
        MultiSelectDropdownField(
            label = "Payment Status",
            placeholder = "Select status",
            items = paymentItems,
            selectedValues = tempPaymentFilters,
            onToggleValue = { st ->
                tempPaymentFilters = if (st in tempPaymentFilters) tempPaymentFilters - st else tempPaymentFilters + st
            },
            searchable = false,
            fieldTestTag = "delivery_filter_status_dropdown"
        )

        MultiSelectDropdownField(
            label = "Customer",
            placeholder = "Select customers",
            items = customerItems,
            selectedValues = tempCustomerKeys,
            onToggleValue = { key ->
                tempCustomerKeys = if (key in tempCustomerKeys) tempCustomerKeys - key else tempCustomerKeys + key
            },
            searchable = true,
            fieldTestTag = "delivery_filter_customer_dropdown"
        )
    }
}
