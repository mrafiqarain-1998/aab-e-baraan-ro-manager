package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.WaterPlantRepository
import com.example.model.Customer
import com.example.model.CustomerOrderItem
import com.example.model.CustomerOrderStatus
import com.example.model.Delivery
import com.example.model.DeliveryItem
import com.example.model.DeliveryStatus
import com.example.model.PaymentMethod
import com.example.util.CashClosingReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PromisedPaymentAndOrdersTest {

    @Test
    fun findDeliveriesDueForPaymentReminder_matchesDueAndOverdueUnpaidOnly() {
        val today = "2026-12-15"
        val dueToday = Delivery(
            id = "d_due_today",
            customerName = "Ali",
            totalAmount = 500.0,
            paymentCollected = 0.0,
            promisedPaymentDate = "2026-12-15",
            status = DeliveryStatus.DELIVERED
        )
        val overduePartial = Delivery(
            id = "d_overdue_partial",
            customerName = "Bilal",
            totalAmount = 600.0,
            paymentCollected = 200.0,
            promisedPaymentDate = "2026-12-12",
            status = DeliveryStatus.DELIVERED
        )
        val futureScheduled = Delivery(
            id = "d_future",
            customerName = "Kamran",
            totalAmount = 500.0,
            paymentCollected = 0.0,
            promisedPaymentDate = "2026-12-20",
            status = DeliveryStatus.DELIVERED
        )
        val alreadyPaid = Delivery(
            id = "d_paid",
            customerName = "Usman",
            totalAmount = 500.0,
            paymentCollected = 500.0,
            promisedPaymentDate = "2026-12-15",
            status = DeliveryStatus.DELIVERED
        )
        val cancelled = Delivery(
            id = "d_cancelled",
            customerName = "Zain",
            totalAmount = 500.0,
            paymentCollected = 0.0,
            promisedPaymentDate = "2026-12-15",
            status = DeliveryStatus.CANCELLED
        )

        val due = CashClosingReminderScheduler.findDeliveriesDueForPaymentReminder(
            deliveries = listOf(dueToday, overduePartial, futureScheduled, alreadyPaid, cancelled),
            todayIso = today
        )

        assertEquals(listOf("d_due_today", "d_overdue_partial"), due.map { it.id })
    }

    @Test
    fun creditDelivery_persistsPromisedPaymentDate_andReschedulesCleanly() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = WaterPlantRepository.getInstance(ctx)

        val custId = repo.addCustomer(
            Customer(
                name = "Tariq Traders",
                phone = "03001112233",
                area = "Gulberg"
            )
        )
        val item = DeliveryItem(
            bottleSizeId = "size_19l",
            bottleName = "19L Bottle",
            quantity = 3,
            unitPrice = 150.0,
            emptyCollected = 3,
            lineTotal = 450.0
        )

        // Partial payment (Rs. 150 paid, Rs. 300 credit) with scheduled payment date
        val delNum = repo.recordDelivery(
            customerId = custId,
            items = listOf(item),
            assignedStaffName = "Admin",
            notes = "Partial payment",
            immediatePaymentAmount = 150.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = "2026-12-10",
            promisedPaymentDate = "2026-12-15"
        )
        assertTrue(delNum.startsWith("DEL-"))

        val recorded = repo.deliveries.value.first { it.deliveryNumber == delNum }
        assertEquals("2026-12-15", recorded.promisedPaymentDate)
        val linkedInvoice = repo.invoices.value.first { it.deliveryId == recorded.id }
        assertEquals("2026-12-15", linkedInvoice.dueDate)

        // Reschedule payment date when customer asks for a new date
        val (ok, _) = repo.rescheduleDeliveryPaymentDate(recorded.id, "2026-12-22")
        assertTrue(ok)
        val updated = repo.deliveries.value.first { it.id == recorded.id }
        assertEquals("2026-12-22", updated.promisedPaymentDate)
        val updatedInvoice = repo.invoices.value.first { it.deliveryId == recorded.id }
        assertEquals("2026-12-22", updatedInvoice.dueDate)

        // Full payment delivery ignores promisedPaymentDate
        val paidDelNum = repo.recordDelivery(
            customerId = custId,
            items = listOf(item),
            assignedStaffName = "Admin",
            notes = "Full cash",
            immediatePaymentAmount = 450.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = "2026-12-10",
            promisedPaymentDate = "2026-12-18"
        )
        val paidDel = repo.deliveries.value.first { it.deliveryNumber == paidDelNum }
        assertEquals("", paidDel.promisedPaymentDate)
    }

    @Test
    fun adminCanAlwaysCancelCustomerOrder() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = WaterPlantRepository.getInstance(ctx)

        val custId = repo.addCustomer(
            Customer(
                name = "Hassan Mart",
                phone = "03009998877",
                area = "Model Town"
            )
        )
        val (added, _) = repo.addCustomerOrder(
            customerId = custId,
            deliveryDate = "2026-12-16",
            items = listOf(
                CustomerOrderItem(
                    bottleSizeId = "size_19l",
                    bottleName = "19L Bottle",
                    orderedQty = 5
                )
            ),
            deliveryInstruction = "Morning delivery"
        )
        assertTrue(added)

        val order = repo.customerOrders.value.first { it.customerId == custId }
        val (cancelledOk, _) = repo.cancelCustomerOrder(order.id)
        assertTrue(cancelledOk)

        val updated = repo.customerOrders.value.first { it.id == order.id }
        assertEquals(CustomerOrderStatus.CANCELLED, updated.status)
        assertFalse(updated.isOpen())
    }
}
