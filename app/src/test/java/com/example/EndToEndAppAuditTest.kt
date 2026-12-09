package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.WaterPlantRepository
import com.example.model.*
import com.example.util.DeliveryFilterLogic
import com.example.util.DeliveryPaymentFilter
import com.example.util.ExcelExportGenerator
import com.example.util.PhoneFormatUtil
import com.example.viewmodel.WaterPlantViewModel
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EndToEndAppAuditTest {

    private lateinit var app: Application
    private lateinit var context: Context
    private lateinit var repository: WaterPlantRepository
    private lateinit var viewModel: WaterPlantViewModel

    @Before
    fun setUp() {
        WaterPlantRepository.resetInstanceForTesting()
        app = ApplicationProvider.getApplicationContext()
        context = app
        repository = WaterPlantRepository.getInstance(context)
        repository.switchUserRole(UserRole.ADMIN)
        viewModel = WaterPlantViewModel(app)
    }

    @Test
    fun testPhoneFormatUtilNormalizesPakistaniWhatsAppAndDialNumbers() {
        // Local Pakistani mobile formats -> international 923XXXXXXXXX for wa.me
        assertEquals("923001234567", PhoneFormatUtil.normalizeWhatsAppNumber("0300-1234567"))
        assertEquals("923211234567", PhoneFormatUtil.normalizeWhatsAppNumber("0321 123 4567"))
        assertEquals("923451234567", PhoneFormatUtil.normalizeWhatsAppNumber("3451234567"))
        assertEquals("923001234567", PhoneFormatUtil.normalizeWhatsAppNumber("+92 300 1234567"))
        assertEquals("923001234567", PhoneFormatUtil.normalizeWhatsAppNumber("0092-300-1234567"))
        assertEquals("", PhoneFormatUtil.normalizeWhatsAppNumber("   ---  "))
        assertEquals("", PhoneFormatUtil.normalizeWhatsAppNumber(""))

        // Dial number preserves leading '+' and strips dashes/spaces
        assertEquals("03001234567", PhoneFormatUtil.normalizeDialNumber("0300-123 4567"))
        assertEquals("+923001234567", PhoneFormatUtil.normalizeDialNumber("+92 300-1234567"))
        assertEquals("", PhoneFormatUtil.normalizeDialNumber("   "))
    }

    @Test
    fun testCustomerFullLifecycleAndDeleteProtection() {
        val custId = viewModel.addCustomer(
            Customer(
                name = "Audit House Customer",
                phone = "0300-5556677",
                area = "Gulberg",
                address = "House 12",
                active = true
            )
        )
        assertTrue(custId.isNotBlank())
        assertTrue(viewModel.userFeedbackMessage.value.orEmpty().contains("saved", ignoreCase = true))

        viewModel.setCustomerPrice(custId, "size_19l", 140.0)
        assertEquals(140.0, viewModel.getCustomerPrice(custId, "size_19l"), 0.01)

        // Toggle active -> inactive -> active
        viewModel.toggleCustomerActive(custId)
        assertFalse(repository.customers.value.first { it.id == custId }.active)
        viewModel.toggleCustomerActive(custId)
        assertTrue(repository.customers.value.first { it.id == custId }.active)

        // Add credit delivery -> customer cannot be deleted while balance > 0 or empty held > 0
        viewModel.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_19l",
                    bottleName = "19L",
                    quantity = 5,
                    emptyCollected = 3,
                    unitPrice = 140.0,
                    lineTotal = 700.0
                )
            ),
            assignedStaffName = "Admin",
            notes = "Credit order",
            immediatePaymentAmount = 0.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = "2026-11-30"
        )
        assertFalse(
            "Customer with due balance and held bottles must not be deleted",
            viewModel.deleteCustomer(custId)
        )

        // Settle full balance and return remaining 2 empty bottles -> deletion succeeds
        viewModel.recordPayment(
            customerId = custId,
            amount = 700.0,
            method = PaymentMethod.CASH,
            allocations = null,
            notes = "Full settlement",
            paymentDate = "2026-11-30"
        )
        viewModel.returnBottlesFromCustomer(custId, "size_19l", 2, isFull = false, reason = "Closing account")
        val clearedCust = repository.customers.value.first { it.id == custId }
        assertEquals(0.0, clearedCust.currentBalance, 0.01)
        assertEquals(0, clearedCust.emptyBottlesOwed)
        assertTrue("Cleared customer must delete cleanly", viewModel.deleteCustomer(custId))
        assertNull(repository.customers.value.find { it.id == custId })
    }

    @Test
    fun testDeliveryMultiCustomerAndMultiStatusFilterAndSummaryTotals() {
        val c1 = repository.addCustomer(Customer(name = "Alpha Mart", phone = "03001110001", area = "Block A"))
        val c2 = repository.addCustomer(Customer(name = "Beta Cafe", phone = "03001110002", area = "Block B"))
        val c3 = repository.addCustomer(Customer(name = "Gamma Office", phone = "03001110003", area = "Block C"))

        val today = "2026-11-30"
        // c1: PAID Rs. 500
        repository.recordDelivery(
            customerId = c1,
            items = listOf(DeliveryItem("size_19l", "19L", quantity = 5, emptyCollected = 5, unitPrice = 100.0, lineTotal = 500.0)),
            assignedStaffName = "Ali",
            notes = "",
            immediatePaymentAmount = 500.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = today
        )
        // c2: PARTIALLY PAID Rs. 300 of Rs. 800 (Due Rs. 500)
        repository.recordDelivery(
            customerId = c2,
            items = listOf(DeliveryItem("size_19l", "19L", quantity = 8, emptyCollected = 6, unitPrice = 100.0, lineTotal = 800.0)),
            assignedStaffName = "Ali",
            notes = "",
            immediatePaymentAmount = 300.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = today
        )
        // c3: UNPAID Rs. 0 of Rs. 600 (Due Rs. 600)
        repository.recordDelivery(
            customerId = c3,
            items = listOf(DeliveryItem("size_19l", "19L", quantity = 6, emptyCollected = 4, unitPrice = 100.0, lineTotal = 600.0)),
            assignedStaffName = "Ali",
            notes = "",
            immediatePaymentAmount = 0.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = today
        )

        val todayDels = repository.deliveries.value.filter { it.date == today && it.customerId in setOf(c1, c2, c3) }
        assertEquals(3, todayDels.size)

        // Filter: UNPAID + PARTIAL_DUE combined across all 3 customers
        val unpaidAndPartial = DeliveryFilterLogic.filterDeliveries(
            periodDeliveries = todayDels,
            selectedPaymentFilters = DeliveryFilterLogic.UNPAID_AND_DUE_SET
        )
        assertEquals(2, unpaidAndPartial.size)
        val dueSummary = DeliveryFilterLogic.computeSummary(unpaidAndPartial)
        assertEquals(2, dueSummary.orderCount)
        assertEquals(1400.0, dueSummary.totalAmount, 0.01)
        assertEquals(1100.0, dueSummary.totalCreditDue, 0.01)
        assertEquals(14, dueSummary.totalFullDelivered)
        assertEquals(10, dueSummary.totalEmptyCollected)

        // Multi-customer filter: c1 + c3 with PAID + UNPAID
        val multiCustKeys = setOf(
            DeliveryFilterLogic.customerKey(c1, "Alpha Mart"),
            DeliveryFilterLogic.customerKey(c3, "Gamma Office")
        )
        val filteredMulti = DeliveryFilterLogic.filterDeliveries(
            periodDeliveries = todayDels,
            selectedCustomerKeys = multiCustKeys,
            selectedPaymentFilters = setOf(DeliveryPaymentFilter.PAID, DeliveryPaymentFilter.UNPAID)
        )
        assertEquals(2, filteredMulti.size)
        val multiSummary = DeliveryFilterLogic.computeSummary(filteredMulti)
        assertEquals(1100.0, multiSummary.totalAmount, 0.01)
        assertEquals(600.0, multiSummary.totalCreditDue, 0.01)
    }

    @Test
    fun testRbacViewOnlyBlocksMutationsAndViewModelDoesNotReportSuccess() {
        val custId = repository.addCustomer(Customer(name = "Existing Client", phone = "03009998877", area = "DHA"))

        // Switch to VIEW_ONLY
        repository.switchUserRole(UserRole.VIEW_ONLY)

        // 1. Add customer blocked
        val blockedCustId = viewModel.addCustomer(Customer(name = "Blocked Client", phone = "03001112222"))
        assertEquals("", blockedCustId)
        assertTrue(
            "ViewModel must report permission denied, got: ${viewModel.userFeedbackMessage.value}",
            viewModel.userFeedbackMessage.value.orEmpty().contains("Permission denied", ignoreCase = true)
        )

        // 2. Record delivery blocked
        val beforeDelCount = repository.deliveries.value.size
        viewModel.recordDelivery(
            customerId = custId,
            items = listOf(DeliveryItem("size_19l", "19L", quantity = 2, unitPrice = 100.0, lineTotal = 200.0)),
            assignedStaffName = "Viewer",
            notes = "Should fail"
        )
        assertEquals(beforeDelCount, repository.deliveries.value.size)
        assertFalse(
            "ViewModel must NOT report 'recorded!' when delivery is blocked, got: ${viewModel.userFeedbackMessage.value}",
            viewModel.userFeedbackMessage.value.orEmpty().contains("recorded!", ignoreCase = true)
        )

        // 3. Add expense blocked
        val beforeExpCount = repository.expenses.value.size
        viewModel.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Blocked fuel",
            amount = 500.0,
            method = PaymentMethod.CASH,
            payee = "Pump",
            notes = ""
        )
        assertEquals(beforeExpCount, repository.expenses.value.size)
        assertTrue(
            "ViewModel must report permission denied for expense, got: ${viewModel.userFeedbackMessage.value}",
            viewModel.userFeedbackMessage.value.orEmpty().contains("Permission denied", ignoreCase = true)
        )
    }

    @Test
    fun testGestureResetPreservesVoiceSpellCheckAndAutoUpdateSchedule() {
        viewModel.updateGestureSettings {
            it.copy(
                deliverySwipeRight = SwipeShortcutAction.APPROVE,
                deliverySwipeLeft = SwipeShortcutAction.DELETE,
                expenseSwipeRight = SwipeShortcutAction.EDIT,
                expenseSwipeLeft = SwipeShortcutAction.DELETE,
                hapticFeedbackEnabled = false,
                voiceConfirmationEnabled = true,
                spellCheckEnabled = false,
                autoUpdateSchedule = AutoUpdateSchedule.WEEKLY
            )
        }

        // Perform the exact Reset Defaults update used by SettingsScreen
        val defaults = GestureShortcutSettings()
        viewModel.updateGestureSettings { cur ->
            cur.copy(
                deliverySwipeRight = defaults.deliverySwipeRight,
                deliverySwipeLeft = defaults.deliverySwipeLeft,
                expenseSwipeRight = defaults.expenseSwipeRight,
                expenseSwipeLeft = defaults.expenseSwipeLeft,
                hapticFeedbackEnabled = defaults.hapticFeedbackEnabled
            )
        }

        val afterReset = repository.gestureSettings.value
        assertEquals(defaults.deliverySwipeRight, afterReset.deliverySwipeRight)
        assertEquals(defaults.deliverySwipeLeft, afterReset.deliverySwipeLeft)
        assertEquals(defaults.expenseSwipeRight, afterReset.expenseSwipeRight)
        assertEquals(defaults.expenseSwipeLeft, afterReset.expenseSwipeLeft)
        assertEquals(defaults.hapticFeedbackEnabled, afterReset.hapticFeedbackEnabled)
        // Non-gesture preferences MUST be preserved
        assertTrue("Voice confirmation must survive gesture reset", afterReset.voiceConfirmationEnabled)
        assertFalse("Spell check preference must survive gesture reset", afterReset.spellCheckEnabled)
        assertEquals("Auto-update schedule must survive gesture reset", AutoUpdateSchedule.WEEKLY, afterReset.autoUpdateSchedule)
    }

    @Test
    fun testExcelExportHandlesNormalAndInvertedDateRangesIdentically() {
        val c1 = repository.addCustomer(Customer(name = "Excel Test Buyer", phone = "03004445566", area = "Model Town"))
        repository.recordDelivery(
            customerId = c1,
            items = listOf(DeliveryItem("size_19l", "19L", quantity = 4, emptyCollected = 4, unitPrice = 120.0, lineTotal = 480.0)),
            assignedStaffName = "Admin",
            notes = "In range",
            immediatePaymentAmount = 480.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = "2026-11-20"
        )
        repository.recordDelivery(
            customerId = c1,
            items = listOf(DeliveryItem("size_19l", "19L", quantity = 3, emptyCollected = 3, unitPrice = 120.0, lineTotal = 360.0)),
            assignedStaffName = "Admin",
            notes = "Out of range",
            immediatePaymentAmount = 360.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = "2026-10-05"
        )

        val normalFile = File(context.cacheDir, "audit_normal.xlsx")
        val invertedFile = File(context.cacheDir, "audit_inverted.xlsx")
        try {
            ExcelExportGenerator.generateCompleteWorkbook(
                outputFile = normalFile,
                exportedBy = "Admin",
                customers = repository.customers.value,
                customerRates = repository.customerRates.value,
                customerAllocations = repository.customerAllocations.value,
                deliveries = repository.deliveries.value,
                payments = repository.payments.value,
                invoices = repository.invoices.value,
                expenses = repository.expenses.value,
                bottleSizes = repository.bottleSizes.value,
                inventory = repository.inventory.value,
                bottleRefills = repository.bottleRefills.value,
                bottlePurchases = repository.bottlePurchases.value,
                bottleIssueSales = repository.bottleIssueSales.value,
                factoryMaterials = repository.factoryMaterials.value,
                materialTransactions = repository.materialTransactions.value,
                roPlantItems = repository.roPlantItems.value,
                roTransactions = repository.roTransactions.value,
                cashClosings = repository.cashClosings.value,
                securityDeposits = repository.securityDeposits.value,
                userAccounts = repository.userAccounts.value,
                fromDate = "2026-11-01",
                toDate = "2026-11-30"
            )
            ExcelExportGenerator.generateCompleteWorkbook(
                outputFile = invertedFile,
                exportedBy = "Admin",
                customers = repository.customers.value,
                customerRates = repository.customerRates.value,
                customerAllocations = repository.customerAllocations.value,
                deliveries = repository.deliveries.value,
                payments = repository.payments.value,
                invoices = repository.invoices.value,
                expenses = repository.expenses.value,
                bottleSizes = repository.bottleSizes.value,
                inventory = repository.inventory.value,
                bottleRefills = repository.bottleRefills.value,
                bottlePurchases = repository.bottlePurchases.value,
                bottleIssueSales = repository.bottleIssueSales.value,
                factoryMaterials = repository.factoryMaterials.value,
                materialTransactions = repository.materialTransactions.value,
                roPlantItems = repository.roPlantItems.value,
                roTransactions = repository.roTransactions.value,
                cashClosings = repository.cashClosings.value,
                securityDeposits = repository.securityDeposits.value,
                userAccounts = repository.userAccounts.value,
                fromDate = "2026-11-30",
                toDate = "2026-11-01"
            )

            assertTrue(normalFile.exists() && normalFile.length() > 500)
            assertTrue(invertedFile.exists() && invertedFile.length() > 500)

            fun readSharedStrings(xlsx: File): String {
                ZipFile(xlsx).use { zf ->
                    val workbookXml = zf.getEntry("xl/workbook.xml")
                    assertNotNull("Valid xlsx must include xl/workbook.xml", workbookXml)
                    // Check sheet3 (Deliveries) or all sheet XMLs combined
                    return zf.entries().asSequence()
                        .filter { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                        .joinToString("\n") { entry -> zf.getInputStream(entry).bufferedReader().readText() }
                }
            }

            val normalContent = readSharedStrings(normalFile)
            val invertedContent = readSharedStrings(invertedFile)
            assertTrue("Normal export should include 2026-11-20 delivery", normalContent.contains("2026-11-20"))
            assertFalse("Normal export should exclude 2026-10-05 delivery", normalContent.contains("2026-10-05"))
            assertTrue("Inverted range export should still include 2026-11-20 delivery", invertedContent.contains("2026-11-20"))
            assertFalse("Inverted range export should still exclude 2026-10-05 delivery", invertedContent.contains("2026-10-05"))
        } finally {
            normalFile.delete()
            invertedFile.delete()
        }
    }

    @Test
    fun testCashClosingShortageApprovalRejectionAndCarryForward() {
        val day1 = "2026-11-28"
        val day2 = "2026-11-29"
        repository.clearPastCashClosings(beforeDate = null)

        val custId = repository.addCustomer(Customer(name = "Cash Test Shop", phone = "03007778899", area = "Johar"))
        repository.recordDelivery(
            customerId = custId,
            items = listOf(DeliveryItem("size_19l", "19L", quantity = 10, emptyCollected = 10, unitPrice = 100.0, lineTotal = 1000.0)),
            assignedStaffName = "Ali",
            notes = "Cash sale",
            immediatePaymentAmount = 1000.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = day1
        )
        repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Petrol",
            amount = 200.0,
            method = PaymentMethod.CASH,
            payee = "Pump",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = day1
        )

        val summaryDay1 = repository.getDailyCashSummary(day1)
        assertEquals(800.0, summaryDay1.expectedClosingCash, 0.01)

        // Submit with Rs. 50 shortage -> should flag difference pending approval
        val closing = repository.submitCashClosing(summaryDay1, actualCountedCash = 750.0, notes = "Short Rs 50")
        assertEquals(-50.0, closing.difference, 0.01)
        assertTrue(closing.isDifferencePendingApproval)

        // Approve shortage
        repository.approveCashClosingDifference(closing.id)
        val approved = repository.cashClosings.value.first { it.id == closing.id }
        assertFalse(approved.isDifferencePendingApproval)
        assertEquals("APPROVED", approved.effectiveApprovalStatus)

        // Next day opening cash carries forward actual counted cash (750.0)
        val summaryDay2 = repository.getDailyCashSummary(day2)
        assertEquals(750.0, summaryDay2.openingCash, 0.01)
    }

    @Test
    fun testBackupExportAndRestorePreservesDataIntegrity() {
        val custId = repository.addCustomer(Customer(name = "Backup Integrity Client", phone = "03001239876", area = "Cantt"))
        repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Backup test expense",
            amount = 450.0,
            method = PaymentMethod.CASH,
            payee = "Station",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = "2026-11-30"
        )

        val snapshot = repository.createFullBackupSnapshot(BackupType.MANUAL, "Audit backup")
        assertTrue(snapshot.customers.any { it.name == "Backup Integrity Client" })
        assertTrue(snapshot.expenses.any { it.description == "Backup test expense" })

        val storage = com.example.data.PlantDataStorage(context)
        val jsonBackup = storage.serializeBackupData(snapshot)
        val report = repository.verifyBackupPayload(jsonBackup)
        assertTrue("Valid backup JSON must pass verification: ${report.errors}", report.isValid)
        assertTrue("Checksum must match", report.checksumMatched)
        val parsed = storage.deserializeBackupData(jsonBackup)
        assertNotNull("Deserialized backup data must not be null", parsed)
        assertTrue(
            "Deserialized backup must contain Backup Integrity Client",
            parsed!!.customers.any { it.id == custId }
        )
        assertTrue(
            "Deserialized backup must contain Backup test expense",
            parsed.expenses.any { it.description == "Backup test expense" }
        )
    }

    @Test
    fun testRapidMultiTapDuplicatePaymentBlocked12Times() {
        val testDate = "2026-12-05"
        val shahidId = repository.addCustomer(
            Customer(
                name = "Shahid",
                phone = "03001112233",
                area = "Old City",
                currentBalance = 1400.0
            )
        )
        val beforePaymentsCount = repository.payments.value.size
        val beforeSummary = repository.getDailyCashSummary(testDate)

        // Simulate mobile hang where user taps Receive 12 times rapidly for Rs. 400
        val firstPayment = viewModel.recordPayment(
            customerId = shahidId,
            amount = 400.0,
            method = PaymentMethod.CASH,
            allocations = null,
            notes = "Pending recovery",
            paymentDate = testDate
        )
        repeat(11) {
            val dup = viewModel.recordPayment(
                customerId = shahidId,
                amount = 400.0,
                method = PaymentMethod.CASH,
                allocations = null,
                notes = "Pending recovery",
                paymentDate = testDate
            )
            assertEquals("Duplicate tap must return original payment receipt", firstPayment.id, dup.id)
        }

        // Only ONE payment must exist, balance reduced ONCE by Rs. 400 (1400 -> 1000), cash collection +400 ONCE
        assertEquals(beforePaymentsCount + 1, repository.payments.value.size)
        val shahidAfter = repository.getCustomerById(shahidId)!!
        assertEquals(1000.0, shahidAfter.currentBalance, 0.01)
        val afterSummary = repository.getDailyCashSummary(testDate)
        assertEquals(beforeSummary.customerCashCollected + 400.0, afterSummary.customerCashCollected, 0.01)
        assertTrue(
            "ViewModel must show duplicate-blocked feedback message",
            viewModel.userFeedbackMessage.value.orEmpty().contains("Duplicate payment blocked", ignoreCase = true)
        )

        // Legitimate different amount payment for the same customer must still succeed immediately
        val secondLegit = viewModel.recordPayment(
            customerId = shahidId,
            amount = 250.0,
            method = PaymentMethod.CASH,
            allocations = null,
            notes = "Second installment",
            paymentDate = testDate
        )
        assertNotEquals(firstPayment.id, secondLegit.id)
        assertEquals(beforePaymentsCount + 2, repository.payments.value.size)
        assertEquals(750.0, repository.getCustomerById(shahidId)!!.currentBalance, 0.01)
    }

    @Test
    fun testTransactionViewedByAlwaysIncludesCreatorAndMergesMultipleUsers() {
        repository.switchUserRole(UserRole.ADMIN)
        val adminName = repository.currentUser.value.name
        val custId = repository.addCustomer(Customer(name = "Viewer Check Client", phone = "03009998877", area = "DHA", currentBalance = 1000.0))

        // 1. Admin creates Delivery, Expense, and Payment
        val delNum = repository.recordDelivery(
            customerId = custId,
            items = listOf(DeliveryItem("size_19l", "19L", quantity = 2, emptyCollected = 2, unitPrice = 120.0, lineTotal = 240.0)),
            assignedStaffName = adminName,
            notes = "View test del"
        )
        val del = repository.deliveries.value.first { it.deliveryNumber == delNum }
        val expVoucher = repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "View test exp",
            amount = 300.0,
            method = PaymentMethod.CASH,
            payee = "Pump",
            notes = ""
        )
        val exp = repository.expenses.value.first { it.voucherNumber == expVoucher }
        val pay = repository.recordPayment(
            customerId = custId,
            amount = 200.0,
            method = PaymentMethod.CASH,
            notes = "View test pay"
        )

        // Creator MUST already be in merged viewers for all 3 types — even if legacyViewedBy is empty!
        val delViewersAfterCreate = repository.getMergedViewersForTransaction("delivery", del.id, emptyList())
        val expViewersAfterCreate = repository.getMergedViewersForTransaction("expense", exp.id, emptyList())
        val payViewersAfterCreate = repository.getMergedViewersForTransaction("payment", pay.id, emptyList())
        assertTrue("Creator must appear in Delivery viewers", delViewersAfterCreate.any { it.userName.equals(adminName, ignoreCase = true) })
        assertTrue("Creator must appear in Expense viewers", expViewersAfterCreate.any { it.userName.equals(adminName, ignoreCase = true) })
        assertTrue("Creator must appear in Payment viewers", payViewersAfterCreate.any { it.userName.equals(adminName, ignoreCase = true) })

        // 2. Simulate a second distinct user (Supervisor on another device) viewing all 3 transactions
        val supervisorReceiptDel = TransactionViewReceipt(
            id = "delivery_${del.id}__user_incharge_02",
            recordType = "delivery",
            recordId = del.id,
            userId = "user_incharge_02",
            userName = "Rashid Minhas",
            userRole = UserRole.INCHARGE.displayName,
            viewedAt = System.currentTimeMillis() + 5_000L
        )
        val supervisorReceiptExp = TransactionViewReceipt(
            id = "expense_${exp.id}__user_incharge_02",
            recordType = "expense",
            recordId = exp.id,
            userId = "user_incharge_02",
            userName = "Rashid Minhas",
            userRole = UserRole.INCHARGE.displayName,
            viewedAt = System.currentTimeMillis() + 5_000L
        )
        val supervisorReceiptPay = TransactionViewReceipt(
            id = "payment_${pay.id}__user_incharge_02",
            recordType = "payment",
            recordId = pay.id,
            userId = "user_incharge_02",
            userName = "Rashid Minhas",
            userRole = UserRole.INCHARGE.displayName,
            viewedAt = System.currentTimeMillis() + 5_000L
        )
        val allReceipts = repository.transactionViews.value + listOf(
            supervisorReceiptDel,
            supervisorReceiptExp,
            supervisorReceiptPay
        )

        // Merged viewers for each transaction must now include BOTH creator (Admin) AND second user, with no duplicates
        val delViewersBoth = repository.getMergedViewersForTransaction("delivery", del.id, del.viewedBy, allReceipts)
        val expViewersBoth = repository.getMergedViewersForTransaction("expense", exp.id, exp.viewedBy, allReceipts)
        val payViewersBoth = repository.getMergedViewersForTransaction("payment", pay.id, pay.viewedBy, allReceipts)

        assertEquals("Delivery should have 2 distinct viewers (creator + supervisor)", 2, delViewersBoth.size)
        assertEquals("Expense should have 2 distinct viewers (creator + supervisor)", 2, expViewersBoth.size)
        assertEquals("Payment should have 2 distinct viewers (creator + supervisor)", 2, payViewersBoth.size)
        assertTrue(delViewersBoth.any { it.userName == "Rashid Minhas" })
        assertTrue(expViewersBoth.any { it.userName == "Rashid Minhas" })
        assertTrue(payViewersBoth.any { it.userName == "Rashid Minhas" })
    }

    @Test
    fun testCashClosingSummaryCombinesOpexAndCapexInLiveDrawerFormula() {
        val day = "2026-12-06"
        repository.clearPastCashClosings(beforeDate = null)
        val custId = repository.addCustomer(Customer(name = "Combined Expense Client", phone = "03005556677", area = "Clifton", currentBalance = 2000.0))

        repository.recordPayment(custId, 1500.0, PaymentMethod.CASH, notes = "Cash collected", paymentDate = day)
        repository.addExpense("cat_fuel", "Fuel", "Van fuel", 300.0, PaymentMethod.CASH, "Pump", "", ExpenseType.OPEX, day, PaymentSource.PAY_FROM_SALE)
        repository.addExpense("cat_asset", "Machinery", "Filter housing", 200.0, PaymentMethod.CASH, "Vendor", "", ExpenseType.CAPEX, day, PaymentSource.PAY_FROM_SALE)

        val summary = repository.getDailyCashSummary(day)
        assertEquals(1500.0, summary.customerCashCollected, 0.01)
        assertEquals(500.0, summary.liveAllCashExpenses, 0.01)
        assertEquals(summary.openingCash + 1500.0 - 500.0, summary.liveCashInHand, 0.01)
    }

    @Test
    fun testRapidMultiTapDuplicateDeliveryBlocked() {
        val testDate = "2026-12-07"
        val custId = repository.addCustomer(
            Customer(
                name = "Bilal Delivery Guard",
                phone = "03004445566",
                area = "Gulberg",
                currentBalance = 0.0
            )
        )
        val beforeDelCount = repository.deliveries.value.size
        val beforeInvCount = repository.invoices.value.size
        val beforePayCount = repository.payments.value.size
        val items = listOf(
            DeliveryItem(
                bottleSizeId = "size_19l",
                bottleName = "19L",
                quantity = 3,
                emptyCollected = 3,
                unitPrice = 100.0,
                lineTotal = 300.0
            )
        )

        // Simulate mobile hang: user taps Submit Delivery 10 times rapidly with identical inputs
        viewModel.recordDelivery(
            customerId = custId,
            items = items,
            assignedStaffName = "Supervisor",
            notes = "Gate delivery",
            deliveryCharges = 0.0,
            immediatePaymentAmount = 100.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = testDate,
            discount = 0.0
        )
        val firstDelNum = repository.deliveries.value.first { it.customerId == custId }.deliveryNumber
        repeat(9) {
            viewModel.recordDelivery(
                customerId = custId,
                items = items,
                assignedStaffName = "Supervisor",
                notes = "Gate delivery",
                deliveryCharges = 0.0,
                immediatePaymentAmount = 100.0,
                paymentMethod = PaymentMethod.CASH,
                deliveryDate = testDate,
                discount = 0.0
            )
        }

        // Only 1 delivery, 1 invoice, 1 spot payment; customer balance charged ONCE (300 - 100 = 200)
        assertEquals(beforeDelCount + 1, repository.deliveries.value.size)
        assertEquals(beforeInvCount + 1, repository.invoices.value.size)
        assertEquals(beforePayCount + 1, repository.payments.value.size)
        assertEquals(200.0, repository.getCustomerById(custId)!!.currentBalance, 0.01)
        assertTrue(
            "ViewModel must surface duplicate delivery blocked feedback",
            viewModel.userFeedbackMessage.value.orEmpty().contains("Duplicate delivery blocked", ignoreCase = true)
        )

        // Legitimate different delivery (e.g., different quantity or note) must succeed immediately
        viewModel.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_19l",
                    bottleName = "19L",
                    quantity = 2,
                    emptyCollected = 2,
                    unitPrice = 100.0,
                    lineTotal = 200.0
                )
            ),
            assignedStaffName = "Supervisor",
            notes = "Second order",
            deliveryDate = testDate
        )
        val custDeliveries = repository.deliveries.value.filter { it.customerId == custId }
        assertEquals(2, custDeliveries.size)
        assertTrue(custDeliveries.any { it.deliveryNumber != firstDelNum })
        assertEquals(beforeDelCount + 2, repository.deliveries.value.size)
        assertEquals(400.0, repository.getCustomerById(custId)!!.currentBalance, 0.01)
    }

    @Test
    fun testRapidMultiTapDuplicateExpensesBlocked() {
        val testDate = "2026-12-07"
        val beforeExpCount = repository.expenses.value.size

        // 1. Non-Inventory Expense tapped 10 times rapidly
        viewModel.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Suzuki petrol refill",
            amount = 1500.0,
            method = PaymentMethod.CASH,
            payee = "PSO Pump",
            notes = "Morning shift",
            type = ExpenseType.OPEX,
            expenseDate = testDate,
            paymentSource = PaymentSource.PAY_FROM_SALE
        )
        val firstVoucher = repository.expenses.value.first { it.description == "Suzuki petrol refill" }.voucherNumber
        repeat(9) {
            viewModel.addExpense(
                categoryId = "cat_fuel",
                categoryName = "Fuel",
                description = "Suzuki petrol refill",
                amount = 1500.0,
                method = PaymentMethod.CASH,
                payee = "PSO Pump",
                notes = "Morning shift",
                type = ExpenseType.OPEX,
                expenseDate = testDate,
                paymentSource = PaymentSource.PAY_FROM_SALE
            )
        }
        assertEquals(beforeExpCount + 1, repository.expenses.value.size)
        assertTrue(
            "ViewModel must surface duplicate expense blocked feedback",
            viewModel.userFeedbackMessage.value.orEmpty().contains("Duplicate expense blocked", ignoreCase = true)
        )

        // Legitimate expense with different amount succeeds immediately
        viewModel.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Suzuki petrol refill",
            amount = 900.0,
            method = PaymentMethod.CASH,
            payee = "PSO Pump",
            notes = "Evening shift",
            type = ExpenseType.OPEX,
            expenseDate = testDate,
            paymentSource = PaymentSource.PAY_FROM_SALE
        )
        val fuelExpenses = repository.expenses.value.filter { it.description == "Suzuki petrol refill" }
        assertEquals(2, fuelExpenses.size)
        assertTrue(fuelExpenses.any { it.voucherNumber != firstVoucher })
        assertEquals(beforeExpCount + 2, repository.expenses.value.size)

        // 2. Multi-Item Inventory Expense tapped rapidly -> stock must NOT be double-added
        val capMaterial = repository.factoryMaterials.value.firstOrNull() ?: run {
            val matId = repository.addFactoryMaterial(
                FactoryMaterial(
                    name = "19L Caps",
                    uom = "pcs",
                    currentStock = 100.0,
                    minStockLevel = 20.0,
                    purchaseRate = 10.0
                )
            )
            repository.factoryMaterials.value.first { it.id == matId }
        }
        val stockBefore = capMaterial.currentStock
        val invItem = ExpenseInventoryLineItem(
            itemType = "MATERIAL",
            itemId = capMaterial.id,
            itemName = capMaterial.name,
            categoryId = "cat_consumables",
            categoryName = "Consumables",
            uom = capMaterial.uom,
            quantity = 50.0,
            unitRate = 10.0,
            lineTotal = 500.0
        )
        val firstInvRes = repository.recordMultiItemInventoryExpense(
            items = listOf(invItem),
            expenseType = ExpenseType.OPEX,
            supplierName = "Star Plastics",
            invoiceNo = "INV-99",
            notes = "Caps refill",
            expenseDate = testDate,
            paymentSource = PaymentSource.PAY_FROM_SALE,
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue("First inventory expense must succeed", firstInvRes.first)

        val dupInvRes = repository.recordMultiItemInventoryExpense(
            items = listOf(invItem),
            expenseType = ExpenseType.OPEX,
            supplierName = "Star Plastics",
            invoiceNo = "INV-99",
            notes = "Caps refill",
            expenseDate = testDate,
            paymentSource = PaymentSource.PAY_FROM_SALE,
            paymentMethod = PaymentMethod.CASH
        )
        assertFalse("Rapid duplicate inventory expense must be blocked", dupInvRes.first)
        assertTrue(dupInvRes.second.contains("Duplicate expense blocked", ignoreCase = true))

        val stockAfter = repository.factoryMaterials.value.first { it.id == capMaterial.id }.currentStock
        assertEquals("Material stock must only increase ONCE (+50), never doubled", stockBefore + 50.0, stockAfter, 0.01)
        assertEquals(beforeExpCount + 3, repository.expenses.value.size)
    }

    @Test
    fun testDuplicatePaymentBurstCleanupRestoresShahidExactLedgerAndCashClosing() {
        val deliveryDate = "2026-12-03"
        val paymentDate = "2026-12-05"
        repository.clearPastCashClosings(beforeDate = null)

        // 1. Shahid has 1 previous unpaid delivery of Rs. 400
        val shahidId = repository.addCustomer(
            Customer(name = "Shahid Cleanup Test", phone = "03007654321", area = "Model Town", currentBalance = 0.0)
        )
        val delNum = repository.recordDelivery(
            customerId = shahidId,
            items = listOf(DeliveryItem("size_19l", "19L", quantity = 4, emptyCollected = 4, unitPrice = 100.0, lineTotal = 400.0)),
            assignedStaffName = "Supervisor",
            notes = "Credit delivery",
            immediatePaymentAmount = 0.0,
            deliveryDate = deliveryDate
        )
        assertEquals(400.0, repository.getCustomerById(shahidId)!!.currentBalance, 0.01)

        // 2. Reproduce pre-fix mobile hang: 12 identical Rs. 400 cash payments recorded on paymentDate
        repeat(12) {
            repository.recordPayment(
                customerId = shahidId,
                amount = 400.0,
                method = PaymentMethod.CASH,
                notes = "",
                paymentDate = paymentDate,
                allowDuplicate = true
            )
        }
        assertEquals(12, repository.payments.value.count { it.customerId == shahidId && it.date == paymentDate })
        assertEquals(-4400.0, repository.getCustomerById(shahidId)!!.currentBalance, 0.01)

        // Even if a cash closing was already submitted with inflated Rs. 4,800 collection
        val inflatedSummary = repository.getDailyCashSummary(paymentDate)
        assertEquals(4800.0, inflatedSummary.customerCashCollected, 0.01)
        repository.submitCashClosing(inflatedSummary, actualCountedCash = 400.0, notes = "Physical cash is only 400")

        // 3. Detector finds Shahid's 12x Rs. 400 burst (Keep 1, Remove 11 = Rs. 4,400 extra)
        val clusters = viewModel.findDuplicatePaymentClusters()
        val shahidCluster = clusters.firstOrNull { it.customerId == shahidId }
        assertNotNull("Duplicate payment cluster must be detected for Shahid", shahidCluster)
        assertEquals(12, shahidCluster!!.totalCount)
        assertEquals(11, shahidCluster.duplicateCount)
        assertEquals(4400.0, shahidCluster.extraAmountTotal, 0.01)

        // 4. 1-Tap Cleanup removes 11 duplicates and recalculates entire ledger + cash closing
        val result = viewModel.cleanupDuplicatePaymentCluster(shahidCluster)
        assertEquals(11, result.removedCount)
        assertEquals(4400.0, result.removedAmount, 0.01)
        assertEquals(1, result.recalculatedClosingsCount)

        // 5. Verify 100% exact restored state
        val remainingPayments = repository.payments.value.filter { it.customerId == shahidId && it.date == paymentDate }
        assertEquals("Only 1 real payment of Rs. 400 must remain", 1, remainingPayments.size)
        assertEquals(0.0, repository.getCustomerById(shahidId)!!.currentBalance, 0.01)

        val delAfter = repository.deliveries.value.first { it.deliveryNumber == delNum }
        assertEquals("Original delivery must remain PAID (Rs. 400)", 400.0, delAfter.paymentCollected, 0.01)
        val invAfter = repository.invoices.value.first { it.deliveryId == delAfter.id }
        assertEquals(InvoiceStatus.PAID, invAfter.status)
        assertEquals(0.0, invAfter.balanceDue, 0.01)

        val fixedSummary = repository.getDailyCashSummary(paymentDate)
        assertEquals("Today's cash collection must now be Rs. 400", 400.0, fixedSummary.customerCashCollected, 0.01)

        val fixedClosing = repository.cashClosings.value.first { it.date == paymentDate }
        assertEquals("Saved CashClosing must be recalculated to Rs. 400", 400.0, fixedClosing.customerCashCollected, 0.01)
        assertEquals(0.0, fixedClosing.difference, 0.01)
        assertTrue("Recalculated closing should now be balanced", fixedClosing.isBalanced)

        assertTrue(
            "Zero duplicate clusters should remain for Shahid after cleanup",
            viewModel.findDuplicatePaymentClusters().none { it.customerId == shahidId }
        )
    }

    @Test
    fun testCostingIncludesDailyFuelCostAndProratedMidMonthStaffSalary() {
        // Clear existing workers so costing salary assertions are exact
        repository.plantWorkers.value.forEach { repository.deletePlantWorker(it.id) }

        val workerId = "worker_mid_month_test"
        val (added, msg) = repository.addPlantWorker(
            PlantWorker(
                id = workerId,
                name = "Imran MidMonth",
                designation = "Delivery Driver",
                phone = "03001122334",
                monthlySalary = 10000.0,
                joiningDate = "2026-11-15",
                active = true
            )
        )
        assertTrue("Worker should be added: $msg", added)

        // 1. Oct 2026 (before joining): worker still visible in summary, but payable = Rs. 0
        val octSummary = repository.getWorkerMonthlySalarySummary(workerId, "2026-10")
        assertTrue("Worker must be flagged joinedAfterMonth for Oct 2026", octSummary.joinedAfterMonth)
        assertEquals(0.0, octSummary.payableSalaryForMonth, 0.01)
        assertEquals(0, octSummary.workingDaysInMonth)
        val octCosting = repository.getCostingProfitLossReport(CostingReportPeriod.MONTHLY, "2026-10-20")
        assertEquals("Oct 2026 costing must not count new worker salary", 0.0, octCosting.allocatedStaffSalaryCost, 0.01)

        // 2. Nov 2026 (30 days, joined 15th -> 16 working days: 15..30 inclusive)
        val expectedNovSalary = 10000.0 * 16.0 / 30.0
        val novSummary = repository.getWorkerMonthlySalarySummary(workerId, "2026-11")
        assertFalse(novSummary.joinedAfterMonth)
        assertEquals(16, novSummary.workingDaysInMonth)
        assertEquals(30, novSummary.totalDaysInMonth)
        assertEquals(expectedNovSalary, novSummary.payableSalaryForMonth, 0.05)

        val novMonthlyCosting = repository.getCostingProfitLossReport(CostingReportPeriod.MONTHLY, "2026-11-20")
        assertEquals("Nov 2026 monthly costing must use prorated 16/30 salary", expectedNovSalary, novMonthlyCosting.allocatedStaffSalaryCost, 0.05)

        // Daily costing on Nov 14 (before joining) = 0; on Nov 15 (joining day) = 10000 / 30
        val nov14Costing = repository.getCostingProfitLossReport(CostingReportPeriod.DAILY, "2026-11-14")
        assertEquals(0.0, nov14Costing.allocatedStaffSalaryCost, 0.01)
        val nov15Costing = repository.getCostingProfitLossReport(CostingReportPeriod.DAILY, "2026-11-15")
        assertEquals(10000.0 / 30.0, nov15Costing.allocatedStaffSalaryCost, 0.05)

        // 3. Dec 2026 (full month) -> full Rs. 10,000
        val decSummary = repository.getWorkerMonthlySalarySummary(workerId, "2026-12")
        assertEquals(10000.0, decSummary.payableSalaryForMonth, 0.01)
        assertEquals(31, decSummary.workingDaysInMonth)

        // 4. Daily Fuel Cost deducted in Costing P&L
        val fuelDay = "2026-11-20"
        val beforeFuelReport = repository.getCostingProfitLossReport(CostingReportPeriod.DAILY, fuelDay)
        repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Van petrol morning",
            amount = 650.0,
            method = PaymentMethod.CASH,
            payee = "PSO",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = fuelDay
        )
        val afterFuelReport = repository.getCostingProfitLossReport(CostingReportPeriod.DAILY, fuelDay)
        assertEquals(beforeFuelReport.dailyFuelCost + 650.0, afterFuelReport.dailyFuelCost, 0.01)
        assertEquals(beforeFuelReport.totalCost + 650.0, afterFuelReport.totalCost, 0.01)
        assertEquals(beforeFuelReport.netProfitOrLoss - 650.0, afterFuelReport.netProfitOrLoss, 0.01)
    }

    @Test
    fun testPreviousMonthStaffSalaryPaymentCreditsTargetMonth() {
        val workerId = "worker_prev_month_sal"
        repository.addPlantWorker(
            PlantWorker(
                id = workerId,
                name = "Kamran PrevMonth",
                designation = "Plant Operator",
                phone = "03009988112",
                monthlySalary = 12000.0,
                joiningDate = "2026-09-01",
                active = true
            )
        )

        // Pay Oct 2026 salary on Nov 05, 2026
        viewModel.addExpense(
            categoryId = "cat_salary",
            categoryName = "Staff Salary",
            description = "Oct 2026 Salary - Kamran PrevMonth",
            amount = 12000.0,
            method = PaymentMethod.CASH,
            payee = "Kamran PrevMonth",
            notes = "Paid in Nov for Oct",
            type = ExpenseType.OPEX,
            expenseDate = "2026-11-05",
            paymentSource = PaymentSource.PAY_FROM_SALE,
            staffMemberId = workerId,
            staffMemberName = "Kamran PrevMonth",
            salaryMonth = "2026-10"
        )

        val octSummary = repository.getWorkerMonthlySalarySummary(workerId, "2026-10")
        assertEquals(12000.0, octSummary.paidOrAdvanceThisMonth, 0.01)
        assertEquals(0.0, octSummary.remainingSalary, 0.01)

        val novSummary = repository.getWorkerMonthlySalarySummary(workerId, "2026-11")
        assertEquals("Nov 2026 must remain unpaid when salaryMonth was 2026-10", 0.0, novSummary.paidOrAdvanceThisMonth, 0.01)
        assertEquals(12000.0, novSummary.remainingSalary, 0.01)
    }

    @Test
    fun testFiveSecondUndoRestoresDeletedExpensePaymentAndDelivery() {
        val testDate = "2026-12-08"
        val custId = repository.addCustomer(
            Customer(name = "Undo Safety Client", phone = "03005544332", area = "Model Town", currentBalance = 0.0)
        )

        // 1. Delete & Undo Expense
        val expVoucher = repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Undo Fuel Test",
            amount = 750.0,
            method = PaymentMethod.CASH,
            payee = "Shell",
            notes = "",
            expenseDate = testDate
        )
        val exp = repository.expenses.value.first { it.voucherNumber == expVoucher }
        viewModel.deleteExpense(exp.id)
        assertNull(repository.expenses.value.find { it.id == exp.id })
        assertNotNull("Undo banner must be offered after deleteExpense", viewModel.pendingUndoAction.value)
        assertTrue(viewModel.performUndo())
        assertNotNull("Expense must be restored after Undo", repository.expenses.value.find { it.id == exp.id })

        // 2. Delete & Undo Delivery
        val delNum = repository.recordDelivery(
            customerId = custId,
            items = listOf(DeliveryItem("size_19l", "19L", quantity = 4, emptyCollected = 4, unitPrice = 100.0, lineTotal = 400.0)),
            assignedStaffName = "Admin",
            notes = "Undo delivery",
            immediatePaymentAmount = 0.0,
            deliveryDate = testDate
        )
        val del = repository.deliveries.value.first { it.deliveryNumber == delNum }
        assertEquals(400.0, repository.getCustomerById(custId)!!.currentBalance, 0.01)
        viewModel.deleteDelivery(del.id)
        assertNull(repository.deliveries.value.find { it.id == del.id })
        assertEquals(0.0, repository.getCustomerById(custId)!!.currentBalance, 0.01)
        assertNotNull("Undo banner must be offered after deleteDelivery", viewModel.pendingUndoAction.value)
        assertTrue(viewModel.performUndo())
        assertNotNull("Delivery must be restored after Undo", repository.deliveries.value.find { it.id == del.id })
        assertEquals(400.0, repository.getCustomerById(custId)!!.currentBalance, 0.01)

        // 3. Delete & Undo Payment
        val pay = repository.recordPayment(
            customerId = custId,
            amount = 300.0,
            method = PaymentMethod.CASH,
            notes = "Undo payment",
            paymentDate = testDate
        )
        assertEquals(100.0, repository.getCustomerById(custId)!!.currentBalance, 0.01)
        viewModel.deletePayment(pay.id)
        assertNull(repository.payments.value.find { it.id == pay.id })
        assertEquals(400.0, repository.getCustomerById(custId)!!.currentBalance, 0.01)
        assertNotNull("Undo banner must be offered after deletePayment", viewModel.pendingUndoAction.value)
        assertTrue(viewModel.performUndo())
        assertNotNull("Payment must be restored after Undo", repository.payments.value.find { it.id == pay.id })
        assertEquals(100.0, repository.getCustomerById(custId)!!.currentBalance, 0.01)
    }

    @Test
    fun testMonthVsMonthGrowthComparisonAndDailyReportBlock() {
        val cGulberg = repository.addCustomer(Customer(name = "Gulberg Tower", phone = "03001112223", area = "Gulberg"))
        val cDha = repository.addCustomer(Customer(name = "DHA Office", phone = "03001112224", area = "DHA"))

        // Previous month (2026-10): Rs. 2,000 sales, Rs. 500 Fuel
        repository.recordDelivery(
            customerId = cDha,
            items = listOf(DeliveryItem("size_19l", "19L", quantity = 20, emptyCollected = 20, unitPrice = 100.0, lineTotal = 2000.0)),
            assignedStaffName = "Admin",
            notes = "",
            deliveryDate = "2026-10-15"
        )
        repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Oct Fuel",
            amount = 500.0,
            method = PaymentMethod.CASH,
            payee = "Pump",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = "2026-10-15"
        )

        // Current month (2026-11): Rs. 5,000 in Gulberg + Rs. 1,000 in DHA; Rs. 2,000 Fuel (spike +1,500)
        repository.recordDelivery(
            customerId = cGulberg,
            items = listOf(DeliveryItem("size_19l", "19L", quantity = 50, emptyCollected = 50, unitPrice = 100.0, lineTotal = 5000.0)),
            assignedStaffName = "Admin",
            notes = "",
            deliveryDate = "2026-11-18"
        )
        repository.recordDelivery(
            customerId = cDha,
            items = listOf(DeliveryItem("size_19l", "19L", quantity = 10, emptyCollected = 10, unitPrice = 100.0, lineTotal = 1000.0)),
            assignedStaffName = "Admin",
            notes = "",
            deliveryDate = "2026-11-19"
        )
        repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Nov Fuel Spike",
            amount = 2000.0,
            method = PaymentMethod.CASH,
            payee = "Pump",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = "2026-11-19"
        )

        val growth = viewModel.getMonthVsMonthGrowthReport("2026-11-20")
        assertTrue("Current month sales must exceed previous month", growth.salesDiffAmount > 0.0)
        assertEquals("Gulberg", growth.topAreaName)
        assertEquals("Fuel", growth.topSpikeExpenseCategory)
        assertEquals(1500.0, growth.spikeDiffAmount, 0.01)

        val formattedBlock = viewModel.formatMonthVsMonthGrowthBlock("2026-11-20")
        assertTrue(formattedBlock.contains("MONTH-VS-MONTH GROWTH COMPARISON"))
        assertTrue(formattedBlock.contains("Gulberg"))
        assertTrue(formattedBlock.contains("Fuel"))

        val dailySummary = viewModel.generateDailyReportSummary()
        assertTrue(
            "Daily share report must include Month-vs-Month Growth Comparison section",
            dailySummary.contains("MONTH-VS-MONTH GROWTH COMPARISON")
        )
    }
}




