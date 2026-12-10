package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.OfflineAiRulesEngine
import com.example.data.WaterPlantRepository
import com.example.model.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HybridAiEngineTest {

    private lateinit var repository: WaterPlantRepository

    @Before
    fun setUp() {
        WaterPlantRepository.resetInstanceForTesting()
        val context = ApplicationProvider.getApplicationContext<Context>()
        repository = WaterPlantRepository.getInstance(context)
        repository.switchUserRole(UserRole.ADMIN)
    }

    private fun baseInput(
        settings: AiSettings = AiSettings(enabled = true),
        customers: List<Customer> = emptyList(),
        deliveries: List<Delivery> = emptyList(),
        invoices: List<Invoice> = emptyList(),
        payments: List<Payment> = emptyList(),
        expenses: List<Expense> = emptyList(),
        cashClosings: List<CashClosing> = emptyList(),
        todayCashSummary: CashClosingSummary = CashClosingSummary(),
        bottleSizes: List<BottleSize> = emptyList(),
        inventory: List<BottleInventory> = emptyList(),
        bottlePurchases: List<BottlePurchaseRecord> = emptyList(),
        bottleRefills: List<BottleRefillRecord> = emptyList(),
        bottleIssueSales: List<BottleIssueSaleRecord> = emptyList(),
        factoryMaterials: List<FactoryMaterial> = emptyList(),
        materialTransactions: List<MaterialTransaction> = emptyList(),
        customerRates: List<CustomerRate> = emptyList(),
        monthlyRecurringExpenses: List<MonthlyRecurringExpense> = emptyList(),
        todayDateStr: String = "2026-11-30",
        currentHourOfDay: Int = 20,
        currentMinuteOfHour: Int = 30,
        rateResolver: (String, String, String) -> Double = { _, _, _ -> 0.0 }
    ) = OfflineAiRulesEngine.EvaluationInput(
        settings = settings,
        customers = customers,
        deliveries = deliveries,
        invoices = invoices,
        payments = payments,
        expenses = expenses,
        cashClosings = cashClosings,
        todayCashSummary = todayCashSummary,
        bottleSizes = bottleSizes,
        inventory = inventory,
        bottlePurchases = bottlePurchases,
        bottleRefills = bottleRefills,
        bottleIssueSales = bottleIssueSales,
        factoryMaterials = factoryMaterials,
        materialTransactions = materialTransactions,
        customerRates = customerRates,
        monthlyRecurringExpenses = monthlyRecurringExpenses,
        todayDateStr = todayDateStr,
        currentHourOfDay = currentHourOfDay,
        currentMinuteOfHour = currentMinuteOfHour,
        resolveCustomerRateForDate = rateResolver
    )

    @Test
    fun testAccountantDailyClosingReminderReconciliationAndLedgerMath() {
        val custMismatch = Customer(
            id = "c_ledger",
            name = "Khan Hotel",
            openingBalance = 500.0,
            currentBalance = 1800.0 // Expected: 500 + 1000 - 300 = 1200 (diff 600)
        )
        val del = Delivery(
            id = "d_ledger",
            deliveryNumber = "DEL-101",
            customerId = "c_ledger",
            customerName = "Khan Hotel",
            date = "2026-11-30",
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_19l",
                    bottleName = "19L",
                    quantity = 10,
                    emptyCollected = 10,
                    unitPrice = 100.0,
                    lineTotal = 1000.0
                )
            ),
            subtotal = 1000.0,
            totalAmount = 1000.0,
            paymentCollected = 300.0,
            status = DeliveryStatus.DELIVERED
        )
        val pay = Payment(
            id = "p_ledger",
            customerId = "c_ledger",
            customerName = "Khan Hotel",
            date = "2026-11-30",
            amount = 300.0,
            paymentMethod = PaymentMethod.CASH
        )
        val closingShortage = CashClosing(
            id = "cc_1",
            date = "2026-11-29",
            openingCash = 2000.0,
            customerCashCollected = 5000.0,
            cashExpenses = 1000.0,
            expectedClosingCash = 6000.0,
            actualClosingCash = 5500.0,
            difference = -500.0
        )

        val alerts = OfflineAiRulesEngine.evaluateAll(
            baseInput(
                settings = AiSettings(dailyClosingReminderHour = 19, dailyClosingReminderMinute = 0),
                customers = listOf(custMismatch),
                deliveries = listOf(del),
                payments = listOf(pay),
                cashClosings = listOf(closingShortage),
                todayDateStr = "2026-11-30",
                currentHourOfDay = 20,
                currentMinuteOfHour = 15
            )
        )

        // 1. Today's cash closing reminder fires after 19:00 because no closing exists for 2026-11-30
        val reminder = alerts.find { it.ruleKey == "daily_cash_closing_reminder" }
        assertNotNull("Expected daily cash closing reminder", reminder)
        assertEquals(AiRole.ACCOUNTANT, reminder!!.role)
        assertTrue(reminder.title(AiLanguage.ROMAN_URDU).contains("Aj ka Hisaab", ignoreCase = true))
        assertTrue(reminder.title(AiLanguage.ENGLISH).contains("Cash Closing", ignoreCase = true))

        // 2. Cash closing shortage reconciliation flag
        val recon = alerts.find { it.ruleKey == "cash_closing_mismatch" }
        assertNotNull("Expected cash closing reconciliation alert", recon)
        assertTrue(recon!!.isAuditHighlight)

        // 3. Customer ledger math mismatch
        val ledgerAlert = alerts.find { it.ruleKey == "customer_ledger_mismatch" && it.targetId == "c_ledger" }
        assertNotNull("Expected customer ledger math mismatch alert", ledgerAlert)
        assertTrue(ledgerAlert!!.isAuditHighlight)
    }

    @Test
    fun testAccountantCapexOpexAndDailyMonthlyPeriodFixThroughRepository() {
        val today = "2026-11-30"
        // Enter an RO Membrane purchase wrongly as OPEX
        repository.addExpense(
            categoryId = "cat_maint",
            categoryName = "Plant Maintenance",
            description = "New RO Membrane Replacement",
            amount = 18000.0,
            method = PaymentMethod.CASH,
            payee = "Aqua Tech",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = today,
            paymentSource = PaymentSource.PAY_FROM_SALE
        )
        // Enter Monthly Electricity Bill wrongly in Daily period
        repository.addExpense(
            categoryId = "cat_electricity",
            categoryName = "Electricity Bill",
            description = "Monthly WAPDA electricity bill",
            amount = 45000.0,
            method = PaymentMethod.CASH,
            payee = "IESCO",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = today,
            paymentSource = PaymentSource.PAY_FROM_SALE
        )

        val alerts = repository.evaluateOfflineAiAlerts(todayDateStr = today, currentHourOfDay = 12)
        val capexAlert = alerts.find { it.ruleKey == "capex_entered_as_opex" }
        assertNotNull("Expected CAPEX-in-OPEX alert for RO Membrane", capexAlert)
        assertEquals(AiFixActionType.RECLASSIFY_EXPENSE_TO_CAPEX, capexAlert!!.fixActionType)

        val monthlyAlert = alerts.find { it.ruleKey == "monthly_posted_in_daily" }
        assertNotNull("Expected Monthly-in-Daily alert for WAPDA electricity bill", monthlyAlert)
        assertEquals(AiFixActionType.RECLASSIFY_EXPENSE_TO_MONTHLY, monthlyAlert!!.fixActionType)

        // Apply 1-click fixes
        val (fixedCapex, _) = repository.applyAiAlertFix(capexAlert)
        assertTrue(fixedCapex)
        assertEquals(
            ExpenseType.CAPEX,
            repository.expenses.value.first { it.id == capexAlert.targetId }.expenseType
        )

        val (fixedPeriod, _) = repository.applyAiAlertFix(monthlyAlert)
        assertTrue(fixedPeriod)
        assertEquals(
            "MONTHLY",
            repository.expenses.value.first { it.id == monthlyAlert.targetId }.expensePeriod
        )

        // Re-evaluate: both alerts should now be resolved
        val afterAlerts = repository.evaluateOfflineAiAlerts(todayDateStr = today, currentHourOfDay = 12)
        assertNull(afterAlerts.find { it.ruleKey == "capex_entered_as_opex" && it.targetId == capexAlert.targetId })
        assertNull(afterAlerts.find { it.ruleKey == "monthly_posted_in_daily" && it.targetId == monthlyAlert.targetId })
    }

    @Test
    fun testAuditorInventoryProductionLeaksRateBugAndClosedInvoiceSafety() {
        // 1. Inventory & production leak:
        //    - Single-use 1.5L: 5,000 purchased, 6,000 issued -> MUST flag issued_exceeds_purchased
        //    - Single-use 500ml: 5,000 purchased, 0 issued, 6,000 produced -> MUST flag production_without_issue & production_exceeds_stock
        //    - Reusable 19L (MULTIPLE_TIME): 50 purchased, 200 issued -> MUST NOT trigger false leak alert
        val size19 = BottleSize(id = "size_19l", name = "19L Bottle", capacityLitres = 19.0, usageType = BottleUsageType.MULTIPLE_TIME, isReturnableBottle = true)
        val size15 = BottleSize(id = "size_1_5l", name = "1.5L PET", capacityLitres = 1.5, usageType = BottleUsageType.ONE_TIME, isReturnableBottle = false)
        val size500 = BottleSize(id = "size_500ml", name = "500ml PET", capacityLitres = 0.5, usageType = BottleUsageType.ONE_TIME, isReturnableBottle = false)
        val inv19 = BottleInventory(bottleSizeId = "size_19l", sizeName = "19L Bottle", atPlantFull = 50, atPlantEmpty = 20)
        val inv15 = BottleInventory(bottleSizeId = "size_1_5l", sizeName = "1.5L PET", atPlantFull = 50, atPlantEmpty = 20)
        val inv500 = BottleInventory(bottleSizeId = "size_500ml", sizeName = "500ml PET", atPlantFull = 100, atPlantEmpty = 20)

        val purchases = listOf(
            BottlePurchaseRecord(id = "bp0", bottleSizeId = "size_19l", sizeName = "19L Bottle", quantity = 50, date = "2026-11-20"),
            BottlePurchaseRecord(id = "bp1", bottleSizeId = "size_1_5l", sizeName = "1.5L PET", quantity = 5000, date = "2026-11-20"),
            BottlePurchaseRecord(id = "bp2", bottleSizeId = "size_500ml", sizeName = "500ml PET", quantity = 5000, date = "2026-11-20")
        )
        val issues = listOf(
            BottleIssueSaleRecord(id = "bi0", bottleSizeId = "size_19l", bottleSizeName = "19L Bottle", quantity = 200, date = "2026-11-25"),
            BottleIssueSaleRecord(id = "bi1", bottleSizeId = "size_1_5l", bottleSizeName = "1.5L PET", quantity = 6000, date = "2026-11-25")
        )
        val refills = listOf(
            BottleRefillRecord(id = "br1", bottleSizeId = "size_500ml", sizeName = "500ml PET", quantityFilled = 6000, date = "2026-11-26")
        )

        // 2. Stale rate bug on open delivery vs closed paid delivery + math mismatch
        val cust = Customer(id = "c_rate", name = "A-One Ramzan Hotel")
        val openWrongRateDel = Delivery(
            id = "d_open",
            deliveryNumber = "DEL-201",
            customerId = "c_rate",
            customerName = "A-One Ramzan Hotel",
            date = "2026-11-30",
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_500ml",
                    bottleName = "500ml Carton",
                    quantity = 2,
                    emptyCollected = 0,
                    unitPrice = 300.0,
                    lineTotal = 600.0
                )
            ),
            subtotal = 600.0,
            totalAmount = 600.0,
            paymentCollected = 0.0
        )
        val closedOldDel = Delivery(
            id = "d_closed",
            deliveryNumber = "DEL-150",
            customerId = "c_rate",
            customerName = "A-One Ramzan Hotel",
            date = "2026-11-10",
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_500ml",
                    bottleName = "500ml Carton",
                    quantity = 2,
                    emptyCollected = 0,
                    unitPrice = 300.0,
                    lineTotal = 600.0
                )
            ),
            subtotal = 600.0,
            totalAmount = 600.0,
            paymentCollected = 600.0 // Closed paid invoice
        )
        val mathBrokenDel = Delivery(
            id = "d_math",
            deliveryNumber = "DEL-202",
            customerId = "c_rate",
            customerName = "A-One Ramzan Hotel",
            date = "2026-11-30",
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_500ml",
                    bottleName = "500ml Carton",
                    quantity = 3,
                    emptyCollected = 0,
                    unitPrice = 320.0,
                    lineTotal = 960.0
                )
            ),
            subtotal = 960.0,
            totalAmount = 500.0, // Wrong total! Should be 960
            paymentCollected = 0.0
        )

        val alerts = OfflineAiRulesEngine.evaluateAll(
            baseInput(
                customers = listOf(cust),
                deliveries = listOf(openWrongRateDel, closedOldDel, mathBrokenDel),
                bottleSizes = listOf(size19, size15, size500),
                inventory = listOf(inv19, inv15, inv500),
                bottlePurchases = purchases,
                bottleIssueSales = issues,
                bottleRefills = refills,
                rateResolver = { cid, sid, date ->
                    if (cid == "c_rate" && sid == "size_500ml") {
                        if (date >= "2026-11-25") 320.0 else 300.0
                    } else 0.0
                }
            )
        )

        assertNull("Reusable 19L bottle must NOT be flagged as issued_exceeds_purchased", alerts.find { it.ruleKey == "issued_exceeds_purchased" && it.targetId == "size_19l" })
        assertNotNull("Expected issued > purchased leak on single-use 1.5L", alerts.find { it.ruleKey == "issued_exceeds_purchased" && it.targetId == "size_1_5l" })
        assertNotNull("Expected production without issue leak", alerts.find { it.ruleKey == "production_without_issue" && it.targetId == "size_500ml" })
        assertNotNull("Expected production > purchased leak", alerts.find { it.ruleKey == "production_exceeds_stock" && it.targetId == "size_500ml" })

        val rateBugAlert = alerts.find { it.ruleKey == "customer_rate_mismatch" && it.targetId == "d_open" }
        assertNotNull("Expected CRITICAL rate mismatch on open delivery", rateBugAlert)
        assertEquals(AiAlertSeverity.CRITICAL, rateBugAlert!!.severity)
        // Old closed paid delivery must NOT be flagged when its historical rate was 300
        assertNull(alerts.find { it.ruleKey == "customer_rate_mismatch" && it.targetId == "d_closed" })

        val mathBugAlert = alerts.find { it.ruleKey == "delivery_bill_math_mismatch" && it.targetId == "d_math" }
        assertNotNull("Expected delivery math mismatch bug", mathBugAlert)
        assertEquals(AiAlertSeverity.CRITICAL, mathBugAlert!!.severity)
    }

    @Test
    fun testManagerSmartUdhaarLearningLowStockAndInactiveCustomer() {
        val custRegular = Customer(id = "c_udhaar", name = "Bilal Mart", active = true, currentBalance = 4500.0)
        val custSilent = Customer(id = "c_silent", name = "Silent Office", active = true, currentBalance = 0.0)

        // Regular customer paid every 7 days: Nov 01, Nov 08, Nov 15 -> avg cycle = 7 days; today Nov 30 => 15 days since last payment (overdue!)
        val payments = listOf(
            Payment(id = "p1", customerId = "c_udhaar", customerName = "Bilal Mart", date = "2026-11-01", amount = 2000.0),
            Payment(id = "p2", customerId = "c_udhaar", customerName = "Bilal Mart", date = "2026-11-08", amount = 2000.0),
            Payment(id = "p3", customerId = "c_udhaar", customerName = "Bilal Mart", date = "2026-11-15", amount = 2000.0)
        )
        // Silent regular customer ordered 3 times previously (Oct 10, Oct 20, Nov 01 -> avg 11 days), now 29 days silent
        val deliveries = listOf(
            Delivery(id = "ds0", deliveryNumber = "DEL-0", customerId = "c_silent", customerName = "Silent Office", date = "2026-10-10", totalAmount = 500.0),
            Delivery(id = "ds1", deliveryNumber = "DEL-1", customerId = "c_silent", customerName = "Silent Office", date = "2026-10-20", totalAmount = 500.0),
            Delivery(id = "ds2", deliveryNumber = "DEL-2", customerId = "c_silent", customerName = "Silent Office", date = "2026-11-01", totalAmount = 500.0)
        )

        val lowBottle = BottleInventory(bottleSizeId = "size_19l", sizeName = "19L Bottle", atPlantFull = 5, atPlantEmpty = 2)
        val lowMaterial = FactoryMaterial(id = "mat_caps", name = "19L Caps", currentStock = 4.0, minStockLevel = 20.0, active = true)

        val alerts = OfflineAiRulesEngine.evaluateAll(
            baseInput(
                settings = AiSettings(lowStockThresholdBottles = 20, lowStockThresholdMaterial = 10, defaultUdhaarGraceDays = 7),
                customers = listOf(custRegular, custSilent),
                deliveries = deliveries,
                payments = payments,
                inventory = listOf(lowBottle),
                factoryMaterials = listOf(lowMaterial),
                todayDateStr = "2026-11-30"
            )
        )

        val udhaarAlert = alerts.find { it.ruleKey == "smart_udhaar_reminder" && it.targetId == "c_udhaar" }
        assertNotNull("Expected smart udhaar overdue reminder", udhaarAlert)
        assertTrue(udhaarAlert!!.metricsSummary.contains("7d"))

        assertNotNull("Expected inactive customer alert", alerts.find { it.ruleKey == "regular_customer_stopped_ordering" && it.targetId == "c_silent" })
        assertNotNull("Expected low bottle stock alert", alerts.find { it.ruleKey == "low_bottle_stock" && it.targetId == "size_19l" })
        assertNotNull("Expected low material stock alert", alerts.find { it.ruleKey == "low_material_stock" && it.targetId == "mat_caps" })

        // Test custom payment cycle override (e.g., set cycle to 30 days -> no longer overdue at 15 days!)
        val overrideAlerts = OfflineAiRulesEngine.evaluateAll(
            baseInput(
                settings = AiSettings(
                    defaultUdhaarGraceDays = 7,
                    customerCycleOverrides = listOf(
                        AiCustomerCycleOverride(customerId = "c_udhaar", customerName = "Bilal Mart", cycleDays = 30)
                    )
                ),
                customers = listOf(custRegular),
                payments = payments,
                todayDateStr = "2026-11-30"
            )
        )
        assertNull("Custom 30-day override should clear 15-day overdue reminder", overrideAlerts.find { it.ruleKey == "smart_udhaar_reminder" })
    }

    @Test
    fun testCeoSalesDropCustomKeywordLearningAndIgnoreException() {
        // 7-day rolling average: Rs. 10,000/day for Nov 23..29; today Nov 30 dropped to Rs. 3,000 (70% drop)
        val rollingDeliveries = (23..29).map { day ->
            Delivery(
                id = "d_day_$day",
                deliveryNumber = "DEL-$day",
                customerId = "c1",
                customerName = "Customer 1",
                date = "2026-11-$day",
                totalAmount = 10000.0
            )
        } + Delivery(
            id = "d_today",
            deliveryNumber = "DEL-30",
            customerId = "c1",
            customerName = "Customer 1",
            date = "2026-11-30",
            totalAmount = 3000.0
        )

        val ceoAlerts = OfflineAiRulesEngine.evaluateAll(
            baseInput(
                settings = AiSettings(salesDropThresholdPercent = 20),
                deliveries = rollingDeliveries,
                todayDateStr = "2026-11-30"
            )
        )
        val salesDrop = ceoAlerts.find { it.ruleKey == "sales_drop_vs_7day_avg" }
        assertNotNull("Expected CEO sales drop insight", salesDrop)
        assertEquals(AiRole.CEO, salesDrop!!.role)

        // Custom learning keyword rule: treat "filter candle" as CAPEX via repository
        repository.addAiKeywordRule(keyword = "filter candle", targetCategory = "CAPEX")
        repository.addExpense(
            categoryId = "cat_filters",
            categoryName = "Filter and Cartridge",
            description = "Filter Candle bulk pack",
            amount = 4500.0,
            method = PaymentMethod.CASH,
            payee = "Supplier",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = "2026-11-30",
            paymentSource = PaymentSource.PAY_FROM_SALE
        )

        val learnedAlerts = repository.evaluateOfflineAiAlerts(todayDateStr = "2026-11-30", currentHourOfDay = 12)
        val customCapexAlert = learnedAlerts.find { it.ruleKey == "capex_entered_as_opex" }
        assertNotNull("Custom keyword 'filter candle' -> CAPEX should flag OPEX expense", customCapexAlert)

        // Always Allow / Ignore Exception suppresses the alert
        repository.ignoreAiAlertException(customCapexAlert!!)
        val afterIgnore = repository.evaluateOfflineAiAlerts(todayDateStr = "2026-11-30", currentHourOfDay = 12)
        assertNull(
            "Ignored exception must suppress the alert",
            afterIgnore.find { it.ruleKey == customCapexAlert.ruleKey && it.targetId == customCapexAlert.targetId }
        )

        // Removing the ignored exception restores the alert
        val excId = repository.aiSettings.value.ignoredExceptions.first().id
        repository.removeAiIgnoredException(excId)
        val afterRestore = repository.evaluateOfflineAiAlerts(todayDateStr = "2026-11-30", currentHourOfDay = 12)
        assertNotNull(
            "Removing ignored exception should restore the alert",
            afterRestore.find { it.ruleKey == customCapexAlert.ruleKey && it.targetId == customCapexAlert.targetId }
        )
    }

    @Test
    fun testDailyCashClosingReminderRespectsExactConfiguredTime() {
        val today = "2026-11-30"
        val todayDel = Delivery(
            id = "d_time_1",
            deliveryNumber = "DEL-901",
            customerId = "c1",
            customerName = "Ali Mart",
            date = today,
            totalAmount = 2500.0,
            paymentCollected = 2500.0,
            status = DeliveryStatus.DELIVERED
        )
        val todayExp = Expense(
            id = "e_time_1",
            voucherNumber = "EXP-901",
            date = today,
            categoryId = "cat_fuel",
            categoryName = "Fuel / Vehicle Rent",
            description = "Delivery van fuel",
            amount = 800.0,
            expenseType = ExpenseType.OPEX
        )
        val settings9Pm = AiSettings(
            enabled = true,
            dailyClosingReminderHour = 21,
            dailyClosingReminderMinute = 0
        )

        // At 8:00 PM (20:00), reminder set for 9:00 PM MUST NOT fire even with active deliveries & expenses
        val alertsAt8Pm = OfflineAiRulesEngine.evaluateAll(
            baseInput(
                settings = settings9Pm,
                deliveries = listOf(todayDel),
                expenses = listOf(todayExp),
                todayDateStr = today,
                currentHourOfDay = 20,
                currentMinuteOfHour = 0
            )
        )
        assertNull(
            "Cash closing reminder must NOT fire at 8:00 PM when configured for 9:00 PM",
            alertsAt8Pm.find { it.ruleKey == "daily_cash_closing_reminder" }
        )

        // At 8:59 PM (20:59), still before 9:00 PM -> MUST NOT fire
        val alertsAt859Pm = OfflineAiRulesEngine.evaluateAll(
            baseInput(
                settings = settings9Pm,
                deliveries = listOf(todayDel),
                expenses = listOf(todayExp),
                todayDateStr = today,
                currentHourOfDay = 20,
                currentMinuteOfHour = 59
            )
        )
        assertNull(
            "Cash closing reminder must NOT fire at 8:59 PM when configured for 9:00 PM",
            alertsAt859Pm.find { it.ruleKey == "daily_cash_closing_reminder" }
        )

        // At 9:00 PM (21:00), closing not submitted -> MUST fire
        val alertsAt9Pm = OfflineAiRulesEngine.evaluateAll(
            baseInput(
                settings = settings9Pm,
                deliveries = listOf(todayDel),
                expenses = listOf(todayExp),
                todayDateStr = today,
                currentHourOfDay = 21,
                currentMinuteOfHour = 0
            )
        )
        val reminder9Pm = alertsAt9Pm.find { it.ruleKey == "daily_cash_closing_reminder" }
        assertNotNull("Cash closing reminder SHOULD fire at 9:00 PM", reminder9Pm)
        assertTrue(reminder9Pm!!.message(AiLanguage.ROMAN_URDU).contains("9:00 PM"))

        // Once today's closing IS submitted -> MUST NOT fire even at 9:30 PM
        val alertsAfterClosing = OfflineAiRulesEngine.evaluateAll(
            baseInput(
                settings = settings9Pm,
                deliveries = listOf(todayDel),
                expenses = listOf(todayExp),
                cashClosings = listOf(CashClosing(id = "cc_today", date = today, expectedClosingCash = 1700.0, actualClosingCash = 1700.0)),
                todayDateStr = today,
                currentHourOfDay = 21,
                currentMinuteOfHour = 30
            )
        )
        assertNull(
            "Cash closing reminder must NOT fire after today's closing is submitted",
            alertsAfterClosing.find { it.ruleKey == "daily_cash_closing_reminder" }
        )
    }

    @Test
    fun testNoFalsePositiveCapexMonthlyOrMorningSalesDropAlerts() {
        val today = "2026-11-30"
        val routineVehicleMaint = Expense(
            id = "e_vm_1",
            voucherNumber = "EXP-910",
            date = today,
            categoryId = "cat_vehicle_maint",
            categoryName = "Vehicle Maintenance",
            description = "Vehicle oil change and brake service",
            amount = 1500.0,
            expenseType = ExpenseType.OPEX,
            expenseTargetMonth = "2026-11"
        )
        val routineFuel = Expense(
            id = "e_fuel_1",
            voucherNumber = "EXP-911",
            date = today,
            categoryId = "cat_fuel",
            categoryName = "Fuel / Vehicle Rent",
            description = "Daily petrol for loader rickshaw",
            amount = 2000.0,
            expenseType = ExpenseType.OPEX
        )
        val rollingDeliveries = (23..29).map { day ->
            Delivery(
                id = "d_hist_$day",
                deliveryNumber = "DEL-H$day",
                customerId = "c1",
                customerName = "Customer 1",
                date = "2026-11-$day",
                totalAmount = 10000.0
            )
        } + Delivery(
            id = "d_morning_1",
            deliveryNumber = "DEL-M1",
            customerId = "c1",
            customerName = "Customer 1",
            date = today,
            totalAmount = 1500.0
        )

        val morningAlerts = OfflineAiRulesEngine.evaluateAll(
            baseInput(
                settings = AiSettings(enabled = true, salesDropThresholdPercent = 20),
                deliveries = rollingDeliveries,
                expenses = listOf(routineVehicleMaint, routineFuel),
                todayDateStr = today,
                currentHourOfDay = 9,
                currentMinuteOfHour = 30
            )
        )
        assertNull(
            "Routine vehicle maintenance must NOT be flagged as CAPEX",
            morningAlerts.find { it.ruleKey == "capex_entered_as_opex" && it.targetId == "e_vm_1" }
        )
        assertNull(
            "Routine daily fuel under Fuel / Vehicle Rent must NOT be flagged as Monthly",
            morningAlerts.find { it.ruleKey == "monthly_posted_in_daily" && it.targetId == "e_fuel_1" }
        )
        assertNull(
            "Sales drop alert must NOT fire prematurely at 9:30 AM for today",
            morningAlerts.find { it.ruleKey == "sales_drop_vs_7day_avg" }
        )
    }

    @Test
    fun testDailySummaryIntentAndLiveShareableSummary() {
        assertTrue(OfflineAiRulesEngine.isDailySummaryQuery("aaj ki summary do"))
        assertTrue(OfflineAiRulesEngine.isDailySummaryQuery("Aj ki report share karo"))
        assertTrue(OfflineAiRulesEngine.isDailySummaryQuery("Give me today's summary"))
        assertFalse(OfflineAiRulesEngine.isDailySummaryQuery("how many customers have udhaar?"))

        val today = "2026-11-30"
        val settings = AiSettings(enabled = true, language = AiLanguage.ROMAN_URDU)
        val deliveries = listOf(
            Delivery(
                id = "d_sum_1",
                deliveryNumber = "DEL-701",
                customerId = "c1",
                customerName = "Bilal Hotel",
                date = today,
                items = listOf(
                    DeliveryItem(
                        bottleSizeId = "size_19l",
                        bottleName = "19L Bottle",
                        quantity = 12,
                        emptyCollected = 10,
                        unitPrice = 120.0,
                        lineTotal = 1440.0
                    )
                ),
                subtotal = 1440.0,
                totalAmount = 1440.0,
                paymentCollected = 1000.0,
                status = DeliveryStatus.DELIVERED
            )
        )
        val expenses = listOf(
            Expense(
                id = "e_sum_1",
                voucherNumber = "EXP-701",
                date = today,
                categoryId = "cat_fuel",
                categoryName = "Fuel / Vehicle Rent",
                description = "Petrol",
                amount = 400.0,
                expenseType = ExpenseType.OPEX
            )
        )
        val cashSummary = CashClosingSummary(
            openingCash = 2000.0,
            customerCashCollected = 1000.0,
            cashExpenses = 400.0,
            expectedClosingCash = 2600.0,
            liveCashInHand = 2600.0
        )

        val summaryText = OfflineAiRulesEngine.buildDailySummaryText(
            dateStr = today,
            language = AiLanguage.ROMAN_URDU,
            settings = settings,
            deliveries = deliveries,
            payments = emptyList(),
            expenses = expenses,
            customers = emptyList(),
            cashClosings = emptyList(),
            todayCashSummary = cashSummary,
            pendingOrdersCount = 2,
            alerts = emptyList(),
            currentHourOfDay = 18,
            currentMinuteOfHour = 30
        )
        assertTrue("Summary should include today's date", summaryText.contains(today))
        assertTrue("Summary should include 12 bottles", summaryText.contains("12"))
        assertTrue("Summary should include revenue Rs. 1440", summaryText.contains("1440"))
        assertTrue("Summary should include expenses Rs. 400", summaryText.contains("400"))
        assertTrue("Summary should include live cash Rs. 2600", summaryText.contains("2600"))

        val reply = OfflineAiRulesEngine.answerOfflineAssistantQuery(
            question = "aaj ki summary do",
            dateStr = today,
            language = AiLanguage.ROMAN_URDU,
            settings = settings,
            deliveries = deliveries,
            payments = emptyList(),
            expenses = expenses,
            customers = emptyList(),
            inventory = emptyList(),
            factoryMaterials = emptyList(),
            cashClosings = emptyList(),
            todayCashSummary = cashSummary,
            pendingOrdersCount = 2,
            alerts = emptyList()
        )
        assertTrue(reply.contains("1440"))
        assertTrue(reply.contains("2600"))
    }

    @Test
    fun testMaintenanceExpenseTargetMonthAllocationInCosting() {
        // Pay November's RO Plant Maintenance & Vehicle Maintenance on December 5th
        val roVoucher = repository.addExpense(
            categoryId = "cat_maint",
            categoryName = "RO Plant Maintenance",
            description = "RO Plant Maintenance (Nov 2026)",
            amount = 6000.0,
            method = PaymentMethod.CASH,
            payee = "RO Tech",
            notes = "Filter cleaning for Nov",
            type = ExpenseType.OPEX,
            expenseDate = "2026-12-05",
            paymentSource = PaymentSource.PAY_FROM_SALE,
            expenseTargetMonth = "2026-11"
        )
        val vehVoucher = repository.addExpense(
            categoryId = "cat_vehicle_maint",
            categoryName = "Vehicle Maintenance",
            description = "Vehicle Maintenance (Nov 2026)",
            amount = 3500.0,
            method = PaymentMethod.CASH,
            payee = "Auto Workshop",
            notes = "Brake pad & tuning for Nov",
            type = ExpenseType.OPEX,
            expenseDate = "2026-12-05",
            paymentSource = PaymentSource.PAY_FROM_SALE,
            expenseTargetMonth = "2026-11"
        )
        assertTrue(roVoucher.isNotBlank())
        assertTrue(vehVoucher.isNotBlank())

        val savedRo = repository.expenses.value.first { it.voucherNumber == roVoucher }
        assertEquals("2026-11", savedRo.expenseTargetMonth)
        assertEquals("2026-11", savedRo.effectiveAccountingMonth)

        val novSummary = repository.getMonthlyOperationalCategorySummary("2026-11")
        val decSummary = repository.getMonthlyOperationalCategorySummary("2026-12")

        val novRo = novSummary.firstOrNull { it.categoryId == "cat_maint" }
        val novVeh = novSummary.firstOrNull { it.categoryId == "cat_vehicle_maint" }
        assertNotNull("Expected RO Plant Maintenance category in Nov costing", novRo)
        assertNotNull("Expected Vehicle Maintenance category in Nov costing", novVeh)
        assertEquals(6000.0, novRo!!.actualAmount, 0.01)
        assertEquals(3500.0, novVeh!!.actualAmount, 0.01)

        val decRo = decSummary.firstOrNull { it.categoryId == "cat_maint" }
        val decVeh = decSummary.firstOrNull { it.categoryId == "cat_vehicle_maint" }
        assertEquals(0.0, decRo?.actualAmount ?: 0.0, 0.01)
        assertEquals(0.0, decVeh?.actualAmount ?: 0.0, 0.01)
    }
}
