package com.example.util

import com.example.model.Delivery

enum class DeliveryPaymentFilter(val label: String, val urduLabel: String) {
    PAID("Paid", "وصول شدہ"),
    UNPAID("Unpaid", "ادھار / باقی"),
    PARTIAL_DUE("Due (Partial)", "جزوی بقایا")
}

data class DeliverySummaryMetrics(
    val orderCount: Int,
    val totalAmount: Double,
    val totalCollected: Double,
    val totalCreditDue: Double,
    val totalFullDelivered: Int,
    val totalEmptyCollected: Int,
    val creditOrderCount: Int
)

object DeliveryFilterLogic {

    val UNPAID_AND_DUE_SET: Set<DeliveryPaymentFilter> = setOf(
        DeliveryPaymentFilter.UNPAID,
        DeliveryPaymentFilter.PARTIAL_DUE
    )

    fun remainingDue(delivery: Delivery): Double {
        if (delivery.totalAmount <= 0.0) return 0.0
        return (delivery.totalAmount - delivery.paymentCollected).coerceAtLeast(0.0)
    }

    fun classifyPaymentStatus(delivery: Delivery): DeliveryPaymentFilter? {
        if (delivery.totalAmount <= 0.0) return null
        val due = remainingDue(delivery)
        return when {
            due <= 0.01 -> DeliveryPaymentFilter.PAID
            delivery.paymentCollected <= 0.01 -> DeliveryPaymentFilter.UNPAID
            else -> DeliveryPaymentFilter.PARTIAL_DUE
        }
    }

    fun matchesCustomer(
        delivery: Delivery,
        selectedCustomerId: String?,
        selectedCustomerName: String?
    ): Boolean {
        if (selectedCustomerId.isNullOrBlank() && selectedCustomerName.isNullOrBlank()) return true
        if (!selectedCustomerId.isNullOrBlank() && delivery.customerId == selectedCustomerId) return true
        if (!selectedCustomerName.isNullOrBlank() &&
            delivery.customerName.trim().equals(selectedCustomerName.trim(), ignoreCase = true)
        ) {
            return true
        }
        return false
    }

    fun filterDeliveries(
        periodDeliveries: List<Delivery>,
        selectedCustomerId: String? = null,
        selectedCustomerName: String? = null,
        selectedPaymentFilters: Set<DeliveryPaymentFilter> = emptySet(),
        searchQuery: String = ""
    ): List<Delivery> {
        val q = searchQuery.trim().lowercase()
        return periodDeliveries.filter { del ->
            if (!matchesCustomer(del, selectedCustomerId, selectedCustomerName)) {
                return@filter false
            }
            if (selectedPaymentFilters.isNotEmpty()) {
                val status = classifyPaymentStatus(del)
                if (status == null || status !in selectedPaymentFilters) {
                    return@filter false
                }
            }
            if (q.isNotEmpty()) {
                val matchesQuery = del.customerName.lowercase().contains(q) ||
                    del.deliveryNumber.lowercase().contains(q) ||
                    del.customerArea.lowercase().contains(q) ||
                    del.customerPhone.lowercase().contains(q)
                if (!matchesQuery) return@filter false
            }
            true
        }
    }

    fun computeSummary(deliveries: List<Delivery>): DeliverySummaryMetrics {
        var totalAmount = 0.0
        var totalCollected = 0.0
        var totalCreditDue = 0.0
        var totalFull = 0
        var totalEmpty = 0
        var creditCount = 0

        deliveries.forEach { del ->
            totalAmount += del.totalAmount
            totalCollected += del.paymentCollected.coerceIn(0.0, del.totalAmount.coerceAtLeast(0.0))
            val due = remainingDue(del)
            totalCreditDue += due
            totalFull += del.totalFullDelivered
            totalEmpty += del.totalEmptyCollected
            if (del.totalAmount > 0.0 && due > 0.01) {
                creditCount++
            }
        }

        return DeliverySummaryMetrics(
            orderCount = deliveries.size,
            totalAmount = totalAmount,
            totalCollected = totalCollected,
            totalCreditDue = totalCreditDue,
            totalFullDelivered = totalFull,
            totalEmptyCollected = totalEmpty,
            creditOrderCount = creditCount
        )
    }

    fun formatActivePaymentFilterLabel(selectedPaymentFilters: Set<DeliveryPaymentFilter>): String {
        if (selectedPaymentFilters.isEmpty()) return "All"
        if (selectedPaymentFilters == UNPAID_AND_DUE_SET) return "Unpaid + Due"
        return selectedPaymentFilters.joinToString(" + ") { it.label }
    }
}
