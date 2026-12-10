package com.example

import com.example.model.Delivery
import com.example.model.DeliveryStatus
import com.example.model.Expense
import com.example.model.Payment
import com.example.model.PaymentAllocation
import com.example.model.PaymentMethod
import com.example.ui.screens.computeDashboardPeriodMetrics
import com.example.ui.screens.isFullMonthRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardPeriodMetricsTest {

    @Test
    fun weeklyFilter_separatesPeriodOwnCollectionFromOldUdhaarRecovery() {
        val deliveries = listOf(
            // Old last-month delivery (outside weekly range)
            Delivery(
                id = "del_old",
                deliveryNumber = "DEL-001",
                customerId = "cust_1",
                date = "2026-11-15",
                status = DeliveryStatus.DELIVERED,
                totalAmount = 2000.0,
                paymentCollected = 0.0,
                paymentMethod = "Unpaid",
                invoiceId = "inv_old"
            ),
            // This week delivery 1: Rs. 1,000, Rs. 500 collected on spot
            Delivery(
                id = "del_w1",
                deliveryNumber = "DEL-010",
                customerId = "cust_2",
                date = "2026-12-06",
                status = DeliveryStatus.DELIVERED,
                totalAmount = 1000.0,
                paymentCollected = 500.0,
                paymentMethod = "Cash",
                invoiceId = "inv_w1"
            ),
            // This week delivery 2: Rs. 600 unpaid on Monday, Rs. 200 paid via Receive Payment on Wednesday
            Delivery(
                id = "del_w2",
                deliveryNumber = "DEL-011",
                customerId = "cust_3",
                date = "2026-12-07",
                status = DeliveryStatus.DELIVERED,
                totalAmount = 600.0,
                paymentCollected = 0.0,
                paymentMethod = "Unpaid",
                invoiceId = "inv_w2"
            )
        )

        val payments = listOf(
            // Spot payment for del_w1
            Payment(
                id = "pay_1",
                customerId = "cust_2",
                amount = 500.0,
                paymentMethod = PaymentMethod.CASH,
                allocations = listOf(PaymentAllocation("inv_w1", "INV-10", 500.0)),
                notes = "Collected on delivery DEL-010",
                date = "2026-12-06"
            ),
            // In-week follow-up payment for del_w2
            Payment(
                id = "pay_2",
                customerId = "cust_3",
                amount = 200.0,
                paymentMethod = PaymentMethod.JAZZCASH,
                allocations = listOf(PaymentAllocation("inv_w2", "INV-11", 200.0)),
                date = "2026-12-09"
            ),
            // Old last-month udhaar recovery collected during this week!
            Payment(
                id = "pay_old_rec",
                customerId = "cust_1",
                amount = 2000.0,
                paymentMethod = PaymentMethod.CASH,
                allocations = listOf(PaymentAllocation("inv_old", "INV-01", 2000.0)),
                date = "2026-12-08"
            )
        )

        val metrics = computeDashboardPeriodMetrics(
            deliveries = deliveries,
            payments = payments,
            expenses = emptyList(),
            startDate = "2026-12-04",
            endDate = "2026-12-10",
            isMonthlySpan = false
        )

        assertEquals(2, metrics.periodOrderCount)
        assertEquals(1600.0, metrics.periodSales, 0.01)
        // Only this week's own deliveries (500 + 200), NOT the 2000 old recovery
        assertEquals(700.0, metrics.periodOwnCollected, 0.01)
        // Reconciles cleanly: 1600 - 700 = 900
        assertEquals(900.0, metrics.periodOutstanding, 0.01)
        // All collected during the selected week: 500 + 200 + 2000 = 2700
        assertEquals(2700.0, metrics.allCollectedInPeriod, 0.01)
    }

    @Test
    fun expenses_separatesActualPeriodExpenseFromPreviousMonthPayments() {
        val expenses = listOf(
            // Daily fuel paid today (actual Dec expense)
            Expense(
                id = "exp_1",
                date = "2026-12-10",
                categoryName = "Fuel",
                amount = 1500.0
            ),
            // November staff salary paid today (Dec 10)
            Expense(
                id = "exp_2",
                date = "2026-12-10",
                categoryName = "Staff Salary",
                amount = 15000.0,
                salaryMonth = "2026-11"
            ),
            // November RO maintenance paid today (Dec 10)
            Expense(
                id = "exp_3",
                date = "2026-12-10",
                categoryName = "RO Plant Maintenance",
                amount = 4000.0,
                expenseTargetMonth = "2026-11"
            ),
            // Normal November expense paid in November
            Expense(
                id = "exp_4",
                date = "2026-11-20",
                categoryName = "Electricity",
                amount = 8000.0
            )
        )

        // 1. Today filter (Dec 10)
        val todayMetrics = computeDashboardPeriodMetrics(
            deliveries = emptyList(),
            payments = emptyList(),
            expenses = expenses,
            startDate = "2026-12-10",
            endDate = "2026-12-10",
            isMonthlySpan = false
        )
        assertEquals(1500.0, todayMetrics.periodActualExpenses, 0.01)
        assertEquals(20500.0, todayMetrics.periodTotalPaidExpenses, 0.01)

        // 2. Custom full-month filter for November (2026-11-01..2026-11-30)
        assertTrue(isFullMonthRange("2026-11-01", "2026-11-30"))
        assertFalse(isFullMonthRange("2026-12-04", "2026-12-10"))

        val novMetrics = computeDashboardPeriodMetrics(
            deliveries = emptyList(),
            payments = emptyList(),
            expenses = expenses,
            startDate = "2026-11-01",
            endDate = "2026-11-30",
            isMonthlySpan = true
        )
        // Actual November expenses = 8000 (Nov) + 15000 (Nov salary paid Dec 10) + 4000 (Nov RO maint paid Dec 10)
        assertEquals(27000.0, novMetrics.periodActualExpenses, 0.01)
        // Total paid during Nov dates = only 8000
        assertEquals(8000.0, novMetrics.periodTotalPaidExpenses, 0.01)
    }

    @Test
    fun cancelledDeliveries_areExcludedFromSalesCollectionAndOutstanding() {
        val deliveries = listOf(
            Delivery(
                id = "del_ok",
                date = "2026-12-10",
                status = DeliveryStatus.DELIVERED,
                totalAmount = 500.0,
                paymentCollected = 300.0,
                paymentMethod = "Cash"
            ),
            Delivery(
                id = "del_cancel",
                date = "2026-12-10",
                status = DeliveryStatus.CANCELLED,
                totalAmount = 1200.0,
                paymentCollected = 0.0,
                paymentMethod = "Unpaid"
            )
        )

        val metrics = computeDashboardPeriodMetrics(
            deliveries = deliveries,
            payments = emptyList(),
            expenses = emptyList(),
            startDate = "2026-12-10",
            endDate = "2026-12-10"
        )

        assertEquals(1, metrics.periodOrderCount)
        assertEquals(500.0, metrics.periodSales, 0.01)
        assertEquals(300.0, metrics.periodOwnCollected, 0.01)
        assertEquals(200.0, metrics.periodOutstanding, 0.01)
        assertEquals(300.0, metrics.allCollectedInPeriod, 0.01)
    }

    @Test
    fun historicalFilter_rollsBackPostEndDateSalesAndPaymentsForMarketOutstanding() {
        // Suppose on Nov 30, market total outstanding was Rs. 40,000.
        // In December (after Nov 30):
        // - Dec 2: Rs. 15,000 delivery, Rs. 5,000 spot payment
        // - Dec 5: Rs. 5,000 old udhaar recovery payment
        // So currentTotalReceivables today (Dec 10) = 40,000 + 15,000 - 5,000 - 5,000 = 45,000.
        val deliveries = listOf(
            Delivery(
                id = "del_dec2",
                deliveryNumber = "DEL-200",
                customerId = "cust_1",
                date = "2026-12-02",
                status = DeliveryStatus.DELIVERED,
                totalAmount = 15000.0,
                paymentCollected = 5000.0,
                paymentMethod = "Cash",
                invoiceId = "inv_dec2"
            )
        )
        val payments = listOf(
            Payment(
                id = "pay_dec2",
                customerId = "cust_1",
                amount = 5000.0,
                paymentMethod = PaymentMethod.CASH,
                allocations = listOf(PaymentAllocation("inv_dec2", "INV-200", 5000.0)),
                notes = "Collected on delivery DEL-200",
                date = "2026-12-02"
            ),
            Payment(
                id = "pay_dec5",
                customerId = "cust_2",
                amount = 5000.0,
                paymentMethod = PaymentMethod.BANK_TRANSFER,
                date = "2026-12-05"
            )
        )

        // Filtering Nov 1..Nov 30 should roll back Dec activity -> Rs. 40,000 as of Nov 30
        val novMetrics = computeDashboardPeriodMetrics(
            deliveries = deliveries,
            payments = payments,
            expenses = emptyList(),
            startDate = "2026-11-01",
            endDate = "2026-11-30",
            isMonthlySpan = true,
            currentTotalReceivables = 45000.0
        )
        assertEquals(40000.0, novMetrics.marketOutstandingAsOfEndDate, 0.01)

        // Filtering Dec 1..Dec 10 (today) should stay Rs. 45,000
        val decMetrics = computeDashboardPeriodMetrics(
            deliveries = deliveries,
            payments = payments,
            expenses = emptyList(),
            startDate = "2026-12-01",
            endDate = "2026-12-10",
            isMonthlySpan = true,
            currentTotalReceivables = 45000.0
        )
        assertEquals(45000.0, decMetrics.marketOutstandingAsOfEndDate, 0.01)
        assertEquals(10000.0, decMetrics.allCollectedInPeriod, 0.01)
    }
}
