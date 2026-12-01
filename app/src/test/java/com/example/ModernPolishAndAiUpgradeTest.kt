package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.OfflineAiRulesEngine
import com.example.data.WaterPlantRepository
import com.example.model.*
import com.example.util.SpellCheckHelper
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ModernPolishAndAiUpgradeTest {

    private lateinit var repository: WaterPlantRepository
    private lateinit var context: Context

    @Before
    fun setUp() {
        WaterPlantRepository.resetInstanceForTesting()
        context = ApplicationProvider.getApplicationContext()
        repository = WaterPlantRepository.getInstance(context)
        repository.switchUserRole(UserRole.ADMIN)
    }

    private fun baseAiInput(
        settings: AiSettings = AiSettings(enabled = true),
        bottleSizes: List<BottleSize> = emptyList(),
        inventory: List<BottleInventory> = emptyList(),
        bottlePurchases: List<BottlePurchaseRecord> = emptyList(),
        bottleRefills: List<BottleRefillRecord> = emptyList(),
        bottleIssueSales: List<BottleIssueSaleRecord> = emptyList(),
        expenses: List<Expense> = emptyList(),
        todayDateStr: String = "2026-11-30"
    ) = OfflineAiRulesEngine.EvaluationInput(
        settings = settings,
        customers = emptyList(),
        deliveries = emptyList(),
        invoices = emptyList(),
        payments = emptyList(),
        expenses = expenses,
        cashClosings = emptyList(),
        todayCashSummary = CashClosingSummary(),
        bottleSizes = bottleSizes,
        inventory = inventory,
        bottlePurchases = bottlePurchases,
        bottleRefills = bottleRefills,
        bottleIssueSales = bottleIssueSales,
        factoryMaterials = emptyList(),
        materialTransactions = emptyList(),
        customerRates = emptyList(),
        monthlyRecurringExpenses = emptyList(),
        todayDateStr = todayDateStr,
        currentHourOfDay = 12,
        currentMinuteOfHour = 0,
        resolveCustomerRateForDate = { _, _, _ -> 0.0 }
    )

    @Test
    fun testReusable12LAnd19LBottlesDoNotTriggerFalseLeakAlertsWhileSingleUseDoes() {
        val bottle12L = BottleSize(
            id = "size_12l",
            name = "12 Liter Bottle",
            capacityLitres = 12.0,
            usageType = BottleUsageType.MULTIPLE_TIME,
            isReturnableBottle = true,
            active = true
        )
        val bottle19L = BottleSize(
            id = "size_19l",
            name = "19 Liter Bottle",
            capacityLitres = 19.0,
            usageType = BottleUsageType.MULTIPLE_TIME,
            isReturnableBottle = true,
            active = true
        )
        val bottle500ml = BottleSize(
            id = "size_500ml",
            name = "500ml Disposable Bottle",
            capacityLitres = 0.5,
            usageType = BottleUsageType.ONE_TIME,
            isReturnableBottle = false,
            active = true
        )

        val purchases = listOf(
            BottlePurchaseRecord(id = "bp_12", bottleSizeId = "size_12l", sizeName = "12 Liter Bottle", quantity = 50, date = "2026-11-01"),
            BottlePurchaseRecord(id = "bp_19", bottleSizeId = "size_19l", sizeName = "19 Liter Bottle", quantity = 50, date = "2026-11-01"),
            BottlePurchaseRecord(id = "bp_500", bottleSizeId = "size_500ml", sizeName = "500ml Disposable Bottle", quantity = 50, date = "2026-11-01")
        )
        val refills = listOf(
            BottleRefillRecord(id = "br_12", bottleSizeId = "size_12l", sizeName = "12 Liter Bottle", quantityFilled = 200, date = "2026-11-15"),
            BottleRefillRecord(id = "br_19", bottleSizeId = "size_19l", sizeName = "19 Liter Bottle", quantityFilled = 250, date = "2026-11-15")
        )
        val issues = listOf(
            BottleIssueSaleRecord(id = "bi_12", bottleSizeId = "size_12l", bottleSizeName = "12 Liter Bottle", quantity = 200, date = "2026-11-20"),
            BottleIssueSaleRecord(id = "bi_19", bottleSizeId = "size_19l", bottleSizeName = "19 Liter Bottle", quantity = 220, date = "2026-11-20"),
            BottleIssueSaleRecord(id = "bi_500", bottleSizeId = "size_500ml", bottleSizeName = "500ml Disposable Bottle", quantity = 200, date = "2026-11-20")
        )

        val inventories = listOf(
            BottleInventory(bottleSizeId = "size_12l", sizeName = "12 Liter Bottle", atPlantFull = 20, atPlantEmpty = 30),
            BottleInventory(bottleSizeId = "size_19l", sizeName = "19 Liter Bottle", atPlantFull = 20, atPlantEmpty = 30),
            BottleInventory(bottleSizeId = "size_500ml", sizeName = "500ml Disposable Bottle", atPlantFull = 10, atPlantEmpty = 10)
        )

        val alerts = OfflineAiRulesEngine.evaluateAll(
            baseAiInput(
                bottleSizes = listOf(bottle12L, bottle19L, bottle500ml),
                inventory = inventories,
                bottlePurchases = purchases,
                bottleRefills = refills,
                bottleIssueSales = issues
            )
        )

        // 12L & 19L reusable bottles MUST NOT trigger bottle stock leak or production without issue alerts
        val reusableLeaks = alerts.filter {
            (it.targetId == "size_12l" || it.targetId == "size_19l") &&
                (it.ruleKey == "issued_exceeds_purchased" || it.ruleKey == "production_exceeds_stock" || it.ruleKey == "production_without_issue")
        }
        assertTrue(
            "Reusable 12L/19L bottles should never trigger false stock/refill leak alerts, got: $reusableLeaks",
            reusableLeaks.isEmpty()
        )

        // Single-use 500ml with 50 purchased & 200 issued MUST still trigger critical leak alert
        val disposableLeak = alerts.find {
            it.targetId == "size_500ml" && it.ruleKey == "issued_exceeds_purchased"
        }
        assertNotNull("Disposable 500ml bottle issue > purchased must still be flagged", disposableLeak)
        assertEquals(AiRole.AUDITOR, disposableLeak!!.role)
        assertEquals(AiAlertSeverity.CRITICAL, disposableLeak.severity)
    }

    @Test
    fun testScopedAiExceptionOneTimeVsAlwaysAllowRule() {
        val exp1 = Expense(
            id = "exp_pump_1",
            categoryName = "Plant Maintenance",
            description = "New RO Pump motor purchased",
            amount = 18000.0,
            expenseType = ExpenseType.OPEX,
            date = "2026-11-28"
        )
        val exp2 = Expense(
            id = "exp_pump_2",
            categoryName = "Plant Maintenance",
            description = "RO Membrane replacement",
            amount = 25000.0,
            expenseType = ExpenseType.OPEX,
            date = "2026-11-29"
        )

        val baselineAlerts = OfflineAiRulesEngine.evaluateAll(
            baseAiInput(expenses = listOf(exp1, exp2))
        ).filter { it.ruleKey == "capex_entered_as_opex" }
        assertEquals("Both CAPEX-in-OPEX expenses should be flagged initially", 2, baselineAlerts.size)

        // 1. ONE_TIME exception suppresses ONLY exp1, leaving exp2 active
        val alert1 = baselineAlerts.first { it.targetId == "exp_pump_1" }
        val oneTimeSettings = AiSettings(
            enabled = true,
            ignoredExceptions = listOf(
                AiIgnoredException(
                    id = "ex_once",
                    fingerprint = alert1.id,
                    ruleKey = alert1.ruleKey,
                    label = "Allow pump once",
                    scope = AiExceptionScope.ONE_TIME
                )
            )
        )
        val afterOneTime = OfflineAiRulesEngine.evaluateAll(
            baseAiInput(settings = oneTimeSettings, expenses = listOf(exp1, exp2))
        ).filter { it.ruleKey == "capex_entered_as_opex" }
        assertEquals("ONE_TIME should suppress only exp_pump_1", 1, afterOneTime.size)
        assertEquals("exp_pump_2", afterOneTime.first().targetId)

        // 2. ALWAYS_RULE exception suppresses the rule across ALL records
        val alwaysRuleSettings = AiSettings(
            enabled = true,
            ignoredExceptions = listOf(
                AiIgnoredException(
                    id = "ex_always",
                    fingerprint = alert1.id,
                    ruleKey = alert1.ruleKey,
                    label = "Always allow OPEX for maintenance",
                    scope = AiExceptionScope.ALWAYS_RULE
                )
            )
        )
        val afterAlways = OfflineAiRulesEngine.evaluateAll(
            baseAiInput(settings = alwaysRuleSettings, expenses = listOf(exp1, exp2))
        ).filter { it.ruleKey == "capex_entered_as_opex" }
        assertTrue("ALWAYS_RULE should suppress the rule across all records", afterAlways.isEmpty())
    }

    @Test
    fun testSpellCheckHelperSuggestionsAndCorrections() {
        val text = "delvery paymet recived from cusotmer for expsen"
        val suggestions = SpellCheckHelper.findSuggestions(text, maxSuggestions = 5)
        assertTrue("Expected spelling suggestions for misspelled words", suggestions.isNotEmpty())

        val map = suggestions.associate { it.originalWord.lowercase() to it.suggestedWord }
        assertEquals("Delivery", map["delvery"])
        assertEquals("Payment", map["paymet"])
        assertEquals("Received", map["recived"])
        assertEquals("Customer", map["cusotmer"])
        assertEquals("Expense", map["expsen"])

        val firstSuggestion = suggestions.first { it.originalWord.equals("delvery", ignoreCase = true) }
        val fixed = SpellCheckHelper.applySuggestion(text, firstSuggestion)
        assertTrue(fixed.startsWith("Delivery "))

        // Already-correct business words should return no suggestions
        val cleanText = "Delivery Payment Received Customer Expense Cash"
        assertTrue(
            "Clean dictionary words should not trigger false suggestions",
            SpellCheckHelper.findSuggestions(cleanText).isEmpty()
        )
    }

    @Test
    fun testVoiceAndSpellCheckSettingsStayStrictlyLocalAndPersist() {
        repository.updateGestureSettings {
            it.copy(
                deliverySwipeLeft = SwipeShortcutAction.EDIT,
                deliverySwipeRight = SwipeShortcutAction.APPROVE,
                voiceConfirmationEnabled = true,
                spellCheckEnabled = false
            )
        }

        val current = repository.gestureSettings.value
        assertTrue(current.voiceConfirmationEnabled)
        assertFalse(current.spellCheckEnabled)
        assertEquals(SwipeShortcutAction.EDIT, current.deliverySwipeLeft)
        assertEquals(SwipeShortcutAction.APPROVE, current.deliverySwipeRight)
    }

    @Test
    fun testDeleteSingleAndClearPastCashClosings() {
        val summary1 = CashClosingSummary(date = "2026-11-25", expectedClosingCash = 5000.0)
        val summary2 = CashClosingSummary(date = "2026-11-26", expectedClosingCash = 6200.0)
        val summaryToday = CashClosingSummary(date = "2026-11-30", expectedClosingCash = 7500.0)

        repository.submitCashClosing(summary1, actualCountedCash = 5000.0, notes = "Old 1")
        repository.submitCashClosing(summary2, actualCountedCash = 6100.0, notes = "Old 2")
        repository.submitCashClosing(summaryToday, actualCountedCash = 7500.0, notes = "Today")

        assertTrue(repository.cashClosings.value.any { it.date == "2026-11-25" })
        assertTrue(repository.cashClosings.value.any { it.date == "2026-11-26" })
        assertTrue(repository.cashClosings.value.any { it.date == "2026-11-30" })

        // Delete one specific closing
        val old1 = repository.cashClosings.value.first { it.date == "2026-11-25" }
        val deletedOne = repository.deleteCashClosing(old1.id)
        assertTrue(deletedOne)
        assertFalse(repository.cashClosings.value.any { it.id == old1.id })

        // Clear all closings strictly before today ("2026-11-30")
        val clearedCount = repository.clearPastCashClosings(beforeDate = "2026-11-30")
        assertTrue("Expected at least 1 pre-today record cleared", clearedCount >= 1)
        assertFalse(repository.cashClosings.value.any { it.date < "2026-11-30" })
        assertTrue("Today's closing must be preserved when clearing beforeDate=today",
            repository.cashClosings.value.any { it.date == "2026-11-30" })
    }

    @Test
    fun testLiveCashInHandMeterDeductsBothOpexAndCapexExpenses() {
        val today = "2026-11-30"
        // Clear any prior closings for a clean opening baseline
        repository.clearPastCashClosings(beforeDate = null)

        val custId = repository.addCustomer(
            Customer(
                name = "Al-Madina Mart",
                phone = "03001112233",
                address = "Main Road",
                distanceKm = 5.5
            )
        )
        val savedCustomer = repository.customers.value.first { it.id == custId }
        assertEquals(5.5, savedCustomer.distanceKm, 0.001)

        // Delivery on credit for Rs. 2000
        repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_19l",
                    bottleName = "19L",
                    quantity = 20,
                    emptyCollected = 18,
                    unitPrice = 100.0,
                    lineTotal = 2000.0
                )
            ),
            assignedStaffName = "Ali",
            notes = "Credit delivery",
            immediatePaymentAmount = 0.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = today
        )

        // Receive Rs. 1500 cash payment with Rs. 100 discount
        repository.recordPayment(
            customerId = custId,
            amount = 1500.0,
            method = PaymentMethod.CASH,
            notes = "Partial payment",
            paymentDate = today,
            discount = 100.0
        )

        // Add Rs. 300 OPEX cash expense and Rs. 400 CAPEX cash expense today
        repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Loader petrol",
            amount = 300.0,
            method = PaymentMethod.CASH,
            payee = "PSO Pump",
            notes = "Fuel",
            type = ExpenseType.OPEX,
            expenseDate = today
        )
        repository.addExpense(
            categoryId = "cat_equip",
            categoryName = "Equipment",
            description = "Water dispenser stand",
            amount = 400.0,
            method = PaymentMethod.CASH,
            payee = "Hardware Store",
            notes = "Stand",
            type = ExpenseType.CAPEX,
            expenseDate = today
        )

        val summary = repository.getDailyCashSummary(today)
        assertEquals(1500.0, summary.customerCashCollected, 0.01)
        assertEquals(300.0, summary.liveOpexCashExpenses, 0.01)
        assertEquals(400.0, summary.liveCapexCashExpenses, 0.01)
        assertEquals("Live cash meter must deduct BOTH OPEX (300) + CAPEX (400) = 700", 700.0, summary.liveAllCashExpenses, 0.01)
        assertEquals(
            "Expected live cash in hand = opening + 1500 - 700",
            summary.openingCash + 1500.0 - 700.0,
            summary.liveCashInHand,
            0.01
        )

        // Verify customer balance: 2000 - 1500 - 100 discount = 400
        val updatedCust = repository.customers.value.first { it.id == custId }
        assertEquals(400.0, updatedCust.currentBalance, 0.01)
    }

    @Test
    fun testAutoUpdateScheduleIntervalsAndLocalPersistence() {
        val now = 1_750_000_000_000L
        val oneHourMs = 60L * 60L * 1000L
        val oneDayMs = 24L * oneHourMs
        val sevenDaysMs = 7L * oneDayMs

        // OFF never auto-checks
        assertFalse(com.example.data.AppUpdateChecker.shouldAutoCheck(AutoUpdateSchedule.OFF, 0L, now))
        assertFalse(com.example.data.AppUpdateChecker.shouldAutoCheck(AutoUpdateSchedule.OFF, now - sevenDaysMs, now))

        // First-ever check (lastCheck == 0) always triggers for active schedules
        assertTrue(com.example.data.AppUpdateChecker.shouldAutoCheck(AutoUpdateSchedule.DAILY, 0L, now))
        assertTrue(com.example.data.AppUpdateChecker.shouldAutoCheck(AutoUpdateSchedule.WEEKLY, 0L, now))
        assertTrue(com.example.data.AppUpdateChecker.shouldAutoCheck(AutoUpdateSchedule.ON_APP_OPEN, 0L, now))

        // DAILY: skips after 12h, triggers at >= 24h
        assertFalse(com.example.data.AppUpdateChecker.shouldAutoCheck(AutoUpdateSchedule.DAILY, now - 12L * oneHourMs, now))
        assertTrue(com.example.data.AppUpdateChecker.shouldAutoCheck(AutoUpdateSchedule.DAILY, now - oneDayMs, now))

        // WEEKLY: skips after 3 days, triggers at >= 7 days
        assertFalse(com.example.data.AppUpdateChecker.shouldAutoCheck(AutoUpdateSchedule.WEEKLY, now - 3L * oneDayMs, now))
        assertTrue(com.example.data.AppUpdateChecker.shouldAutoCheck(AutoUpdateSchedule.WEEKLY, now - sevenDaysMs, now))

        // ON_APP_OPEN: skips within 15 min cooldown, triggers at >= 15 min
        assertFalse(com.example.data.AppUpdateChecker.shouldAutoCheck(AutoUpdateSchedule.ON_APP_OPEN, now - 5L * 60L * 1000L, now))
        assertTrue(com.example.data.AppUpdateChecker.shouldAutoCheck(AutoUpdateSchedule.ON_APP_OPEN, now - 16L * 60L * 1000L, now))

        // Persists locally in gestureSettings
        assertEquals(AutoUpdateSchedule.DAILY, repository.gestureSettings.value.autoUpdateSchedule)
        repository.setAutoUpdateSchedule(AutoUpdateSchedule.WEEKLY)
        assertEquals(AutoUpdateSchedule.WEEKLY, repository.gestureSettings.value.autoUpdateSchedule)
        repository.setAutoUpdateSchedule(AutoUpdateSchedule.OFF)
        assertEquals(AutoUpdateSchedule.OFF, repository.gestureSettings.value.autoUpdateSchedule)
    }
}
