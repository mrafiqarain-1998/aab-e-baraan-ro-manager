package com.example.ai

import com.example.model.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure, 100% offline deterministic rules engine monitoring the entire water plant app
 * across 4 labeled roles: Accountant, Auditor, Manager, and CEO.
 */
object OfflineAiRulesEngine {

    private val DEFAULT_CAPEX_KEYWORDS = listOf(
        "ro membrane", "membrane", "pump", "motor", "generator",
        "vehicle", "loader", "van", "bike", "rickshaw", "tank",
        "dispenser", "cooler", "equipment", "construction", "machinery",
        "compressor", "bore", "pressure vessel", "plant setup", "solar",
        "inverter", "ups", "panel", "filter housing", "chiller"
    )

    private val DEFAULT_OPEX_KEYWORDS = listOf(
        "petrol", "diesel", "fuel", "chai", "tea", "lunch", "food",
        "nashta", "labor", "labour", "mazdoori", "daily wage", "cleaning",
        "detergent", "surf", "wash", "stationery", "mobile load", "air",
        "puncture", "toll", "challan", "ice", "courier", "photocopy"
    )

    private val DEFAULT_DAILY_EXPENSE_KEYWORDS = listOf(
        "petrol", "diesel", "fuel", "chai", "tea", "food", "lunch",
        "nashta", "daily labor", "daily labour", "mazdoori", "puncture", "toll"
    )

    private val DEFAULT_MONTHLY_EXPENSE_KEYWORDS = listOf(
        "rent", "kiraya", "electricity", "wapda", "iesco", "lesco", "ke bill",
        "gas bill", "sui gas", "salary", "salaries", "tankhwah", "internet",
        "wifi", "broadband", "monthly bill", "shop rent", "plant rent"
    )

    data class EvaluationInput(
        val settings: AiSettings,
        val customers: List<Customer>,
        val deliveries: List<Delivery>,
        val invoices: List<Invoice>,
        val payments: List<Payment>,
        val expenses: List<Expense>,
        val cashClosings: List<CashClosing>,
        val todayCashSummary: CashClosingSummary,
        val bottleSizes: List<BottleSize>,
        val inventory: List<BottleInventory>,
        val bottlePurchases: List<BottlePurchaseRecord>,
        val bottleRefills: List<BottleRefillRecord>,
        val bottleIssueSales: List<BottleIssueSaleRecord>,
        val factoryMaterials: List<FactoryMaterial>,
        val materialTransactions: List<MaterialTransaction>,
        val customerRates: List<CustomerRate>,
        val monthlyRecurringExpenses: List<MonthlyRecurringExpense>,
        val todayDateStr: String,
        val currentHourOfDay: Int,
        val currentMinuteOfHour: Int = 0,
        val resolveCustomerRateForDate: (customerId: String, bottleSizeId: String, date: String) -> Double
    )

    fun evaluateAll(input: EvaluationInput): List<AiAlertItem> {
        val settings = input.settings
        if (!settings.enabled) return emptyList()

        val ignoredFingerprints = settings.ignoredExceptions.map { it.fingerprint }.toSet()
        val alwaysAllowedRuleKeys = settings.ignoredExceptions
            .filter { it.scope == AiExceptionScope.ALWAYS_RULE && it.ruleKey.isNotBlank() }
            .map { it.ruleKey }
            .toSet()
        val alerts = mutableListOf<AiAlertItem>()

        if (settings.accountantEnabled) {
            evaluateAccountantRules(input, alerts)
        }
        if (settings.auditorEnabled) {
            evaluateAuditorRules(input, alerts)
        }
        if (settings.managerEnabled) {
            evaluateManagerRules(input, alerts)
        }
        if (settings.ceoEnabled) {
            evaluateCeoRules(input, alerts)
        }

        return alerts
            .distinctBy { it.id }
            .filter { it.id !in ignoredFingerprints && it.ruleKey !in alwaysAllowedRuleKeys }
            .sortedWith(
                compareBy<AiAlertItem>(
                    {
                        when (it.severity) {
                            AiAlertSeverity.CRITICAL -> 0
                            AiAlertSeverity.AUDIT_WARNING -> 1
                            AiAlertSeverity.SUGGESTION -> 2
                        }
                    },
                    { it.role.ordinal }
                )
            )
    }

    // =========================================================================
    // 1. ACCOUNTANT ROLE
    // =========================================================================
    private fun evaluateAccountantRules(input: EvaluationInput, out: MutableList<AiAlertItem>) {
        val today = input.todayDateStr
        val settings = input.settings

        // 1A. Daily Cash Closing Reminder ("Aj ka hisaab")
        // STRICT TIME CHECK: Never alert before the configured daily closing reminder time!
        val todayClosing = input.cashClosings.firstOrNull { it.date == today }
        val todayHasActivity = input.deliveries.any { it.date == today && it.status != DeliveryStatus.CANCELLED } ||
            input.payments.any { it.date == today } ||
            input.expenses.any { it.date == today }
        val pastReminderTime = input.currentHourOfDay > settings.dailyClosingReminderHour ||
            (input.currentHourOfDay == settings.dailyClosingReminderHour &&
                input.currentMinuteOfHour >= settings.dailyClosingReminderMinute)

        if (todayClosing == null && pastReminderTime) {
            val expectedCash = input.todayCashSummary.expectedClosingCash.toInt()
            val reminderTimeText = formatHourMinute12h(
                settings.dailyClosingReminderHour,
                settings.dailyClosingReminderMinute
            )
            val severity = if (todayHasActivity || expectedCash > 0) {
                AiAlertSeverity.AUDIT_WARNING
            } else {
                AiAlertSeverity.SUGGESTION
            }
            out += AiAlertItem(
                id = "acc_closing_reminder_$today",
                ruleKey = "daily_cash_closing_reminder",
                role = AiRole.ACCOUNTANT,
                severity = severity,
                targetType = AiTargetType.CASH_CLOSING,
                targetId = today,
                targetLabel = "Cash Closing ($today)",
                titleEn = "Today's Cash Closing Pending",
                titleRomanUrdu = "Aj ka Hisaab (Cash Closing) abhi mukammal nahi hua",
                messageEn = "Cash closing for $today is not submitted yet (closing time $reminderTimeText has passed). Expected drawer cash is Rs. $expectedCash.",
                messageRomanUrdu = "Aaj ($today) ki cash closing abhi submit nahi hui ($reminderTimeText ka waqt guzar chuka hai). Expected drawer cash Rs. $expectedCash ban raha hai.",
                suggestionEn = "Open Daily Cash Closing, count physical cash in drawer, and submit today's hisaab.",
                suggestionRomanUrdu = "Daily Cash Closing khol kar drawer ka cash gin kar aaj ka hisaab submit kar dein.",
                fixActionType = AiFixActionType.OPEN_CASH_CLOSING,
                fixLabelEn = "Open Cash Closing",
                fixLabelRomanUrdu = "Cash Closing Kholen",
                metricsSummary = "Expected Drawer: Rs. $expectedCash • Due: $reminderTimeText"
            )
        }

        // 1B. Reconcile Daily Cash Closings (Opening + Cash In - Cash Expenses vs Actual Counted)
        input.cashClosings.take(15).forEach { closing ->
            val recomputedExpected = closing.openingCash + closing.customerCashCollected +
                closing.otherCashIncome - closing.cashExpenses - closing.cashRefunds
            val diff = closing.actualClosingCash - recomputedExpected
            if (abs(diff) >= 1.0) {
                val isShort = diff < 0
                val absDiff = abs(diff).roundToInt()
                out += AiAlertItem(
                    id = "acc_closing_diff_${closing.id}_${absDiff}",
                    ruleKey = "cash_closing_mismatch",
                    role = AiRole.ACCOUNTANT,
                    severity = if (absDiff >= 500) AiAlertSeverity.CRITICAL else AiAlertSeverity.AUDIT_WARNING,
                    targetType = AiTargetType.CASH_CLOSING,
                    targetId = closing.id.ifBlank { closing.date },
                    targetLabel = "Cash Closing ${closing.date}",
                    titleEn = if (isShort) "Cash Shortage: Rs. $absDiff" else "Cash Surplus: Rs. $absDiff",
                    titleRomanUrdu = if (isShort) "Cash Closing mein Rs. $absDiff ki kami (Shortage)" else "Cash Closing mein Rs. $absDiff zyada (Surplus)",
                    messageEn = "On ${closing.date}, Opening (${closing.openingCash.toInt()}) + Cash In (${closing.customerCashCollected.toInt()}) - Cash Expenses (${closing.cashExpenses.toInt()}) = Expected Rs. ${recomputedExpected.toInt()}, but Actual Counted is Rs. ${closing.actualClosingCash.toInt()}.",
                    messageRomanUrdu = "${closing.date} ko Opening (${closing.openingCash.toInt()}) + Cash In (${closing.customerCashCollected.toInt()}) - Expenses (${closing.cashExpenses.toInt()}) = Expected Rs. ${recomputedExpected.toInt()}, jabke Actual Count Rs. ${closing.actualClosingCash.toInt()} hai.",
                    suggestionEn = "Check unrecorded cash expenses, spot deliveries, or drawer count before approving closing.",
                    suggestionRomanUrdu = "Unrecorded kharchay, cash wasooli ya drawer ki ginti check karein aur phir closing verify karein.",
                    fixActionType = AiFixActionType.OPEN_CASH_CLOSING,
                    fixLabelEn = "Review Closing",
                    fixLabelRomanUrdu = "Closing Check Karein",
                    metricsSummary = "Expected: Rs. ${recomputedExpected.toInt()} • Actual: Rs. ${closing.actualClosingCash.toInt()}"
                )
            }
        }

        // Build custom keyword sets merged with defaults
        val customCapex = settings.customKeywordRules.filter { it.targetCategory.equals("CAPEX", true) }.map { it.keyword.trim().lowercase() }.filter { it.isNotBlank() }
        val customOpex = settings.customKeywordRules.filter { it.targetCategory.equals("OPEX", true) }.map { it.keyword.trim().lowercase() }.filter { it.isNotBlank() }
        val customDaily = settings.customKeywordRules.filter { it.targetCategory.equals("DAILY", true) }.map { it.keyword.trim().lowercase() }.filter { it.isNotBlank() }
        val customMonthly = settings.customKeywordRules.filter { it.targetCategory.equals("MONTHLY", true) }.map { it.keyword.trim().lowercase() }.filter { it.isNotBlank() }

        val capexKeywords = (customCapex + DEFAULT_CAPEX_KEYWORDS).distinct()
        val opexKeywords = (customOpex + DEFAULT_OPEX_KEYWORDS).distinct()
        val dailyKeywords = (customDaily + DEFAULT_DAILY_EXPENSE_KEYWORDS).distinct()
        val monthlyKeywords = (customMonthly + DEFAULT_MONTHLY_EXPENSE_KEYWORDS).distinct()
        val routineMaintRepairKeywords = listOf(
            "repair", "service", "oil", "tuning", "puncture", "tyre", "tire",
            "wash", "cleaning", "winding", "bearing", "belt", "brake", "clutch",
            "petrol", "diesel", "fuel", "cng", "kiraya", "rent"
        )

        // 1C & 1D. Audit Expenses for CAPEX vs OPEX mistakes AND Daily vs Monthly period mistakes
        input.expenses.forEach { exp ->
            val descAndNotes = "${exp.description} ${exp.notes} ${exp.payee}".lowercase()
            val hay = "${exp.categoryName} $descAndNotes".lowercase()

            // Respect user's custom rules first (so user can override default classifications)
            val matchedCustomCapex = customCapex.firstOrNull { containsKeyword(hay, it) }
            val matchedCustomOpex = customOpex.firstOrNull { containsKeyword(hay, it) }

            val isRoutineVehicleOrFuelOpex = exp.categoryId in setOf("cat_vehicle_maint", "cat_fuel", "cat_vehicle_rent") ||
                routineMaintRepairKeywords.any { containsKeyword(descAndNotes, it) }

            // Avoid false CAPEX alarms on routine vehicle maintenance/fuel/repair or small bills (< Rs. 5,000) unless user added a custom rule.
            val matchedDefaultCapex = if (matchedCustomOpex == null && !isRoutineVehicleOrFuelOpex && exp.amount >= 5000.0) {
                DEFAULT_CAPEX_KEYWORDS.firstOrNull { kw ->
                    // Match against description/notes (not just category name like "Vehicle Maintenance")
                    containsKeyword(descAndNotes, kw)
                }
            } else null

            val matchedCapex = matchedCustomCapex ?: matchedDefaultCapex
            val matchedOpex = matchedCustomOpex ?: if (matchedCapex == null) opexKeywords.firstOrNull { containsKeyword(descAndNotes, it) } else null

            if (exp.expenseType == ExpenseType.OPEX && matchedCapex != null) {
                out += AiAlertItem(
                    id = "acc_capex_in_opex_${exp.id}",
                    ruleKey = "capex_entered_as_opex",
                    role = AiRole.ACCOUNTANT,
                    severity = AiAlertSeverity.AUDIT_WARNING,
                    targetType = AiTargetType.EXPENSE,
                    targetId = exp.id,
                    targetLabel = "${exp.voucherNumber} • ${exp.description.ifBlank { exp.categoryName }}",
                    titleEn = "CAPEX Asset Entered as OPEX",
                    titleRomanUrdu = "CAPEX kharcha ghalti se OPEX mein dala gaya",
                    messageEn = "\"${exp.description.ifBlank { exp.categoryName }}\" (Rs. ${exp.amount.toInt()}) matches capital asset keyword \"$matchedCapex\" but is saved under OPEX.",
                    messageRomanUrdu = "\"${exp.description.ifBlank { exp.categoryName }}\" (Rs. ${exp.amount.toInt()}) capital asset (\"$matchedCapex\") lagta hai, magar OPEX mein entry hui hai. Is se daily profit aur cash closing ghalat ho sakti hai.",
                    suggestionEn = "Reclassify this expense to CAPEX so daily operating costs stay accurate.",
                    suggestionRomanUrdu = "Is kharchay ko 1-click se CAPEX mein shift kar dein taake daily operating cost sahi rahe.",
                    fixActionType = AiFixActionType.RECLASSIFY_EXPENSE_TO_CAPEX,
                    fixLabelEn = "Move to CAPEX",
                    fixLabelRomanUrdu = "CAPEX Karein",
                    metricsSummary = "Rs. ${exp.amount.toInt()} • Keyword: $matchedCapex"
                )
            } else if (exp.expenseType == ExpenseType.CAPEX && matchedOpex != null && !exp.hasInventoryItems) {
                out += AiAlertItem(
                    id = "acc_opex_in_capex_${exp.id}",
                    ruleKey = "opex_entered_as_capex",
                    role = AiRole.ACCOUNTANT,
                    severity = AiAlertSeverity.AUDIT_WARNING,
                    targetType = AiTargetType.EXPENSE,
                    targetId = exp.id,
                    targetLabel = "${exp.voucherNumber} • ${exp.description.ifBlank { exp.categoryName }}",
                    titleEn = "Routine OPEX Entered as CAPEX",
                    titleRomanUrdu = "Rozmarra OPEX kharcha CAPEX mein dala gaya",
                    messageEn = "\"${exp.description.ifBlank { exp.categoryName }}\" (Rs. ${exp.amount.toInt()}) matches routine operating keyword \"$matchedOpex\" but is saved under CAPEX.",
                    messageRomanUrdu = "\"${exp.description.ifBlank { exp.categoryName }}\" (Rs. ${exp.amount.toInt()}) rozmarra ka OPEX kharcha (\"$matchedOpex\") hai magar CAPEX mein save hua hai.",
                    suggestionEn = "Reclassify this routine expense to OPEX.",
                    suggestionRomanUrdu = "Isay OPEX mein tabdeel karein taake rozana expenses sahi count hon.",
                    fixActionType = AiFixActionType.RECLASSIFY_EXPENSE_TO_OPEX,
                    fixLabelEn = "Move to OPEX",
                    fixLabelRomanUrdu = "OPEX Karein",
                    metricsSummary = "Rs. ${exp.amount.toInt()} • Keyword: $matchedOpex"
                )
            }

            // Daily vs Monthly period check (skip if user already assigned an explicit target month or if it's clearly fuel/petrol under "Fuel / Vehicle Rent")
            val period = exp.expensePeriod.uppercase()
            val hasExplicitMonth = exp.salaryMonth.isNotBlank() || exp.expenseTargetMonth.isNotBlank()
            val matchedDaily = dailyKeywords.firstOrNull { containsKeyword(descAndNotes, it) }
            val matchedMonthly = if (exp.categoryId == "cat_fuel" && matchedDaily != null) {
                null
            } else {
                monthlyKeywords.firstOrNull { containsKeyword(descAndNotes, it) }
                    ?: if (exp.categoryId != "cat_fuel" && exp.categoryId != "cat_salary") {
                        customMonthly.firstOrNull { containsKeyword(hay, it) }
                    } else null
            }

            if (period != "MONTHLY" && !hasExplicitMonth && matchedMonthly != null && matchedDaily == null && exp.amount >= 2500.0) {
                out += AiAlertItem(
                    id = "acc_monthly_in_daily_${exp.id}",
                    ruleKey = "monthly_posted_in_daily",
                    role = AiRole.ACCOUNTANT,
                    severity = AiAlertSeverity.AUDIT_WARNING,
                    targetType = AiTargetType.EXPENSE,
                    targetId = exp.id,
                    targetLabel = "${exp.voucherNumber} • ${exp.description.ifBlank { exp.categoryName }}",
                    titleEn = "Monthly Overhead Posted in Daily",
                    titleRomanUrdu = "Mahana kharcha (Monthly) Daily mein post hua hai",
                    messageEn = "\"${exp.description.ifBlank { exp.categoryName }}\" (Rs. ${exp.amount.toInt()}) looks like a Monthly overhead (\"$matchedMonthly\") posted as Daily, which can distort today's daily cash closing.",
                    messageRomanUrdu = "\"${exp.description.ifBlank { exp.categoryName }}\" (Rs. ${exp.amount.toInt()}) mahana bill/salary (\"$matchedMonthly\") lagta hai jo Daily mein dala gaya hai. Is se aaj ka daily hisaab bigar sakta hai.",
                    suggestionEn = "Mark this expense period as Monthly overhead.",
                    suggestionRomanUrdu = "Is kharchay ka period Monthly set kar dein.",
                    fixActionType = AiFixActionType.RECLASSIFY_EXPENSE_TO_MONTHLY,
                    fixLabelEn = "Mark as Monthly",
                    fixLabelRomanUrdu = "Monthly Karein",
                    metricsSummary = "Rs. ${exp.amount.toInt()} • $matchedMonthly"
                )
            } else if (period == "MONTHLY" && matchedDaily != null) {
                out += AiAlertItem(
                    id = "acc_daily_in_monthly_${exp.id}",
                    ruleKey = "daily_posted_in_monthly",
                    role = AiRole.ACCOUNTANT,
                    severity = AiAlertSeverity.AUDIT_WARNING,
                    targetType = AiTargetType.EXPENSE,
                    targetId = exp.id,
                    targetLabel = "${exp.voucherNumber} • ${exp.description.ifBlank { exp.categoryName }}",
                    titleEn = "Daily Routine Cost Posted as Monthly",
                    titleRomanUrdu = "Rozana ka kharcha Monthly mein dala gaya hai",
                    messageEn = "\"${exp.description.ifBlank { exp.categoryName }}\" (Rs. ${exp.amount.toInt()}) matches daily routine cost \"$matchedDaily\" but is marked Monthly.",
                    messageRomanUrdu = "\"${exp.description.ifBlank { exp.categoryName }}\" (Rs. ${exp.amount.toInt()}) rozana ka kharcha (\"$matchedDaily\") hai magar Monthly mark hua hai.",
                    suggestionEn = "Change this expense period back to Daily.",
                    suggestionRomanUrdu = "Is kharchay ko Daily period mein tabdeel karein.",
                    fixActionType = AiFixActionType.RECLASSIFY_EXPENSE_TO_DAILY,
                    fixLabelEn = "Mark as Daily",
                    fixLabelRomanUrdu = "Daily Karein",
                    metricsSummary = "Rs. ${exp.amount.toInt()} • $matchedDaily"
                )
            }
        }

        // Also audit MonthlyRecurringExpense items for daily keywords (e.g. petrol/chai entered in Monthly Recurring)
        input.monthlyRecurringExpenses.forEach { rec ->
            val recTitle = rec.description.ifBlank { rec.category.name }
            val hay = "$recTitle ${rec.category.name} ${rec.notes}".lowercase()
            val matchedDaily = dailyKeywords.firstOrNull { containsKeyword(hay, it) }
            if (matchedDaily != null) {
                out += AiAlertItem(
                    id = "acc_recurring_daily_${rec.id}",
                    ruleKey = "daily_in_monthly_recurring",
                    role = AiRole.ACCOUNTANT,
                    severity = AiAlertSeverity.AUDIT_WARNING,
                    targetType = AiTargetType.GLOBAL,
                    targetId = rec.id,
                    targetLabel = "Monthly Cost: $recTitle",
                    titleEn = "Daily Item Inside Monthly Recurring Costs",
                    titleRomanUrdu = "Daily kharcha Monthly Recurring list mein hai",
                    messageEn = "\"$recTitle\" (Rs. ${rec.amount.toInt()}/mo) looks like a daily routine cost (\"$matchedDaily\") rather than a fixed monthly bill.",
                    messageRomanUrdu = "\"$recTitle\" (Rs. ${rec.amount.toInt()}/mah) rozana ka kharcha (\"$matchedDaily\") lagta hai, mahana fixed bill nahi.",
                    suggestionEn = "Move daily variable expenses like petrol/chai to Daily Expenses instead of Monthly Recurring.",
                    suggestionRomanUrdu = "Petrol/chai jaise rozana kharchay Daily Expenses mein record karein.",
                    metricsSummary = "Rs. ${rec.amount.toInt()}/mo"
                )
            }
        }

        // 1E. Verify Customer Ledger Math: Opening Balance + Total Bills - Total Payments = Current Balance
        val deliveriesByCustomer = input.deliveries
            .filter { it.status != DeliveryStatus.CANCELLED }
            .groupBy { it.customerId }
        val paymentsByCustomer = input.payments.groupBy { it.customerId }

        input.customers.forEach { customer ->
            val custDeliveries = deliveriesByCustomer[customer.id].orEmpty()
            val custPayments = paymentsByCustomer[customer.id].orEmpty()
            // Only audit ledger when the customer has recorded activity (avoids flagging pure legacy opening adjustments with no transactions)
            if (custDeliveries.isEmpty() && custPayments.isEmpty()) return@forEach

            val totalBills = custDeliveries.sumOf { it.totalAmount }
            val totalPaymentsSettled = custPayments.sumOf { it.totalSettled }
            val expectedBalance = customer.openingBalance + totalBills - totalPaymentsSettled
            val diff = customer.currentBalance - expectedBalance

            if (abs(diff) >= 2.0) {
                out += AiAlertItem(
                    id = "acc_ledger_mismatch_${customer.id}_${diff.roundToInt()}",
                    ruleKey = "customer_ledger_mismatch",
                    role = AiRole.ACCOUNTANT,
                    severity = AiAlertSeverity.AUDIT_WARNING,
                    targetType = AiTargetType.CUSTOMER,
                    targetId = customer.id,
                    targetLabel = customer.name,
                    titleEn = "Customer Ledger Math Mismatch",
                    titleRomanUrdu = "${customer.name} ke khata hisaab mein farq hai",
                    messageEn = "Opening (${customer.openingBalance.toInt()}) + Bills (${totalBills.toInt()}) - Payments (${totalPaymentsSettled.toInt()}) = Rs. ${expectedBalance.toInt()}, but Current Balance shows Rs. ${customer.currentBalance.toInt()} (Diff: Rs. ${diff.roundToInt()}).",
                    messageRomanUrdu = "Opening (${customer.openingBalance.toInt()}) + Total Bills (${totalBills.toInt()}) - Wasooli (${totalPaymentsSettled.toInt()}) = Rs. ${expectedBalance.toInt()} banta hai, magar Current Balance Rs. ${customer.currentBalance.toInt()} show ho raha hai (Farq: Rs. ${diff.roundToInt()}).",
                    suggestionEn = "Open customer ledger and check edited deliveries, manual balance edits, or unlinked spot payments.",
                    suggestionRomanUrdu = "Customer ka khata khol kar edited deliveries ya payments verify karein.",
                    metricsSummary = "Expected: Rs. ${expectedBalance.toInt()} • Saved: Rs. ${customer.currentBalance.toInt()}"
                )
            }
        }
    }

    // =========================================================================
    // 2. AUDITOR ROLE (Operational Leaks & Technical Bug Detector)
    // =========================================================================
    private fun evaluateAuditorRules(input: EvaluationInput, out: MutableList<AiAlertItem>) {
        // 2A. Inventory & Production Leaks — Bottles
        val sizeById = input.bottleSizes.associateBy { it.id }
        val purchasesBySize = input.bottlePurchases.groupBy { it.bottleSizeId }
        val refillsBySize = input.bottleRefills.groupBy { it.bottleSizeId }
        val issuesBySize = input.bottleIssueSales.groupBy { it.bottleSizeId }

        input.inventory.forEach { inv ->
            val size = sizeById[inv.bottleSizeId]
            val opening = size?.openingStock ?: 0
            val purchasedHistory = purchasesBySize[inv.bottleSizeId].orEmpty().sumOf { it.quantity }
            val totalPurchasedEffective = maxOf(inv.totalPurchased, purchasedHistory)
            val totalAvailableSupply = opening + totalPurchasedEffective
            val totalRefilled = refillsBySize[inv.bottleSizeId].orEmpty().sumOf { it.quantityFilled }
            val issuedHistory = issuesBySize[inv.bottleSizeId].orEmpty().sumOf { it.quantity }
            val totalIssuedEffective = maxOf(inv.totalIssuedOrSold, issuedHistory)

            // Negative stock bug
            if (inv.atPlantFull < 0 || inv.atPlantEmpty < 0 || inv.inUse < 0) {
                out += AiAlertItem(
                    id = "aud_neg_bottle_stock_${inv.bottleSizeId}",
                    ruleKey = "negative_bottle_stock",
                    role = AiRole.AUDITOR,
                    severity = AiAlertSeverity.CRITICAL,
                    targetType = AiTargetType.INVENTORY_BOTTLE,
                    targetId = inv.bottleSizeId,
                    targetLabel = inv.sizeName.ifBlank { size?.name ?: inv.bottleSizeId },
                    titleEn = "Negative Bottle Stock Detected",
                    titleRomanUrdu = "${inv.sizeName} ka stock minus (negative) ho gaya hai",
                    messageEn = "Full: ${inv.atPlantFull}, Empty: ${inv.atPlantEmpty}, In Use: ${inv.inUse}. Negative inventory indicates missing purchase/refill entries or a stock leak.",
                    messageRomanUrdu = "Full: ${inv.atPlantFull}, Empty: ${inv.atPlantEmpty}, In Use: ${inv.inUse}. Stock minus hona missing purchase ya inventory leak ki nishandahi karta hai.",
                    suggestionEn = "Audit bottle purchases, refills, and deliveries for this size.",
                    suggestionRomanUrdu = "Is bottle size ki purchases, refill batches aur deliveries check karein.",
                    fixActionType = AiFixActionType.OPEN_INVENTORY,
                    fixLabelEn = "Check Stock",
                    fixLabelRomanUrdu = "Stock Check Karein"
                )
            }

            // Distinguish Reusable / Multiple-Time bottles (e.g., 19L, 12L) from Single-Use / One-Time bottles (500ml, 1.5L).
            // Reusable bottles are returned and refilled/delivered hundreds of times from a fixed pool (e.g. 50 purchased -> 200+ refills is 100% normal!).
            val isReusableBottle = size != null && (
                size.usageType == BottleUsageType.MULTIPLE_TIME ||
                    size.isReturnableBottle ||
                    size.capacityLitres >= 10.0
                )
            val isOneTime = !isReusableBottle

            // Cumulative Issued > Purchased & Cumulative Produced > Purchased apply ONLY to One-Time / Single-Use bottles
            if (isOneTime && totalAvailableSupply > 0) {
                // Physical issued quantity exceeding purchased + opening stock (catches 5,000 purchased vs 6,000 issued)
                if (totalIssuedEffective > totalAvailableSupply) {
                    out += AiAlertItem(
                        id = "aud_bottle_over_issued_${inv.bottleSizeId}_$totalIssuedEffective",
                        ruleKey = "issued_exceeds_purchased",
                        role = AiRole.AUDITOR,
                        severity = AiAlertSeverity.CRITICAL,
                        targetType = AiTargetType.INVENTORY_BOTTLE,
                        targetId = inv.bottleSizeId,
                        targetLabel = inv.sizeName.ifBlank { size?.name ?: inv.bottleSizeId },
                        titleEn = "Stock Leak: Issued Exceeds Purchased",
                        titleRomanUrdu = "Stock Leak: ${inv.sizeName} khareed se zyada issue/sale ho gayi",
                        messageEn = "Total purchased/opening is $totalAvailableSupply, but $totalIssuedEffective single-use units were issued/sold (${totalIssuedEffective - totalAvailableSupply} unaccounted).",
                        messageRomanUrdu = "Total purchase/opening $totalAvailableSupply hai, lekin $totalIssuedEffective single-use bottles issue/sale ho chuki hain (${totalIssuedEffective - totalAvailableSupply} ka hisaab nahi mil raha).",
                        suggestionEn = "Record missing empty bottle purchases or audit incorrect issue/delivery quantities.",
                        suggestionRomanUrdu = "Missing purchase entry add karein ya issue/deliveries ki quantity audit karein.",
                        fixActionType = AiFixActionType.OPEN_INVENTORY,
                        fixLabelEn = "Audit Stock",
                        fixLabelRomanUrdu = "Stock Audit Karein",
                        metricsSummary = "Available: $totalAvailableSupply • Issued: $totalIssuedEffective"
                    )
                }

                if (totalRefilled > totalAvailableSupply) {
                    out += AiAlertItem(
                        id = "aud_prod_exceeds_stock_${inv.bottleSizeId}_$totalRefilled",
                        ruleKey = "production_exceeds_stock",
                        role = AiRole.AUDITOR,
                        severity = AiAlertSeverity.CRITICAL,
                        targetType = AiTargetType.INVENTORY_BOTTLE,
                        targetId = inv.bottleSizeId,
                        targetLabel = inv.sizeName,
                        titleEn = "Production Leak: Produced > Available Stock",
                        titleRomanUrdu = "Production Leak: ${inv.sizeName} ki production available stock se zyada hai",
                        messageEn = "$totalRefilled single-use bottles produced/refilled, exceeding total purchased/opening supply of $totalAvailableSupply.",
                        messageRomanUrdu = "$totalRefilled single-use bottles ki production log hui hai jabke total purchased/opening stock sirf $totalAvailableSupply hai.",
                        suggestionEn = "Verify refill batches and empty bottle issue logs immediately.",
                        suggestionRomanUrdu = "Refill batch entries aur RO plant issue record foran verify karein.",
                        fixActionType = AiFixActionType.OPEN_INVENTORY,
                        fixLabelEn = "Inspect Production",
                        fixLabelRomanUrdu = "Production Check Karein",
                        metricsSummary = "Purchased: $totalAvailableSupply • Produced: $totalRefilled"
                    )
                }

                // Production logged without any material/empty bottle issue to plant
                val noIssueLogged = (totalIssuedEffective == 0 && inv.inUse == 0) ||
                    (inv.inUse == 0 && inv.atPlantEmpty >= totalPurchasedEffective && totalPurchasedEffective > 0)
                if (totalRefilled > 0 && noIssueLogged) {
                    out += AiAlertItem(
                        id = "aud_prod_without_issue_${inv.bottleSizeId}_$totalRefilled",
                        ruleKey = "production_without_issue",
                        role = AiRole.AUDITOR,
                        severity = AiAlertSeverity.CRITICAL,
                        targetType = AiTargetType.INVENTORY_BOTTLE,
                        targetId = inv.bottleSizeId,
                        targetLabel = inv.sizeName,
                        titleEn = "Production Logged Without Empty Issue",
                        titleRomanUrdu = "Bina material/empty issue kiye production log hui hai",
                        messageEn = "$totalRefilled units of ${inv.sizeName} were produced while 0 empty bottles were issued from $totalAvailableSupply available stock.",
                        messageRomanUrdu = "${inv.sizeName} ki $totalRefilled units produce hui hain jabke $totalAvailableSupply stock mein se 0 empty bottles issue hui thin.",
                        suggestionEn = "Always issue empty bottles to RO Plant before logging a production batch.",
                        suggestionRomanUrdu = "Production batch se pehle empty bottles ko RO Plant par issue karna yaqeeni banayein."
                    )
                }
            }
        }

        // 2A-2. Inventory Leaks — Factory Materials (Purchased + Opening vs Issued)
        val matTxByMat = input.materialTransactions.groupBy { it.materialId }
        input.factoryMaterials.forEach { mat ->
            val txs = matTxByMat[mat.id].orEmpty()
            val totalPurchased = mat.openingStock + txs.filter { it.actionType == MaterialActionType.REFILL }.sumOf { it.quantity }
            val totalIssued = txs.filter { it.actionType == MaterialActionType.ISSUE }.sumOf { it.quantity }

            if (mat.currentStock < 0.0) {
                out += AiAlertItem(
                    id = "aud_neg_mat_${mat.id}",
                    ruleKey = "negative_material_stock",
                    role = AiRole.AUDITOR,
                    severity = AiAlertSeverity.CRITICAL,
                    targetType = AiTargetType.INVENTORY_MATERIAL,
                    targetId = mat.id,
                    targetLabel = mat.name,
                    titleEn = "Negative Material Stock",
                    titleRomanUrdu = "${mat.name} ka stock minus ho gaya hai",
                    messageEn = "Current stock for ${mat.name} is ${mat.currentStock} ${mat.uom}.",
                    messageRomanUrdu = "${mat.name} ka mojooda stock ${mat.currentStock} ${mat.uom} (minus) dikh raha hai.",
                    suggestionEn = "Check missing material purchases or erroneous issue entries.",
                    suggestionRomanUrdu = "Missing purchase bill add karein ya material issue entry durust karein.",
                    fixActionType = AiFixActionType.OPEN_INVENTORY,
                    fixLabelEn = "Fix Material Stock",
                    fixLabelRomanUrdu = "Material Stock Check"
                )
            } else if (totalPurchased > 0.0 && totalIssued > totalPurchased + 0.01) {
                out += AiAlertItem(
                    id = "aud_mat_over_issued_${mat.id}_${totalIssued.toInt()}",
                    ruleKey = "material_issued_exceeds_purchased",
                    role = AiRole.AUDITOR,
                    severity = AiAlertSeverity.CRITICAL,
                    targetType = AiTargetType.INVENTORY_MATERIAL,
                    targetId = mat.id,
                    targetLabel = mat.name,
                    titleEn = "Material Leak: Issued > Purchased",
                    titleRomanUrdu = "Material Leak: ${mat.name} khareed se zyada issue ho gaya",
                    messageEn = "${totalIssued.toInt()} ${mat.uom} issued vs ${totalPurchased.toInt()} ${mat.uom} purchased/opening (${(totalIssued - totalPurchased).toInt()} over-issued).",
                    messageRomanUrdu = "${mat.name} ka ${totalIssued.toInt()} ${mat.uom} issue hua hai jabke total purchase/opening sirf ${totalPurchased.toInt()} ${mat.uom} hai.",
                    suggestionEn = "Verify unrecorded supplier invoices or duplicate material issues.",
                    suggestionRomanUrdu = "Unrecorded purchase invoice check karein ya duplicate issue entry hatayein.",
                    fixActionType = AiFixActionType.OPEN_INVENTORY,
                    fixLabelEn = "Audit Material",
                    fixLabelRomanUrdu = "Material Audit",
                    metricsSummary = "Purchased: ${totalPurchased.toInt()} • Issued: ${totalIssued.toInt()}"
                )
            }
        }

        // 2B. Technical / Billing Bug Check: Customer Rate Mismatch + Line Math + NaN/Zero/Negative Bills
        input.deliveries.filter { it.status != DeliveryStatus.CANCELLED }.forEach { del ->
            // NaN / Negative / Zero-rate check
            val hasNanOrNegative = del.totalAmount.isNaN() || del.subtotal.isNaN() ||
                del.totalAmount < 0.0 || del.items.any { it.unitPrice.isNaN() || it.lineTotal.isNaN() || it.unitPrice <= 0.0 || it.quantity <= 0 }
            if (hasNanOrNegative) {
                out += AiAlertItem(
                    id = "aud_invalid_bill_${del.id}",
                    ruleKey = "invalid_or_zero_rate_bill",
                    role = AiRole.AUDITOR,
                    severity = AiAlertSeverity.CRITICAL,
                    targetType = AiTargetType.DELIVERY,
                    targetId = del.id,
                    targetLabel = "${del.deliveryNumber} • ${del.customerName}",
                    titleEn = "CRITICAL: Zero/Negative/NaN Delivery Bill",
                    titleRomanUrdu = "CRITICAL Bug: ${del.deliveryNumber} ka rate ya bill ghalat (0 / Negative / NaN)",
                    messageEn = "Delivery ${del.deliveryNumber} (${del.customerName}) has invalid rate, quantity, or bill amount (Total: Rs. ${if (del.totalAmount.isNaN()) "NaN" else del.totalAmount.toInt().toString()}).",
                    messageRomanUrdu = "Delivery ${del.deliveryNumber} (${del.customerName}) mein zero/negative rate ya ghalat bill total aa raha hai.",
                    suggestionEn = "Recompute bill total using saved customer rates immediately.",
                    suggestionRomanUrdu = "Customer ke saved rate ke mutabiq is bill ko foran theek karein.",
                    fixActionType = AiFixActionType.FIX_DELIVERY_RATE_AND_TOTAL,
                    fixLabelEn = "Auto-Fix Bill",
                    fixLabelRomanUrdu = "Bill Theek Karein"
                )
            }

            // Line item math & grand total check: displayed rate * qty == lineTotal, sum + charges - discount == totalAmount
            if (del.items.isNotEmpty() && !hasNanOrNegative) {
                val expectedSubtotal = del.items.sumOf { it.quantity * it.unitPrice }
                val expectedTotal = (expectedSubtotal + del.deliveryCharges - del.discount).coerceAtLeast(0.0)
                val lineMismatch = del.items.any { abs((it.quantity * it.unitPrice) - it.lineTotal) >= 1.0 }
                if (lineMismatch || abs(expectedTotal - del.totalAmount) >= 1.0) {
                    out += AiAlertItem(
                        id = "aud_math_bug_${del.id}_${expectedTotal.toInt()}",
                        ruleKey = "delivery_bill_math_mismatch",
                        role = AiRole.AUDITOR,
                        severity = AiAlertSeverity.CRITICAL,
                        targetType = AiTargetType.DELIVERY,
                        targetId = del.id,
                        targetLabel = "${del.deliveryNumber} • ${del.customerName}",
                        titleEn = "CRITICAL: Rate × Qty ≠ Bill Total",
                        titleRomanUrdu = "CRITICAL Bug: Rate × Bottles bill total se match nahi kar raha",
                        messageEn = "Calculated total is Rs. ${expectedTotal.toInt()} (Subtotal ${expectedSubtotal.toInt()} + Charges ${del.deliveryCharges.toInt()} - Disc ${del.discount.toInt()}), but bill shows Rs. ${del.totalAmount.toInt()}.",
                        messageRomanUrdu = "Hisaab ke mutabiq bill Rs. ${expectedTotal.toInt()} banta hai, magar delivery par Rs. ${del.totalAmount.toInt()} save hai.",
                        suggestionEn = "Recompute delivery line totals and grand total.",
                        suggestionRomanUrdu = "1-click se delivery ka subtotal aur grand total recalculate kar dein.",
                        fixActionType = AiFixActionType.RECOMPUTE_DELIVERY_TOTAL,
                        fixLabelEn = "Recalculate Total",
                        fixLabelRomanUrdu = "Total Theek Karein",
                        metricsSummary = "Calc: Rs. ${expectedTotal.toInt()} • Saved: Rs. ${del.totalAmount.toInt()}"
                    )
                }

                // Compare applied delivery rate vs customer's saved rate effective on delivery date
                // Note: Skip closed old paid invoices unless mismatch is on recent/open deliveries
                val isClosedPaid = del.paymentCollected + 0.01 >= del.totalAmount && del.totalAmount > 0.0
                val isRecent = daysBetween(del.date, input.todayDateStr) <= 7
                if (!isClosedPaid || isRecent) {
                    val mismatches = del.items.mapNotNull { item ->
                        val lookupKey = item.variantId.ifBlank { item.bottleSizeId }
                        val savedRate = input.resolveCustomerRateForDate(del.customerId, lookupKey, del.date)
                        if (savedRate > 0.0 && abs(savedRate - item.unitPrice) >= 1.0) {
                            "${item.bottleName}: applied Rs.${item.unitPrice.toInt()} vs saved Rs.${savedRate.toInt()}"
                        } else null
                    }
                    if (mismatches.isNotEmpty()) {
                        out += AiAlertItem(
                            id = "aud_rate_bug_${del.id}_${mismatches.joinToString().hashCode()}",
                            ruleKey = "customer_rate_mismatch",
                            role = AiRole.AUDITOR,
                            severity = AiAlertSeverity.CRITICAL,
                            targetType = AiTargetType.DELIVERY,
                            targetId = del.id,
                            targetLabel = "${del.deliveryNumber} • ${del.customerName}",
                            titleEn = "CRITICAL: Stale/Wrong Customer Rate Applied",
                            titleRomanUrdu = "CRITICAL Bug: ${del.customerName} par ghalat/purana rate lag gaya",
                            messageEn = "Rate mismatch on ${del.deliveryNumber}: ${mismatches.joinToString("; ")}.",
                            messageRomanUrdu = "Delivery ${del.deliveryNumber} par saved customer rate apply nahi hua: ${mismatches.joinToString("; ")}.",
                            suggestionEn = if (!isClosedPaid) "Apply the saved customer rate to this open delivery (old closed invoices remain untouched)." else "Review this recent paid delivery to confirm if the rate override was intentional.",
                            suggestionRomanUrdu = if (!isClosedPaid) "1-click se is open delivery par sahi saved customer rate apply kar dein (purani closed invoices change nahi hongi)." else "Check karein ke is recent paid delivery par kam/zyada rate jaan boojh kar diya gaya tha ya ghalti se.",
                            fixActionType = if (!isClosedPaid) AiFixActionType.FIX_DELIVERY_RATE_AND_TOTAL else AiFixActionType.NONE,
                            fixLabelEn = "Apply Saved Rate",
                            fixLabelRomanUrdu = "Sahi Rate Lagayein",
                            metricsSummary = mismatches.first()
                        )
                    }
                }
            }
        }

        // 2C. Duplicate Entry Detection (Deliveries, Expenses, Payments)
        // Duplicate deliveries: same customer + date + totalAmount + totalFullDelivered
        input.deliveries
            .filter { it.status != DeliveryStatus.CANCELLED }
            .groupBy { Triple(it.customerId, it.date, "${it.totalAmount.toInt()}_${it.totalFullDelivered}") }
            .values
            .filter { it.size > 1 }
            .forEach { dupGroup ->
                dupGroup.drop(1).forEach { dup ->
                    out += AiAlertItem(
                        id = "aud_dup_del_${dup.id}",
                        ruleKey = "duplicate_delivery",
                        role = AiRole.AUDITOR,
                        severity = AiAlertSeverity.AUDIT_WARNING,
                        targetType = AiTargetType.DELIVERY,
                        targetId = dup.id,
                        targetLabel = "${dup.deliveryNumber} • ${dup.customerName}",
                        titleEn = "Possible Duplicate Delivery",
                        titleRomanUrdu = "Mumkina Duplicate Delivery (${dup.deliveryNumber})",
                        messageEn = "Found ${dupGroup.size} identical deliveries for ${dup.customerName} on ${dup.date} (${dup.totalFullDelivered} units, Rs. ${dup.totalAmount.toInt()}).",
                        messageRomanUrdu = "${dup.date} ko ${dup.customerName} ke naam par ${dupGroup.size} aik jaisi deliveries (${dup.totalFullDelivered} units, Rs. ${dup.totalAmount.toInt()}) darj hain.",
                        suggestionEn = "Check if this delivery was entered twice by mistake, or mark as allowed if intentional.",
                        suggestionRomanUrdu = "Check karein ke ghalti se double entry to nahi hui; agar sahi hai to 'Always Allow' kar dein."
                    )
                }
            }

        // Duplicate expenses: same date + category + amount + normalized description + payee/staff
        input.expenses
            .groupBy {
                Triple(
                    it.date,
                    "${it.categoryName.lowercase()}_${it.payee.trim().lowercase()}_${it.staffMemberId}",
                    "${it.amount.toInt()}_${it.description.trim().lowercase()}"
                )
            }
            .values
            .filter { it.size > 1 }
            .forEach { dupGroup ->
                dupGroup.drop(1).forEach { dup ->
                    out += AiAlertItem(
                        id = "aud_dup_exp_${dup.id}",
                        ruleKey = "duplicate_expense",
                        role = AiRole.AUDITOR,
                        severity = AiAlertSeverity.AUDIT_WARNING,
                        targetType = AiTargetType.EXPENSE,
                        targetId = dup.id,
                        targetLabel = "${dup.voucherNumber} • ${dup.description.ifBlank { dup.categoryName }}",
                        titleEn = "Possible Duplicate Expense",
                        titleRomanUrdu = "Mumkina Duplicate Expense (${dup.voucherNumber})",
                        messageEn = "Found ${dupGroup.size} identical expenses on ${dup.date} for ${dup.categoryName} (Rs. ${dup.amount.toInt()}).",
                        messageRomanUrdu = "${dup.date} ko ${dup.categoryName} mein Rs. ${dup.amount.toInt()} ki ${dupGroup.size} aik jaisi entries hain.",
                        suggestionEn = "Delete the extra entry if duplicated, or click Always Allow if two separate bills were paid.",
                        suggestionRomanUrdu = "Agar ghalti se double entry hai to extra delete karein, warna 'Always Allow' dabayein."
                    )
                }
            }

        // Duplicate payments: same customer + date + amount
        input.payments
            .filter { it.amount > 0.0 }
            .groupBy { Triple(it.customerId, it.date, it.amount.toInt()) }
            .values
            .filter { it.size > 1 }
            .forEach { dupGroup ->
                dupGroup.drop(1).forEach { dup ->
                    out += AiAlertItem(
                        id = "aud_dup_pay_${dup.id}",
                        ruleKey = "duplicate_payment",
                        role = AiRole.AUDITOR,
                        severity = AiAlertSeverity.AUDIT_WARNING,
                        targetType = AiTargetType.PAYMENT,
                        targetId = dup.id,
                        targetLabel = "${dup.receiptNumber} • ${dup.customerName}",
                        titleEn = "Possible Duplicate Payment",
                        titleRomanUrdu = "Mumkina Duplicate Wasooli (${dup.receiptNumber})",
                        messageEn = "${dupGroup.size} payments of Rs. ${dup.amount.toInt()} recorded for ${dup.customerName} on ${dup.date}.",
                        messageRomanUrdu = "${dup.date} ko ${dup.customerName} ki Rs. ${dup.amount.toInt()} ki ${dupGroup.size} aik jaisi wasooliyan darj hain.",
                        suggestionEn = "Confirm whether two separate payments were received on the same day.",
                        suggestionRomanUrdu = "Tasdeeq karein ke aik hi din 2 alag wasooliyan hui thin ya double entry hai."
                    )
                }
            }

        // 2D. Sudden Unexplained Expense Spikes (> 2.5x category average when >= 3 entries exist)
        input.expenses
            .filter { it.amount > 0.0 }
            .groupBy { it.categoryName.ifBlank { "General" } }
            .forEach { (catName, list) ->
                if (list.size >= 3) {
                    val avg = list.map { it.amount }.average()
                    if (avg >= 200.0) {
                        list.filter { it.amount >= avg * 2.5 && (it.amount - avg) >= 1000.0 }.forEach { spike ->
                            val ratio = String.format(Locale.US, "%.1f", spike.amount / avg)
                            out += AiAlertItem(
                                id = "aud_exp_spike_${spike.id}",
                                ruleKey = "expense_spike",
                                role = AiRole.AUDITOR,
                                severity = AiAlertSeverity.AUDIT_WARNING,
                                targetType = AiTargetType.EXPENSE,
                                targetId = spike.id,
                                targetLabel = "${spike.voucherNumber} • $catName",
                                titleEn = "Unusual Expense Spike (${ratio}x Avg)",
                                titleRomanUrdu = "Kharchay mein achanak izafa (${ratio}x aam average se zyada)",
                                messageEn = "\"${spike.description.ifBlank { catName }}\" is Rs. ${spike.amount.toInt()}, which is ${ratio}x the normal average (Rs. ${avg.toInt()}) for $catName.",
                                messageRomanUrdu = "$catName mein Rs. ${spike.amount.toInt()} ka kharcha aam average (Rs. ${avg.toInt()}) se ${ratio} guna zyada hai.",
                                suggestionEn = "Double-check bill amount, extra zero typo, or verify receipt.",
                                suggestionRomanUrdu = "Bill amount check karein kahin extra zero to nahi lag gaya ya raseed verify karein.",
                                metricsSummary = "Rs. ${spike.amount.toInt()} vs Avg Rs. ${avg.toInt()}"
                            )
                        }
                    }
                }
            }
    }

    // =========================================================================
    // 3. MANAGER ROLE (Low Stock, Smart Udhaar Recovery, Inactive Customers)
    // =========================================================================
    private fun evaluateManagerRules(input: EvaluationInput, out: MutableList<AiAlertItem>) {
        val settings = input.settings
        val today = input.todayDateStr

        // 3A. Low Stock Alerts — Bottles (skip inactive sizes)
        val sizeActiveMap = input.bottleSizes.associate { it.id to it.active }
        input.inventory.forEach { inv ->
            if (sizeActiveMap[inv.bottleSizeId] == false) return@forEach
            val plantStock = inv.atPlantFull + inv.atPlantEmpty
            if (plantStock in 0..settings.lowStockThresholdBottles) {
                out += AiAlertItem(
                    id = "mgr_low_bottle_${inv.bottleSizeId}",
                    ruleKey = "low_bottle_stock",
                    role = AiRole.MANAGER,
                    severity = if (plantStock <= settings.lowStockThresholdBottles / 2) AiAlertSeverity.AUDIT_WARNING else AiAlertSeverity.SUGGESTION,
                    targetType = AiTargetType.INVENTORY_BOTTLE,
                    targetId = inv.bottleSizeId,
                    targetLabel = inv.sizeName,
                    titleEn = "Low Bottle Stock: ${inv.sizeName}",
                    titleRomanUrdu = "Stock Kam Hai: ${inv.sizeName} (sirf $plantStock baqi)",
                    messageEn = "${inv.sizeName} has only $plantStock bottles at plant (Full: ${inv.atPlantFull}, Empty: ${inv.atPlantEmpty}), below reorder level of ${settings.lowStockThresholdBottles}.",
                    messageRomanUrdu = "${inv.sizeName} ka plant stock sirf $plantStock reh gaya hai (Full: ${inv.atPlantFull}, Empty: ${inv.atPlantEmpty}), jo reorder limit (${settings.lowStockThresholdBottles}) se kam hai.",
                    suggestionEn = "Schedule refilling or purchase new empty stock before deliveries run short.",
                    suggestionRomanUrdu = "Delivery rukne se pehle nayi bottles order ya refill batch start karwayein.",
                    fixActionType = AiFixActionType.OPEN_INVENTORY,
                    fixLabelEn = "Manage Stock",
                    fixLabelRomanUrdu = "Stock Kholen",
                    metricsSummary = "Plant Stock: $plantStock / Limit: ${settings.lowStockThresholdBottles}"
                )
            }
        }

        // 3A-2. Low Stock Alerts — Factory Materials
        input.factoryMaterials.filter { it.active }.forEach { mat ->
            val threshold = if (mat.minStockLevel > 0.0) mat.minStockLevel else settings.lowStockThresholdMaterial.toDouble()
            if (mat.currentStock >= 0.0 && mat.currentStock <= threshold) {
                out += AiAlertItem(
                    id = "mgr_low_mat_${mat.id}",
                    ruleKey = "low_material_stock",
                    role = AiRole.MANAGER,
                    severity = if (mat.currentStock <= threshold * 0.5) AiAlertSeverity.AUDIT_WARNING else AiAlertSeverity.SUGGESTION,
                    targetType = AiTargetType.INVENTORY_MATERIAL,
                    targetId = mat.id,
                    targetLabel = mat.name,
                    titleEn = "Low Material Stock: ${mat.name}",
                    titleRomanUrdu = "Material Kam Hai: ${mat.name} (${mat.currentStock.toInt()} ${mat.uom})",
                    messageEn = "${mat.name} is down to ${mat.currentStock.toInt()} ${mat.uom} (Reorder level: ${threshold.toInt()} ${mat.uom}).",
                    messageRomanUrdu = "${mat.name} ka stock sirf ${mat.currentStock.toInt()} ${mat.uom} reh gaya hai (Reorder limit: ${threshold.toInt()} ${mat.uom}).",
                    suggestionEn = "Order ${mat.name} from ${mat.supplierName.ifBlank { "supplier" }} before production stops.",
                    suggestionRomanUrdu = "Production rukne se pehle ${mat.supplierName.ifBlank { "supplier" }} se ${mat.name} mangwa lein.",
                    fixActionType = AiFixActionType.OPEN_INVENTORY,
                    fixLabelEn = "Restock Item",
                    fixLabelRomanUrdu = "Stock Bharayein",
                    metricsSummary = "${mat.currentStock.toInt()} / ${threshold.toInt()} ${mat.uom}"
                )
            }
        }

        // 3B. Smart Credit (Udhaar) Recovery Tracker
        val paymentsByCust = input.payments.groupBy { it.customerId }
        val deliveriesByCust = input.deliveries
            .filter { it.status != DeliveryStatus.CANCELLED }
            .groupBy { it.customerId }
        val cycleOverrideByCust = settings.customerCycleOverrides.associateBy { it.customerId }

        input.customers.filter { it.active }.forEach { customer ->
            val custPayments = paymentsByCust[customer.id].orEmpty()
                .filter { it.totalSettled > 0.0 && it.date.isNotBlank() }
                .sortedBy { it.date }
            val custDeliveries = deliveriesByCust[customer.id].orEmpty()
                .filter { it.date.isNotBlank() }
                .sortedBy { it.date }

            // Compute unpaid balance (customer.currentBalance)
            if (customer.currentBalance >= 10.0) {
                val overrideDays = cycleOverrideByCust[customer.id]?.cycleDays
                val learnedCycleDays = overrideDays ?: computeAverageIntervalDays(custPayments.map { it.date }) ?: when (customer.paymentCycle) {
                    PaymentCycle.DAILY -> 1
                    PaymentCycle.WEEKLY -> 7
                    PaymentCycle.MONTHLY -> 30
                    else -> settings.defaultUdhaarGraceDays.coerceAtLeast(1)
                }

                val lastPaymentDate = custPayments.lastOrNull()?.date
                val referenceDate = lastPaymentDate
                    ?: custDeliveries.firstOrNull { it.paymentCollected + 0.01 < it.totalAmount }?.date
                    ?: custDeliveries.lastOrNull()?.date
                val daysElapsed = if (referenceDate != null) daysBetween(referenceDate, today) else 0

                if (daysElapsed >= learnedCycleDays && daysElapsed > 0) {
                    val daysOverdue = (daysElapsed - learnedCycleDays).coerceAtLeast(0)
                    val lastPayTextEn = lastPaymentDate ?: "No payment yet"
                    val lastPayTextUr = lastPaymentDate ?: "Abhi tak koi wasooli nahi"
                    val overdueTextEn = if (daysOverdue == 0) "Due today" else "$daysOverdue days overdue"
                    val overdueTextUr = if (daysOverdue == 0) "Aaj wasooli ka din hai" else "$daysOverdue din late ho chuke hain"

                    out += AiAlertItem(
                        id = "mgr_udhaar_${customer.id}_${learnedCycleDays}",
                        ruleKey = "smart_udhaar_reminder",
                        role = AiRole.MANAGER,
                        severity = if (daysOverdue >= 5) AiAlertSeverity.AUDIT_WARNING else AiAlertSeverity.SUGGESTION,
                        targetType = AiTargetType.CUSTOMER,
                        targetId = customer.id,
                        targetLabel = customer.name,
                        titleEn = "Udhaar Recovery Due: ${customer.name}",
                        titleRomanUrdu = "Udhaar Wasooli Yaad-Dahani: ${customer.name}",
                        messageEn = "Unpaid balance: Rs. ${customer.currentBalance.toInt()} • Last payment: $lastPayTextEn • Avg cycle: ${learnedCycleDays}d • $overdueTextEn.",
                        messageRomanUrdu = "Baqi Udhaar: Rs. ${customer.currentBalance.toInt()} • Aakhri wasooli: $lastPayTextUr • Aam cycle: har $learnedCycleDays din • $overdueTextUr.",
                        suggestionEn = "Follow up for Rs. ${customer.currentBalance.toInt()} collection or record payment now.",
                        suggestionRomanUrdu = "${customer.name} se Rs. ${customer.currentBalance.toInt()} ki wasooli ka follow-up karein ya payment receive karein.",
                        fixActionType = AiFixActionType.OPEN_RECEIVE_PAYMENT,
                        fixLabelEn = "Receive Payment",
                        fixLabelRomanUrdu = "Wasooli Karein",
                        fixPayload = customer.id,
                        metricsSummary = "Due: Rs. ${customer.currentBalance.toInt()} • Cycle: ${learnedCycleDays}d • Overdue: ${daysOverdue}d"
                    )
                }
            }

            // 3C. Regular Active Customer Suddenly Stopped Ordering
            if (custDeliveries.size >= 3) {
                val avgOrderGap = computeAverageIntervalDays(custDeliveries.map { it.date }) ?: 7
                val lastOrderDate = custDeliveries.last().date
                val daysSinceLastOrder = daysBetween(lastOrderDate, today)
                val silentThreshold = maxOf(avgOrderGap * 2, 10)
                if (daysSinceLastOrder >= silentThreshold) {
                    out += AiAlertItem(
                        id = "mgr_inactive_cust_${customer.id}",
                        ruleKey = "regular_customer_stopped_ordering",
                        role = AiRole.MANAGER,
                        severity = AiAlertSeverity.SUGGESTION,
                        targetType = AiTargetType.CUSTOMER,
                        targetId = customer.id,
                        targetLabel = customer.name,
                        titleEn = "Regular Customer Stopped Ordering",
                        titleRomanUrdu = "Regular Gahak ne order dena band kar diya",
                        messageEn = "${customer.name} usually orders every ~$avgOrderGap days, but hasn't ordered for $daysSinceLastOrder days (last delivery: $lastOrderDate).",
                        messageRomanUrdu = "${customer.name} aam tor par har $avgOrderGap din baad order deta hai, lekin pichle $daysSinceLastOrder din se koi order nahi aaya (aakhri delivery: $lastOrderDate).",
                        suggestionEn = "Check in with ${customer.name} to confirm service satisfaction or take a refill order.",
                        suggestionRomanUrdu = "${customer.name} se rabta karein ke koi masla to nahi aur naya order confirm karein.",
                        metricsSummary = "Avg Gap: ${avgOrderGap}d • Silent: ${daysSinceLastOrder}d"
                    )
                }
            }
        }
    }

    // =========================================================================
    // 4. CEO ROLE (Sales Drop Detection, Cash-Flow & Risk Concentration)
    // =========================================================================
    private fun evaluateCeoRules(input: EvaluationInput, out: MutableList<AiAlertItem>) {
        val today = input.todayDateStr
        val settings = input.settings
        val activeDeliveries = input.deliveries.filter { it.status != DeliveryStatus.CANCELLED && it.date.isNotBlank() }

        // 4A. Sales Drop Detection (Today vs 7-day rolling average)
        val prev7Dates = (1..7).map { offsetDate(today, -it) }.toSet()
        val prev7Deliveries = activeDeliveries.filter { it.date in prev7Dates }
        val prev7DaysWithSales = prev7Deliveries.map { it.date }.distinct().size

        if (prev7DaysWithSales >= 2) {
            val avg7DayRevenue = prev7Deliveries.sumOf { it.totalAmount } / 7.0
            val avg7DayBottles = prev7Deliveries.sumOf { it.totalFullDelivered } / 7.0

            val todayDeliveries = activeDeliveries.filter { it.date == today }
            val todayRevenue = todayDeliveries.sumOf { it.totalAmount }
            val todayBottles = todayDeliveries.sumOf { it.totalFullDelivered }

            // Only compare today's sales against full-day 7-day average after 5:00 PM (17:00) or once today's cash closing is done.
            // Earlier in the day, compare yesterday (skipping closed holidays where yesterday had 0 deliveries & 0 expenses).
            val todayClosed = input.cashClosings.any { it.date == today }
            val compareToday = input.currentHourOfDay >= 17 || todayClosed
            val yesterday = offsetDate(today, -1)
            val yesterdayDeliveries = activeDeliveries.filter { it.date == yesterday }
            val yesterdayHadActivity = yesterdayDeliveries.isNotEmpty() || input.expenses.any { it.date == yesterday }

            val targetDate = if (compareToday) today else yesterday
            val targetRevenue = if (compareToday) todayRevenue else yesterdayDeliveries.sumOf { it.totalAmount }
            val targetBottles = if (compareToday) todayBottles else yesterdayDeliveries.sumOf { it.totalFullDelivered }
            val canEvaluateTarget = compareToday || yesterdayHadActivity

            if (canEvaluateTarget && avg7DayRevenue >= 500.0 && targetRevenue < avg7DayRevenue) {
                val dropPct = (((avg7DayRevenue - targetRevenue) / avg7DayRevenue) * 100.0).roundToInt()
                if (dropPct >= settings.salesDropThresholdPercent) {
                    out += AiAlertItem(
                        id = "ceo_sales_drop_${targetDate}_$dropPct",
                        ruleKey = "sales_drop_vs_7day_avg",
                        role = AiRole.CEO,
                        severity = if (dropPct >= settings.salesDropThresholdPercent + 15) AiAlertSeverity.AUDIT_WARNING else AiAlertSeverity.SUGGESTION,
                        targetType = AiTargetType.GLOBAL,
                        targetId = targetDate,
                        targetLabel = "Sales Trend ($targetDate)",
                        titleEn = "Sales Dropped ${dropPct}% vs 7-Day Avg",
                        titleRomanUrdu = "Sale pichle 7 din ki average se ${dropPct}% kam hai",
                        messageEn = "On $targetDate, sales are Rs. ${targetRevenue.toInt()} ($targetBottles bottles) vs 7-day average of Rs. ${avg7DayRevenue.toInt()} (${avg7DayBottles.toInt()} bottles).",
                        messageRomanUrdu = "$targetDate ko sale Rs. ${targetRevenue.toInt()} ($targetBottles bottles) rahi, jabke 7 din ki average Rs. ${avg7DayRevenue.toInt()} (${avg7DayBottles.toInt()} bottles) hai.",
                        suggestionEn = "Follow up with inactive regular customers and check delivery route coverage.",
                        suggestionRomanUrdu = "Un regular customers ko call karein jinhon ne aaj order nahi kiya aur route coverage check karein.",
                        metricsSummary = "Rs. ${targetRevenue.toInt()} vs 7d Avg Rs. ${avg7DayRevenue.toInt()} (-$dropPct%)"
                    )
                }
            }
        }

        // 4B. Top Leaking Cost Concentration (> 35% of last 30-day expenses in one category)
        val last30Dates = (0..29).map { offsetDate(today, -it) }.toSet()
        val recentExpenses = input.expenses.filter { it.date in last30Dates && it.amount > 0.0 }
        val totalRecentExpenses = recentExpenses.sumOf { it.amount }
        if (recentExpenses.size >= 3 && totalRecentExpenses >= 2000.0) {
            val topCat = recentExpenses
                .groupBy { it.categoryName.ifBlank { "General" } }
                .mapValues { (_, list) -> list.sumOf { it.amount } }
                .maxByOrNull { it.value }
            if (topCat != null) {
                val sharePct = ((topCat.value / totalRecentExpenses) * 100.0).roundToInt()
                if (sharePct >= 40) {
                    out += AiAlertItem(
                        id = "ceo_top_cost_${topCat.key.lowercase()}_$sharePct",
                        ruleKey = "top_cost_concentration",
                        role = AiRole.CEO,
                        severity = AiAlertSeverity.SUGGESTION,
                        targetType = AiTargetType.GLOBAL,
                        targetId = topCat.key,
                        targetLabel = "Cost Trend: ${topCat.key}",
                        titleEn = "Top Cost Leak: ${topCat.key} ($sharePct%)",
                        titleRomanUrdu = "Sab se bara kharcha: ${topCat.key} ($sharePct%)",
                        messageEn = "${topCat.key} accounts for Rs. ${topCat.value.toInt()} ($sharePct% of last 30 days' total Rs. ${totalRecentExpenses.toInt()} expenses).",
                        messageRomanUrdu = "Pichle 30 din mein sirf ${topCat.key} par Rs. ${topCat.value.toInt()} ($sharePct% total kharchay ka) kharch hua hai.",
                        suggestionEn = "Negotiate vendor rates or set a monthly budget cap for ${topCat.key}.",
                        suggestionRomanUrdu = "${topCat.key} par control ke liye vendor rate negotiate karein ya monthly budget fix karein.",
                        metricsSummary = "Rs. ${topCat.value.toInt()} / Rs. ${totalRecentExpenses.toInt()} ($sharePct%)"
                    )
                }
            }
        }

        // 4C. Risky Udhaar Concentration (Single customer holds >= 40% of total receivables when total >= 5000)
        val udhaarCustomers = input.customers.filter { it.currentBalance > 0.0 }.sortedByDescending { it.currentBalance }
        val totalReceivables = udhaarCustomers.sumOf { it.currentBalance }
        if (udhaarCustomers.size >= 2 && totalReceivables >= 5000.0) {
            val topCust = udhaarCustomers.first()
            val sharePct = ((topCust.currentBalance / totalReceivables) * 100.0).roundToInt()
            if (sharePct >= 40) {
                out += AiAlertItem(
                    id = "ceo_udhaar_risk_${topCust.id}_$sharePct",
                    ruleKey = "risky_udhaar_concentration",
                    role = AiRole.CEO,
                    severity = AiAlertSeverity.SUGGESTION,
                    targetType = AiTargetType.CUSTOMER,
                    targetId = topCust.id,
                    targetLabel = topCust.name,
                    titleEn = "High Udhaar Concentration ($sharePct%)",
                    titleRomanUrdu = "Zyada Udhaar Risk: ${topCust.name} ($sharePct%)",
                    messageEn = "${topCust.name} holds Rs. ${topCust.currentBalance.toInt()} ($sharePct% of your total Rs. ${totalReceivables.toInt()} market receivables).",
                    messageRomanUrdu = "Aap ke total market udhaar (Rs. ${totalReceivables.toInt()}) ka $sharePct% (Rs. ${topCust.currentBalance.toInt()}) akelay ${topCust.name} ke paas phansa hua hai.",
                    suggestionEn = "Set a credit limit or schedule partial weekly recovery with ${topCust.name} to protect cash flow.",
                    suggestionRomanUrdu = "Cash flow mehfooz rakhne ke liye ${topCust.name} ki credit limit set karein aur haftawar wasooli shuru karein.",
                    fixActionType = AiFixActionType.OPEN_RECEIVE_PAYMENT,
                    fixLabelEn = "Collect Payment",
                    fixLabelRomanUrdu = "Wasooli Karein",
                    fixPayload = topCust.id,
                    metricsSummary = "Rs. ${topCust.currentBalance.toInt()} / Rs. ${totalReceivables.toInt()} ($sharePct%)"
                )
            }
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================
    private fun containsKeyword(haystack: String, keyword: String): Boolean {
        val kw = keyword.trim().lowercase()
        if (kw.isBlank()) return false
        return if (kw.length <= 3) {
            Regex("\\b${Regex.escape(kw)}\\b").containsMatchIn(haystack)
        } else {
            haystack.contains(kw)
        }
    }

    fun computeAverageIntervalDays(sortedDates: List<String>): Int? {
        val uniqueSorted = sortedDates.distinct().sorted()
        if (uniqueSorted.size < 2) return null
        val gaps = mutableListOf<Int>()
        for (i in 1 until uniqueSorted.size) {
            val d = daysBetween(uniqueSorted[i - 1], uniqueSorted[i])
            if (d in 1..120) gaps += d
        }
        if (gaps.isEmpty()) return null
        return gaps.average().roundToInt().coerceAtLeast(1)
    }

    fun daysBetween(fromDateStr: String, toDateStr: String): Int {
        val from = parseYmd(fromDateStr) ?: return 0
        val to = parseYmd(toDateStr) ?: return 0
        return ((to.time - from.time) / (1000L * 60L * 60L * 24L)).toInt()
    }

    private fun offsetDate(dateStr: String, offsetDays: Int): String {
        val base = parseYmd(dateStr) ?: Date()
        val cal = Calendar.getInstance().apply {
            time = base
            add(Calendar.DAY_OF_YEAR, offsetDays)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun formatHourMinute12h(hour24: Int, minute: Int): String {
        val h24 = hour24.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val amPm = if (h24 >= 12) "PM" else "AM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%02d:%02d %s", h12, m, amPm)
    }

    /**
     * Detects natural-language Roman Urdu or English requests for Today's Summary / Daily Report.
     */
    fun isDailySummaryQuery(question: String): Boolean {
        val q = question.trim().lowercase(Locale.US)
        if (q.isBlank()) return false
        val summaryTriggers = listOf(
            "aaj ki summary", "aj ki summary", "aaj ka summary", "aj ka summary",
            "today summary", "today's summary", "todays summary", "daily summary",
            "aaj ka hisab", "aaj ka hisaab", "aj ka hisab", "aj ka hisaab",
            "aaj ki report", "aj ki report", "today report", "today's report", "daily report",
            "summary do", "summary bhejo", "summary share", "summary batao", "summry"
        )
        return summaryTriggers.any { q.contains(it) } ||
            ((q.contains("summary") || q.contains("report")) && (q.contains("aaj") || q.contains("aj") || q.contains("today") || q.contains("daily")))
    }

    /**
     * Generates a 100% accurate, share-ready Daily Business Summary directly from live plant data.
     */
    fun buildDailySummaryText(
        dateStr: String,
        language: AiLanguage,
        settings: AiSettings,
        deliveries: List<Delivery>,
        payments: List<Payment>,
        expenses: List<Expense>,
        customers: List<Customer>,
        cashClosings: List<CashClosing>,
        todayCashSummary: CashClosingSummary,
        pendingOrdersCount: Int,
        alerts: List<AiAlertItem>,
        currentHourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        currentMinuteOfHour: Int = Calendar.getInstance().get(Calendar.MINUTE),
        includeDeliveries: Boolean = true,
        includePaymentsAndCash: Boolean = true,
        includeExpenses: Boolean = true
    ): String {
        val todayDels = if (includeDeliveries) {
            deliveries.filter { it.date == dateStr && it.status != DeliveryStatus.CANCELLED }
        } else emptyList()
        val todayRev = todayDels.sumOf { it.totalAmount }
        val todayBottles = todayDels.sumOf { it.totalFullDelivered }
        val todayEmptyCollected = todayDels.sumOf { it.totalEmptyCollected }

        val bottlesBySize = todayDels
            .flatMap { it.items }
            .groupBy { it.bottleName.ifBlank { it.bottleSizeId } }
            .mapValues { (_, items) -> items.sumOf { it.quantity } }
            .entries
            .sortedByDescending { it.value }

        val todayPayments = if (includePaymentsAndCash) payments.filter { it.date == dateStr } else emptyList()
        val cashCollected = todayPayments.filter { it.paymentMethod.isCash }.sumOf { it.amount }
        val digitalCollected = todayPayments.filter { !it.paymentMethod.isCash }.sumOf { it.amount }
        val totalCollected = cashCollected + digitalCollected
        val todayCreditCreated = (todayRev - todayDels.sumOf { it.paymentCollected }).coerceAtLeast(0.0)
        val totalMarketUdhaar = if (includePaymentsAndCash) {
            customers.filter { it.active }.sumOf { it.currentBalance.coerceAtLeast(0.0) }
        } else 0.0

        val todayExpenses = if (includeExpenses) expenses.filter { it.date == dateStr } else emptyList()
        val todayOpex = todayExpenses.filter { it.expenseType == ExpenseType.OPEX }.sumOf { it.amount }
        val todayCapex = todayExpenses.filter { it.expenseType == ExpenseType.CAPEX }.sumOf { it.amount }
        val todayTotalExp = todayOpex + todayCapex
        val expByCat = todayExpenses
            .groupBy { it.categoryName.ifBlank { "General" } }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
            .take(5)

        val todayClosing = cashClosings.firstOrNull { it.date == dateStr }
        val pastClosingTime = currentHourOfDay > settings.dailyClosingReminderHour ||
            (currentHourOfDay == settings.dailyClosingReminderHour &&
                currentMinuteOfHour >= settings.dailyClosingReminderMinute)
        val closingTimeLabel = formatHourMinute12h(settings.dailyClosingReminderHour, settings.dailyClosingReminderMinute)

        val netOperational = todayRev - todayOpex
        val auditCount = alerts.count { it.isAuditHighlight }

        return if (language == AiLanguage.ROMAN_URDU) {
            buildString {
                appendLine("*AAB E BARAAN RO WATER PLANT*")
                appendLine("Aaj ki Daily Summary ($dateStr)")
                appendLine("--------------------------------")
                if (includeDeliveries) {
                    appendLine("DELIVERIES & SALE:")
                    appendLine("• Total Deliveries: ${todayDels.size} | Bottles: $todayBottles (Empty Wapas: $todayEmptyCollected)")
                    if (bottlesBySize.isNotEmpty()) {
                        appendLine("• Size Wise: ${bottlesBySize.joinToString(", ") { "${it.key}: ${it.value}" }}")
                    }
                    appendLine("• Total Sale: Rs. ${todayRev.toInt()}")
                    if (pendingOrdersCount > 0) {
                        appendLine("• Pending Orders: $pendingOrdersCount")
                    }
                }
                if (includePaymentsAndCash) {
                    appendLine()
                    appendLine("WASOOLI & UDHAAR:")
                    appendLine("• Cash Wasooli: Rs. ${cashCollected.toInt()} | Bank/Online: Rs. ${digitalCollected.toInt()}")
                    appendLine("• Kul Wasooli: Rs. ${totalCollected.toInt()} | Aaj ka Naya Udhaar: Rs. ${todayCreditCreated.toInt()}")
                    appendLine("• Total Market Udhaar: Rs. ${totalMarketUdhaar.toInt()}")
                }
                if (includeExpenses) {
                    appendLine()
                    appendLine("AAJ KE KHARCHAY (EXPENSES):")
                    appendLine("• Total Expense: Rs. ${todayTotalExp.toInt()} (OPEX: Rs. ${todayOpex.toInt()}, CAPEX: Rs. ${todayCapex.toInt()})")
                    if (expByCat.isNotEmpty()) {
                        appendLine("• Tafseel: ${expByCat.joinToString(", ") { "${it.key}: Rs. ${it.value.toInt()}" }}")
                    }
                }
                if (includePaymentsAndCash) {
                    appendLine()
                    appendLine("CASH & CLOSING STATUS:")
                    appendLine("• Live Cash-in-Hand: Rs. ${todayCashSummary.liveCashInHand.toInt()}")
                    if (includeDeliveries && includeExpenses) {
                        appendLine("• Aaj ka Net (Sale - OPEX): Rs. ${netOperational.toInt()}")
                    }
                    val closingText = when {
                        todayClosing != null -> "Mukammal (Actual: Rs. ${todayClosing.actualClosingCash.toInt()})"
                        pastClosingTime -> "Pending (Closing time $closingTimeLabel guzar chuka hai)"
                        else -> "Abhi waqt baqi hai (Closing time: $closingTimeLabel)"
                    }
                    appendLine("• Cash Closing: $closingText")
                }
                appendLine()
                if (auditCount > 0) {
                    append("AI Notice: $auditCount zaroori audit alert(s) check karne wale hain.")
                } else {
                    append("AI Status: Sab hisaab aur entries smooth chal rahi hain.")
                }
            }.trim()
        } else {
            buildString {
                appendLine("*AAB E BARAAN RO WATER PLANT*")
                appendLine("Daily Summary ($dateStr)")
                appendLine("--------------------------------")
                if (includeDeliveries) {
                    appendLine("DELIVERIES & SALES:")
                    appendLine("• Deliveries: ${todayDels.size} | Units: $todayBottles (Empty Returned: $todayEmptyCollected)")
                    if (bottlesBySize.isNotEmpty()) {
                        appendLine("• By Size: ${bottlesBySize.joinToString(", ") { "${it.key}: ${it.value}" }}")
                    }
                    appendLine("• Total Sales: Rs. ${todayRev.toInt()}")
                    if (pendingOrdersCount > 0) {
                        appendLine("• Pending Orders: $pendingOrdersCount")
                    }
                }
                if (includePaymentsAndCash) {
                    appendLine()
                    appendLine("COLLECTIONS & CREDIT:")
                    appendLine("• Cash: Rs. ${cashCollected.toInt()} | Bank/Online: Rs. ${digitalCollected.toInt()}")
                    appendLine("• Total Collected: Rs. ${totalCollected.toInt()} | New Credit Today: Rs. ${todayCreditCreated.toInt()}")
                    appendLine("• Total Receivables: Rs. ${totalMarketUdhaar.toInt()}")
                }
                if (includeExpenses) {
                    appendLine()
                    appendLine("TODAY'S EXPENSES:")
                    appendLine("• Total: Rs. ${todayTotalExp.toInt()} (OPEX: Rs. ${todayOpex.toInt()}, CAPEX: Rs. ${todayCapex.toInt()})")
                    if (expByCat.isNotEmpty()) {
                        appendLine("• Breakdown: ${expByCat.joinToString(", ") { "${it.key}: Rs. ${it.value.toInt()}" }}")
                    }
                }
                if (includePaymentsAndCash) {
                    appendLine()
                    appendLine("CASH & CLOSING:")
                    appendLine("• Live Cash-in-Hand: Rs. ${todayCashSummary.liveCashInHand.toInt()}")
                    if (includeDeliveries && includeExpenses) {
                        appendLine("• Net Operating (Sales - OPEX): Rs. ${netOperational.toInt()}")
                    }
                    val closingText = when {
                        todayClosing != null -> "Submitted (Actual: Rs. ${todayClosing.actualClosingCash.toInt()})"
                        pastClosingTime -> "Pending (past $closingTimeLabel closing time)"
                        else -> "Not due yet (closing time: $closingTimeLabel)"
                    }
                    appendLine("• Cash Closing: $closingText")
                }
                appendLine()
                if (auditCount > 0) {
                    append("AI Status: $auditCount audit alert(s) need review.")
                } else {
                    append("AI Status: All daily operations look healthy.")
                }
            }.trim()
        }
    }

    /**
     * Smart offline assistant fallback when Offline Mode is active or network is unavailable.
     * Answers everyday plant owner questions (summary, expenses, deliveries, udhaar, stock, cash, alerts) accurately.
     */
    fun answerOfflineAssistantQuery(
        question: String,
        dateStr: String,
        language: AiLanguage,
        settings: AiSettings,
        deliveries: List<Delivery>,
        payments: List<Payment>,
        expenses: List<Expense>,
        customers: List<Customer>,
        inventory: List<BottleInventory>,
        factoryMaterials: List<FactoryMaterial>,
        cashClosings: List<CashClosing>,
        todayCashSummary: CashClosingSummary,
        pendingOrdersCount: Int,
        alerts: List<AiAlertItem>,
        includeCustomers: Boolean = true,
        includeDeliveries: Boolean = true,
        includePaymentsAndCash: Boolean = true,
        includeExpenses: Boolean = true,
        includeInventory: Boolean = true
    ): String {
        val q = question.trim().lowercase(Locale.US)
        if (isDailySummaryQuery(q)) {
            return buildDailySummaryText(
                dateStr = dateStr,
                language = language,
                settings = settings,
                deliveries = deliveries,
                payments = payments,
                expenses = expenses,
                customers = customers,
                cashClosings = cashClosings,
                todayCashSummary = todayCashSummary,
                pendingOrdersCount = pendingOrdersCount,
                alerts = alerts,
                includeDeliveries = includeDeliveries,
                includePaymentsAndCash = includePaymentsAndCash,
                includeExpenses = includeExpenses
            )
        }

        val isUrdu = language == AiLanguage.ROMAN_URDU
        return when {
            q.contains("expense") || q.contains("kharch") || q.contains("cost") || q.contains("bill") -> {
                if (!includeExpenses) return if (isUrdu) "Aap ke account ko Expenses dekhne ki ijazat nahi hai." else "Expenses data is restricted for your role."
                val todayExp = expenses.filter { it.date == dateStr }
                val totalToday = todayExp.sumOf { it.amount }
                val monthKey = dateStr.take(7)
                val monthExp = expenses.filter { it.effectiveAccountingMonth == monthKey }
                val totalMonth = monthExp.sumOf { it.amount }
                val topToday = todayExp.groupBy { it.categoryName.ifBlank { "General" } }
                    .mapValues { (_, l) -> l.sumOf { it.amount } }
                    .entries.sortedByDescending { it.value }.take(4)
                    .joinToString("\n") { "• ${it.key}: Rs. ${it.value.toInt()}" }
                if (isUrdu) {
                    "Aaj ($dateStr) ke kul kharchay: Rs. ${totalToday.toInt()} (${todayExp.size} entries)\n" +
                        (if (topToday.isNotBlank()) "$topToday\n" else "• Aaj koi kharcha darj nahi hua.\n") +
                        "Is mahinay ($monthKey) ke kul kharchay: Rs. ${totalMonth.toInt()}"
                } else {
                    "Today ($dateStr) Expenses: Rs. ${totalToday.toInt()} (${todayExp.size} entries)\n" +
                        (if (topToday.isNotBlank()) "$topToday\n" else "• No expenses recorded today.\n") +
                        "This month ($monthKey) Total: Rs. ${totalMonth.toInt()}"
                }
            }

            q.contains("udhaar") || q.contains("udhar") || q.contains("credit") || q.contains("due") || q.contains("bakaya") || q.contains("wasooli") -> {
                if (!includeCustomers || !includePaymentsAndCash) return if (isUrdu) "Udhaar/Customers data aap ke role ke liye restricted hai." else "Receivables data is restricted for your role."
                val dues = customers.filter { it.active && it.currentBalance > 0.0 }.sortedByDescending { it.currentBalance }
                val totalDue = dues.sumOf { it.currentBalance }
                val top5 = dues.take(5).joinToString("\n") { "• ${it.name}: Rs. ${it.currentBalance.toInt()}" }
                if (isUrdu) {
                    "Total Market Udhaar: Rs. ${totalDue.toInt()} (${dues.size} customers)\nTop Udhaar Customers:\n${top5.ifBlank { "• Koi udhaar baqi nahi!" }}"
                } else {
                    "Total Receivables: Rs. ${totalDue.toInt()} (${dues.size} customers)\nTop Due Customers:\n${top5.ifBlank { "• No pending receivables!" }}"
                }
            }

            q.contains("stock") || q.contains("bottle") || q.contains("material") || q.contains("inventory") -> {
                if (!includeInventory) return if (isUrdu) "Stock data aap ke role ke liye restricted hai." else "Inventory data is restricted for your role."
                val bottleLines = inventory.joinToString("\n") { "• ${it.sizeName}: Full ${it.atPlantFull} | Empty ${it.atPlantEmpty} | In-Use ${it.inUse}" }
                val lowMats = factoryMaterials.filter { it.active && it.currentStock <= (if (it.minStockLevel > 0) it.minStockLevel else settings.lowStockThresholdMaterial.toDouble()) }
                val lowMatLines = lowMats.take(5).joinToString(", ") { "${it.name} (${it.currentStock.toInt()} ${it.uom})" }
                if (isUrdu) {
                    "Bottle Stock:\n${bottleLines.ifBlank { "• Koi bottle stock nahi." }}\nLow Materials: ${lowMatLines.ifBlank { "Sab materials theek hain" }}"
                } else {
                    "Bottle Stock:\n${bottleLines.ifBlank { "• No bottle stock." }}\nLow Materials: ${lowMatLines.ifBlank { "All materials healthy" }}"
                }
            }

            q.contains("cash") || q.contains("drawer") || q.contains("closing") || q.contains("hisaab") || q.contains("hisab") -> {
                if (!includePaymentsAndCash) return if (isUrdu) "Cash data aap ke role ke liye restricted hai." else "Cash data is restricted for your role."
                val closingTimeLabel = formatHourMinute12h(settings.dailyClosingReminderHour, settings.dailyClosingReminderMinute)
                val todayClosing = cashClosings.firstOrNull { it.date == dateStr }
                if (isUrdu) {
                    "Aaj ka Cash Status ($dateStr):\n• Opening: Rs. ${todayCashSummary.openingCash.toInt()}\n• Cash Wasooli: Rs. ${todayCashSummary.customerCashCollected.toInt()}\n• Cash OPEX Kharchay: Rs. ${todayCashSummary.liveOpexCashExpenses.toInt()}\n• Live Cash-in-Hand: Rs. ${todayCashSummary.liveCashInHand.toInt()}\n• Closing: ${if (todayClosing != null) "Submitted" else "Closing time $closingTimeLabel"}"
                } else {
                    "Today's Cash Status ($dateStr):\n• Opening: Rs. ${todayCashSummary.openingCash.toInt()}\n• Cash In: Rs. ${todayCashSummary.customerCashCollected.toInt()}\n• Cash OPEX: Rs. ${todayCashSummary.liveOpexCashExpenses.toInt()}\n• Live Cash-in-Hand: Rs. ${todayCashSummary.liveCashInHand.toInt()}\n• Closing: ${if (todayClosing != null) "Submitted" else "Scheduled at $closingTimeLabel"}"
                }
            }

            else -> {
                // Default to complete Today's Summary so user always gets genuinely useful daily oversight
                buildDailySummaryText(
                    dateStr = dateStr,
                    language = language,
                    settings = settings,
                    deliveries = deliveries,
                    payments = payments,
                    expenses = expenses,
                    customers = customers,
                    cashClosings = cashClosings,
                    todayCashSummary = todayCashSummary,
                    pendingOrdersCount = pendingOrdersCount,
                    alerts = alerts,
                    includeDeliveries = includeDeliveries,
                    includePaymentsAndCash = includePaymentsAndCash,
                    includeExpenses = includeExpenses
                )
            }
        }
    }

    private fun parseYmd(dateStr: String): Date? {
        if (dateStr.isBlank()) return null
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            fmt.parse(dateStr.trim().take(10))
        } catch (_: Exception) {
            null
        }
    }
}
