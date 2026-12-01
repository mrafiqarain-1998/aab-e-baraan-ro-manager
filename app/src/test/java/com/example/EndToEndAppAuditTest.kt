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
}
