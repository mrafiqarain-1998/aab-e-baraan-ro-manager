package com.example

import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun testAutoUpdateScheduleAndFormatting() {
    val now = 1_750_000_000_000L
    val hourMs = 60L * 60L * 1000L
    val dayMs = 24L * hourMs

    assertFalse(com.example.data.AppUpdateChecker.shouldAutoCheck(com.example.model.AutoUpdateSchedule.OFF, 0L, now))
    assertTrue(com.example.data.AppUpdateChecker.shouldAutoCheck(com.example.model.AutoUpdateSchedule.DAILY, 0L, now))
    assertFalse(com.example.data.AppUpdateChecker.shouldAutoCheck(com.example.model.AutoUpdateSchedule.DAILY, now - 12L * hourMs, now))
    assertTrue(com.example.data.AppUpdateChecker.shouldAutoCheck(com.example.model.AutoUpdateSchedule.DAILY, now - dayMs, now))
    assertFalse(com.example.data.AppUpdateChecker.shouldAutoCheck(com.example.model.AutoUpdateSchedule.WEEKLY, now - 3L * dayMs, now))
    assertTrue(com.example.data.AppUpdateChecker.shouldAutoCheck(com.example.model.AutoUpdateSchedule.WEEKLY, now - 7L * dayMs, now))
    assertFalse(com.example.data.AppUpdateChecker.shouldAutoCheck(com.example.model.AutoUpdateSchedule.ON_APP_OPEN, now - 5L * 60L * 1000L, now))
    assertTrue(com.example.data.AppUpdateChecker.shouldAutoCheck(com.example.model.AutoUpdateSchedule.ON_APP_OPEN, now - 16L * 60L * 1000L, now))

    assertEquals("Not checked yet", com.example.data.AppUpdateChecker.formatLastCheckedLabel(0L, now))
    assertEquals("Just now", com.example.data.AppUpdateChecker.formatLastCheckedLabel(now - 10_000L, now))
    assertEquals("Yesterday", com.example.data.AppUpdateChecker.formatLastCheckedLabel(now - dayMs, now))
  }

  @Test
  fun testExcelExportDateFilterIncludesOnlyMatchingRange() {
    val octDelivery = com.example.model.Delivery(
      id = "del_oct",
      deliveryNumber = "DLV-OCT-01",
      customerName = "October Customer",
      date = "2026-10-15",
      totalFullDelivered = 5,
      totalAmount = 600.0
    )
    val novDelivery1 = com.example.model.Delivery(
      id = "del_nov_1",
      deliveryNumber = "DLV-NOV-01",
      customerName = "November Customer One",
      date = "2026-11-10",
      totalFullDelivered = 10,
      totalAmount = 1200.0
    )
    val novDelivery2 = com.example.model.Delivery(
      id = "del_nov_2",
      deliveryNumber = "DLV-NOV-02",
      customerName = "November Customer Two",
      date = "2026-11-25",
      totalFullDelivered = 8,
      totalAmount = 960.0
    )
    val octExpense = com.example.model.Expense(
      id = "exp_oct",
      voucherNumber = "VCH-OCT-99",
      date = "2026-10-20",
      description = "October Diesel Expense",
      amount = 5000.0
    )
    val novExpense = com.example.model.Expense(
      id = "exp_nov",
      voucherNumber = "VCH-NOV-01",
      date = "2026-11-18",
      description = "November Filter Expense",
      amount = 2500.0
    )
    val octPayment = com.example.model.Payment(
      id = "pay_oct",
      receiptNumber = "RCP-OCT-01",
      customerName = "October Customer",
      date = "2026-10-29",
      amount = 600.0
    )
    val novPayment = com.example.model.Payment(
      id = "pay_nov",
      receiptNumber = "RCP-NOV-01",
      customerName = "November Customer One",
      date = "2026-11-12",
      amount = 1200.0
    )

    val tempFile = java.io.File.createTempFile("aab_excel_filter_test_", ".xlsx")
    try {
      com.example.util.ExcelExportGenerator.generateCompleteWorkbook(
        outputFile = tempFile,
        exportedBy = "Super Admin",
        customers = emptyList(),
        customerRates = emptyList(),
        customerAllocations = emptyList(),
        deliveries = listOf(octDelivery, novDelivery1, novDelivery2),
        payments = listOf(octPayment, novPayment),
        invoices = emptyList(),
        expenses = listOf(octExpense, novExpense),
        bottleSizes = emptyList(),
        inventory = emptyList(),
        bottleRefills = emptyList(),
        bottlePurchases = emptyList(),
        bottleIssueSales = emptyList(),
        factoryMaterials = emptyList(),
        materialTransactions = emptyList(),
        roPlantItems = emptyList(),
        roTransactions = emptyList(),
        cashClosings = emptyList(),
        securityDeposits = emptyList(),
        userAccounts = emptyList(),
        fromDate = "2026-11-01",
        toDate = "2026-11-30"
      )

      assertTrue(tempFile.exists() && tempFile.length() > 0L)

      val allXmlContent = StringBuilder()
      java.util.zip.ZipFile(tempFile).use { zip ->
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
          val entry = entries.nextElement()
          if (entry.name.endsWith(".xml")) {
            allXmlContent.append(zip.getInputStream(entry).bufferedReader().readText())
          }
        }
      }

      val xml = allXmlContent.toString()
      assertTrue("Should include date filter period label", xml.contains("2026-11-01 to 2026-11-30"))
      assertTrue("Should include November delivery 1", xml.contains("DLV-NOV-01"))
      assertTrue("Should include November delivery 2", xml.contains("DLV-NOV-02"))
      assertTrue("Should include November expense", xml.contains("VCH-NOV-01"))
      assertTrue("Should include November payment", xml.contains("RCP-NOV-01"))

      assertFalse("Should exclude October delivery", xml.contains("DLV-OCT-01"))
      assertFalse("Should exclude October expense", xml.contains("VCH-OCT-99"))
      assertFalse("Should exclude October payment", xml.contains("RCP-OCT-01"))
    } finally {
      tempFile.delete()
    }
  }

  @Test
  fun testDeliveryFilterAndSummaryMetrics() {
    val dPaid = com.example.model.Delivery(
      id = "d1",
      customerId = "c_ali",
      customerName = "Ali Traders",
      date = "2026-11-10",
      totalFullDelivered = 10,
      totalEmptyCollected = 10,
      totalAmount = 1200.0,
      paymentCollected = 1200.0
    )
    val dUnpaid = com.example.model.Delivery(
      id = "d2",
      customerId = "c_ali",
      customerName = "Ali Traders",
      date = "2026-11-11",
      totalFullDelivered = 5,
      totalEmptyCollected = 4,
      totalAmount = 600.0,
      paymentCollected = 0.0
    )
    val dPartialDue = com.example.model.Delivery(
      id = "d3",
      customerId = "c_bilal",
      customerName = "Bilal Homes",
      date = "2026-11-12",
      totalFullDelivered = 8,
      totalEmptyCollected = 6,
      totalAmount = 1000.0,
      paymentCollected = 400.0
    )
    val all = listOf(dPaid, dUnpaid, dPartialDue)

    // All deliveries summary: 3 orders, Rs. 2800 total, Rs. 1200 credit/due (600 + 600)
    val allSummary = com.example.util.DeliveryFilterLogic.computeSummary(all)
    assertEquals(3, allSummary.orderCount)
    assertEquals(2800.0, allSummary.totalAmount, 0.01)
    assertEquals(1200.0, allSummary.totalCreditDue, 0.01)
    assertEquals(2, allSummary.creditOrderCount)

    // Paid only
    val paidOnly = com.example.util.DeliveryFilterLogic.filterDeliveries(
      periodDeliveries = all,
      selectedPaymentFilters = setOf(com.example.util.DeliveryPaymentFilter.PAID)
    )
    assertEquals(listOf("d1"), paidOnly.map { it.id })
    assertEquals(0.0, com.example.util.DeliveryFilterLogic.computeSummary(paidOnly).totalCreditDue, 0.01)

    // Unpaid only
    val unpaidOnly = com.example.util.DeliveryFilterLogic.filterDeliveries(
      periodDeliveries = all,
      selectedPaymentFilters = setOf(com.example.util.DeliveryPaymentFilter.UNPAID)
    )
    assertEquals(listOf("d2"), unpaidOnly.map { it.id })

    // Partial Due only
    val partialDueOnly = com.example.util.DeliveryFilterLogic.filterDeliveries(
      periodDeliveries = all,
      selectedPaymentFilters = setOf(com.example.util.DeliveryPaymentFilter.PARTIAL_DUE)
    )
    assertEquals(listOf("d3"), partialDueOnly.map { it.id })

    // Unpaid + Due combined
    val unpaidAndDue = com.example.util.DeliveryFilterLogic.filterDeliveries(
      periodDeliveries = all,
      selectedPaymentFilters = com.example.util.DeliveryFilterLogic.UNPAID_AND_DUE_SET
    )
    assertEquals(listOf("d2", "d3"), unpaidAndDue.map { it.id })
    val unpaidAndDueSummary = com.example.util.DeliveryFilterLogic.computeSummary(unpaidAndDue)
    assertEquals(2, unpaidAndDueSummary.orderCount)
    assertEquals(1600.0, unpaidAndDueSummary.totalAmount, 0.01)
    assertEquals(1200.0, unpaidAndDueSummary.totalCreditDue, 0.01)

    // Customer + Unpaid + Due combined (Ali Traders)
    val aliKey = com.example.util.DeliveryFilterLogic.customerKey("c_ali", "Ali Traders")
    val bilalKey = com.example.util.DeliveryFilterLogic.customerKey("c_bilal", "Bilal Homes")
    val aliCredit = com.example.util.DeliveryFilterLogic.filterDeliveries(
      periodDeliveries = all,
      selectedCustomerKeys = setOf(aliKey),
      selectedPaymentFilters = com.example.util.DeliveryFilterLogic.UNPAID_AND_DUE_SET
    )
    assertEquals(listOf("d2"), aliCredit.map { it.id })
    val aliSummary = com.example.util.DeliveryFilterLogic.computeSummary(aliCredit)
    assertEquals(1, aliSummary.orderCount)
    assertEquals(600.0, aliSummary.totalAmount, 0.01)
    assertEquals(600.0, aliSummary.totalCreditDue, 0.01)

    // Multiple customers selected simultaneously (Ali + Bilal)
    val multiCustomerPaidAndPartial = com.example.util.DeliveryFilterLogic.filterDeliveries(
      periodDeliveries = all,
      selectedCustomerKeys = setOf(aliKey, bilalKey),
      selectedPaymentFilters = setOf(
        com.example.util.DeliveryPaymentFilter.PAID,
        com.example.util.DeliveryPaymentFilter.PARTIAL_DUE
      )
    )
    assertEquals(listOf("d1", "d3"), multiCustomerPaidAndPartial.map { it.id })
    val multiSummary = com.example.util.DeliveryFilterLogic.computeSummary(multiCustomerPaidAndPartial)
    assertEquals(2, multiSummary.orderCount)
    assertEquals(2200.0, multiSummary.totalAmount, 0.01)
    assertEquals(600.0, multiSummary.totalCreditDue, 0.01)
  }
}

