package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.LoginOutcome
import com.example.data.WaterPlantRepository
import com.example.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WaterPlantBusinessLogicTest {

    private lateinit var repository: WaterPlantRepository

    @Before
    fun setUp() {
        WaterPlantRepository.resetInstanceForTesting()
        val context = ApplicationProvider.getApplicationContext<Context>()
        repository = WaterPlantRepository.getInstance(context)
        repository.switchUserRole(UserRole.ADMIN)
    }

    @Test
    fun testCustomerBottleSizeAssignmentAndIndependence() {
        // Customer A: Assign 19L at Rs. 130 and 6L at Rs. 55
        repository.setCustomerPrice(
            customerId = "test_cust_a",
            bottleSizeId = "size_19l",
            customPrice = 130.0,
            bottleSizeName = "19 Litre Bottle",
            appliedDate = "2026-10-01"
        )
        repository.setCustomerPrice(
            customerId = "test_cust_a",
            bottleSizeId = "size_6l",
            customPrice = 55.0,
            bottleSizeName = "6 Litre Bottle",
            appliedDate = "2026-10-01"
        )

        // Customer B: Assign 12.5L at Rs. 85 and 1.5L at Rs. 350
        repository.setCustomerPrice(
            customerId = "test_cust_b",
            bottleSizeId = "size_12l",
            customPrice = 85.0,
            bottleSizeName = "12.5 Litre Bottle",
            appliedDate = "2026-10-01"
        )
        repository.setCustomerPrice(
            customerId = "test_cust_b",
            bottleSizeId = "size_1_5l",
            customPrice = 350.0,
            bottleSizeName = "1.5L Pack (Carton)",
            appliedDate = "2026-10-01"
        )

        // Verify Customer A rates
        val ratesA = repository.getCustomerRates("test_cust_a").filter { it.isAssigned }
        assertEquals(2, ratesA.size)
        assertEquals(130.0, repository.getCustomerPrice("test_cust_a", "size_19l"), 0.01)
        assertEquals(55.0, repository.getCustomerPrice("test_cust_a", "size_6l"), 0.01)

        // Verify Customer B rates are independent
        val ratesB = repository.getCustomerRates("test_cust_b").filter { it.isAssigned }
        assertEquals(2, ratesB.size)
        assertEquals(85.0, repository.getCustomerPrice("test_cust_b", "size_12l"), 0.01)
        assertEquals(350.0, repository.getCustomerPrice("test_cust_b", "size_1_5l"), 0.01)

        // Unassigned size for Customer A should default to ZERO (0.0) per Customer Rate Rules
        val defaultPriceForA = repository.getCustomerPrice("test_cust_a", "size_12l")
        assertEquals(0.0, defaultPriceForA, 0.01)
    }

    @Test
    fun testEffectiveDatedRateHistoryAndHistoricalIntegrity() {
        val custId = "cust_effective_test"

        // Initial rate on 2026-09-01: Rs. 100
        repository.setCustomerPrice(
            customerId = custId,
            bottleSizeId = "size_19l",
            customPrice = 100.0,
            bottleSizeName = "19 Litre Bottle",
            appliedDate = "2026-09-01"
        )

        // Updated rate on 2026-10-10: Rs. 120
        repository.setCustomerPrice(
            customerId = custId,
            bottleSizeId = "size_19l",
            customPrice = 120.0,
            bottleSizeName = "19 Litre Bottle",
            appliedDate = "2026-10-10"
        )

        // For a delivery on 2026-09-15 (between 09-01 and 10-10), applicable rate must be 100
        val historicalRate = repository.getCustomerRateForDate(custId, "size_19l", "2026-09-15")
        assertEquals(100.0, historicalRate, 0.01)

        // For a delivery on 2026-10-12 (after 10-10), applicable rate must be 120
        val currentRate = repository.getCustomerRateForDate(custId, "size_19l", "2026-10-12")
        assertEquals(120.0, currentRate, 0.01)

        // Verify rate history has 2 entries
        val rateRecord = repository.getCustomerRates(custId).find { it.bottleSizeId == "size_19l" }
        assertNotNull(rateRecord)
        assertEquals(2, rateRecord!!.rateHistory.size)
    }

    @Test
    fun testDeactivateAndReactivateBottleAssignment() {
        val custId = "cust_deact_test"

        repository.setCustomerPrice(
            customerId = custId,
            bottleSizeId = "size_6l",
            customPrice = 60.0,
            bottleSizeName = "6 Litre Bottle",
            appliedDate = "2026-10-01"
        )

        val beforeDeact = repository.getAssignedCustomerRates(custId)
        assertTrue(beforeDeact.any { it.bottleSizeId == "size_6l" && it.isAssigned })

        // Deactivate size
        repository.removeCustomerBottleSize(custId, "size_6l")
        val afterDeact = repository.getAssignedCustomerRates(custId)
        assertFalse(afterDeact.any { it.bottleSizeId == "size_6l" && it.isAssigned })

        // Reactivate size
        repository.reactivateCustomerBottleSize(custId, "size_6l")
        val afterReactivity = repository.getAssignedCustomerRates(custId)
        assertTrue(afterReactivity.any { it.bottleSizeId == "size_6l" && it.isAssigned })
    }

    @Test
    fun testSecurityDepositReconciliation() {
        val custId = "cust_sec_test"
        val custName = "Sec Customer"

        // Initial deposit: 5000
        repository.recordSecurityDepositTransaction(
            SecurityDepositTransaction(
                id = "sec_tx_1",
                customerId = custId,
                customerName = custName,
                amount = 5000.0,
                type = SecurityDepositTransactionType.INITIAL_DEPOSIT,
                date = "2026-09-01",
                paymentMethod = PaymentMethod.CASH
            )
        )

        assertEquals(5000.0, repository.getCustomerSecurityDepositBalance(custId), 0.01)

        // Additional deposit: 2000 -> Total 7000
        repository.recordSecurityDepositTransaction(
            SecurityDepositTransaction(
                id = "sec_tx_2",
                customerId = custId,
                customerName = custName,
                amount = 2000.0,
                type = SecurityDepositTransactionType.ADDITIONAL_DEPOSIT,
                date = "2026-09-15",
                paymentMethod = PaymentMethod.CASH
            )
        )
        assertEquals(7000.0, repository.getCustomerSecurityDepositBalance(custId), 0.01)

        // Partial refund: 1500 -> Remaining 5500
        repository.recordSecurityDepositTransaction(
            SecurityDepositTransaction(
                id = "sec_tx_3",
                customerId = custId,
                customerName = custName,
                amount = 1500.0,
                type = SecurityDepositTransactionType.PARTIAL_REFUND,
                date = "2026-10-01",
                paymentMethod = PaymentMethod.CASH
            )
        )
        assertEquals(5500.0, repository.getCustomerSecurityDepositBalance(custId), 0.01)

        // Adjustment: -500 -> Remaining 5000
        repository.recordSecurityDepositTransaction(
            SecurityDepositTransaction(
                id = "sec_tx_4",
                customerId = custId,
                customerName = custName,
                amount = -500.0,
                type = SecurityDepositTransactionType.ADJUSTMENT,
                date = "2026-10-05",
                paymentMethod = PaymentMethod.CASH
            )
        )
        assertEquals(5000.0, repository.getCustomerSecurityDepositBalance(custId), 0.01)
    }

    @Test
    fun testDeliveryCalculationWithMultipleAssignedBottles() {
        val custId = "cust_multi_del"

        // Create Customer
        val customer = Customer(
            id = custId,
            customerCode = "C-DEL-01",
            name = "Delivery Customer",
            phone = "0300-9999999",
            paymentCycle = PaymentCycle.DAILY
        )
        repository.addCustomer(customer)

        val items = listOf(
            DeliveryItem(
                bottleSizeId = "size_19l",
                bottleName = "19 Litre Bottle",
                quantity = 4,
                unitPrice = 120.0,
                emptyCollected = 4,
                lineTotal = 480.0
            ),
            DeliveryItem(
                bottleSizeId = "size_6l",
                bottleName = "6 Litre Bottle",
                quantity = 2,
                unitPrice = 50.0,
                emptyCollected = 1,
                lineTotal = 100.0
            )
        )

        val delNum = repository.recordDelivery(
            customerId = custId,
            items = items,
            assignedStaffName = "Rider Test",
            notes = "Test Delivery",
            deliveryCharges = 50.0,
            immediatePaymentAmount = 630.0, // Full payment (480 + 100 + 50 = 630)
            paymentMethod = PaymentMethod.CASH
        )

        assertNotNull(delNum)
        assertTrue(delNum.startsWith("DEL-"))

        val savedDel = repository.deliveries.value.find { it.customerId == custId }
        assertNotNull(savedDel)
        assertEquals(580.0, savedDel!!.subtotal, 0.01)
        assertEquals(630.0, savedDel.totalAmount, 0.01)
        assertEquals(6, savedDel.totalFullDelivered)
        // 19L is multiple-use (4 collected); 6L is single-use (emptyCollected sanitized to 0)
        assertEquals(4, savedDel.totalEmptyCollected)
    }

    @Test
    fun testDarkModeToggle() {
        val initial = repository.isDarkMode.value
        repository.toggleDarkMode()
        assertEquals(!initial, repository.isDarkMode.value)
        repository.setDarkMode(true)
        assertTrue(repository.isDarkMode.value)
        repository.setDarkMode(false)
        assertFalse(repository.isDarkMode.value)
    }

    @Test
    fun testAdminDeleteDeliveryRevertsBalanceAndInventory() {
        val custId = "cust_delete_test"
        val cust = Customer(
            id = custId,
            customerCode = "DEL-TEST",
            name = "Test Delete Customer",
            phone = "0300-1112223",
            currentBalance = 0.0,
            emptyBottlesOwed = 0
        )
        repository.addCustomer(cust)

        val items = listOf(
            DeliveryItem(
                bottleSizeId = "size_19l",
                bottleName = "19 Litre Bottle",
                quantity = 5,
                unitPrice = 120.0,
                emptyCollected = 3,
                lineTotal = 600.0
            )
        )

        repository.recordDelivery(
            customerId = custId,
            items = items,
            assignedStaffName = "Rashid Minhas",
            notes = "Test",
            deliveryCharges = 0.0,
            immediatePaymentAmount = 200.0, // Customer owes 400
            paymentMethod = PaymentMethod.CASH
        )

        val recorded = repository.deliveries.value.find { it.customerId == custId }!!
        val custAfterDelivery = repository.getCustomerById(custId)!!
        assertEquals(400.0, custAfterDelivery.currentBalance, 0.01)
        assertEquals(2, custAfterDelivery.emptyBottlesOwed)

        // Non-admin attempt should be rejected
        repository.switchUserRole(UserRole.INCHARGE)
        val nonAdminDelete = repository.deleteDelivery(recorded.id)
        assertFalse(nonAdminDelete)
        assertNotNull(repository.deliveries.value.find { it.id == recorded.id })

        // Admin deletes delivery
        repository.switchUserRole(UserRole.ADMIN)
        val deleteSuccess = repository.deleteDelivery(recorded.id)
        assertTrue(deleteSuccess)

        // Customer balance and empty bottles must be restored back to 0
        val custAfterDelete = repository.getCustomerById(custId)!!
        assertEquals(0.0, custAfterDelete.currentBalance, 0.01)
        assertEquals(0, custAfterDelete.emptyBottlesOwed)
        assertNull(repository.deliveries.value.find { it.id == recorded.id })
    }

    @Test
    fun testAdminDeleteExpense() {
        val voucher = repository.addExpense(
            categoryId = "cat_test",
            categoryName = "Maintenance",
            description = "Filter replacement",
            amount = 1500.0,
            method = PaymentMethod.CASH,
            payee = "Technician",
            notes = "Test expense",
            type = ExpenseType.OPEX
        )

        val recorded = repository.expenses.value.find { it.voucherNumber == voucher }!!

        // Non-admin attempt should be rejected
        repository.switchUserRole(UserRole.INCHARGE)
        val nonAdminDelete = repository.deleteExpense(recorded.id)
        assertFalse(nonAdminDelete)
        assertNotNull(repository.expenses.value.find { it.id == recorded.id })

        // Admin deletes expense
        repository.switchUserRole(UserRole.ADMIN)
        val deleteSuccess = repository.deleteExpense(recorded.id)
        assertTrue(deleteSuccess)
        assertNull(repository.expenses.value.find { it.id == recorded.id })
    }

    @Test
    fun testAdminDeletePaymentRestoresBalance() {
        val custId = "cust_pay_del_test"
        val cust = Customer(
            id = custId,
            customerCode = "PAY-TEST",
            name = "Pay Delete Customer",
            phone = "0300-3334445",
            currentBalance = 1000.0
        )
        repository.addCustomer(cust)

        val payment = repository.recordPayment(
            customerId = custId,
            amount = 400.0,
            method = PaymentMethod.CASH,
            notes = "Cash received"
        )

        val custAfterPay = repository.getCustomerById(custId)!!
        assertEquals(600.0, custAfterPay.currentBalance, 0.01)

        // Admin deletes the payment
        val deleteSuccess = repository.deletePayment(payment.id)
        assertTrue(deleteSuccess)

        // Customer balance should be restored back to 1000
        val custAfterDelete = repository.getCustomerById(custId)!!
        assertEquals(1000.0, custAfterDelete.currentBalance, 0.01)
        assertNull(repository.payments.value.find { it.id == payment.id })
    }

    @Test
    fun testSupervisorRoleTitleAndDisplay() {
        assertEquals("Supervisor (سپروائزر)", UserRole.INCHARGE.displayName)
        assertEquals("سپروائزر", UserRole.INCHARGE.urduTitle)

        repository.switchUserRole(UserRole.INCHARGE)
        assertEquals(UserRole.INCHARGE, repository.currentUser.value.role)
        assertEquals("Rashid Minhas (Supervisor)", repository.currentUser.value.name)
    }

    @Test
    fun testViewOnlyRoleRestrictions() {
        repository.switchUserRole(UserRole.VIEW_ONLY)
        assertEquals(UserRole.VIEW_ONLY, repository.currentUser.value.role)

        // View-only cannot create customers
        val custResult = repository.addCustomer(
            Customer(id = "cust_vo_test", name = "VO Cust", phone = "0300-0000000")
        )
        assertEquals("", custResult)

        // View-only cannot record delivery
        val delResult = repository.recordDelivery(
            customerId = "cust_vo_test",
            items = listOf(DeliveryItem(bottleSizeId = "size_19l", bottleName = "19L", quantity = 1, unitPrice = 120.0, lineTotal = 120.0)),
            assignedStaffName = "Staff",
            notes = "Test"
        )
        assertTrue(delResult.contains("View-only"))

        // View-only cannot add expenses
        val expResult = repository.addExpense(
            categoryId = "cat_test",
            categoryName = "Misc",
            description = "Test expense",
            amount = 100.0,
            method = PaymentMethod.CASH,
            payee = "Vendor",
            notes = "None"
        )
        assertEquals("", expResult)
    }

    @Test
    fun testAuthorizedVsUnauthorizedGoogleLogin() {
        // 1. Primary Admin is always authorized with ADMIN role
        val adminAuth = repository.handleGoogleAuthSuccess(
            uid = "uid_admin_primary",
            email = "mrafiqarain1998@gmail.com",
            displayName = "Muhammad Rafiq"
        )
        assertTrue(adminAuth)
        assertEquals(UserRole.ADMIN, repository.currentUser.value.role)

        // 1b. Removed old admin email must be rejected
        val removedAdminAuth = repository.handleGoogleAuthSuccess(
            uid = "uid_removed_old",
            email = "muhammadrafiq.utopia@gmail.com",
            displayName = "Old Admin"
        )
        assertFalse(removedAdminAuth)

        // 2. Stranger/unapproved Google account must be rejected
        val strangerAuth = repository.handleGoogleAuthSuccess(
            uid = "uid_stranger_1",
            email = "hacker.unknown@gmail.com",
            displayName = "Attacker"
        )
        assertFalse(strangerAuth)

        // 3. Admin creates an approved incharge and viewer account
        repository.switchUserRole(UserRole.ADMIN)
        repository.createUserAccount(
            UserAccount(
                username = "incharge",
                name = "Rashid Minhas",
                phone = "0300-1234567",
                role = UserRole.INCHARGE,
                active = true
            )
        )
        repository.createUserAccount(
            UserAccount(
                username = "viewer",
                name = "Plant Auditor",
                phone = "0300-7654321",
                role = UserRole.VIEW_ONLY,
                active = true
            )
        )

        // Approved staff member matching an authorized username is granted their role
        val inchargeAuth = repository.handleGoogleAuthSuccess(
            uid = "uid_incharge_staff",
            email = "incharge@aabebaraan.com",
            displayName = "Rashid Minhas"
        )
        assertTrue(inchargeAuth)
        assertEquals(UserRole.INCHARGE, repository.currentUser.value.role)

        // 4. Approved viewer matching viewer username is granted VIEW_ONLY
        val viewerAuth = repository.handleGoogleAuthSuccess(
            uid = "uid_viewer_staff",
            email = "viewer@aabebaraan.com",
            displayName = "Plant Auditor"
        )
        assertTrue(viewerAuth)
        assertEquals(UserRole.VIEW_ONLY, repository.currentUser.value.role)
    }

    @Test
    fun testUnpaidDeliveryTurnsToPaidWhenPaymentReceivedOnDashboard() {
        val custId = "cust_unpaid_test"
        val cust = Customer(
            id = custId,
            name = "Tariq Mahmood",
            customerCode = "CUST-999",
            phone = "03009998877",
            area = "Model Town",
            currentBalance = 0.0
        )
        repository.addCustomer(cust)

        // Create an unpaid delivery with 5 bottles of 19L (Total Rs. 650, Unpaid)
        val delNumber = repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(bottleSizeId = "size_19l", bottleName = "19 Litre", quantity = 5, unitPrice = 130.0, emptyCollected = 5, lineTotal = 650.0)
            ),
            assignedStaffName = "Rider Ali",
            notes = "Test Unpaid Delivery",
            deliveryCharges = 0.0,
            immediatePaymentAmount = 0.0
        )
        val delivery = repository.deliveries.value.first { it.deliveryNumber == delNumber }
        val deliveryId = delivery.id

        // Verify initial state: delivery is Unpaid with 0 payment collected
        val initialDel = repository.deliveries.value.find { it.id == deliveryId }
        assertNotNull(initialDel)
        assertEquals(0.0, initialDel!!.paymentCollected, 0.01)
        assertEquals("Unpaid", initialDel.paymentMethod)

        // Customer receives cash on Dashboard (Receive Payment Screen with synthetic/invoice allocation)
        val payment = repository.recordPayment(
            customerId = custId,
            amount = 650.0,
            method = PaymentMethod.CASH,
            manualAllocations = mapOf("inv_$deliveryId" to 650.0),
            notes = "Full cash received on dashboard"
        )
        assertNotNull(payment)

        // Verify that delivery in repository now reflects Paid status!
        val updatedDel = repository.deliveries.value.find { it.id == deliveryId }
        assertNotNull(updatedDel)
        assertEquals(650.0, updatedDel!!.paymentCollected, 0.01)
        assertEquals("Cash (Naqd)", updatedDel.paymentMethod)
    }

    @Test
    fun testDirectMarkDeliveryAsPaid() {
        val custId = "cust_direct_pay_test"
        val cust = Customer(id = custId, name = "Direct Pay Customer", phone = "03112223344", currentBalance = 300.0)
        repository.addCustomer(cust)

        val delNumber = repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(bottleSizeId = "size_19l", bottleName = "19 Litre", quantity = 2, unitPrice = 150.0, emptyCollected = 2, lineTotal = 300.0)
            ),
            assignedStaffName = "Rider Ali",
            notes = "Direct Pay Delivery",
            immediatePaymentAmount = 0.0
        )
        val delivery = repository.deliveries.value.first { it.deliveryNumber == delNumber }
        val deliveryId = delivery.id

        // Direct receive payment from delivery card
        val success = repository.markDeliveryAsPaid(deliveryId = deliveryId, amountPaid = 300.0, method = PaymentMethod.CASH)
        assertTrue(success)

        val updatedDel = repository.deliveries.value.find { it.id == deliveryId }
        assertNotNull(updatedDel)
        assertEquals(300.0, updatedDel!!.paymentCollected, 0.01)
        assertEquals("Cash (Naqd)", updatedDel.paymentMethod)
    }

    @Test
    fun testAdminStockEditingAndReset() {
        repository.switchUserRole(UserRole.ADMIN)

        // 1. Admin directly edits bottle stock counts
        val editSuccess = repository.editBottleStock(
            bottleSizeId = "size_19l",
            full = 150,
            empty = 80,
            damaged = 5,
            withCustomers = 200,
            withStaff = 15
        )
        assertTrue(editSuccess)

        val inv = repository.inventory.value.find { it.bottleSizeId == "size_19l" }
        assertNotNull(inv)
        assertEquals(150, inv!!.atPlantFull)
        assertEquals(80, inv.atPlantEmpty)
        assertEquals(5, inv.damaged)
        assertEquals(200, inv.withCustomers)
        assertEquals(15, inv.withStaff)

        // 2. Admin deletes bottle stock record
        val deleteSuccess = repository.deleteBottleStock("size_19l")
        assertTrue(deleteSuccess)

        val deletedInv = repository.inventory.value.find { it.bottleSizeId == "size_19l" }
        assertNull("Deleted bottle stock should be removed from inventory", deletedInv)
    }

    @Test
    fun testDailyPlantExpenseRecording() {
        repository.switchUserRole(UserRole.ADMIN)

        val expense = repository.recordDailyPlantExpense(
            categoryId = "cat_electricity",
            categoryName = "Electricity Bill (WAPDA)",
            description = "Monthly Plant Electricity Bill",
            amount = 12500.0,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            payee = "IESCO / WAPDA",
            notes = "Paid via online banking"
        )

        assertNotNull(expense)
        assertEquals(12500.0, expense.amount, 0.01)
        assertEquals(PaymentMethod.BANK_TRANSFER, expense.paymentMethod)

        // Verify present in expenses flow
        val found = repository.expenses.value.find { it.id == expense.id }
        assertNotNull(found)
        assertEquals(12500.0, found!!.amount, 0.01)
    }

    @Test
    fun testReturnBottlesFromCustomerAndInventoryAdjustment() {
        repository.switchUserRole(UserRole.ADMIN)

        // Register a customer with 10 empty bottles owed
        val custId = repository.addCustomer(
            Customer(
                name = "Babar Azam",
                phone = "0300-1112233",
                address = "Gulberg Greens, Islamabad",
                area = "Gulberg",
                type = CustomerType.HOME,
                paymentCycle = PaymentCycle.WEEKLY,
                paymentDueDate = "2026-11-15",
                openingBalance = 0.0,
                emptyBottlesOwed = 10,
                whatsapp = "03001112233"
            )
        )

        val custBefore = repository.getCustomerById(custId)
        assertNotNull(custBefore)
        assertEquals(10, custBefore!!.emptyBottlesOwed)

        // Customer returns 4 empty bottles
        repository.returnBottlesFromCustomer(
            customerId = custId,
            bottleSizeId = "size_19l",
            count = 4,
            isFull = false,
            reason = "Customer returned excess bottles"
        )

        // Customer should now owe 10 - 4 = 6 bottles
        val custAfter = repository.getCustomerById(custId)
        assertNotNull(custAfter)
        assertEquals(6, custAfter!!.emptyBottlesOwed)

        // Verify movement logged
        val movement = repository.bottleMovements.value.firstOrNull { it.customerId == custId }
        assertNotNull(movement)
        assertEquals(4, movement!!.quantity)
        assertEquals(BottleMovementType.RETURN_IN, movement.movementType)
    }

    @Test
    fun testAddAndDeleteExpenseCategory() {
        repository.switchUserRole(UserRole.ADMIN)

        repository.addExpenseCategory(
            name = "Plant Fuel & Diesel",
            urdu = "پلانٹ ڈیزل و فیول",
            type = ExpenseType.OPEX
        )

        val cat = repository.expenseCategories.value.find { it.name == "Plant Fuel & Diesel" }
        assertNotNull(cat)
        assertEquals("پلانٹ ڈیزل و فیول", cat!!.urduName)

        val deleted = repository.deleteExpenseCategory(cat.id)
        assertTrue(deleted)
        assertNull(repository.expenseCategories.value.find { it.id == cat.id })
    }

    @Test
    fun testSwitchUserByCredentialsAndInactiveProtection() {
        repository.switchUserRole(UserRole.ADMIN)
        repository.createUserAccount(
            UserAccount(
                id = "staff_switch_1",
                username = "driver_ali",
                password = "secret99",
                name = "Ali Raza",
                phone = "0300-1110000",
                role = UserRole.INCHARGE,
                active = true
            )
        )

        // Ensure Admin has a custom strong password (default admin123 is permanently retired)
        assertTrue(repository.changeUserPassword("user_admin_01", "AdminStrong@99"))

        // Missing password or wrong password rejected
        assertFalse(repository.switchUserByCredentials("driver_ali", "").first)
        assertFalse(repository.switchUserByCredentials("driver_ali", "wrong").first)

        // Valid credentials switch to user's assigned role & name
        val okSwitch = repository.switchUserByCredentials("driver_ali", "secret99")
        assertTrue(okSwitch.first)
        assertEquals(UserRole.INCHARGE, repository.currentUser.value.role)
        assertEquals("Ali Raza", repository.currentUser.value.name)

        // Deactivate user as Admin -> switching into inactive user rejected
        val adminAcc = repository.userAccounts.value.first { it.id == "user_admin_01" }
        assertTrue(repository.switchUserByCredentials(adminAcc.username, "AdminStrong@99").first)
        val toggled = repository.toggleUserAccountActive("staff_switch_1")
        assertTrue(toggled.first)
        val inactiveSwitch = repository.switchUserByCredentials("driver_ali", "secret99")
        assertFalse(inactiveSwitch.first)
    }

    @Test
    fun testDeleteProtectionAndChangeOwnPassword() {
        repository.switchUserRole(UserRole.ADMIN)
        // Primary admin account cannot be deleted or deactivated
        assertFalse(repository.deleteUserAccount("user_admin_01").first)
        assertFalse(repository.toggleUserAccountActive("user_admin_01").first)

        // Staff account can be deleted cleanly
        repository.createUserAccount(
            UserAccount(
                id = "staff_del_1",
                username = "temp_staff",
                password = "pass123",
                name = "Temp Staff",
                role = UserRole.VIEW_ONLY,
                active = true
            )
        )
        assertTrue(repository.deleteUserAccount("staff_del_1").first)
        assertNull(repository.userAccounts.value.find { it.id == "staff_del_1" })

        // Change own password checks current password first
        val adminAcc = repository.userAccounts.value.first { it.id == "user_admin_01" }
        assertTrue(repository.changeUserPassword("user_admin_01", "InitialAdmin@88"))
        assertFalse(repository.changeOwnPassword("wrong_curr", "newpass12").first)
        assertTrue(repository.changeOwnPassword("InitialAdmin@88", "newAdmin99").first)
        assertTrue(repository.switchUserByCredentials(adminAcc.username, "newAdmin99").first)
    }

    @Test
    fun testAddBottleStockPaymentSourceAndMode() {
        repository.switchUserRole(UserRole.ADMIN)
        val initialExpCount = repository.expenses.value.size
        val initialEmpty = repository.inventory.value.find { it.bottleSizeId == "size_19l" }?.atPlantEmpty ?: 0
        val testDate = "2026-11-01"
        val baselineDrawer = repository.getDailyCashSummary(testDate)

        // Pay from Investment Account -> adds stock to Plant Empty AND logs Expense with PAY_FROM_INVESTMENT
        val invPurchase = repository.refillBottleStock(
            bottleSizeId = "size_19l",
            quantity = 10,
            purchaseDate = testDate,
            supplierName = "Plastics Co",
            unitPurchaseRate = 500.0,
            notes = "Investment batch",
            paymentSource = PaymentSource.PAY_FROM_INVESTMENT,
            paymentMode = StockPaymentMode.CASH
        )
        assertTrue(invPurchase.first)
        assertEquals(initialExpCount + 1, repository.expenses.value.size)
        val invExp = repository.expenses.value.first()
        assertEquals(5000.0, invExp.amount, 0.01)
        assertEquals(PaymentSource.PAY_FROM_INVESTMENT, invExp.paymentSource)
        val afterInvEmpty = repository.inventory.value.find { it.bottleSizeId == "size_19l" }?.atPlantEmpty ?: 0
        assertEquals(initialEmpty + 10, afterInvEmpty)
        // Daily Cash Drawer must NOT deduct Investment Account expenses
        assertEquals(baselineDrawer.cashExpenses, repository.getDailyCashSummary(testDate).cashExpenses, 0.01)

        // Pay from Sale -> adds stock to Plant Empty AND records CAPEX Expense with PAY_FROM_SALE
        val salePurchase = repository.refillBottleStock(
            bottleSizeId = "size_19l",
            quantity = 5,
            purchaseDate = testDate,
            supplierName = "Plastics Co",
            unitPurchaseRate = 500.0,
            notes = "From sale drawer",
            paymentSource = PaymentSource.PAY_FROM_SALE,
            paymentMode = StockPaymentMode.CASH
        )
        assertTrue(salePurchase.first)
        assertEquals(initialExpCount + 2, repository.expenses.value.size)
        val saleExp = repository.expenses.value.first()
        assertEquals(2500.0, saleExp.amount, 0.01)
        assertEquals(PaymentSource.PAY_FROM_SALE, saleExp.paymentSource)
        // Daily Cash Closing deducts ONLY OPEX + PAY_FROM_SALE expenses (CAPEX bottle purchase is excluded!)
        assertEquals(ExpenseType.CAPEX, saleExp.expenseType)
        assertEquals(baselineDrawer.cashExpenses, repository.getDailyCashSummary(testDate).cashExpenses, 0.01)
        assertEquals(baselineDrawer.excludedCapexExpenses + 7500.0, repository.getDailyCashSummary(testDate).excludedCapexExpenses, 0.01)

        // Single-use Add Stock must ALSO increase Plant Empty (not Plant Full)
        val singleSize = repository.bottleSizes.value.first { it.usageType == BottleUsageType.ONE_TIME }
        val beforeSingleEmpty = repository.inventory.value.find { it.bottleSizeId == singleSize.id }?.atPlantEmpty ?: 0
        val beforeSingleFull = repository.inventory.value.find { it.bottleSizeId == singleSize.id }?.atPlantFull ?: 0
        val singlePurchase = repository.refillBottleStock(
            bottleSizeId = singleSize.id,
            quantity = 50,
            purchaseDate = testDate,
            supplierName = "PET Suppliers",
            unitPurchaseRate = 10.0,
            notes = "Single-use empty bottles",
            paymentSource = PaymentSource.PAY_FROM_SALE,
            paymentMode = StockPaymentMode.CASH
        )
        assertTrue(singlePurchase.first)
        val afterSingleInv = repository.inventory.value.find { it.bottleSizeId == singleSize.id }!!
        assertEquals(beforeSingleEmpty + 50, afterSingleInv.atPlantEmpty)
        assertEquals(beforeSingleFull, afterSingleInv.atPlantFull)
    }

    @Test
    fun testSingleUseRefillBatchAndIssueBounds() {
        repository.switchUserRole(UserRole.ADMIN)

        // Refill Batch strictly rejects Multiple Time bottle
        val rejectMulti = repository.refillSingleUseBatch("size_19l", 20, "2026-11-01", "Invalid")
        assertFalse(rejectMulti.first)

        val singleSize = repository.bottleSizes.value.first { it.usageType == BottleUsageType.ONE_TIME }
        // 1. Add 100 empty single-use bottles -> increases Plant Empty
        assertTrue(
            repository.refillBottleStock(
                bottleSizeId = singleSize.id,
                quantity = 100,
                purchaseDate = "2026-11-01",
                supplierName = "PET Co",
                unitPurchaseRate = 10.0,
                notes = "Empty single-use stock"
            ).first
        )
        val afterAddInv = repository.inventory.value.find { it.bottleSizeId == singleSize.id }!!

        // 2. Issuing more than Plant Empty to RO Plant is rejected
        val failTooMuchEmpty = repository.issueBottleStock(
            bottleSizeId = singleSize.id,
            target = BottleIssueTarget.INTERNAL_USE,
            customerId = null,
            quantity = afterAddInv.atPlantEmpty + 100,
            issueDate = "2026-11-01",
            deposit = 0.0,
            notes = "Overdraw"
        )
        assertFalse(failTooMuchEmpty.first)

        // 3. Issue 40 to RO Plant -> moves Plant Empty to In Use
        val okRoIssue = repository.issueBottleStock(
            bottleSizeId = singleSize.id,
            target = BottleIssueTarget.INTERNAL_USE,
            customerId = null,
            quantity = 40,
            issueDate = "2026-11-01",
            deposit = 0.0,
            notes = "RO Plant line"
        )
        assertTrue(okRoIssue.first)
        val afterRoInv = repository.inventory.value.find { it.bottleSizeId == singleSize.id }!!
        assertEquals(afterAddInv.atPlantEmpty - 40, afterRoInv.atPlantEmpty)
        assertEquals(afterAddInv.inUse + 40, afterRoInv.inUse)

        // 4. Refill Batch exceeding In Use must be rejected
        val overRefill = repository.refillSingleUseBatch(singleSize.id, afterRoInv.inUse + 1, "2026-11-01", "Too many")
        assertFalse(overRefill.first)

        // 5. Refill Batch within In Use moves In Use -> Plant Full
        val okBatch = repository.refillSingleUseBatch(singleSize.id, 30, "2026-11-01", "Morning fill")
        assertTrue(okBatch.first)
        val afterBatchInv = repository.inventory.value.find { it.bottleSizeId == singleSize.id }!!
        assertEquals(afterRoInv.inUse - 30, afterBatchInv.inUse)
        assertEquals(afterRoInv.atPlantFull + 30, afterBatchInv.atPlantFull)
    }

    @Test
    fun testBottleLossAndMaterialDamageMalfunction() {
        repository.switchUserRole(UserRole.ADMIN)
        repository.editBottleStock("size_19l", full = 20, empty = 10, damaged = 0)

        // Exceeding Plant Full stock rejected
        assertFalse(repository.recordBottleLossOrDamage(BottleLossSource.PLANT_FULL, "size_19l", 25, "2026-11-01", "Broken").first)
        // Valid loss updates Plant Full & Damaged
        assertTrue(repository.recordBottleLossOrDamage(BottleLossSource.PLANT_FULL, "size_19l", 3, "2026-11-01", "Dropped").first)
        val invAfter = repository.inventory.value.find { it.bottleSizeId == "size_19l" }!!
        assertEquals(17, invAfter.atPlantFull)
        assertEquals(3, invAfter.damaged)

        // Material Add + Damage + Malfunction bounds
        val matId = repository.addFactoryMaterial(
            FactoryMaterial(
                name = "RO Cartridge 20in",
                itemCategory = "Filter & Cartridge",
                uom = "Piece",
                openingStock = 10.0,
                currentStock = 10.0,
                purchaseRate = 450.0
            )
        )
        assertFalse(repository.recordMaterialDamageOrMalfunction(matId, MaterialActionType.DAMAGE, 15.0, "2026-11-01", "Too high").first)
        assertTrue(repository.recordMaterialDamageOrMalfunction(matId, MaterialActionType.DAMAGE, 2.0, "2026-11-01", "Cracked").first)
        assertTrue(repository.recordMaterialDamageOrMalfunction(matId, MaterialActionType.MALFUNCTION, 3.0, "2026-11-01", "Faulty valve").first)
        val updatedMat = repository.factoryMaterials.value.find { it.id == matId }!!
        assertEquals(5.0, updatedMat.currentStock, 0.01)
    }

    @Test
    fun testExpensePaymentSourceCategoriesAndPdf() {
        repository.switchUserRole(UserRole.ADMIN)

        // Verify all 13 requested categories exist in SampleData
        val catNames = com.example.data.SampleData.expenseCategories.map { it.name.lowercase() }
        listOf(
            "asset / machinery",
            "entertainment",
            "fuel / rent",
            "electricity bill",
            "plant maintenance",
            "vehicle maintenance",
            "filter and cartridge",
            "packing material",
            "chemical and mineral",
            "general",
            "staff salary",
            "raw material",
            "others"
        ).forEach { expected ->
            assertTrue("Missing category: $expected", catNames.contains(expected))
        }

        val testDate = "2026-11-12"
        val baselineSummary = repository.getDailyCashSummary(testDate)

        // Expense paid from Investment must NOT deduct from Sale Cash Drawer
        val invVoucher = repository.addExpense(
            categoryId = "cat_asset_machinery",
            categoryName = "Asset / Machinery",
            description = "New Booster Pump",
            amount = 5000.0,
            method = PaymentMethod.CASH,
            payee = "Al-Fatah Machinery",
            notes = "Paid by owner investment",
            type = ExpenseType.CAPEX,
            expenseDate = testDate,
            paymentSource = PaymentSource.PAY_FROM_INVESTMENT
        )
        val afterInvSummary = repository.getDailyCashSummary(testDate)
        assertEquals(baselineSummary.cashExpenses, afterInvSummary.cashExpenses, 0.01)

        // Expense paid from Sale MUST deduct from Sale Cash Drawer
        val saleVoucher = repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel / Rent",
            description = "Van Diesel",
            amount = 1200.0,
            method = PaymentMethod.CASH,
            payee = "PSO Pump",
            notes = "Daily route fuel",
            type = ExpenseType.OPEX,
            expenseDate = testDate,
            paymentSource = PaymentSource.PAY_FROM_SALE
        )
        val afterSaleSummary = repository.getDailyCashSummary(testDate)
        assertEquals(baselineSummary.cashExpenses + 1200.0, afterSaleSummary.cashExpenses, 0.01)

        // Non-admin cannot edit or delete expense; Admin can edit & delete
        val saleExp = repository.expenses.value.first { it.voucherNumber == saleVoucher }
        repository.switchUserRole(UserRole.INCHARGE)
        assertFalse(repository.updateExpense(saleExp.copy(amount = 1500.0)))
        assertFalse(repository.deleteExpense(saleExp.id))

        repository.switchUserRole(UserRole.ADMIN)
        assertTrue(repository.updateExpense(saleExp.copy(amount = 1500.0, payee = "Shell Pump")))
        val editedExp = repository.expenses.value.first { it.id == saleExp.id }
        assertEquals(1500.0, editedExp.amount, 0.01)
        assertEquals("Shell Pump", editedExp.payee)

        // Verify Expense voucher summary formatting for sharing
        val summary = com.example.util.PdfGenerator.buildExpenseShareSummary(editedExp)
        assertTrue(summary.contains(saleVoucher))
        assertTrue(summary.contains("Rs. 1500"))
        assertTrue(summary.contains("Shell Pump"))
        assertTrue(summary.contains("From Sale"))

        // Cleanup expense
        val invExp = repository.expenses.value.first { it.voucherNumber == invVoucher }
        assertTrue(repository.deleteExpense(editedExp.id))
        assertTrue(repository.deleteExpense(invExp.id))
    }

    @Test
    fun testDeliveryRatesInstallmentsAndAdminEdit() {
        repository.switchUserRole(UserRole.ADMIN)
        val custId = repository.addCustomer(
            Customer(
                id = "cust_del_test",
                name = "Test Delivery Customer",
                phone = "03001234567",
                area = "DHA Phase 5",
                emptyBottlesOwed = 2,
                currentBalance = 0.0
            )
        )
        val customer = repository.customers.value.first { it.id == custId }
        val initialBalance = customer.currentBalance
        val initialEmptiesOwed = customer.emptyBottlesOwed

        // 1. Assign custom rate for 19L & verify getCustomerRateForDate resolves it
        repository.setCustomerPrice(
            customerId = customer.id,
            bottleSizeId = "size_19l",
            customPrice = 160.0,
            bottleSizeName = "19 Liter",
            appliedDate = "2026-11-01"
        )
        assertEquals(160.0, repository.getCustomerRateForDate(customer.id, "size_19l", "2026-11-12"), 0.01)

        // 2. Record Credit delivery combining Multi-Time (19L) + One-Time (500ml) with Delivery Charges
        val items = listOf(
            DeliveryItem(
                bottleSizeId = "size_19l",
                bottleName = "19 Liter",
                quantity = 4,
                emptyCollected = 2,
                unitPrice = 160.0,
                lineTotal = 640.0
            ),
            DeliveryItem(
                bottleSizeId = "size_500ml",
                bottleName = "500 ml",
                quantity = 10,
                emptyCollected = 0, // Locked for single-use
                unitPrice = 30.0,
                lineTotal = 300.0
            )
        )
        val delNumber = repository.recordDelivery(
            customerId = customer.id,
            items = items,
            assignedStaffName = "Tariq",
            notes = "Credit test delivery",
            deliveryCharges = 60.0,
            immediatePaymentAmount = 0.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = "2026-11-10"
        )
        val delivery = repository.deliveries.value.first { it.deliveryNumber == delNumber }
        assertEquals(1000.0, delivery.totalAmount, 0.01)
        assertEquals("Unpaid", delivery.paymentMethod)
        assertEquals(0.0, delivery.paymentCollected, 0.01)

        // Customer empties owed increases ONLY by (4 - 2) = 2 (500ml one-time is NOT counted as owed)
        val custAfterDel = repository.customers.value.first { it.id == customer.id }
        assertEquals(initialEmptiesOwed + 2, custAfterDel.emptyBottlesOwed)
        assertEquals(initialBalance + 1000.0, custAfterDel.currentBalance, 0.01)

        // 3. Partial installment 1 (Cash Rs. 400) + Partial installment 2 (Online Rs. 600)
        assertTrue(repository.markDeliveryAsPaid(delivery.id, amountPaid = 400.0, method = PaymentMethod.CASH))
        val afterFirstPay = repository.deliveries.value.first { it.id == delivery.id }
        assertEquals(400.0, afterFirstPay.paymentCollected, 0.01)

        assertTrue(repository.markDeliveryAsPaid(delivery.id, amountPaid = 600.0, method = PaymentMethod.BANK_TRANSFER))
        val afterSecondPay = repository.deliveries.value.first { it.id == delivery.id }
        assertEquals(1000.0, afterSecondPay.paymentCollected, 0.01)

        val relatedPayments = com.example.util.PdfGenerator.findRelatedPaymentsForDelivery(afterSecondPay, repository.payments.value)
        assertEquals(2, relatedPayments.size)
        assertEquals(1000.0, relatedPayments.sumOf { it.amount }, 0.01)

        // 4. Non-admin cannot edit delivery; Admin can edit delivery date, qty & charges cleanly
        val editedItems = listOf(
            items[0].copy(quantity = 5, emptyCollected = 3, lineTotal = 800.0),
            items[1]
        )
        val editedPayload = afterSecondPay.copy(
            date = "2026-11-11",
            items = editedItems,
            totalFullDelivered = 15,
            totalEmptyCollected = 3,
            subtotal = 1100.0,
            deliveryCharges = 100.0,
            totalAmount = 1200.0
        )

        repository.switchUserRole(UserRole.INCHARGE)
        assertFalse(repository.updateDelivery(editedPayload))

        repository.switchUserRole(UserRole.ADMIN)
        assertTrue(repository.updateDelivery(editedPayload))

        val updatedDel = repository.deliveries.value.first { it.id == delivery.id }
        assertEquals("2026-11-11", updatedDel.date)
        assertEquals(1200.0, updatedDel.totalAmount, 0.01)

        val updatedInvoice = repository.invoices.value.first { it.id == updatedDel.invoiceId }
        assertEquals("2026-11-11", updatedInvoice.date)
        assertEquals(1200.0, updatedInvoice.totalAmount, 0.01)
        assertEquals(200.0, updatedInvoice.balanceDue, 0.01)

        // Clean up test delivery
        assertTrue(repository.deleteDelivery(delivery.id))
    }

    @Test
    fun testPerSizeBottleAllocationIssueReturnAndDamage() {
        repository.switchUserRole(UserRole.ADMIN)
        val custId = repository.addCustomer(
            Customer(
                id = "cust_alloc_sizes",
                name = "Multi Size Allocation Customer",
                phone = "03005556677",
                area = "Bahria Town"
            )
        )

        // Seed Plant Empty stock before issuing multiple-use bottles to customer
        repository.editBottleStock("size_19l", full = 10, empty = 20, damaged = 0)
        repository.editBottleStock("size_12l", full = 10, empty = 20, damaged = 0)

        // Issue 6 bottles of 19L and 4 bottles of 12.5L
        repository.issueBottlesToCustomer(custId, "size_19l", 6, 3000.0)
        repository.issueBottlesToCustomer(custId, "size_12l", 4, 1600.0)

        // Return 2 bottles of 19L and 1 bottle of 12.5L
        repository.returnBottlesFromCustomer(custId, "size_19l", 2, isFull = false, reason = "Routine return")
        repository.returnBottlesFromCustomer(custId, "size_12l", 1, isFull = false, reason = "Routine return")

        // Mark 1 damaged on 19L
        repository.recordCustomerDamage(custId, "size_19l", 1, "Cracked neck")

        val alloc19 = repository.customerAllocations.value.first { it.customerId == custId && it.bottleSizeId == "size_19l" }
        val alloc12 = repository.customerAllocations.value.first { it.customerId == custId && it.bottleSizeId == "size_12l" }

        assertEquals(6, alloc19.totalIssued)
        assertEquals(2, alloc19.returnedCount)
        assertEquals(1, alloc19.damagedCount)
        assertEquals(3, alloc19.emptyHeld)

        assertEquals(4, alloc12.totalIssued)
        assertEquals(1, alloc12.returnedCount)
        assertEquals(0, alloc12.damagedCount)
        assertEquals(3, alloc12.emptyHeld)

        val updatedCust = repository.getCustomerById(custId)!!
        assertEquals(6, updatedCust.emptyBottlesOwed)
    }

    @Test
    fun testRefillBatchPacketConversionExampleScenario() {
        repository.switchUserRole(UserRole.ADMIN)
        val size500 = repository.bottleSizes.value.firstOrNull { it.id == "size_500ml" }
            ?: repository.bottleSizes.value.first { it.usageType == BottleUsageType.ONE_TIME }

        // Start clean on 500ml
        repository.editBottleStock(size500.id, full = 0, empty = 0, damaged = 0, withCustomers = 0, withStaff = 0)

        // Step 1: Add 200 bottles -> all go to Plant Empty
        assertTrue(
            repository.refillBottleStock(
                bottleSizeId = size500.id,
                quantity = 200,
                purchaseDate = "2026-11-14",
                supplierName = "PET Factory",
                unitPurchaseRate = 8.0,
                notes = "Initial 200 empty"
            ).first
        )
        val afterAdd = repository.inventory.value.first { it.bottleSizeId == size500.id }
        assertEquals(200, afterAdd.atPlantEmpty)
        assertEquals(0, afterAdd.inUse)
        assertEquals(0, afterAdd.atPlantFull)

        // Step 2: Issue 125 bottles to RO Plant -> Plant Empty = 75, In Use = 125
        assertTrue(
            repository.issueBottleStock(
                bottleSizeId = size500.id,
                target = BottleIssueTarget.INTERNAL_USE,
                customerId = null,
                quantity = 125,
                issueDate = "2026-11-14",
                deposit = 0.0,
                notes = "Shift 1 bottling"
            ).first
        )
        val afterRo = repository.inventory.value.first { it.bottleSizeId == size500.id }
        assertEquals(75, afterRo.atPlantEmpty)
        assertEquals(125, afterRo.inUse)

        // Validation guards
        assertFalse(repository.refillSingleUseBatchWithConversion(size500.id, 130, 12, 0, "2026-11-14", "").first) // exceeds In Use
        assertFalse(repository.refillSingleUseBatchWithConversion(size500.id, 125, 12, 126, "2026-11-14", "").first) // damaged > refill
        assertFalse(repository.refillSingleUseBatchWithConversion(size500.id, 125, 10, 5, "2026-11-14", "").first) // invalid packet size

        // Step 3: Exact prompt example -> Refill 125, Packet Size 12, Damaged 5
        // Expected: In Use = 0, Usable = 120, Complete Packets = 10, Remaining Loose = 0, Plant Full = 120, Damaged = 5
        val convResult = repository.refillSingleUseBatchWithConversion(
            bottleSizeId = size500.id,
            refillQuantity = 125,
            packetSize = 12,
            damagedQuantity = 5,
            date = "2026-11-14",
            notes = "Batch #1"
        )
        assertTrue(convResult.first)

        val afterConv = repository.inventory.value.first { it.bottleSizeId == size500.id }
        assertEquals(75, afterConv.atPlantEmpty)
        assertEquals(0, afterConv.inUse)
        assertEquals(120, afterConv.atPlantFull)
        assertEquals(10, afterConv.fullPackets)
        assertEquals(0, afterConv.fullLooseBottles)
        assertEquals(5, afterConv.damaged)

        val latestRec = repository.bottleRefills.value.first()
        assertEquals(120, latestRec.quantityFilled)
        assertEquals(12, latestRec.packetSize)
        assertEquals(10, latestRec.completePackets)
        assertEquals(120, latestRec.packedBottles)
        assertEquals(0, latestRec.looseBottles)
        assertEquals(5, latestRec.damagedBottles)

        // Step 4: Test remaining loose bottles case (issue remaining 75, refill 75 with 24-pack & 1 damaged -> 74 usable = 3 packets + 2 loose)
        assertTrue(repository.issueBottleStock(size500.id, BottleIssueTarget.INTERNAL_USE, null, 75, "2026-11-14", 0.0, "Shift 2").first)
        assertTrue(repository.refillSingleUseBatchWithConversion(size500.id, 75, 24, 1, "2026-11-14", "Batch #2").first)
        val afterSecond = repository.inventory.value.first { it.bottleSizeId == size500.id }
        assertEquals(0, afterSecond.inUse)
        assertEquals(120 + 74, afterSecond.atPlantFull)
        assertEquals(10 + 3, afterSecond.fullPackets)
        assertEquals(2, afterSecond.fullLooseBottles)
        assertEquals(5 + 1, afterSecond.damaged)
    }

    @Test
    fun testCustomerIssueMultipleUseOnlyZeroRatesAndSingleUseEmptyLock() {
        repository.switchUserRole(UserRole.ADMIN)
        val custId = repository.addCustomer(
            Customer(
                id = "cust_rules_test",
                name = "Rules Check Customer",
                phone = "03001112244",
                area = "Johar Town"
            )
        )

        // 1. Default bottle rates must be ZERO for unassigned sizes
        val sizes = repository.bottleSizes.value.filter { it.active }
        sizes.forEach { sz ->
            assertEquals(0.0, repository.getCustomerPrice(custId, sz.id), 0.01)
            assertEquals(0.0, repository.getCustomerRateForDate(custId, sz.id, "2026-11-14"), 0.01)
        }

        // 2. Single-use bottle cannot be issued to customer
        val oneTime = repository.bottleSizes.value.first { it.usageType == BottleUsageType.ONE_TIME }
        repository.refillBottleStock(oneTime.id, 20, "2026-11-14", "S", 10.0, "")
        val singleCustIssue = repository.issueBottleStock(
            bottleSizeId = oneTime.id,
            target = BottleIssueTarget.CUSTOMER,
            customerId = custId,
            quantity = 2,
            issueDate = "2026-11-14",
            deposit = 0.0,
            notes = ""
        )
        assertFalse(singleCustIssue.first)

        // 3. Multiple-use customer issue deducts strictly from Plant Empty and updates Customer allocation
        repository.refillBottleStock("size_19l", 10, "2026-11-14", "Plastic Co", 500.0, "Seed 19L empty")
        val before19Empty = repository.inventory.value.first { it.bottleSizeId == "size_19l" }.atPlantEmpty
        val before19Full = repository.inventory.value.first { it.bottleSizeId == "size_19l" }.atPlantFull
        val multiCustIssue = repository.issueBottleStock(
            bottleSizeId = "size_19l",
            target = BottleIssueTarget.CUSTOMER,
            customerId = custId,
            quantity = 3,
            issueDate = "2026-11-14",
            deposit = 1500.0,
            notes = "Initial bottles"
        )
        assertTrue(multiCustIssue.first)
        val after19Inv = repository.inventory.value.first { it.bottleSizeId == "size_19l" }
        assertEquals(before19Empty - 3, after19Inv.atPlantEmpty)
        assertEquals(before19Full, after19Inv.atPlantFull)
        val alloc19 = repository.customerAllocations.value.first { it.customerId == custId && it.bottleSizeId == "size_19l" }
        assertEquals(3, alloc19.emptyHeld)

        // 4. Single-use delivery forces emptyCollected = 0 even if non-zero passed, and deducts Plant Full
        repository.editBottleStock(oneTime.id, full = 30, empty = 0, damaged = 0)
        repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = oneTime.id,
                    bottleName = oneTime.name,
                    quantity = 6,
                    emptyCollected = 5, // Must be sanitized to 0!
                    unitPrice = 40.0,
                    lineTotal = 240.0
                )
            ),
            assignedStaffName = "Rider",
            notes = "Single-use delivery",
            deliveryDate = "2026-11-14"
        )
        val del = repository.deliveries.value.first { it.customerId == custId }
        assertEquals(0, del.totalEmptyCollected)
        assertEquals(0, del.items.first().emptyCollected)
        assertEquals(24, repository.inventory.value.first { it.bottleSizeId == oneTime.id }.atPlantFull)
        // Customer empties owed remains 3 from 19L issue (unaffected by single-use delivery)
        assertEquals(3, repository.getCustomerById(custId)!!.emptyBottlesOwed)
    }

    @Test
    fun testStockAndCostAdminOnlyEditAndDelete() {
        repository.switchUserRole(UserRole.ADMIN)
        val tempSizeId = repository.addNewBottleSize(
            name = "Test Size Admin Guard",
            purchaseRate = 100.0,
            packQty = 1,
            uom = "Bottle",
            openingStock = 0,
            usageType = BottleUsageType.MULTIPLE_TIME,
            defaultRefillPrice = 0.0,
            salePrice = 0.0,
            capacityLitres = 5.0,
            depositAmount = 200.0
        )
        val tempMatId = repository.addFactoryMaterial(
            FactoryMaterial(
                name = "Test Guard Material",
                itemCategory = "General",
                uom = "Piece",
                openingStock = 0.0,
                purchaseRate = 50.0
            )
        )

        // Non-Admin (Supervisor / View-Only) must be blocked from editing or deleting Stock & Cost items
        listOf(UserRole.INCHARGE, UserRole.VIEW_ONLY).forEach { nonAdmin ->
            repository.switchUserRole(nonAdmin)
            val editSizeRes = repository.updateBottleSizeDetails(tempSizeId, "Hacked Name", 5.0, BottleUsageType.MULTIPLE_TIME, 10.0, 100.0, 200.0, "Bottle")
            assertFalse(editSizeRes.first)
            val delSizeRes = repository.deleteOrArchiveBottleSize(tempSizeId)
            assertFalse(delSizeRes.first)
            val forceDelRes = repository.forceDeleteBottleSize(tempSizeId)
            assertFalse(forceDelRes.first)

            val matBefore = repository.factoryMaterials.value.first { it.id == tempMatId }
            repository.updateFactoryMaterial(matBefore.copy(name = "Hacked Mat"))
            assertEquals("Test Guard Material", repository.factoryMaterials.value.first { it.id == tempMatId }.name)
            val delMatRes = repository.deleteOrArchiveFactoryMaterial(tempMatId)
            assertFalse(delMatRes.first)
        }

        // Admin can edit and delete cleanly
        repository.switchUserRole(UserRole.ADMIN)
        assertTrue(repository.updateBottleSizeDetails(tempSizeId, "Verified Admin Edit", 5.0, BottleUsageType.MULTIPLE_TIME, 20.0, 100.0, 200.0, "Bottle").first)
        assertEquals("Verified Admin Edit", repository.bottleSizes.value.first { it.id == tempSizeId }.name)
        assertTrue(repository.deleteOrArchiveBottleSize(tempSizeId).first)

        val matCurrent = repository.factoryMaterials.value.first { it.id == tempMatId }
        repository.updateFactoryMaterial(matCurrent.copy(name = "Verified Admin Material"))
        assertEquals("Verified Admin Material", repository.factoryMaterials.value.first { it.id == tempMatId }.name)
        assertTrue(repository.deleteOrArchiveFactoryMaterial(tempMatId).first)
    }

    @Test
    fun testDualSourceExpensesSummedInTotalsAndReports() {
        repository.switchUserRole(UserRole.ADMIN)
        val date = "2026-11-14"
        val baselineCash = repository.getDailyCashSummary(date).cashExpenses

        repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel / Rent",
            description = "Fuel from sale",
            amount = 800.0,
            method = PaymentMethod.CASH,
            payee = "PSO",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = date,
            paymentSource = PaymentSource.PAY_FROM_SALE
        )
        repository.addExpense(
            categoryId = "cat_asset_machinery",
            categoryName = "Asset / Machinery",
            description = "Pump from investment",
            amount = 3200.0,
            method = PaymentMethod.CASH,
            payee = "Pump Co",
            notes = "",
            type = ExpenseType.CAPEX,
            expenseDate = date,
            paymentSource = PaymentSource.PAY_FROM_INVESTMENT
        )

        val dayExpenses = repository.expenses.value.filter { it.date == date }
        assertEquals(2, dayExpenses.size)
        assertEquals(4000.0, dayExpenses.sumOf { it.amount }, 0.01)
        assertEquals(800.0, dayExpenses.filter { it.paymentSource == PaymentSource.PAY_FROM_SALE }.sumOf { it.amount }, 0.01)
        assertEquals(3200.0, dayExpenses.filter { it.paymentSource == PaymentSource.PAY_FROM_INVESTMENT }.sumOf { it.amount }, 0.01)

        // Cash drawer continues to deduct strictly PAY_FROM_SALE cash expenses
        assertEquals(baselineCash + 800.0, repository.getDailyCashSummary(date).cashExpenses, 0.01)
    }

    @Test
    fun testBottleStockAndMaterialCostCategoryOpexVsCapex() {
        repository.switchUserRole(UserRole.ADMIN)
        val date = "2026-11-15"

        // 1. Multiple-use bottle purchase must log as CAPEX
        val singleSize = repository.bottleSizes.value.first { it.usageType == BottleUsageType.ONE_TIME }
        val multiSize = repository.bottleSizes.value.first { it.usageType == BottleUsageType.MULTIPLE_TIME }

        assertTrue(
            repository.refillBottleStock(
                bottleSizeId = multiSize.id,
                quantity = 10,
                purchaseDate = date,
                supplierName = "Petra Multi",
                unitPurchaseRate = 500.0,
                notes = "Multi purchase"
            ).first
        )
        val multiExp = repository.expenses.value.first()
        assertEquals(ExpenseType.CAPEX, multiExp.expenseType)

        // 2. Single-use bottle purchase must log as OPEX
        assertTrue(
            repository.refillBottleStock(
                bottleSizeId = singleSize.id,
                quantity = 100,
                purchaseDate = date,
                supplierName = "Single PET",
                unitPurchaseRate = 10.0,
                notes = "Single purchase"
            ).first
        )
        val singleExp = repository.expenses.value.first()
        assertEquals(ExpenseType.OPEX, singleExp.expenseType)

        // 3. FactoryMaterial purchase inherits item's OPEX vs CAPEX category
        val capexMatId = repository.addFactoryMaterial(
            FactoryMaterial(
                name = "High Pressure Membrane",
                itemCategory = "Asset / Machinery",
                costType = ExpenseType.CAPEX,
                uom = "Piece",
                openingStock = 0.0,
                purchaseRate = 15000.0
            )
        )
        assertTrue(
            repository.refillFactoryMaterial(
                materialId = capexMatId,
                quantity = 2.0,
                purchaseRate = 15000.0,
                date = date,
                supplierName = "RO Mach",
                invoiceNo = "INV-CAP-1",
                notes = "Membrane purchase"
            ).first
        )
        assertEquals(ExpenseType.CAPEX, repository.expenses.value.first().expenseType)

        val opexMatId = repository.addFactoryMaterial(
            FactoryMaterial(
                name = "Anti-Scalant Chemical",
                itemCategory = "Chemical & Mineral",
                costType = ExpenseType.OPEX,
                uom = "Litre",
                openingStock = 0.0,
                purchaseRate = 800.0
            )
        )
        assertTrue(
            repository.refillFactoryMaterial(
                materialId = opexMatId,
                quantity = 5.0,
                purchaseRate = 800.0,
                date = date,
                supplierName = "Chem Co",
                invoiceNo = "INV-OP-1",
                notes = "Chem purchase"
            ).first
        )
        assertEquals(ExpenseType.OPEX, repository.expenses.value.first().expenseType)
    }

    @Test
    fun testCustomBottlePacketCartonConversionLooseReturnAndDelivery() {
        repository.switchUserRole(UserRole.ADMIN)

        // 1. Add custom single-use bottle "300Ml Water Bottle"
        val bottleId = repository.addNewBottleSize(
            name = "300Ml Water Bottle",
            purchaseRate = 7.0,
            packQty = 1,
            uom = "Bottle",
            openingStock = 0,
            usageType = BottleUsageType.ONE_TIME,
            defaultRefillPrice = 0.0,
            salePrice = 20.0,
            capacityLitres = 0.3,
            depositAmount = 0.0
        )

        // 2. Purchase 100 bottles -> OPEX expense & Plant Empty = 100
        assertTrue(
            repository.refillBottleStock(
                bottleSizeId = bottleId,
                quantity = 100,
                purchaseDate = "2026-11-16",
                supplierName = "PET Co",
                unitPurchaseRate = 7.0,
                notes = "Initial 300ml"
            ).first
        )
        assertEquals(ExpenseType.OPEX, repository.expenses.value.first().expenseType)
        assertEquals(100, repository.inventory.value.first { it.bottleSizeId == bottleId }.atPlantEmpty)

        // 3. Issue 60 bottles to RO Plant -> Empty = 40, In Use = 60
        assertTrue(
            repository.issueBottleStock(
                bottleSizeId = bottleId,
                target = BottleIssueTarget.INTERNAL_USE,
                customerId = null,
                quantity = 60,
                issueDate = "2026-11-16",
                deposit = 0.0,
                notes = "RO line"
            ).first
        )

        // 4. Convert 50 bottles into 12-Bottle PACKET with 0 damaged and returnLooseToInUse = true
        // 50 / 12 = 4 complete packets (48 bottles in Plant Full), 2 loose returned to In Use!
        // Remaining In Use = 60 - 50 + 2 = 12.
        val convPacket = repository.refillSingleUseBatchWithConversion(
            bottleSizeId = bottleId,
            refillQuantity = 50,
            packetSize = 12,
            damagedQuantity = 0,
            date = "2026-11-16",
            notes = "Packet run",
            containerType = PackContainerType.PACKET,
            returnLooseToInUse = true
        )
        assertTrue(convPacket.first)

        val invAfterPacket = repository.inventory.value.first { it.bottleSizeId == bottleId }
        assertEquals(12, invAfterPacket.inUse)
        assertEquals(48, invAfterPacket.atPlantFull)
        assertEquals(4, invAfterPacket.fullPackets)
        assertEquals(0, invAfterPacket.fullLooseBottles)
        val pktVariant = invAfterPacket.packVariants.first { it.variantId == makePackVariantId(bottleId, 12, PackContainerType.PACKET) }
        assertEquals("300ml Packet", pktVariant.displayName)
        assertEquals(4, pktVariant.packetCount)

        // 5. Convert remaining 12 In Use into 6-Bottle CARTON -> produces 2 cartons coexisting separately!
        val convCarton = repository.refillSingleUseBatchWithConversion(
            bottleSizeId = bottleId,
            refillQuantity = 12,
            packetSize = 6,
            damagedQuantity = 0,
            date = "2026-11-16",
            notes = "Carton run",
            containerType = PackContainerType.CARTON,
            returnLooseToInUse = true
        )
        assertTrue(convCarton.first)

        val invAfterBoth = repository.inventory.value.first { it.bottleSizeId == bottleId }
        assertEquals(0, invAfterBoth.inUse)
        assertEquals(60, invAfterBoth.atPlantFull)
        assertEquals(6, invAfterBoth.fullPackets)
        assertEquals(2, invAfterBoth.packVariants.size)
        val cartonVariant = invAfterBoth.packVariants.first { it.variantId == makePackVariantId(bottleId, 6, PackContainerType.CARTON) }
        assertEquals("300ml Carton", cartonVariant.displayName)
        assertEquals(2, cartonVariant.packetCount)

        // 6. Deliver 2 packets of "300Ml Water Bottle (12 Bottle Packet)" -> deducts 2 packets (24 bottles)
        val custId = repository.addCustomer(
            Customer(
                id = "cust_variant_del",
                name = "Mart Variant",
                phone = "03007778899",
                area = "Model Town"
            )
        )
        val delNum = repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = bottleId,
                    variantId = pktVariant.variantId,
                    packSize = 12,
                    bottleName = pktVariant.displayName,
                    quantity = 2,
                    unitPrice = 240.0,
                    emptyCollected = 0,
                    lineTotal = 480.0
                )
            ),
            assignedStaffName = "Rider",
            notes = "Pack variant delivery",
            deliveryDate = "2026-11-16"
        )
        val savedDel = repository.deliveries.value.first { it.deliveryNumber == delNum }
        assertEquals("300ml Packet", savedDel.items.first().bottleName)

        val invAfterDel = repository.inventory.value.first { it.bottleSizeId == bottleId }
        assertEquals(2, invAfterDel.packVariants.first { it.variantId == pktVariant.variantId }.packetCount)
        assertEquals(2, invAfterDel.packVariants.first { it.variantId == cartonVariant.variantId }.packetCount)
        assertEquals(4, invAfterDel.fullPackets)
        assertEquals(36, invAfterDel.atPlantFull)

        // 7. Deleting the delivery restores variant packetCount, fullPackets, and atPlantFull cleanly
        assertTrue(repository.deleteDelivery(savedDel.id))
        val invRestored = repository.inventory.value.first { it.bottleSizeId == bottleId }
        assertEquals(4, invRestored.packVariants.first { it.variantId == pktVariant.variantId }.packetCount)
        assertEquals(6, invRestored.fullPackets)
        assertEquals(60, invRestored.atPlantFull)
    }

    @Test
    fun testPdfLogoBitmapsAreCompactRgb565() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (headerLogo, watermarkLogo) = com.example.util.PdfGenerator.getCompactLogoBitmaps(context)
        assertNotNull("Header logo bitmap should decode", headerLogo)
        assertNotNull("Watermark logo bitmap should decode", watermarkLogo)

        val h = headerLogo!!
        val w = watermarkLogo!!
        assertEquals(android.graphics.Bitmap.Config.RGB_565, h.config)
        assertEquals(android.graphics.Bitmap.Config.RGB_565, w.config)
        assertTrue("Header bitmap width should be compact (<=72px)", h.width <= 72)
        assertTrue("Watermark bitmap width should be compact (<=110px)", w.width <= 110)

        val totalBitmapBytes = h.allocationByteCount + w.allocationByteCount
        assertTrue(
            "Combined uncompressed logo bitmaps should be < 40KB for tiny PDFs, was $totalBitmapBytes",
            totalBitmapBytes < 40 * 1024
        )
    }

    @Test
    fun testFirestoreSyncHelperAddsAccessMetadataAndNormalizesEmails() {
        val sampleCustomer = Customer(
            id = "cust_sync_1",
            name = "Cloud Sync Mart",
            phone = "03005551122",
            active = true
        )
        val custPayload = com.example.data.FirestoreSyncHelper.toFirestorePayload(
            data = sampleCustomer,
            ownerId = "owner_uid_1",
            memberUids = listOf("staff_uid_2"),
            memberEmails = listOf("MRafiqArain1998@gmail.com", "StaffMember.Test@gmail.com")
        )
        assertEquals("owner_uid_1", custPayload["ownerId"])
        @Suppress("UNCHECKED_CAST")
        val uids = custPayload["memberUids"] as List<String>
        assertTrue(uids.containsAll(listOf("owner_uid_1", "staff_uid_2")))
        @Suppress("UNCHECKED_CAST")
        val emails = custPayload["memberEmails"] as List<String>
        assertTrue(emails.contains("mrafiqarain1998@gmail.com"))
        assertTrue(emails.contains("staffmember.test@gmail.com"))
        assertNotNull(custPayload["updatedAt"])

        val expensePayload = com.example.data.FirestoreSyncHelper.toFirestorePayload(
            data = Expense(
                id = "exp_sync_1",
                date = "2026-11-16",
                expenseType = ExpenseType.OPEX,
                amount = 500.0,
                description = "Fuel"
            ),
            ownerId = "owner_uid_1",
            memberUids = listOf("owner_uid_1"),
            memberEmails = listOf("mrafiqarain1998@gmail.com")
        )
        assertEquals("OPEX", expensePayload["expenseType"])
        assertEquals("owner_uid_1", expensePayload["ownerId"])
    }

    @Test
    fun testFreshInstallStartsUnauthenticatedOnLoginScreen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Ensure a fresh install (cleared session files) never auto-logs in as Admin
        java.io.File(context.filesDir, "db_session_login.txt").delete()
        java.io.File(context.filesDir, "db_clean_slate_v2.txt").delete()
        java.io.File(context.filesDir, "db_clean_slate_v3_wiped.txt").delete()
        WaterPlantRepository.resetInstanceForTesting()

        val freshRepo = WaterPlantRepository.getInstance(context)
        assertFalse("Fresh install must start on Login page (not auto-logged in)", freshRepo.isUserLoggedIn())
    }

    @Test
    fun testCreatedUserPersistsAcrossAppRestartAndLogsInWithOutcome() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Clean fresh Run-1 install
        java.io.File(context.filesDir, "db_clean_slate_v2.txt").delete()
        java.io.File(context.filesDir, "db_clean_slate_v3_wiped.txt").delete()
        java.io.File(context.filesDir, "db_user_accounts.json").delete()
        java.io.File(context.filesDir, "db_session_login.txt").delete()
        WaterPlantRepository.resetInstanceForTesting()

        val run1Repo = WaterPlantRepository.getInstance(context)
        assertFalse(run1Repo.isUserLoggedIn())
        assertNull("Retired admin123 default password must never log in", run1Repo.authenticate("admin", "admin123"))
        assertTrue(run1Repo.handleGoogleAuthSuccess("uid_admin", "mrafiqarain1998@gmail.com", "Admin"))

        // Create a staff user in Run 1 with leading '@' & whitespace edge cases + Gmail
        val staffId = run1Repo.createUserAccount(
            UserAccount(
                username = " @RashidStaff ",
                password = " pass9988 ",
                name = "Rashid Khan",
                phone = "03001234567",
                googleEmail = "Rashid.Khan@Gmail.com",
                role = UserRole.INCHARGE,
                active = true
            )
        )
        assertTrue(staffId.isNotBlank())
        run1Repo.logout()
        assertFalse(run1Repo.isUserLoggedIn())

        // Simulate Run 2 (app restart / APK reinstall over Run 1): Run 2 MUST NOT wipe user accounts!
        WaterPlantRepository.resetInstanceForTesting()
        val run2Repo = WaterPlantRepository.getInstance(context)
        assertFalse("After logout, restart must still require login", run2Repo.isUserLoggedIn())

        val persistedStaff = run2Repo.userAccounts.value.find { it.id == staffId }
        assertNotNull("Staff created in Run 1 must survive Run 2 initialization", persistedStaff)
        assertEquals("rashidstaff", persistedStaff?.username)
        assertEquals("rashid.khan@gmail.com", persistedStaff?.googleEmail)

        // Unknown user on unsynced offline device reports CLOUD_SYNC_REQUIRED instead of false wrong-password
        val unknownOutcome = runBlocking { run2Repo.authenticateWithOutcome("someone_else", "abc") }
        assertEquals(LoginOutcome.CLOUD_SYNC_REQUIRED, unknownOutcome.first)

        // Wrong password for existing user reports INVALID_CREDENTIALS
        val wrongPwdOutcome = runBlocking { run2Repo.authenticateWithOutcome("rashidstaff", "wrong") }
        assertEquals(LoginOutcome.INVALID_CREDENTIALS, wrongPwdOutcome.first)

        // Correct credentials (even with '@' prefix or spaces) succeed with exact role
        val okOutcome = runBlocking { run2Repo.authenticateWithOutcome("@RashidStaff", "pass9988") }
        assertEquals(LoginOutcome.SUCCESS, okOutcome.first)
        assertEquals(UserRole.INCHARGE, run2Repo.currentUser.value.role)
        assertTrue(run2Repo.isUserLoggedIn())

        // Inactive user returns INACTIVE_ACCOUNT
        assertTrue(run2Repo.handleGoogleAuthSuccess("uid_admin", "mrafiqarain1998@gmail.com", "Admin"))
        assertTrue(run2Repo.toggleUserAccountActive(staffId).first)
        val inactiveOutcome = runBlocking { run2Repo.authenticateWithOutcome("rashidstaff", "pass9988") }
        assertEquals(LoginOutcome.INACTIVE_ACCOUNT, inactiveOutcome.first)
    }

    @Test
    fun testSingleBottlePackFormattingOmitsPacketLabel() {
        val fullName1 = formatPackVariantName("500ml Bottle", packSize = 1, containerType = PackContainerType.PACKET)
        assertEquals("500ml Bottle", fullName1)
        assertFalse(fullName1.contains("Packet", ignoreCase = true))

        val short1 = formatPackVariantShortLabel("500ml Bottle", capacityLitres = 0.5, packSize = 1, containerType = PackContainerType.PACKET)
        assertEquals("500ml", short1)
        assertFalse(short1.contains("Pkt", ignoreCase = true))
        assertFalse(short1.contains("1B", ignoreCase = true))

        val short6 = formatPackVariantShortLabel("6 Litre Bottle", capacityLitres = 6.0, packSize = 1, containerType = PackContainerType.PACKET)
        assertEquals("6L", short6)
        assertFalse(short6.contains("1 Bottle", ignoreCase = true))

        val fullName12 = formatPackVariantName("500ml Bottle", packSize = 12, containerType = PackContainerType.PACKET)
        assertEquals("500ml Packet", fullName12)

        val short12 = formatPackVariantShortLabel("500ml Bottle", capacityLitres = 0.5, packSize = 12, containerType = PackContainerType.PACKET)
        assertEquals("500ml Packet", short12)

        val short24 = formatPackVariantShortLabel("500ml Bottle", capacityLitres = 0.5, packSize = 24, containerType = PackContainerType.CARTON)
        assertEquals("500ml Carton", short24)
    }

    @Test
    fun testCustomerDamageValidatesSizeSpecificHeldCountNotAggregate() {
        val custId = repository.addCustomer(
            Customer(name = "Size Held Test Customer", phone = "03001112233", active = true)
        )
        // Purchase 10 empty 19L bottles so Plant Empty has stock to issue
        val stockRes = repository.refillBottleStock(
            bottleSizeId = "size_19l",
            quantity = 10,
            purchaseDate = "2026-11-18",
            supplierName = "Factory",
            unitPurchaseRate = 300.0,
            notes = "Test stock"
        )
        assertTrue(stockRes.first)
        // Customer holds 4 x 19L bottles and 0 x 12.5L bottles
        repository.issueBottlesToCustomer(custId, "size_19l", 4, 2000.0)
        assertEquals(
            4,
            repository.customerAllocations.value.find { it.customerId == custId && it.bottleSizeId == "size_19l" }?.emptyHeld
        )

        // Trying to damage 1 x 12.5L MUST fail (size-specific held is 0, not aggregate 4)
        val wrongSizeRes = repository.recordCustomerDamageStock(
            customerId = custId,
            bottleSizeId = "size_12l",
            damagedQuantity = 1,
            date = "2026-11-18",
            remarks = "Cracked"
        )
        assertFalse("Damage on size with 0 held must be rejected", wrongSizeRes.first)
        assertTrue(wrongSizeRes.second.contains("(0)"))

        // Trying to damage 5 x 19L MUST fail (held is 4)
        val overRes = repository.recordCustomerDamageStock(
            customerId = custId,
            bottleSizeId = "size_19l",
            damagedQuantity = 5,
            date = "2026-11-18",
            remarks = "Cracked"
        )
        assertFalse(overRes.first)

        // Damaging 2 x 19L MUST succeed and decrement size_19l emptyHeld from 4 to 2
        val okRes = repository.recordCustomerDamageStock(
            customerId = custId,
            bottleSizeId = "size_19l",
            damagedQuantity = 2,
            date = "2026-11-18",
            remarks = "Dropped by customer"
        )
        assertTrue(okRes.first)
        val alloc19 = repository.customerAllocations.value.find { it.customerId == custId && it.bottleSizeId == "size_19l" }
        assertEquals(2, alloc19?.emptyHeld)
        assertEquals(2, alloc19?.damagedCount)
    }

    @Test
    fun testFactoryMaterialMinStockLevelAndCustomDatesPersist() {
        val matId = repository.addFactoryMaterial(
            FactoryMaterial(
                name = "500ml Shrink Roll",
                itemCategory = "Packing Material",
                usageType = MaterialUsageType.PRODUCTION_CONSUMABLE,
                uom = "Rolls",
                openingStock = 10.0,
                minStockLevel = 4.0,
                purchaseRate = 1200.0,
                supplierName = "Pak Packaging"
            )
        )
        val savedMat = repository.factoryMaterials.value.find { it.id == matId }
        assertNotNull(savedMat)
        assertEquals(4.0, savedMat!!.minStockLevel, 0.001)

        // Add stock with manual date
        val matRefill = repository.refillFactoryMaterial(
            materialId = matId,
            quantity = 5.0,
            purchaseRate = 1250.0,
            date = "2026-11-10",
            supplierName = "Pak Packaging",
            invoiceNo = "INV-88",
            notes = "Manual date refill"
        )
        assertTrue(matRefill.first)
        val refillTx = repository.materialTransactions.value.firstOrNull {
            it.materialId == matId && it.actionType == MaterialActionType.REFILL && it.date == "2026-11-10"
        }
        assertNotNull("Material refill must preserve manual purchase date", refillTx)

        // Add bottle stock with manual date
        val btlRefill = repository.refillBottleStock(
            bottleSizeId = "size_19l",
            quantity = 20,
            purchaseDate = "2026-11-05",
            supplierName = "Bottle Factory",
            unitPurchaseRate = 300.0,
            notes = "Manual bottle stock date"
        )
        assertTrue(btlRefill.first)
        val movement = repository.bottleMovements.value.firstOrNull {
            it.bottleSizeId == "size_19l" && it.date == "2026-11-05" && it.movementType == BottleMovementType.PURCHASE_NEW
        }
        assertNotNull("Bottle stock add must preserve manual purchase date", movement)
    }

    @Test
    fun testNonAdminPaymentStartsUnsettledUntilAdminMarksClear() {
        val custId = repository.addCustomer(
            Customer(name = "Payment Verify Customer", phone = "03009998877", currentBalance = 2000.0, active = true)
        )

        // Record payment as Incharge (non-admin) -> must start Unsettle (isAcknowledged = false)
        repository.switchUserRole(UserRole.INCHARGE)
        val staffPayment = repository.recordPayment(
            customerId = custId,
            amount = 500.0,
            method = PaymentMethod.CASH,
            notes = "Collected on route"
        )
        assertFalse("Non-admin payment must start Unsettle", staffPayment.isAcknowledged)

        // Non-admin attempt to acknowledge must be ignored
        repository.acknowledgePayment(staffPayment.id)
        val stillUnsettled = repository.payments.value.first { it.id == staffPayment.id }
        assertFalse("Non-admin must not be able to Clear payment", stillUnsettled.isAcknowledged)

        // Admin marks payment Clear -> isAcknowledged becomes true
        repository.switchUserRole(UserRole.ADMIN)
        repository.acknowledgePayments(listOf(staffPayment.id))
        val clearedPayment = repository.payments.value.first { it.id == staffPayment.id }
        assertTrue("Admin acknowledgement must mark payment Clear", clearedPayment.isAcknowledged)
        assertTrue(clearedPayment.acknowledgedBy.isNotBlank())
    }

    @Test
    fun testCleanSlateSampleDataIsEmptyForMaterialsCostingsRecurring() {
        assertTrue(com.example.data.SampleData.initialFactoryMaterials.isEmpty())
        assertTrue(com.example.data.SampleData.initialBottleCostings.isEmpty())
        assertTrue(com.example.data.SampleData.initialMonthlyRecurringExpenses.isEmpty())
    }

    @Test
    fun testCrossDevicePasswordVerifierSyncRejectsDefaultAdminPassword() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Phone A: Admin signs in via authorized Super Admin Google account and sets a custom strong password
        assertNull("Default admin123 must be permanently blocked", repository.authenticate("admin", "admin123"))
        assertTrue(repository.handleGoogleAuthSuccess("uid_admin", "mrafiqarain1998@gmail.com", "Admin"))
        val changed = repository.changeUserPassword("user_admin_01", "MyNewAdmin@789")
        assertTrue("Admin password change must succeed", changed)
        val adminOnPhoneA = repository.userAccounts.value.first { it.username == "admin" }
        assertTrue(adminOnPhoneA.passwordHash.isNotBlank())
        assertTrue(adminOnPhoneA.passwordSalt.isNotBlank())
        assertTrue(adminOnPhoneA.passwordUpdatedAtMillis > 0L)

        // Phone B: Fresh install (cleared local prefs/files) receives remote credential verifier from RTDB
        context.filesDir.listFiles()?.forEach { it.deleteRecursively() }
        WaterPlantRepository.resetInstanceForTesting()
        val phoneBRepo = WaterPlantRepository.getInstance(context)

        val applied = phoneBRepo.applyRemoteCredentialVerifier(
            username = "admin",
            credVerifier = adminOnPhoneA.passwordHash,
            credSalt = adminOnPhoneA.passwordSalt,
            updatedAtMillis = adminOnPhoneA.passwordUpdatedAtMillis,
            active = true
        )
        assertTrue("Remote credential verifier must apply on fresh device", applied)

        // Old default password admin123 MUST be rejected on Phone B
        val oldPassAttempt = runBlocking { phoneBRepo.authenticateWithOutcome("admin", "admin123") }
        assertEquals(LoginOutcome.INVALID_CREDENTIALS, oldPassAttempt.first)

        // New password synced from Phone A MUST succeed on Phone B
        val newPassAttempt = runBlocking { phoneBRepo.authenticateWithOutcome("admin", "MyNewAdmin@789") }
        assertEquals(LoginOutcome.SUCCESS, newPassAttempt.first)
    }

    @Test
    fun testGranularAdminControlsForRatesStockAndNewItems() {
        val custId = repository.addCustomer(
            Customer(name = "Control Gate Customer", phone = "03005554433", active = true)
        )
        // Create staff user where Admin explicitly blocks CUSTOMER_RATES, BOTTLE_STOCK ADD, FACTORY_MATERIALS ADD, NEW_ITEMS ADD
        val blockedPerms = PermissionDefaults.defaultPermissionsForRole(UserRole.INCHARGE).toMutableMap()
        blockedPerms[AppModule.CUSTOMER_RATES.name] = emptyList()
        blockedPerms[AppModule.BOTTLE_STOCK.name] = listOf(PermissionAction.VIEW.name)
        blockedPerms[AppModule.FACTORY_MATERIALS.name] = listOf(PermissionAction.VIEW.name)
        blockedPerms[AppModule.NEW_ITEMS.name] = emptyList()

        val staffId = repository.createUserAccount(
            UserAccount(
                username = "limited_incharge",
                password = "pass1234",
                name = "Limited Incharge",
                role = UserRole.INCHARGE,
                active = true,
                permissions = blockedPerms
            )
        )
        assertTrue(staffId.isNotBlank())
        assertNotNull(repository.authenticate("limited_incharge", "pass1234"))

        // 1. Blocked from changing customer rates
        val beforePrices = repository.customerRates.value.size
        repository.setCustomerPrice(custId, "size_19l", 111.0, "19L", "2026-11-19")
        assertEquals("Blocked staff must not change customer rates", beforePrices, repository.customerRates.value.size)

        // 2. Blocked from adding bottle stock
        val stockRes = repository.refillBottleStock("size_19l", 10, "2026-11-19", "Test", 300.0, "")
        assertFalse("Blocked staff must not add bottle stock", stockRes.first)

        // 3. Blocked from adding new bottle size / item
        val newSizeId = repository.addBottleSize(BottleSize(name = "Blocked 8L", capacityLitres = 8.0))
        assertTrue("Blocked staff must not add new bottle sizes", newSizeId.isBlank())

        // Admin grants all 3 controls back -> operations succeed
        assertTrue(repository.handleGoogleAuthSuccess("uid_admin", "mrafiqarain1998@gmail.com", "Admin"))
        val staffAccount = repository.userAccounts.value.first { it.id == staffId }
        val allowedPerms = staffAccount.permissions.toMutableMap()
        allowedPerms[AppModule.CUSTOMER_RATES.name] = listOf(
            PermissionAction.VIEW.name,
            PermissionAction.ADD.name,
            PermissionAction.EDIT.name,
            PermissionAction.DELETE.name
        )
        allowedPerms[AppModule.BOTTLE_STOCK.name] = listOf(
            PermissionAction.VIEW.name,
            PermissionAction.ADD.name,
            PermissionAction.EDIT.name
        )
        allowedPerms[AppModule.NEW_ITEMS.name] = listOf(
            PermissionAction.VIEW.name,
            PermissionAction.ADD.name,
            PermissionAction.EDIT.name
        )
        repository.updateUserAccount(staffAccount.copy(permissions = allowedPerms))

        assertNotNull(repository.authenticate("limited_incharge", "pass1234"))
        repository.setCustomerPrice(custId, "size_19l", 115.0, "19L", "2026-11-19")
        assertTrue(repository.customerRates.value.any { it.customerId == custId && it.bottleSizeId == "size_19l" && it.customPrice == 115.0 })

        val allowedStock = repository.refillBottleStock("size_19l", 5, "2026-11-19", "Test", 300.0, "")
        assertTrue(allowedStock.first)

        val allowedNewSize = repository.addBottleSize(BottleSize(name = "Allowed 8L", capacityLitres = 8.0))
        assertTrue(allowedNewSize.isNotBlank())
    }

    @Test
    fun testCleanBottleTabsAndTwelveLitreNormalization() {
        val size12 = repository.bottleSizes.value.first { it.id == "size_12l" }
        assertEquals(12.0, size12.capacityLitres, 0.001)
        assertFalse("12L bottle name must not contain 12.5", size12.name.contains("12.5"))
        assertEquals("12 Litre Bottle", normalizeLegacyBottleName("12.5 Litre Bottle"))

        val tabs = com.example.ui.screens.buildDeliverySelectableOptions(
            bottleSizes = repository.bottleSizes.value,
            inventory = repository.inventory.value
        ).map { it.shortName }

        assertTrue("Expected 19L tab in $tabs", tabs.contains("19L"))
        assertTrue("Expected 12L tab in $tabs", tabs.contains("12L"))
        assertTrue("Expected 6L tab in $tabs", tabs.contains("6L"))
        assertTrue("Expected 500ml Carton tab in $tabs", tabs.contains("500ml Carton"))
        assertTrue("Expected 500ml Packet tab in $tabs", tabs.contains("500ml Packet"))
        assertTrue("Expected 1.5L Carton tab in $tabs", tabs.contains("1.5L Carton"))
        assertTrue("Expected 1.5L Packet tab in $tabs", tabs.contains("1.5L Packet"))
        assertFalse("Must not contain 12.5L", tabs.any { it.contains("12.5") })
        assertFalse("Must not append 1 Bottle to 6L", tabs.any { it.contains("1 Bottle", ignoreCase = true) || it.contains("(1B)", ignoreCase = true) })
    }

    @Test
    fun testWorkflowConflictsAutoClearedAndUnapprovedStatementTracked() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = com.example.data.PlantDataStorage(context)
        val syncManager = com.example.data.OfflineSyncManager(context, storage)

        // Simulate a legacy false-positive conflict when staff added an expense/payment and admin verified/cleared it
        syncManager.recordConflict(
            SyncConflictRecord(
                id = "c_exp_1",
                collection = "expenses",
                docId = "exp_1",
                recordLabel = "Expense EXP-1",
                localSummary = "Unverified",
                remoteSummary = "Verified by Admin",
                resolved = false
            )
        )
        syncManager.recordConflict(
            SyncConflictRecord(
                id = "c_pay_1",
                collection = "payments",
                docId = "pay_1",
                recordLabel = "Payment RCP-1",
                localSummary = "Unsettled",
                remoteSummary = "Cleared by Admin",
                resolved = false
            )
        )
        assertTrue(syncManager.conflicts.value.any { !it.resolved })

        // Operational workflow Verify/Clear/Approve conflicts must be automatically cleared
        syncManager.clearFalsePositiveWorkflowConflicts()
        assertTrue(
            "Workflow verify/clear conflicts must be auto-resolved",
            syncManager.conflicts.value.none { !it.resolved && (it.docId == "exp_1" || it.docId == "pay_1") }
        )

        // Verify unapproved staff payment & expense are preserved for Daily/Weekly/Monthly statement reports
        val custId = repository.addCustomer(
            Customer(name = "Statement Customer", phone = "03001234999", currentBalance = 1500.0, active = true)
        )
        repository.switchUserRole(UserRole.INCHARGE)
        val unapprovedPayment = repository.recordPayment(
            customerId = custId,
            amount = 500.0,
            method = PaymentMethod.CASH,
            notes = "Pending admin clear"
        )
        assertFalse("Staff payment starts unapproved", unapprovedPayment.isAcknowledged)

        val unapprovedExpVoucher = repository.addExpense(
            categoryId = repository.expenseCategories.value.first().id,
            categoryName = repository.expenseCategories.value.first().name,
            description = "Pending admin verify fuel",
            amount = 800.0,
            method = PaymentMethod.CASH,
            payee = "Pump",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = "2026-11-19",
            paymentSource = PaymentSource.PAY_FROM_SALE
        )
        val unapprovedExp = repository.expenses.value.first { it.voucherNumber == unapprovedExpVoucher }
        assertFalse("Staff expense starts unapproved", unapprovedExp.isAcknowledged && unapprovedExp.isApprovedByOwner)

        // Admin approves both — no sync conflict created
        repository.switchUserRole(UserRole.ADMIN)
        repository.acknowledgePayments(listOf(unapprovedPayment.id))
        repository.acknowledgeExpense(unapprovedExp.id)
        assertTrue(repository.payments.value.first { it.id == unapprovedPayment.id }.isAcknowledged)
        assertTrue(repository.expenses.value.first { it.id == unapprovedExp.id }.isAcknowledged)
    }

    @Test
    fun testNewRecordBadgeShowsOnlyForOtherUsersAndDismissesOnSeen() {
        // 1. Admin creates two staff accounts and adds Customer, Delivery, Payment, and Expense
        repository.switchUserRole(UserRole.ADMIN)
        repository.createUserAccount(
            UserAccount(
                id = "staff_badge_1",
                username = "staff_one",
                password = "pass123",
                name = "Staff One",
                phone = "0300-1111111",
                role = UserRole.INCHARGE,
                active = true
            )
        )
        repository.createUserAccount(
            UserAccount(
                id = "staff_badge_2",
                username = "staff_two",
                password = "pass456",
                name = "Staff Two",
                phone = "0300-2222222",
                role = UserRole.VIEW_ONLY,
                active = true
            )
        )
        val adminUser = repository.currentUser.value

        val custId = repository.addCustomer(
            Customer(
                name = "Fresh Badge Customer",
                phone = "03001112233",
                whatsapp = "03001112233",
                area = "Gulberg",
                address = "House 10, Block B",
                active = true
            )
        )
        val createdCustomer = repository.customers.value.first { it.id == custId }

        val deliveryItems = listOf(
            DeliveryItem(
                bottleSizeId = "size_19l",
                bottleName = "19 L",
                quantity = 2,
                emptyCollected = 2,
                unitPrice = 200.0,
                lineTotal = 400.0
            )
        )
        val delNum = repository.recordDelivery(
            customerId = custId,
            items = deliveryItems,
            assignedStaffName = "Rider Badge",
            notes = "Badge delivery test",
            immediatePaymentAmount = 0.0,
            paymentMethod = PaymentMethod.CASH
        )
        val createdDelivery = repository.deliveries.value.first { it.deliveryNumber == delNum }

        val createdPayment = repository.recordPayment(
            customerId = custId,
            amount = 200.0,
            method = PaymentMethod.CASH,
            notes = "Badge payment test"
        )

        val expVoucher = repository.addExpense(
            categoryId = repository.expenseCategories.value.first().id,
            categoryName = repository.expenseCategories.value.first().name,
            description = "Badge expense test",
            amount = 350.0,
            method = PaymentMethod.CASH,
            payee = "Vendor",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = "2026-11-19",
            paymentSource = PaymentSource.PAY_FROM_SALE
        )
        val createdExpense = repository.expenses.value.first { it.voucherNumber == expVoucher }

        // Creator (Admin) must NOT see NEW badge on any of their own created records
        assertFalse(
            "Admin must not see NEW badge on own customer",
            repository.isRecordNewForCurrentUser("customer", createdCustomer.id, createdCustomer.createdByUid, createdCustomer.createdBy, createdCustomer.createdAt, repository.seenRecordKeys.value, adminUser)
        )
        assertFalse(
            "Admin must not see NEW badge on own delivery",
            repository.isRecordNewForCurrentUser("delivery", createdDelivery.id, createdDelivery.createdByUid, createdDelivery.createdBy, createdDelivery.createdAt, repository.seenRecordKeys.value, adminUser)
        )
        assertFalse(
            "Admin must not see NEW badge on own payment",
            repository.isRecordNewForCurrentUser("payment", createdPayment.id, createdPayment.createdByUid, createdPayment.receivedBy, createdPayment.createdAt, repository.seenRecordKeys.value, adminUser)
        )
        assertFalse(
            "Admin must not see NEW badge on own expense",
            repository.isRecordNewForCurrentUser("expense", createdExpense.id, createdExpense.createdByUid, createdExpense.enteredBy, createdExpense.createdAt, repository.seenRecordKeys.value, adminUser)
        )

        // 2. Log in as Staff One — all 4 records must show NEW badge
        assertTrue(repository.switchUserByCredentials("staff_one", "pass123").first)
        val staffOne = repository.currentUser.value
        assertTrue(
            "Other user (Staff One) must see NEW badge on new customer",
            repository.isRecordNewForCurrentUser("customer", createdCustomer.id, createdCustomer.createdByUid, createdCustomer.createdBy, createdCustomer.createdAt, repository.seenRecordKeys.value, staffOne)
        )
        assertTrue(
            "Other user (Staff One) must see NEW badge on new delivery",
            repository.isRecordNewForCurrentUser("delivery", createdDelivery.id, createdDelivery.createdByUid, createdDelivery.createdBy, createdDelivery.createdAt, repository.seenRecordKeys.value, staffOne)
        )
        assertTrue(
            "Other user (Staff One) must see NEW badge on new payment",
            repository.isRecordNewForCurrentUser("payment", createdPayment.id, createdPayment.createdByUid, createdPayment.receivedBy, createdPayment.createdAt, repository.seenRecordKeys.value, staffOne)
        )
        assertTrue(
            "Other user (Staff One) must see NEW badge on new expense",
            repository.isRecordNewForCurrentUser("expense", createdExpense.id, createdExpense.createdByUid, createdExpense.enteredBy, createdExpense.createdAt, repository.seenRecordKeys.value, staffOne)
        )

        // 3. Staff One taps / views each record -> NEW badge disappears for Staff One
        repository.markRecordSeen("customer", createdCustomer.id)
        repository.markRecordSeen("delivery", createdDelivery.id)
        repository.markRecordSeen("payment", createdPayment.id)
        repository.markRecordSeen("expense", createdExpense.id)

        assertFalse(
            repository.isRecordNewForCurrentUser("customer", createdCustomer.id, createdCustomer.createdByUid, createdCustomer.createdBy, createdCustomer.createdAt, repository.seenRecordKeys.value, staffOne)
        )
        assertFalse(
            repository.isRecordNewForCurrentUser("delivery", createdDelivery.id, createdDelivery.createdByUid, createdDelivery.createdBy, createdDelivery.createdAt, repository.seenRecordKeys.value, staffOne)
        )
        assertFalse(
            repository.isRecordNewForCurrentUser("payment", createdPayment.id, createdPayment.createdByUid, createdPayment.receivedBy, createdPayment.createdAt, repository.seenRecordKeys.value, staffOne)
        )
        assertFalse(
            repository.isRecordNewForCurrentUser("expense", createdExpense.id, createdExpense.createdByUid, createdExpense.enteredBy, createdExpense.createdAt, repository.seenRecordKeys.value, staffOne)
        )

        // 4. Another user (Staff Two) who hasn't opened them yet must STILL see NEW badge
        assertTrue(repository.switchUserByCredentials("staff_two", "pass456").first)
        val staffTwo = repository.currentUser.value
        assertTrue(
            "Staff Two who hasn't opened customer must still see NEW badge",
            repository.isRecordNewForCurrentUser("customer", createdCustomer.id, createdCustomer.createdByUid, createdCustomer.createdBy, createdCustomer.createdAt, repository.seenRecordKeys.value, staffTwo)
        )
        assertTrue(
            "Staff Two who hasn't opened delivery must still see NEW badge",
            repository.isRecordNewForCurrentUser("delivery", createdDelivery.id, createdDelivery.createdByUid, createdDelivery.createdBy, createdDelivery.createdAt, repository.seenRecordKeys.value, staffTwo)
        )

        // 5. Returning to Staff One must still remember seen state from SharedPreferences
        assertTrue(repository.switchUserByCredentials("staff_one", "pass123").first)
        assertFalse(
            "Staff One seen state must persist across user switches",
            repository.isRecordNewForCurrentUser("customer", createdCustomer.id, createdCustomer.createdByUid, createdCustomer.createdBy, createdCustomer.createdAt, repository.seenRecordKeys.value, repository.currentUser.value)
        )
    }

    @Test
    fun testCustomerMissingDetailsDetectionClearsWhenAllFilled() {
        repository.switchUserRole(UserRole.ADMIN)

        // Add customer with missing whatsapp, area, and address
        val custId = repository.addCustomer(
            Customer(
                name = "Incomplete Profile User",
                phone = "03009998877",
                whatsapp = "",
                area = "",
                address = "",
                active = true
            )
        )
        val incomplete = repository.customers.value.first { it.id == custId }
        assertTrue("Customer with blank whatsapp/area/address must flag missing details", incomplete.hasMissingDetails)
        val missing = incomplete.missingDetailLabels()
        assertTrue(missing.contains("WhatsApp"))
        assertTrue(missing.contains("Area"))
        assertTrue(missing.contains("Address"))

        // Partially fill area only -> still missing WhatsApp & Address
        repository.updateCustomer(incomplete.copy(area = "Model Town"))
        val stillIncomplete = repository.customers.value.first { it.id == custId }
        assertTrue("Customer must keep flagging missing details until ALL fields are filled", stillIncomplete.hasMissingDetails)
        assertEquals(listOf("WhatsApp", "Address"), stillIncomplete.missingDetailLabels())

        // Fill remaining missing details -> blinking orange dot clears
        repository.updateCustomer(
            stillIncomplete.copy(
                whatsapp = "03009998877",
                address = "House 42, Street 5"
            )
        )
        val completed = repository.customers.value.first { it.id == custId }
        assertFalse("Completed customer profile must NOT show missing details indicator", completed.hasMissingDetails)
        assertTrue(completed.missingDetailLabels().isEmpty())
    }

    @Test
    fun testCostingProfitLossDashboardDailyWeeklyMonthlyRules() {
        repository.switchUserRole(UserRole.ADMIN)
        val testDate = "2026-11-15" // November 2026 has exactly 30 days
        val testMonth = "2026-11"

        // 1. Configure Multi-Time Use 19L bottle (Purchase = 800 MUST BE EXCLUDED in P&L)
        val save19L = repository.saveBottleCosting(
            BottleCostingRecord(
                bottleSizeId = "size_19l",
                packingType = CostingPackingType.SINGLE,
                bottlePurchaseRate = 800.0,
                fillingRate = 20.0,
                packingRate = 5.0,
                packQty = 1,
                salePrice = 120.0,
                date = testDate
            )
        )
        assertTrue(save19L.first)

        // 2. Configure One-Time Use 500ml Packet AND 500ml Carton side-by-side (both must coexist!)
        val singleSize = repository.bottleSizes.value.first { it.usageType == BottleUsageType.ONE_TIME }
        val savePacket = repository.saveBottleCosting(
            BottleCostingRecord(
                bottleSizeId = singleSize.id,
                packingType = CostingPackingType.PACKET,
                bottlePurchaseRate = 120.0,
                fillingRate = 30.0,
                packingRate = 25.0,
                packQty = 12,
                salePrice = 300.0,
                date = testDate
            )
        )
        assertTrue(savePacket.first)

        val saveCarton = repository.saveBottleCosting(
            BottleCostingRecord(
                bottleSizeId = singleSize.id,
                packingType = CostingPackingType.CARTON,
                bottlePurchaseRate = 240.0,
                fillingRate = 60.0,
                packingRate = 50.0,
                packQty = 24,
                salePrice = 600.0,
                date = testDate
            )
        )
        assertTrue(saveCarton.first)

        val savedForSingle = repository.bottleCostings.value.filter { it.bottleSizeId == singleSize.id }
        assertEquals("Packet and Carton costing records for same bottle size must coexist", 2, savedForSingle.size)

        // 3. Record deliveries on testDate:
        //    - 10 x 19L Single @ Rs.120 = 1200 rev; Cost: Purchase=0 (multi-use!), Filling=200, Packing=50 => 250
        //    - 2 x Packet @ Rs.300 = 600 rev; Cost: Purchase=240, Filling=60, Packing=50 => 350
        //    - 1 x Carton @ Rs.600 = 600 rev; Cost: Purchase=240, Filling=60, Packing=50 => 350
        //    Total Revenue = 2400; Total Single-Use Purchase = 480; Filling = 320; Packing = 150; Total Bottle+Pack = 950
        repository.adjustBottleStock("size_19l", fullChange = 50, reason = "Test stock")
        repository.adjustBottleStock(singleSize.id, fullChange = 100, reason = "Test stock")
        val custId = repository.addCustomer(Customer(name = "PnL Test Customer", phone = "03001112233"))
        repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_19l",
                    variantId = "",
                    packSize = 1,
                    bottleName = "19 Litre Bottle",
                    quantity = 10,
                    unitPrice = 120.0,
                    emptyCollected = 10,
                    lineTotal = 1200.0
                ),
                DeliveryItem(
                    bottleSizeId = singleSize.id,
                    variantId = "${singleSize.id}__12_PACKET",
                    packSize = 12,
                    bottleName = "${singleSize.name} Packet",
                    quantity = 2,
                    unitPrice = 300.0,
                    emptyCollected = 0,
                    lineTotal = 600.0
                ),
                DeliveryItem(
                    bottleSizeId = singleSize.id,
                    variantId = "${singleSize.id}__24_CARTON",
                    packSize = 24,
                    bottleName = "${singleSize.name} Carton",
                    quantity = 1,
                    unitPrice = 600.0,
                    emptyCollected = 0,
                    lineTotal = 600.0
                )
            ),
            assignedStaffName = "Admin",
            notes = "",
            deliveryDate = testDate
        )

        // 4. Add OPEX expense (500 -> INCLUDED) and CAPEX expense (15000 -> EXCLUDED)
        repository.addExpense(
            categoryId = "cat_maint",
            categoryName = "Plant Maintenance",
            description = "Valve repair",
            amount = 500.0,
            method = PaymentMethod.CASH,
            payee = "Tech",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = testDate,
            paymentSource = PaymentSource.PAY_FROM_SALE
        )
        repository.addExpense(
            categoryId = "cat_asset_machinery",
            categoryName = "Asset / Machinery",
            description = "Heavy RO Motor",
            amount = 15000.0,
            method = PaymentMethod.CASH,
            payee = "Vendor",
            notes = "",
            type = ExpenseType.CAPEX,
            expenseDate = testDate,
            paymentSource = PaymentSource.PAY_FROM_INVESTMENT
        )

        // 5. Add Monthly Fixed Cost (30,000 for 30-day Nov => 1,000/day, 7,000/week, 30,000/month)
        val recSave = repository.addMonthlyRecurringExpense(
            MonthlyRecurringExpense(
                category = MonthlyCostCategory.STAFF_SALARIES,
                description = "Monthly Staff Salaries",
                amount = 30000.0,
                month = testMonth,
                date = testDate
            )
        )
        assertTrue(recSave.first)

        // Verify DAILY P&L:
        val daily = repository.getCostingProfitLossReport(CostingReportPeriod.DAILY, testDate)
        assertEquals(30, daily.daysInReferenceMonth)
        assertEquals(1, daily.daysInPeriod)
        assertEquals(2400.0, daily.totalSalesRevenue, 0.01)
        assertEquals(480.0, daily.singleUsePurchaseCost, 0.01) // 19L purchase (800*10) strictly excluded!
        assertEquals(320.0, daily.fillingCost, 0.01)
        assertEquals(150.0, daily.packingCost, 0.01)
        assertEquals(950.0, daily.totalBottleAndPackingCost, 0.01)
        assertEquals(500.0, daily.opexExpenses, 0.01) // CAPEX 15000 excluded!
        assertEquals(15000.0, daily.excludedCapexExpenses, 0.01)
        assertEquals(1000.0, daily.dailyFixedCostRate, 0.01)
        assertEquals(1000.0, daily.proratedMonthlyFixedCost, 0.01)
        // Total Daily Cost = 950 + 500 + 1000 = 2450 => Net Loss = 2400 - 2450 = -50
        assertEquals(2450.0, daily.totalCost, 0.01)
        assertEquals(-50.0, daily.netProfitOrLoss, 0.01)

        // Verify WEEKLY P&L: prorated fixed = 1000 * 7 = 7000
        val weekly = repository.getCostingProfitLossReport(CostingReportPeriod.WEEKLY, testDate)
        assertEquals(7, weekly.daysInPeriod)
        assertEquals(7000.0, weekly.proratedMonthlyFixedCost, 0.01)

        // Verify MONTHLY P&L: prorated fixed = full 30000
        val monthly = repository.getCostingProfitLossReport(CostingReportPeriod.MONTHLY, testDate)
        assertEquals(30, monthly.daysInPeriod)
        assertEquals(30000.0, monthly.proratedMonthlyFixedCost, 0.01)
    }

    @Test
    fun testDailyCashClosingDeductsOnlyOpexFromSale() {
        repository.switchUserRole(UserRole.ADMIN)
        val testDate = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
        val baseline = repository.getDailyCashSummary(testDate)
        val custId = repository.addCustomer(Customer(name = "Closing Filter Customer", currentBalance = 5000.0))

        // Received: Cash 2000 + Bank Transfer 1000 = 3000 Total Received
        repository.recordPayment(custId, 2000.0, PaymentMethod.CASH, notes = "Cash pay")
        repository.recordPayment(custId, 1000.0, PaymentMethod.BANK_TRANSFER, notes = "Bank pay")

        // Expenses on testDate:
        // 1. OPEX + PAY_FROM_SALE (Cash) = 400 -> INCLUDED
        repository.addExpense("cat_fuel", "Fuel", "Diesel", 400.0, PaymentMethod.CASH, "Pump", "", ExpenseType.OPEX, testDate, PaymentSource.PAY_FROM_SALE)
        // 2. OPEX + PAY_FROM_INVESTMENT (Cash) = 600 -> EXCLUDED
        repository.addExpense("cat_maint", "Maintenance", "Extra repair", 600.0, PaymentMethod.CASH, "Shop", "", ExpenseType.OPEX, testDate, PaymentSource.PAY_FROM_INVESTMENT)
        // 3. CAPEX + PAY_FROM_SALE (Cash) = 5000 -> EXCLUDED
        repository.addExpense("cat_asset", "Machinery", "Pump motor", 5000.0, PaymentMethod.CASH, "Vendor", "", ExpenseType.CAPEX, testDate, PaymentSource.PAY_FROM_SALE)

        val summary = repository.getDailyCashSummary(testDate)
        assertEquals(baseline.customerCashCollected + 2000.0, summary.customerCashCollected, 0.01)
        assertEquals(baseline.digitalCollected + 1000.0, summary.digitalCollected, 0.01)
        assertEquals(baseline.totalReceivedAmount + 3000.0, summary.totalReceivedAmount, 0.01)
        assertEquals(baseline.cashExpenses + 400.0, summary.cashExpenses, 0.01)
        assertEquals(baseline.opexFromSaleExpenses + 400.0, summary.opexFromSaleExpenses, 0.01)
        assertEquals(baseline.excludedCapexExpenses + 5000.0, summary.excludedCapexExpenses, 0.01)
        assertEquals(baseline.excludedInvestmentExpenses + 600.0, summary.excludedInvestmentExpenses, 0.01)
        assertEquals(baseline.dailyNetReceivedAfterOpex + 2600.0, summary.dailyNetReceivedAfterOpex, 0.01)
    }

    @Test
    fun testNotificationSelfSuppressionAndGithubRepoNormalization() {
        // Self-suppression: same UID or same name returns true
        assertTrue(
            com.example.util.TransactionNotificationHelper.isOwnTransaction(
                createdByUid = "uid_123",
                createdByName = "Staff Ali",
                currentActorUid = "uid_123|staff_1",
                currentActorName = "Admin"
            )
        )
        assertFalse(
            com.example.util.TransactionNotificationHelper.isOwnTransaction(
                createdByUid = "uid_999",
                createdByName = "Staff Bilal",
                currentActorUid = "uid_123|admin_1",
                currentActorName = "Admin"
            )
        )

        // GitHub URL normalization handles www, /releases, .git, and API URLs
        assertEquals("owner/repo", com.example.data.AppUpdateChecker.normalizeGithubRepo("https://www.github.com/owner/repo/releases"))
        assertEquals("owner/repo", com.example.data.AppUpdateChecker.normalizeGithubRepo("https://github.com/owner/repo.git"))
        assertEquals("owner/repo", com.example.data.AppUpdateChecker.normalizeGithubRepo("https://api.github.com/repos/owner/repo/releases/latest"))
    }

    @Test
    fun testDirectExpenseLinkedMaterialAndBottleStockAtomicSyncAndReversal() {
        repository.switchUserRole(UserRole.ADMIN)
        val testDate = "2026-11-18"

        // 1. Add an existing FactoryMaterial first (new items are created only in Other Material)
        val matId = repository.addFactoryMaterial(
            FactoryMaterial(
                name = "Shrink Roll 500ml",
                itemCategory = "Packing Material",
                uom = "Roll",
                openingStock = 5.0,
                currentStock = 5.0,
                purchaseRate = 1200.0
            )
        )
        val expCountBeforeMat = repository.expenses.value.size
        val mtxCountBefore = repository.materialTransactions.value.size

        // 2. Direct Expense -> Material Refill (atomic: 1 Expense + stock +8 + 1 MaterialTransaction)
        val matRes = repository.recordExpenseWithMaterialRefill(
            materialId = matId,
            quantity = 8.0,
            unitCost = 1250.0,
            categoryId = "cat_packing_material",
            categoryName = "Packing Material",
            expenseType = ExpenseType.OPEX,
            description = "Purchased 8 Roll Shrink Roll 500ml",
            supplierName = "PackPro Traders",
            invoiceNo = "INV-PACK-99",
            notes = "Urgent batch",
            expenseDate = testDate,
            paymentSource = PaymentSource.PAY_FROM_SALE,
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(matRes.second, matRes.first)
        assertEquals(expCountBeforeMat + 1, repository.expenses.value.size)
        assertEquals(mtxCountBefore + 1, repository.materialTransactions.value.size)

        val matAfterRefill = repository.factoryMaterials.value.first { it.id == matId }
        assertEquals(13.0, matAfterRefill.currentStock, 0.01)
        assertEquals(1250.0, matAfterRefill.purchaseRate, 0.01)

        val linkedMatExp = repository.expenses.value.first()
        assertEquals("MATERIAL", linkedMatExp.linkedInventoryType)
        assertEquals(matId, linkedMatExp.linkedInventoryItemId)
        assertEquals(10000.0, linkedMatExp.amount, 0.01)
        assertEquals("INV-PACK-99", linkedMatExp.invoiceNumber)

        // Deleting linked Expense atomically reverses stock back to 5.0 and removes MaterialTransaction
        assertTrue(repository.deleteExpense(linkedMatExp.id))
        assertEquals(5.0, repository.factoryMaterials.value.first { it.id == matId }.currentStock, 0.01)
        assertEquals(mtxCountBefore, repository.materialTransactions.value.size)

        // 3. Direct Expense -> Bottle Stock Purchase (atomic: 1 Expense + Plant Empty +50 + 1 BottlePurchaseRecord)
        val size19 = repository.bottleSizes.value.first { it.id == "size_19l" }
        val invBefore = repository.inventory.value.first { it.bottleSizeId == size19.id }
        val purCountBefore = repository.bottlePurchases.value.size
        val expCountBeforeBottle = repository.expenses.value.size

        val bottleRes = repository.recordExpenseWithBottlePurchase(
            bottleSizeId = size19.id,
            quantity = 50,
            unitCost = 520.0,
            categoryId = "cat_bottle_purchase",
            categoryName = "Bottle Purchase",
            expenseType = ExpenseType.CAPEX,
            description = "Purchased 50 19L bottles",
            supplierName = "Crystal PET",
            invoiceNo = "INV-BOT-50",
            notes = "New stock",
            expenseDate = testDate,
            paymentSource = PaymentSource.PAY_FROM_INVESTMENT,
            paymentMethod = PaymentMethod.BANK_TRANSFER
        )
        assertTrue(bottleRes.second, bottleRes.first)
        assertEquals(expCountBeforeBottle + 1, repository.expenses.value.size)
        assertEquals(purCountBefore + 1, repository.bottlePurchases.value.size)

        val invAfter = repository.inventory.value.first { it.bottleSizeId == size19.id }
        assertEquals(invBefore.atPlantEmpty + 50, invAfter.atPlantEmpty)
        assertEquals(invBefore.totalPurchased + 50, invAfter.totalPurchased)

        val linkedBottleExp = repository.expenses.value.first()
        assertEquals("BOTTLE", linkedBottleExp.linkedInventoryType)
        assertEquals(size19.id, linkedBottleExp.linkedInventoryItemId)
        assertEquals(26000.0, linkedBottleExp.amount, 0.01)

        // Deleting linked Expense atomically reverses Plant Empty & removes BottlePurchaseRecord
        assertTrue(repository.deleteExpense(linkedBottleExp.id))
        val invReversed = repository.inventory.value.first { it.bottleSizeId == size19.id }
        assertEquals(invBefore.atPlantEmpty, invReversed.atPlantEmpty)
        assertEquals(purCountBefore, repository.bottlePurchases.value.size)
    }

    @Test
    fun testUnifiedExpenseCategoriesReflectInInventory() {
        repository.switchUserRole(UserRole.ADMIN)
        val invName = "Solar Inverter Spares"
        val nonInvName = "Office Internet Bill"
        repository.addExpenseCategory(invName, "سولر پارٹس", ExpenseType.OPEX, isInventoryCategory = true)
        repository.addExpenseCategory(nonInvName, "انٹرنیٹ بل", ExpenseType.OPEX, isInventoryCategory = false)

        val inventoryCats = repository.getAllInventoryCategories()
        assertTrue(
            "New Inventory Expense category must appear in inventory categories",
            inventoryCats.any { it.equals(invName, ignoreCase = true) }
        )
        assertFalse(
            "Non-Inventory category must NOT appear in inventory categories",
            inventoryCats.any { it.equals(nonInvName, ignoreCase = true) }
        )
        assertFalse(
            "Built-in Non-Inventory category Fuel / Rent must NOT appear in inventory categories",
            inventoryCats.any { it.equals("Fuel / Rent", ignoreCase = true) }
        )
    }

    @Test
    fun testPlantWorkersCrudAndSmartMonthlySalaryAdvanceDeduction() {
        repository.switchUserRole(UserRole.ADMIN)

        val addRes = repository.addPlantWorker(
            PlantWorker(
                name = "Imran Qureshi",
                cnic = "35202-1234567-1",
                phone = "03001122334",
                designation = "Delivery Rider",
                monthlySalary = 30000.0
            )
        )
        assertTrue(addRes.second, addRes.first)
        val worker = repository.plantWorkers.value.first { it.name == "Imran Qureshi" }
        assertEquals("35202-1234567-1", worker.cnic)
        assertEquals(30000.0, worker.monthlySalary, 0.01)

        val month = "2026-11"
        val initialSummary = repository.getWorkerMonthlySalarySummary(worker.id, month)
        assertEquals(30000.0, initialSummary.remainingSalary, 0.01)
        assertEquals(0.0, initialSummary.paidOrAdvanceThisMonth, 0.01)

        // Advance #1 linked via staffMemberId (Rs. 8,000)
        repository.addExpense(
            categoryId = "cat_salary",
            categoryName = "Staff Salary",
            description = "Mid-month salary advance",
            amount = 8000.0,
            method = PaymentMethod.CASH,
            payee = worker.name,
            notes = "Advance 1",
            type = ExpenseType.OPEX,
            expenseDate = "2026-11-10",
            paymentSource = PaymentSource.PAY_FROM_SALE,
            staffMemberId = worker.id,
            staffMemberName = worker.name
        )
        val afterAdv1 = repository.getWorkerMonthlySalarySummary(worker.id, month)
        assertEquals(8000.0, afterAdv1.paidOrAdvanceThisMonth, 0.01)
        assertEquals(22000.0, afterAdv1.remainingSalary, 0.01)

        // Advance #2 legacy-compatible record (blank staffMemberId, matched by payee name)
        repository.addExpense(
            categoryId = "cat_salary",
            categoryName = "Staff Salary",
            description = "Legacy advance entry",
            amount = 5000.0,
            method = PaymentMethod.CASH,
            payee = "Imran Qureshi",
            notes = "Advance 2",
            type = ExpenseType.OPEX,
            expenseDate = "2026-11-15",
            paymentSource = PaymentSource.PAY_FROM_SALE
        )
        val afterAdv2 = repository.getWorkerMonthlySalarySummary(worker.id, month)
        assertEquals(13000.0, afterAdv2.paidOrAdvanceThisMonth, 0.01)
        assertEquals(17000.0, afterAdv2.remainingSalary, 0.01)
        assertEquals(2, afterAdv2.paymentsCount)

        // Previous month payment must NOT deduct from 2026-11
        repository.addExpense(
            categoryId = "cat_salary",
            categoryName = "Staff Salary",
            description = "October salary",
            amount = 30000.0,
            method = PaymentMethod.CASH,
            payee = worker.name,
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = "2026-10-30",
            paymentSource = PaymentSource.PAY_FROM_SALE,
            staffMemberId = worker.id,
            staffMemberName = worker.name
        )
        val novSummaryStill = repository.getWorkerMonthlySalarySummary(worker.id, month)
        assertEquals(13000.0, novSummaryStill.paidOrAdvanceThisMonth, 0.01)
        assertEquals(17000.0, novSummaryStill.remainingSalary, 0.01)
    }

    @Test
    fun testAdminPerUserDataVisibilityRestrictionsPreserveStoredData() {
        val today = "2026-11-20"
        val yesterday = "2026-11-19"

        val adminUser = UserProfile(
            id = "user_admin_01",
            name = "Admin",
            username = "admin",
            role = UserRole.ADMIN,
            isSuperAdmin = true,
            restrictToOwnDataOnly = true, // Admin must ALWAYS remain unrestricted
            restrictToTodayOnly = true
        )
        val staffOwnOnly = UserProfile(
            id = "user_ali",
            uid = "uid_ali",
            name = "Ali Rider",
            username = "alirider",
            role = UserRole.INCHARGE,
            restrictToOwnDataOnly = true,
            restrictToTodayOnly = false
        )
        val staffTodayOnly = staffOwnOnly.copy(
            restrictToOwnDataOnly = false,
            restrictToTodayOnly = true
        )
        val staffBoth = staffOwnOnly.copy(
            restrictToOwnDataOnly = true,
            restrictToTodayOnly = true
        )

        val sampleExpenses = listOf(
            Expense(id = "e1", date = today, enteredBy = "Ali Rider", createdByUid = "uid_ali", amount = 100.0),
            Expense(id = "e2", date = yesterday, enteredBy = "Ali Rider", createdByUid = "uid_ali", amount = 200.0),
            Expense(id = "e3", date = today, enteredBy = "Bilal Staff", createdByUid = "uid_bilal", amount = 300.0),
            Expense(id = "e4", date = yesterday, enteredBy = "Admin", createdByUid = "user_admin_01", amount = 400.0)
        )
        val sampleDeliveries = listOf(
            Delivery(id = "d1", date = today, createdBy = "Ali Rider", createdByUid = "uid_ali", staffName = "Ali Rider"),
            Delivery(id = "d2", date = yesterday, createdBy = "Ali Rider", createdByUid = "uid_ali", staffName = "Ali Rider"),
            Delivery(id = "d3", date = today, createdBy = "Bilal Staff", createdByUid = "uid_bilal", staffName = "Bilal Staff")
        )
        val samplePayments = listOf(
            Payment(id = "p1", date = today, receivedBy = "Ali Rider", createdByUid = "uid_ali", amount = 500.0),
            Payment(id = "p2", date = yesterday, receivedBy = "Ali Rider", createdByUid = "uid_ali", amount = 600.0),
            Payment(id = "p3", date = today, receivedBy = "Bilal Staff", createdByUid = "uid_bilal", amount = 700.0)
        )

        // Admin sees all 4 expenses, 3 deliveries, 3 payments
        assertEquals(4, repository.filterVisibleExpenses(sampleExpenses, adminUser, today).size)
        assertEquals(3, repository.filterVisibleDeliveries(sampleDeliveries, adminUser, today).size)
        assertEquals(3, repository.filterVisiblePayments(samplePayments, adminUser, today).size)

        // Own-data-only sees only Ali's records (both today & yesterday)
        assertEquals(listOf("e1", "e2"), repository.filterVisibleExpenses(sampleExpenses, staffOwnOnly, today).map { it.id })
        assertEquals(listOf("d1", "d2"), repository.filterVisibleDeliveries(sampleDeliveries, staffOwnOnly, today).map { it.id })
        assertEquals(listOf("p1", "p2"), repository.filterVisiblePayments(samplePayments, staffOwnOnly, today).map { it.id })

        // Today-only sees only today's records (both Ali & Bilal)
        assertEquals(listOf("e1", "e3"), repository.filterVisibleExpenses(sampleExpenses, staffTodayOnly, today).map { it.id })
        assertEquals(listOf("d1", "d3"), repository.filterVisibleDeliveries(sampleDeliveries, staffTodayOnly, today).map { it.id })
        assertEquals(listOf("p1", "p3"), repository.filterVisiblePayments(samplePayments, staffTodayOnly, today).map { it.id })

        // Both restrictions enabled -> only Ali's records from today
        assertEquals(listOf("e1"), repository.filterVisibleExpenses(sampleExpenses, staffBoth, today).map { it.id })
        assertEquals(listOf("d1"), repository.filterVisibleDeliveries(sampleDeliveries, staffBoth, today).map { it.id })
        assertEquals(listOf("p1"), repository.filterVisiblePayments(samplePayments, staffBoth, today).map { it.id })

        // Cash closings also obey own-data & today-only filters
        val sampleClosings = listOf(
            CashClosing(id = "c1", date = today, closedBy = "Ali Rider"),
            CashClosing(id = "c2", date = yesterday, closedBy = "Ali Rider"),
            CashClosing(id = "c3", date = today, closedBy = "Bilal Staff")
        )
        assertEquals(3, repository.filterVisibleCashClosings(sampleClosings, adminUser, today).size)
        assertEquals(listOf("c1", "c2"), repository.filterVisibleCashClosings(sampleClosings, staffOwnOnly, today).map { it.id })
        assertEquals(listOf("c1", "c3"), repository.filterVisibleCashClosings(sampleClosings, staffTodayOnly, today).map { it.id })
        assertEquals(listOf("c1"), repository.filterVisibleCashClosings(sampleClosings, staffBoth, today).map { it.id })
    }

    @Test
    fun testRetiredAdminDefaultPasswordsAreBlockedEverywhereAndScrubbedFromOldCaches() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Neither admin123 nor Admin@123 can authenticate, verifyRolePassword, or switchUserByCredentials
        assertNull(repository.authenticate("admin", "admin123"))
        assertNull(repository.authenticate("admin", "Admin@123"))
        assertFalse(repository.verifyRolePassword(UserRole.ADMIN, "admin123"))
        assertFalse(repository.verifyRolePassword(UserRole.ADMIN, "Admin@123"))
        assertEquals(LoginOutcome.INVALID_CREDENTIALS, repository.authenticateWithOutcome("admin", "admin123").first)
        assertFalse(repository.switchUserByCredentials("admin", "admin123").first)

        // 2. Admin cannot re-assign admin123 / Admin@123 via resetUserPassword, changeUserPassword, or changeOwnPassword
        assertTrue(repository.handleGoogleAuthSuccess("uid_admin", "mrafiqarain1998@gmail.com", "Admin"))
        assertFalse(repository.changeUserPassword("user_admin_01", "admin123"))
        assertFalse(repository.changeUserPassword("user_admin_01", "Admin@123"))
        assertFalse(repository.resetUserPassword("user_admin_01", "admin123"))
        assertFalse(repository.changeOwnPassword("admin123", "admin123").first)

        // 3. Setting a strong custom password works, and admin123 remains rejected
        assertTrue(repository.changeUserPassword("user_admin_01", "PlantBoss@2026"))
        assertNull(repository.authenticate("admin", "admin123"))
        assertNotNull(repository.authenticate("admin", "PlantBoss@2026"))

        // 4. Simulate an OLD device cache containing a legacy admin123 PBKDF2 hash -> startup MUST scrub it!
        val legacySalt = com.example.util.PasswordHashUtil.generateSalt()
        val legacyHash = com.example.util.PasswordHashUtil.hashPassword("admin123", legacySalt)
        val oldCachedAdmin = UserAccount(
            id = "user_admin_01",
            username = "admin",
            password = "",
            passwordHash = legacyHash,
            passwordSalt = legacySalt,
            name = "Admin",
            role = UserRole.ADMIN,
            active = true,
            isSuperAdmin = true
        )
        com.example.data.PlantDataStorage(context).saveUserAccounts(listOf(oldCachedAdmin))
        WaterPlantRepository.resetInstanceForTesting()
        val oldDeviceRepo = WaterPlantRepository.getInstance(context)

        assertNull("Old device cached admin123 hash must be scrubbed on startup", oldDeviceRepo.authenticate("admin", "admin123"))
        assertEquals(LoginOutcome.INVALID_CREDENTIALS, oldDeviceRepo.authenticateWithOutcome("admin", "admin123").first)
        val scrubbedAdmin = oldDeviceRepo.userAccounts.value.first { it.id == "user_admin_01" }
        assertTrue("Scrubbed admin must have empty hash", scrubbedAdmin.passwordHash.isBlank())
        assertTrue("Scrubbed admin must have empty plaintext password", scrubbedAdmin.password.isBlank())
    }

    @Test
    fun testStrictGranularPermissionsHideDeniedModulesAndEnforceExpenseApproval() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(repository.handleGoogleAuthSuccess("uid_admin", "mrafiqarain1998@gmail.com", "Admin"))

        // Create staff user with ONLY DELIVERIES (VIEW) enabled — DASHBOARD, EXPENSES, CUSTOMERS etc. explicitly denied!
        val minimalPerms = mapOf(
            AppModule.DELIVERIES.name to listOf(PermissionAction.VIEW.name)
        )
        val staffId = repository.createUserAccount(
            UserAccount(
                username = "strict_view_rider",
                password = "RiderPass@99",
                name = "Strict Rider",
                role = UserRole.INCHARGE,
                active = true,
                permissions = minimalPerms,
                hasExplicitPermissions = true
            )
        )
        assertTrue(staffId.isNotBlank())

        // Even when RTDB strips empty lists, normalizePermissions(explicitMode = true) MUST keep missing modules denied!
        val normalizedExplicit = PermissionDefaults.normalizePermissions(
            role = UserRole.INCHARGE,
            input = emptyMap(),
            explicitMode = true
        )
        assertTrue(
            "When explicitMode=true and map is empty, DASHBOARD must remain empty (DENIED)",
            normalizedExplicit[AppModule.DASHBOARD.name].isNullOrEmpty()
        )

        // Log in as strict_view_rider -> DASHBOARD must be hidden, DELIVERIES VIEW allowed, DELIVERIES ADD/EDIT/DELETE denied
        assertNotNull(repository.authenticate("strict_view_rider", "RiderPass@99"))
        assertTrue(repository.currentUser.value.hasExplicitPermissions)
        assertFalse("Denied DASHBOARD must return false", repository.hasPermission(AppModule.DASHBOARD, PermissionAction.VIEW))
        assertFalse("Denied CUSTOMERS must return false", repository.hasPermission(AppModule.CUSTOMERS, PermissionAction.VIEW))
        assertFalse("Denied EXPENSES must return false", repository.hasPermission(AppModule.EXPENSES, PermissionAction.VIEW))
        assertTrue("Granted DELIVERIES VIEW must return true", repository.hasPermission(AppModule.DELIVERIES, PermissionAction.VIEW))
        assertFalse("Denied DELIVERIES ADD must return false", repository.hasPermission(AppModule.DELIVERIES, PermissionAction.ADD))
        assertFalse("Denied DELIVERIES EDIT must return false", repository.hasPermission(AppModule.DELIVERIES, PermissionAction.EDIT))
        assertFalse("Denied DELIVERIES DELETE must return false", repository.hasPermission(AppModule.DELIVERIES, PermissionAction.DELETE))

        // Persist and restart -> explicit denied permissions MUST survive restart!
        WaterPlantRepository.resetInstanceForTesting()
        val restartedRepo = WaterPlantRepository.getInstance(context)
        assertFalse("Denied DASHBOARD must remain denied after restart", restartedRepo.hasPermission(AppModule.DASHBOARD, PermissionAction.VIEW))
        assertTrue("Granted DELIVERIES VIEW must remain granted after restart", restartedRepo.hasPermission(AppModule.DELIVERIES, PermissionAction.VIEW))

        // Verify acknowledgeExpense enforces EXPENSES: APPROVE
        assertTrue(restartedRepo.handleGoogleAuthSuccess("uid_admin", "mrafiqarain1998@gmail.com", "Admin"))
        val expNoApproveId = restartedRepo.createUserAccount(
            UserAccount(
                username = "exp_editor_only",
                password = "ExpPass@11",
                name = "Expense Clerk",
                role = UserRole.INCHARGE,
                active = true,
                permissions = mapOf(
                    AppModule.EXPENSES.name to listOf(PermissionAction.VIEW.name, PermissionAction.ADD.name)
                ),
                hasExplicitPermissions = true
            )
        )
        assertTrue(expNoApproveId.isNotBlank())
        assertNotNull(restartedRepo.authenticate("exp_editor_only", "ExpPass@11"))
        val createdVoucher = restartedRepo.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Generator fuel",
            amount = 1500.0,
            method = PaymentMethod.CASH,
            payee = "PSO",
            notes = "",
            expenseDate = "2026-11-20"
        )
        assertTrue(createdVoucher.isNotBlank())
        val savedExp = restartedRepo.expenses.value.first { it.voucherNumber == createdVoucher }
        assertFalse("Non-admin expense starts unverified", savedExp.isAcknowledged)

        // Attempt to acknowledge without APPROVE permission -> MUST be blocked
        restartedRepo.acknowledgeExpense(savedExp.id)
        assertFalse(
            "Staff without EXPENSES:APPROVE must not be able to verify expense",
            restartedRepo.expenses.value.first { it.id == savedExp.id }.isAcknowledged
        )

        // Admin verifies -> succeeds
        assertTrue(restartedRepo.handleGoogleAuthSuccess("uid_admin", "mrafiqarain1998@gmail.com", "Admin"))
        restartedRepo.acknowledgeExpense(savedExp.id)
        assertTrue(
            "Admin must be able to verify expense",
            restartedRepo.expenses.value.first { it.id == savedExp.id }.isAcknowledged
        )
    }

    @Test
    fun testInAppNotificationToggleAndOwnDataNotificationSuppression() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Default is enabled
        repository.setNotificationsEnabled(true)
        assertTrue(repository.notificationsEnabled.value)
        assertTrue(com.example.util.TransactionNotificationHelper.isNotificationsEnabled(context))

        // Turn OFF via repository -> persists in TransactionNotificationHelper and StateFlow
        repository.toggleNotifications()
        assertFalse(repository.notificationsEnabled.value)
        assertFalse(com.example.util.TransactionNotificationHelper.isNotificationsEnabled(context))

        // Turn back ON
        repository.setNotificationsEnabled(true)
        assertTrue(repository.notificationsEnabled.value)
        assertTrue(com.example.util.TransactionNotificationHelper.isNotificationsEnabled(context))

        // When staff has restrictToOwnDataOnly = true, active notification context records restrictOwnData = true
        assertTrue(repository.handleGoogleAuthSuccess("uid_admin", "mrafiqarain1998@gmail.com", "Admin"))
        val ownOnlyId = repository.createUserAccount(
            UserAccount(
                username = "private_staff",
                password = "PrivPass@123",
                name = "Private Staff",
                role = UserRole.INCHARGE,
                active = true,
                restrictToOwnDataOnly = true
            )
        )
        assertTrue(ownOnlyId.isNotBlank())
        assertNotNull(repository.authenticate("private_staff", "PrivPass@123"))
        assertTrue(
            "Restrict-own-data user must propagate flag to notification helper so remote alerts for other users are suppressed",
            com.example.util.TransactionNotificationHelper.isRestrictOwnDataEnabled(context)
        )
    }

    @Test
    fun testMultiInvoiceCheckboxPaymentUpdatesSelectedDeliveriesOnly() {
        repository.switchUserRole(UserRole.ADMIN)
        val custId = repository.addCustomer(
            Customer(
                id = "cust_multi_inv_cb",
                name = "Checkbox Ledger Customer",
                phone = "03009998877",
                area = "Gulberg"
            )
        )

        fun createCreditDelivery(date: String, amount: Double): Pair<Delivery, Invoice> {
            val delNum = repository.recordDelivery(
                customerId = custId,
                items = listOf(
                    DeliveryItem(
                        bottleSizeId = "size_19l",
                        bottleName = "19L",
                        quantity = 1,
                        emptyCollected = 1,
                        unitPrice = amount,
                        lineTotal = amount
                    )
                ),
                assignedStaffName = "Rider",
                notes = "Credit order",
                immediatePaymentAmount = 0.0,
                paymentMethod = PaymentMethod.CASH,
                deliveryDate = date
            )
            val del = repository.deliveries.value.first { it.deliveryNumber == delNum }
            val inv = repository.invoices.value.first { it.id == del.invoiceId }
            return del to inv
        }

        val (del1, inv1) = createCreditDelivery("2026-11-18", 200.0)
        val (del2, inv2) = createCreditDelivery("2026-11-19", 350.0)
        val (del3, inv3) = createCreditDelivery("2026-11-20", 450.0)

        // Check ONLY Invoice #1 (200) and Invoice #3 (450) -> Total Rs. 650
        repository.recordPayment(
            customerId = custId,
            amount = 650.0,
            method = PaymentMethod.CASH,
            manualAllocations = mapOf(
                inv1.id to 200.0,
                inv3.id to 450.0
            ),
            notes = "Checkbox selected payment"
        )

        // Verify Invoices: #1 and #3 are PAID; #2 remains UNPAID
        val inv1After = repository.invoices.value.first { it.id == inv1.id }
        val inv2After = repository.invoices.value.first { it.id == inv2.id }
        val inv3After = repository.invoices.value.first { it.id == inv3.id }
        assertEquals(0.0, inv1After.balanceDue, 0.01)
        assertEquals(350.0, inv2After.balanceDue, 0.01)
        assertEquals(0.0, inv3After.balanceDue, 0.01)

        // Verify Deliveries list automatically updated too!
        val del1After = repository.deliveries.value.first { it.id == del1.id }
        val del2After = repository.deliveries.value.first { it.id == del2.id }
        val del3After = repository.deliveries.value.first { it.id == del3.id }
        assertEquals(200.0, del1After.paymentCollected, 0.01)
        assertEquals(PaymentMethod.CASH.label, del1After.paymentMethod)
        assertEquals(0.0, del2After.paymentCollected, 0.01)
        assertEquals("Unpaid", del2After.paymentMethod)
        assertEquals(450.0, del3After.paymentCollected, 0.01)
        assertEquals(PaymentMethod.CASH.label, del3After.paymentMethod)
    }

    @Test
    fun testEditAuditMetadataStampedOnCustomerDeliveryExpenseAndPayment() {
        repository.switchUserRole(UserRole.ADMIN)
        val adminName = repository.currentUser.value.name

        // 1. Customer Edit stamps metadata
        val custId = repository.addCustomer(
            Customer(id = "cust_edit_meta", name = "Edit Meta Cust", phone = "03001112233", area = "Block A")
        )
        val originalCust = repository.getCustomerById(custId)!!
        assertEquals(0L, originalCust.lastEditedAt)
        repository.updateCustomer(originalCust.copy(area = "Block B"))
        val editedCust = repository.getCustomerById(custId)!!
        assertTrue(editedCust.lastEditedAt > 0L)
        assertEquals(adminName, editedCust.lastEditedBy)

        // 2. Delivery Edit (including date) stamps metadata
        val delNum = repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_19l",
                    bottleName = "19L",
                    quantity = 2,
                    emptyCollected = 2,
                    unitPrice = 150.0,
                    lineTotal = 300.0
                )
            ),
            assignedStaffName = "Rider",
            notes = "",
            deliveryDate = "2026-11-18"
        )
        val del = repository.deliveries.value.first { it.deliveryNumber == delNum }
        assertTrue(repository.updateDelivery(del.copy(date = "2026-11-19", notes = "Date fixed")))
        val editedDel = repository.deliveries.value.first { it.id == del.id }
        assertEquals("2026-11-19", editedDel.date)
        assertTrue(editedDel.lastEditedAt > 0L)
        assertEquals(adminName, editedDel.lastEditedBy)

        // 3. Expense Edit (including date) stamps metadata
        val voucher = repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel / Rent",
            description = "Fuel",
            amount = 500.0,
            method = PaymentMethod.CASH,
            payee = "PSO",
            notes = "",
            expenseDate = "2026-11-18"
        )
        val exp = repository.expenses.value.first { it.voucherNumber == voucher }
        assertTrue(repository.updateExpense(exp.copy(date = "2026-11-19", amount = 600.0)))
        val editedExp = repository.expenses.value.first { it.id == exp.id }
        assertEquals("2026-11-19", editedExp.date)
        assertTrue(editedExp.lastEditedAt > 0L)
        assertEquals(adminName, editedExp.lastEditedBy)

        // 4. Payment Edit stamps metadata
        val pay = repository.recordPayment(custId, 100.0, PaymentMethod.CASH, null, "Initial pay")
        assertTrue(repository.updatePayment(pay.copy(notes = "Corrected note")))
        val editedPay = repository.payments.value.first { it.id == pay.id }
        assertEquals("Corrected note", editedPay.notes)
        assertTrue(editedPay.lastEditedAt > 0L)
        assertEquals(adminName, editedPay.lastEditedBy)
    }

    @Test
    fun testCashClosingDifferenceApprovalAndCarryForwardOpeningCash() {
        repository.switchUserRole(UserRole.ADMIN)
        val day1 = "2026-11-20"
        val day2 = "2026-11-21"

        val summaryDay1 = CashClosingSummary(
            date = day1,
            openingCash = 1000.0,
            customerCashCollected = 5000.0,
            cashExpenses = 1000.0,
            expectedClosingCash = 5000.0
        )

        // Submit day 1 closing with Rs. 4500 actual drawer cash (Rs. -500 shortage)
        val closing = repository.submitCashClosing(summaryDay1, actualCountedCash = 4500.0, notes = "Short by 500")
        assertEquals("PENDING", closing.effectiveApprovalStatus)
        assertTrue(closing.isDifferencePendingApproval)
        // Before Admin approves -> next day continues from EXPECTED cash (5000)
        assertEquals(5000.0, closing.carryForwardOpeningCash, 0.01)
        assertEquals(5000.0, repository.getDailyCashSummary(day2).openingCash, 0.01)

        // If Admin rejects difference -> next day still continues from EXPECTED cash (5000)
        assertTrue(repository.rejectCashClosingDifference(closing.id))
        val rejected = repository.cashClosings.value.first { it.id == closing.id }
        assertEquals("REJECTED", rejected.effectiveApprovalStatus)
        assertEquals(5000.0, rejected.carryForwardOpeningCash, 0.01)
        assertEquals(5000.0, repository.getDailyCashSummary(day2).openingCash, 0.01)

        // Submit another closing with difference and APPROVE it -> next day opens with ACTUAL drawer cash (4500)
        val closing2 = repository.submitCashClosing(summaryDay1, actualCountedCash = 4500.0, notes = "Approved shortage")
        assertTrue(repository.approveCashClosingDifference(closing2.id))
        val approved = repository.cashClosings.value.first { it.id == closing2.id }
        assertEquals("APPROVED", approved.effectiveApprovalStatus)
        assertFalse(approved.isDifferencePendingApproval)
        assertEquals(4500.0, approved.carryForwardOpeningCash, 0.01)
        assertEquals(4500.0, repository.getDailyCashSummary(day2).openingCash, 0.01)
    }

    @Test
    fun testAdminPhoneSyncForPdfAndPeriodTextReportFormat() {
        repository.switchUserRole(UserRole.ADMIN)
        val adminAcc = repository.userAccounts.value.first { it.role == UserRole.ADMIN }
        repository.updateUserAccount(adminAcc.copy(phone = "0321-7654321"))

        assertEquals("0321-7654321", repository.getPrimaryAdminPhone())
        assertEquals("0321-7654321", com.example.util.PdfGenerator.defaultAdminPhone)

        val vm = com.example.viewmodel.WaterPlantViewModel(ApplicationProvider.getApplicationContext())
        val del = Delivery(
            id = "d_rep_1",
            deliveryNumber = "DEL-101",
            customerId = "c1",
            customerName = "Ali Mart",
            date = "2026-11-21",
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_19l",
                    bottleName = "19L",
                    quantity = 5,
                    emptyCollected = 5,
                    unitPrice = 150.0,
                    lineTotal = 750.0
                )
            ),
            totalFullDelivered = 5,
            totalAmount = 750.0,
            paymentCollected = 500.0
        )
        val todayLinkedPay = Payment(
            id = "p_rep_today",
            receiptNumber = "RCP-101",
            customerId = "c1",
            customerName = "Ali Mart",
            date = "2026-11-21",
            amount = 500.0,
            paymentMethod = PaymentMethod.CASH,
            allocations = listOf(PaymentAllocation("inv_d_rep_1", "DEL-101", 500.0))
        )
        val oldRecoveryPay = Payment(
            id = "p_rep_old",
            receiptNumber = "RCP-102",
            customerId = "c2",
            customerName = "Bilal Traders",
            date = "2026-11-21",
            amount = 400.0,
            paymentMethod = PaymentMethod.CASH,
            allocations = listOf(PaymentAllocation("inv_old_99", "DEL-055", 400.0))
        )
        val exp = Expense(
            id = "e_rep_1",
            voucherNumber = "EXP-101",
            date = "2026-11-21",
            categoryName = "Fuel / Rent",
            description = "Bike petrol",
            amount = 300.0
        )

        val reportText = vm.generatePeriodTextReport(
            periodLabel = "Daily Report",
            dateLabel = "21 Nov 2026",
            periodDeliveries = listOf(del),
            periodPayments = listOf(todayLinkedPay, oldRecoveryPay),
            periodExpenses = listOf(exp)
        )
        assertTrue(reportText.startsWith("AAB E BARAAN RO PLANT"))
        assertTrue(reportText.contains("Daily Report — 21 Nov 2026"))
        assertTrue(reportText.contains("DELIVERIES (Customer-wise):"))
        // One clean line per customer: Name | Qty | Bill | Paid | Bal
        assertTrue(reportText.contains("Ali Mart | Qty: 5 | Bill: Rs.750 | Paid: Rs.500 | Bal: Rs.250"))
        // Only old delivery payments appear in OLD DELIVERY PAYMENTS section
        assertTrue(reportText.contains("OLD DELIVERY PAYMENTS (Previous Recovery):"))
        assertTrue(reportText.contains("Bilal Traders | DEL-055 | Paid: Rs.400"))
        assertFalse(reportText.contains("Ali Mart | DEL-101 | Paid: Rs.500"))
        assertTrue(reportText.contains("EXPENSES:"))
        assertFalse(reportText.contains("0321-7654321"))
        assertFalse(reportText.contains("Contact:"))
        assertFalse(reportText.contains("Pending Admin"))

        val cust = Customer(id = "c1", name = "Ali Mart", customerCode = "C-001", phone = "03001112222", currentBalance = 250.0)
        val ledgerText = vm.generateCustomerLedgerText(cust, "2026-11-01", "2026-11-21", listOf(del), listOf(todayLinkedPay))
        assertTrue(ledgerText.contains("Customer Ledger — 2026-11-01 to 2026-11-21"))
        assertTrue(ledgerText.contains("Total Delivered: Rs. 750"))
        assertTrue(ledgerText.contains("Total Paid: Rs. 500"))
        assertFalse(ledgerText.contains("0321-7654321"))
        assertFalse(ledgerText.contains("03001112222"))
        assertFalse(ledgerText.contains("Contact:"))
        assertFalse(ledgerText.contains("Phone:"))
    }

    @Test
    fun testMultiItemInventoryExpenseCreatesSingleVoucherAndUpdatesAllStock() {
        repository.switchUserRole(UserRole.ADMIN)
        val size15L = repository.bottleSizes.value.firstOrNull { it.id == "size_1_5l" }
            ?: repository.bottleSizes.value.first { it.name.contains("1.5", ignoreCase = true) }
        val size500ml = repository.bottleSizes.value.firstOrNull { it.id == "size_500ml" }
            ?: repository.bottleSizes.value.first { it.name.contains("500", ignoreCase = true) }

        val capMaterialId = repository.addFactoryMaterial(
            FactoryMaterial(
                name = "Blue Bottle Caps",
                itemCategory = "Packing Material",
                uom = "Piece",
                openingStock = 100.0,
                currentStock = 100.0,
                purchaseRate = 2.0
            )
        )

        val before15Empty = repository.inventory.value.first { it.bottleSizeId == size15L.id }.atPlantEmpty
        val before500Empty = repository.inventory.value.first { it.bottleSizeId == size500ml.id }.atPlantEmpty
        val beforeCapStock = repository.factoryMaterials.value.first { it.id == capMaterialId }.currentStock
        val beforeExpCount = repository.expenses.value.size

        // Purchase 500 x 1.5L (@ Rs.18) + 200 x 500ml (@ Rs.10) + 1000 Caps (@ Rs.2) in ONE expense
        val result = repository.recordMultiItemInventoryExpense(
            items = listOf(
                ExpenseInventoryLineItem(
                    itemType = "BOTTLE",
                    itemId = size15L.id,
                    itemName = size15L.name,
                    quantity = 500.0,
                    unitRate = 18.0,
                    lineTotal = 9000.0
                ),
                ExpenseInventoryLineItem(
                    itemType = "BOTTLE",
                    itemId = size500ml.id,
                    itemName = size500ml.name,
                    quantity = 200.0,
                    unitRate = 10.0,
                    lineTotal = 2000.0
                ),
                ExpenseInventoryLineItem(
                    itemType = "MATERIAL",
                    itemId = capMaterialId,
                    itemName = "Blue Bottle Caps",
                    quantity = 1000.0,
                    unitRate = 2.0,
                    lineTotal = 2000.0
                )
            ),
            expenseType = ExpenseType.OPEX,
            supplierName = "National PET Suppliers",
            invoiceNo = "BILL-7788",
            notes = "Combined bottle + cap purchase",
            expenseDate = "2026-11-22",
            paymentSource = PaymentSource.PAY_FROM_SALE,
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(result.first)

        // Exactly ONE expense voucher created with summed total = 9000 + 2000 + 2000 = 13000
        assertEquals(beforeExpCount + 1, repository.expenses.value.size)
        val created = repository.expenses.value.first()
        assertTrue(created.isInventoryExpense)
        assertEquals(13000.0, created.amount, 0.01)
        assertEquals(3, created.effectiveInventoryItems.size)
        assertEquals("National PET Suppliers", created.payee)
        assertEquals("BILL-7788", created.invoiceNumber)
        // Auto-picked categories on line items
        assertEquals("Packing Material", created.effectiveInventoryItems.first { it.itemId == capMaterialId }.categoryName)
        assertTrue(created.effectiveInventoryItems.first { it.itemId == size15L.id }.categoryName.isNotBlank())

        // Stock updated accurately for every item
        assertEquals(before15Empty + 500, repository.inventory.value.first { it.bottleSizeId == size15L.id }.atPlantEmpty)
        assertEquals(before500Empty + 200, repository.inventory.value.first { it.bottleSizeId == size500ml.id }.atPlantEmpty)
        assertEquals(beforeCapStock + 1000.0, repository.factoryMaterials.value.first { it.id == capMaterialId }.currentStock, 0.01)

        // Share summary includes item-wise breakdown
        val shareSummary = com.example.util.PdfGenerator.buildExpenseShareSummary(created)
        assertTrue(shareSummary.contains("Items:"))
        assertTrue(shareSummary.contains("Blue Bottle Caps"))
        assertTrue(shareSummary.contains("Rs. 13000"))
    }

    @Test
    fun testEditAndDeleteMultiItemInventoryExpenseReconcilesStockAtomically() {
        repository.switchUserRole(UserRole.ADMIN)
        val size15L = repository.bottleSizes.value.firstOrNull { it.id == "size_1_5l" }
            ?: repository.bottleSizes.value.first { it.name.contains("1.5", ignoreCase = true) }
        val size500ml = repository.bottleSizes.value.firstOrNull { it.id == "size_500ml" }
            ?: repository.bottleSizes.value.first { it.name.contains("500", ignoreCase = true) }

        val baseline15 = repository.inventory.value.first { it.bottleSizeId == size15L.id }.atPlantEmpty
        val baseline500 = repository.inventory.value.first { it.bottleSizeId == size500ml.id }.atPlantEmpty

        assertTrue(
            repository.recordMultiItemInventoryExpense(
                items = listOf(
                    ExpenseInventoryLineItem(
                        itemType = "BOTTLE",
                        itemId = size15L.id,
                        itemName = size15L.name,
                        quantity = 100.0,
                        unitRate = 20.0,
                        lineTotal = 2000.0
                    ),
                    ExpenseInventoryLineItem(
                        itemType = "BOTTLE",
                        itemId = size500ml.id,
                        itemName = size500ml.name,
                        quantity = 50.0,
                        unitRate = 10.0,
                        lineTotal = 500.0
                    )
                ),
                expenseType = ExpenseType.OPEX,
                supplierName = "Old Vendor",
                invoiceNo = "INV-100",
                notes = "Initial note",
                expenseDate = "2026-11-20",
                paymentSource = PaymentSource.PAY_FROM_SALE,
                paymentMethod = PaymentMethod.CASH
            ).first
        )

        val originalExp = repository.expenses.value.first()
        assertEquals(2500.0, originalExp.amount, 0.01)
        assertEquals(baseline15 + 100, repository.inventory.value.first { it.bottleSizeId == size15L.id }.atPlantEmpty)
        assertEquals(baseline500 + 50, repository.inventory.value.first { it.bottleSizeId == size500ml.id }.atPlantEmpty)

        // Edit ALL fields: change 1.5L qty 100 -> 150 @ Rs.22, remove 500ml, change date, vendor, invoice, mode & note
        val updatedItems = listOf(
            ExpenseInventoryLineItem(
                itemType = "BOTTLE",
                itemId = size15L.id,
                itemName = size15L.name,
                quantity = 150.0,
                unitRate = 22.0,
                lineTotal = 3300.0
            )
        )
        assertTrue(
            repository.updateExpense(
                originalExp.copy(
                    date = "2026-11-21",
                    payee = "Updated Vendor",
                    invoiceNumber = "INV-200",
                    paymentMethod = PaymentMethod.BANK_TRANSFER,
                    paymentSource = PaymentSource.PAY_FROM_INVESTMENT,
                    notes = "Edited note",
                    isInventoryExpense = true,
                    inventoryItems = updatedItems
                )
            )
        )

        val edited = repository.expenses.value.first { it.id == originalExp.id }
        assertEquals(3300.0, edited.amount, 0.01)
        assertEquals("2026-11-21", edited.date)
        assertEquals("Updated Vendor", edited.payee)
        assertEquals("INV-200", edited.invoiceNumber)
        assertEquals(PaymentMethod.BANK_TRANSFER, edited.paymentMethod)
        assertEquals(PaymentSource.PAY_FROM_INVESTMENT, edited.paymentSource)
        assertEquals(1, edited.effectiveInventoryItems.size)
        assertTrue(edited.lastEditedAt > 0L)
        assertTrue(edited.lastEditedBy.isNotBlank())

        // Stock reconciled: 1.5L is now +150, 500ml is fully reversed back to baseline!
        assertEquals(baseline15 + 150, repository.inventory.value.first { it.bottleSizeId == size15L.id }.atPlantEmpty)
        assertEquals(baseline500, repository.inventory.value.first { it.bottleSizeId == size500ml.id }.atPlantEmpty)

        // Delete expense -> all remaining stock (+150 of 1.5L) reversed cleanly back to baseline
        assertTrue(repository.deleteExpense(edited.id))
        assertEquals(baseline15, repository.inventory.value.first { it.bottleSizeId == size15L.id }.atPlantEmpty)
        assertEquals(baseline500, repository.inventory.value.first { it.bottleSizeId == size500ml.id }.atPlantEmpty)
    }

    @Test
    fun testDeleteExpenseCategoryMovesStockItemsToUncategorizedAndRemovesFromDropdown() {
        repository.switchUserRole(UserRole.ADMIN)
        val customCatName = "Shrink Labels Custom"

        // 1. Add custom Inventory category in Expenses
        repository.addExpenseCategory(
            name = customCatName,
            urdu = "لیبل",
            type = ExpenseType.OPEX,
            isInventoryCategory = true
        )
        val createdCat = repository.expenseCategories.value.first { it.name == customCatName }
        assertTrue(createdCat.isInventoryCategory)
        assertTrue(repository.getAllInventoryCategories().contains(customCatName))

        // 2. Assign that category to both a FactoryMaterial and a BottleSize
        val matId = repository.addFactoryMaterial(
            FactoryMaterial(
                name = "PVC Neck Label",
                itemCategory = customCatName,
                uom = "Roll",
                openingStock = 5.0,
                currentStock = 5.0,
                purchaseRate = 600.0
            )
        )
        val bottleId = repository.addNewBottleSize(
            name = "250ml Special",
            purchaseRate = 6.0,
            packQty = 1,
            uom = "Bottle",
            openingStock = 0,
            usageType = BottleUsageType.ONE_TIME,
            defaultRefillPrice = 15.0,
            salePrice = 15.0,
            capacityLitres = 0.25,
            depositAmount = 0.0,
            categoryName = customCatName
        )

        assertEquals(customCatName, repository.factoryMaterials.value.first { it.id == matId }.itemCategory)
        assertEquals(customCatName, repository.bottleSizes.value.first { it.id == bottleId }.categoryName)

        // 3. Delete the category in Expenses -> disappears from dropdown, stock items preserved with blank category (Uncategorized)
        assertTrue(repository.deleteExpenseCategory(createdCat.id))
        assertFalse(repository.getAllInventoryCategories().contains(customCatName))

        val uncategorizedMat = repository.factoryMaterials.value.first { it.id == matId }
        val uncategorizedBottle = repository.bottleSizes.value.first { it.id == bottleId }
        assertEquals("", uncategorizedMat.itemCategory)
        assertEquals("", uncategorizedBottle.categoryName)
        assertEquals(5.0, uncategorizedMat.currentStock, 0.01)

        // 4. Both items can later be assigned to a new existing category
        repository.updateFactoryMaterial(uncategorizedMat.copy(itemCategory = "Packing Material"))
        assertTrue(
            repository.updateBottleSizeDetails(
                bottleSizeId = bottleId,
                name = "250ml Special",
                capacityLitres = 0.25,
                usageType = BottleUsageType.ONE_TIME,
                defaultRefillPrice = 15.0,
                purchaseCost = 6.0,
                depositAmount = 0.0,
                uom = "Bottle",
                categoryName = "Bottle Purchase"
            ).first
        )
        assertEquals("Packing Material", repository.factoryMaterials.value.first { it.id == matId }.itemCategory)
        assertEquals("Bottle Purchase", repository.bottleSizes.value.first { it.id == bottleId }.categoryName)
    }

    @Test
    fun testDeliveryEditPaymentReconciliationAbnormalGuardsAndEditNotes() {
        repository.switchUserRole(UserRole.ADMIN)
        val custId = repository.addCustomer(
            Customer(
                id = "cust_del501_test",
                name = "DEL-501 Test Customer",
                phone = "03009998877",
                area = "Model Town"
            )
        )
        // 1. Record delivery Rs. 1000 with Rs. 1000 collected initially
        val delNum = repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_19l",
                    bottleName = "19 Litre Dispenser Bottle",
                    quantity = 10,
                    unitPrice = 100.0,
                    emptyCollected = 10,
                    lineTotal = 1000.0
                )
            ),
            deliveryCharges = 0.0,
            immediatePaymentAmount = 1000.0,
            paymentMethod = PaymentMethod.CASH,
            assignedStaffName = "Supervisor",
            notes = "",
            deliveryDate = "2026-11-21"
        )
        val del = repository.deliveries.value.first { it.deliveryNumber == delNum }
        assertEquals(1000.0, del.totalAmount, 0.01)
        assertEquals(1000.0, del.paymentCollected, 0.01)

        // 2. Edit delivery paid amount from 1000 -> 500 with edit reason
        assertTrue(
            repository.updateDelivery(
                del.copy(
                    paymentCollected = 500.0,
                    paymentMethod = "Partial (Cash)",
                    lastEditNote = "Supervisor received only 500"
                )
            )
        )
        val afterReduce = repository.deliveries.value.first { it.id == del.id }
        val invAfterReduce = repository.invoices.value.first { it.id == afterReduce.invoiceId }
        val custAfterReduce = repository.getCustomerById(custId)!!
        val linkedAfterReduce = com.example.util.PdfGenerator.findRelatedPaymentsForDelivery(afterReduce, repository.payments.value)

        assertEquals(500.0, afterReduce.paymentCollected, 0.01)
        assertEquals(500.0, invAfterReduce.paidAmount, 0.01)
        assertEquals(500.0, invAfterReduce.balanceDue, 0.01)
        assertEquals(InvoiceStatus.PARTIALLY_PAID, invAfterReduce.status)
        assertEquals(500.0, custAfterReduce.currentBalance, 0.01)
        assertEquals(1, linkedAfterReduce.size)
        assertEquals(500.0, linkedAfterReduce.sumOf { com.example.util.PdfGenerator.allocatedAmountForDelivery(afterReduce, it) }, 0.01)
        assertTrue(afterReduce.lastEditNote.contains("Supervisor received only 500"))
        assertTrue(afterReduce.lastEditNote.contains("Paid: Rs.1000 → Rs.500"))

        // 3. Pay remaining Rs. 500 via Direct Payment (now two Rs. 500 payments exist = Rs. 1000 total)
        assertTrue(repository.markDeliveryAsPaid(afterReduce.id, amountPaid = 500.0, method = PaymentMethod.CASH))
        val afterSecondPay = repository.deliveries.value.first { it.id == del.id }
        assertEquals(1000.0, afterSecondPay.paymentCollected, 0.01)
        assertEquals(2, com.example.util.PdfGenerator.findRelatedPaymentsForDelivery(afterSecondPay, repository.payments.value).size)

        // 4. Now Admin lowers paid amount back to Rs. 300 (below the subsequent Rs. 500 payment!)
        //    Reconciliation MUST trim excess payments so total linked payments == Rs. 300 (NEVER 1000 or 500!)
        assertTrue(
            repository.updateDelivery(
                afterSecondPay.copy(
                    paymentCollected = 300.0,
                    paymentMethod = "Partial (Cash)"
                )
            )
        )
        val afterTrim = repository.deliveries.value.first { it.id == del.id }
        val linkedAfterTrim = com.example.util.PdfGenerator.findRelatedPaymentsForDelivery(afterTrim, repository.payments.value)
        assertEquals(300.0, afterTrim.paymentCollected, 0.01)
        assertEquals(300.0, linkedAfterTrim.sumOf { com.example.util.PdfGenerator.allocatedAmountForDelivery(afterTrim, it) }, 0.01)
        assertEquals(700.0, repository.invoices.value.first { it.id == afterTrim.invoiceId }.balanceDue, 0.01)

        // 5. Abnormal Delivery Edit Guard: reducing bottle qty so Total Bill (Rs. 200) < Paid (Rs. 300) MUST be rejected
        assertFalse(
            repository.updateDelivery(
                afterTrim.copy(
                    items = listOf(afterTrim.items.first().copy(quantity = 2, lineTotal = 200.0)),
                    subtotal = 200.0,
                    totalAmount = 200.0,
                    paymentCollected = 300.0
                )
            )
        )

        // 6. Exact token matching guard: DEL-501 must NEVER match DEL-5010
        assertTrue(com.example.util.PdfGenerator.matchesDeliveryNumberToken("Collected on delivery DEL-501", "DEL-501"))
        assertFalse(com.example.util.PdfGenerator.matchesDeliveryNumberToken("Collected on delivery DEL-5010", "DEL-501"))

        // 7. Expense edit populates structured lastEditNote
        val exp = repository.recordDailyPlantExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel / Rent",
            description = "Suzuki Fuel",
            amount = 1500.0,
            paymentMethod = PaymentMethod.CASH,
            date = "2026-11-21"
        )
        assertTrue(
            repository.updateExpense(
                exp.copy(amount = 1200.0, lastEditNote = "Receipt corrected")
            )
        )
        val editedExp = repository.expenses.value.first { it.id == exp.id }
        assertTrue(editedExp.lastEditNote.contains("Receipt corrected"))
        assertTrue(editedExp.lastEditNote.contains("Amt: Rs.1500 → Rs.1200"))
    }

    @Test
    fun testAOneRamzanHotelRateMismatchFixedAcrossAliasesAndHistory() {
        repository.switchUserRole(UserRole.ADMIN)
        val hotelId = repository.addCustomer(
            Customer(name = "A-One Ramzan Hotel", phone = "0300-5551234", area = "Main Bazaar")
        )

        // 1. Assign Rs. 300 using fallback alias key (size_500ml_carton_24) with a later date
        repository.setCustomerPrice(
            customerId = hotelId,
            bottleSizeId = "size_500ml_carton_24",
            customPrice = 300.0,
            bottleSizeName = "500ml Carton",
            appliedDate = "2026-11-15"
        )
        assertEquals(300.0, repository.getCustomerRateForDate(hotelId, "size_500ml_carton_24", "2026-11-20"), 0.01)

        // 2. Update rate to Rs. 320 using variant alias key (size_500ml__24_CARTON) with an earlier/older appliedDate
        // Previously this left a stale Rs. 300 entry & duplicate alias doc causing Delivery to still pick Rs. 300!
        repository.setCustomerPrice(
            customerId = hotelId,
            bottleSizeId = "size_500ml__24_CARTON",
            customPrice = 320.0,
            bottleSizeName = "500ml Carton",
            appliedDate = "2026-11-10"
        )

        // Both alias keys MUST now resolve to the single canonical saved rate Rs. 320
        assertEquals(320.0, repository.getCustomerRateForDate(hotelId, "size_500ml__24_CARTON", "2026-11-26"), 0.01)
        assertEquals(320.0, repository.getCustomerRateForDate(hotelId, "size_500ml_carton_24", "2026-11-26"), 0.01)
        assertEquals(320.0, repository.findCustomerRate(hotelId, "size_500ml_carton_24")?.customPrice ?: 0.0, 0.01)

        // Confirm duplicate alias docs were merged cleanly into a single rate entry
        val hotelCartonRates = repository.customerRates.value.filter { it.customerId == hotelId }
        assertEquals(1, hotelCartonRates.size)

        // 3. Updating to Rs. 335 effective 2026-11-25 keeps backdated 2026-11-18 delivery at Rs. 320 and 2026-11-26 at Rs. 335
        repository.setCustomerPrice(
            customerId = hotelId,
            bottleSizeId = "size_500ml__24_CARTON",
            customPrice = 335.0,
            bottleSizeName = "500ml Carton",
            appliedDate = "2026-11-25"
        )
        assertEquals(320.0, repository.getCustomerRateForDate(hotelId, "size_500ml__24_CARTON", "2026-11-18"), 0.01)
        assertEquals(335.0, repository.getCustomerRateForDate(hotelId, "size_500ml__24_CARTON", "2026-11-26"), 0.01)
    }

    @Test
    fun testDeliveryDiscountLifecycleInvoicesCustomerBalanceAndDelete() {
        repository.switchUserRole(UserRole.ADMIN)
        val custId = repository.addCustomer(Customer(name = "Discount Hotel", phone = "0311-1234567"))

        // Record delivery: Subtotal 1000 + Delivery Charges 100 - Discount 150 = Total 950; Paid 450 -> Due 500
        val delNum = repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_19l",
                    bottleName = "19 Liter",
                    quantity = 10,
                    unitPrice = 100.0,
                    emptyCollected = 10,
                    lineTotal = 1000.0
                )
            ),
            assignedStaffName = "Supervisor",
            notes = "Special discount",
            deliveryCharges = 100.0,
            immediatePaymentAmount = 450.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = "2026-11-22",
            discount = 150.0
        )

        val del = repository.deliveries.value.first { it.deliveryNumber == delNum }
        val inv = repository.invoices.value.first { it.id == del.invoiceId }
        val cust = repository.getCustomerById(custId)!!

        assertEquals(1000.0, del.subtotal, 0.01)
        assertEquals(100.0, del.deliveryCharges, 0.01)
        assertEquals(150.0, del.discount, 0.01)
        assertEquals(950.0, del.totalAmount, 0.01)
        assertEquals(950.0, inv.totalAmount, 0.01)
        assertEquals(450.0, inv.paidAmount, 0.01)
        assertEquals(500.0, inv.balanceDue, 0.01)
        assertEquals(500.0, cust.currentBalance, 0.01)
        assertEquals(950.0, cust.totalPurchases, 0.01)

        // Edit delivery: reduce discount from 150 to 50 -> Total becomes 1050, Due becomes 600
        assertTrue(repository.updateDelivery(del.copy(discount = 50.0)))
        val editedDel = repository.deliveries.value.first { it.id == del.id }
        val editedInv = repository.invoices.value.first { it.id == del.invoiceId }
        val editedCust = repository.getCustomerById(custId)!!

        assertEquals(50.0, editedDel.discount, 0.01)
        assertEquals(1050.0, editedDel.totalAmount, 0.01)
        assertEquals(600.0, editedInv.balanceDue, 0.01)
        assertEquals(600.0, editedCust.currentBalance, 0.01)
        assertTrue(editedDel.lastEditNote.contains("Discount: Rs.150 → Rs.50"))

        // Delete delivery -> completely reverts balance and totalPurchases
        assertTrue(repository.deleteDelivery(del.id))
        val revertedCust = repository.getCustomerById(custId)!!
        assertEquals(0.0, revertedCust.currentBalance, 0.01)
        assertEquals(0.0, revertedCust.totalPurchases, 0.01)
    }

    @Test
    fun testDeliveryAndExpenseSeenStatusTrackingAndPreservation() {
        repository.switchUserRole(UserRole.ADMIN)
        val custId = repository.addCustomer(Customer(name = "Seen Test Customer"))
        val delNum = repository.recordDelivery(
            customerId = custId,
            items = listOf(DeliveryItem(bottleSizeId = "size_19l", bottleName = "19L", quantity = 2, unitPrice = 150.0, lineTotal = 300.0)),
            assignedStaffName = "Rider",
            notes = "",
            deliveryDate = "2026-11-23"
        )
        val del = repository.deliveries.value.first { it.deliveryNumber == delNum }
        val exp = repository.recordDailyPlantExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Petrol",
            amount = 500.0,
            date = "2026-11-23"
        )

        // Admin views both
        repository.recordTransactionViewed("delivery", del.id)
        repository.recordTransactionViewed("expense", exp.id)
        // Re-viewing immediately by same user does not duplicate entry
        repository.recordTransactionViewed("delivery", del.id)
        assertEquals(1, repository.deliveries.value.first { it.id == del.id }.viewedBy.size)

        // Create a distinct Staff account and switch into it via real credentials
        repository.createUserAccount(
            UserAccount(
                id = "staff_seen_tester",
                username = "seen_staff_1",
                password = "StaffPassword@1",
                name = "Bilal Supervisor",
                phone = "0300-2223333",
                role = UserRole.INCHARGE,
                active = true
            )
        )
        assertTrue(repository.switchUserByCredentials("seen_staff_1", "StaffPassword@1").first)
        repository.recordTransactionViewed("delivery", del.id)
        repository.recordTransactionViewed("expense", exp.id)

        val viewedDel = repository.deliveries.value.first { it.id == del.id }
        val viewedExp = repository.expenses.value.first { it.id == exp.id }
        assertEquals(2, viewedDel.viewedBy.size)
        assertEquals(2, viewedExp.viewedBy.size)
        assertTrue(viewedDel.viewedBy.any { it.userName == "Bilal Supervisor" })
        assertTrue(viewedExp.viewedBy.any { it.userName == "Bilal Supervisor" })

        // Editing delivery & expense preserves existing viewedBy list
        repository.switchUserRole(UserRole.ADMIN)
        assertTrue(repository.updateDelivery(viewedDel.copy(notes = "Updated note")))
        assertTrue(repository.updateExpense(viewedExp.copy(notes = "Updated expense note")))
        assertEquals(2, repository.deliveries.value.first { it.id == del.id }.viewedBy.size)
        assertEquals(2, repository.expenses.value.first { it.id == exp.id }.viewedBy.size)
    }

    @Test
    fun testPendingPaymentManualDateSyncsToCashCollectionAndInvoice() {
        repository.switchUserRole(UserRole.ADMIN)
        val custId = repository.addCustomer(Customer(name = "Manual Date Customer"))
        val deliveryDate = "2026-11-10"
        val manualPayDate1 = "2026-11-15"
        val manualPayDate2 = "2026-11-16"
        val unrelatedDate = "2026-11-24"

        val base15 = repository.getDailyCashSummary(manualPayDate1)
        val base16 = repository.getDailyCashSummary(manualPayDate2)
        val base24 = repository.getDailyCashSummary(unrelatedDate)

        val delNum = repository.recordDelivery(
            customerId = custId,
            items = listOf(DeliveryItem(bottleSizeId = "size_19l", bottleName = "19L", quantity = 10, unitPrice = 100.0, lineTotal = 1000.0)),
            assignedStaffName = "Staff",
            notes = "",
            immediatePaymentAmount = 0.0,
            deliveryDate = deliveryDate
        )
        val del = repository.deliveries.value.first { it.deliveryNumber == delNum }

        // 1. Pay Rs. 400 via Pay Now (markDeliveryAsPaid) with manual payment date 2026-11-15
        assertTrue(
            repository.markDeliveryAsPaid(
                deliveryId = del.id,
                amountPaid = 400.0,
                method = PaymentMethod.CASH,
                paymentDate = manualPayDate1
            )
        )

        // 2. Pay remaining Rs. 600 via Receive Payment (recordPayment) with manual payment date 2026-11-16
        val pay2 = repository.recordPayment(
            customerId = custId,
            amount = 600.0,
            method = PaymentMethod.BANK_TRANSFER,
            manualAllocations = mapOf(del.invoiceId to 600.0),
            notes = "Online clearance",
            paymentDate = manualPayDate2
        )

        assertEquals(manualPayDate2, pay2.date)
        val linkedPayments = com.example.util.PdfGenerator.findRelatedPaymentsForDelivery(
            repository.deliveries.value.first { it.id == del.id },
            repository.payments.value
        )
        assertEquals(2, linkedPayments.size)
        assertTrue(linkedPayments.any { it.date == manualPayDate1 && it.amount == 400.0 })
        assertTrue(linkedPayments.any { it.date == manualPayDate2 && it.amount == 600.0 })

        // Cash Collection summaries reflect ONLY the selected manual dates
        val sum15 = repository.getDailyCashSummary(manualPayDate1)
        val sum16 = repository.getDailyCashSummary(manualPayDate2)
        val sum24 = repository.getDailyCashSummary(unrelatedDate)
        assertEquals(base15.customerCashCollected + 400.0, sum15.customerCashCollected, 0.01)
        assertEquals(base16.digitalCollected + 600.0, sum16.digitalCollected, 0.01)
        assertEquals(base24.totalReceivedAmount, sum24.totalReceivedAmount, 0.01)

        // Invoice is fully PAID
        val inv = repository.invoices.value.first { it.id == del.invoiceId }
        assertEquals(InvoiceStatus.PAID, inv.status)
        assertEquals(0.0, inv.balanceDue, 0.01)
    }

    @Test
    fun testRedesignedCostingEngineBottle10FieldsActualOverridesBudgetAutoStaffAndYearPnl() {
        repository.switchUserRole(UserRole.ADMIN)
        val testDate = "2027-04-15" // Clean future 30-day month & year with zero seeded clutter
        val testMonth = "2027-04"

        // Clear any existing workers so auto staff salary calculation is exact
        repository.plantWorkers.value.forEach { repository.deletePlantWorker(it.id) }
        repository.bottleCostings.value.forEach { repository.deleteBottleCosting(it.id) }

        // 1. Add 2 active staff (30,000 + 30,000 = 60,000/mo -> 2,000/day in 30-day April) + 1 inactive (excluded)
        repository.addPlantWorker(PlantWorker(name = "Operator Ali", monthlySalary = 30000.0, active = true))
        repository.addPlantWorker(PlantWorker(name = "Driver Usman", monthlySalary = 30000.0, active = true))
        repository.addPlantWorker(PlantWorker(name = "Former Staff", monthlySalary = 50000.0, active = false))

        // 2. Save 10-field Bottle Costing for 500ml Carton (24 bottles)
        // Per-bottle: bottle(5) + label(1) + seal(0.5) + water(1) + cap(0.5) = 8 * 24 = 192
        // Per-pack: carton(15) + tape(3) + delivery(5) + labor(3) + misc(2) = 28 -> Auto Calc = 220
        // Confirm Packet Cost manually adjusted to Rs. 225!
        val cartonRecord = BottleCostingRecord(
            bottleSizeId = "size_500ml",
            bottleSizeName = "500ml Carton",
            packingType = CostingPackingType.CARTON,
            packQty = 24,
            bottlePrice = 5.0,
            labelPrice = 1.0,
            sealPrice = 0.5,
            waterFillingCost = 1.0,
            capCost = 0.5,
            cartonCost = 15.0,
            tapeCost = 3.0,
            deliveryCost = 5.0,
            labourCost = 3.0,
            miscCost = 2.0,
            confirmedPacketCost = 225.0,
            usesDetailedCosting = true
        )
        assertEquals(220.0, cartonRecord.computeDetailedPackCost(), 0.01)
        assertEquals(225.0, cartonRecord.effectiveUnitCostForPnl(), 0.01)
        assertTrue(repository.saveBottleCosting(cartonRecord).first)

        // Save separate 500ml Packet costing (12 bottles, confirmed Rs. 115) — must NOT overwrite Carton!
        val packetRecord = BottleCostingRecord(
            bottleSizeId = "size_500ml",
            bottleSizeName = "500ml Packet",
            packingType = CostingPackingType.PACKET,
            packQty = 12,
            confirmedPacketCost = 115.0,
            usesDetailedCosting = true
        )
        assertTrue(repository.saveBottleCosting(packetRecord).first)
        assertEquals(2, repository.bottleCostings.value.count { it.bottleSizeId == "size_500ml" })

        // 3. Save Monthly Operational Costs for 2027-04:
        //    Vehicle Maint: Budget 5000, Actual 4500 -> Actual (4500) MUST override Budget!
        //    RO Maint:      Budget 4500, Actual 0    -> Uses Budget (4500)
        //    RO Rent:       Budget 15000, Actual 0   -> Uses Budget (15000)
        //    Vehicle Rent:  Budget 6000, Actual 0    -> Uses Budget (6000)
        //    Electricity:   Budget 0, Actual 3000    -> Uses Actual (3000)
        //    Other Fixed:   Budget 0, Actual 0       -> 0
        //    Total Effective Monthly Operational Cost = 33,000 => 1,100/day in 30-day April!
        val opSave = repository.saveMonthlyOperationalCost(
            MonthlyOperationalCostRecord(
                month = testMonth,
                vehicleMaintenance = OperationalCostLine(budgetAmount = 5000.0, actualAmount = 4500.0),
                roMaintenance = OperationalCostLine(budgetAmount = 4500.0, actualAmount = 0.0),
                roPlantRent = OperationalCostLine(budgetAmount = 15000.0, actualAmount = 0.0),
                vehicleMonthlyRent = OperationalCostLine(budgetAmount = 6000.0, actualAmount = 0.0),
                electricityBill = OperationalCostLine(budgetAmount = 0.0, actualAmount = 3000.0),
                otherFixedCosts = OperationalCostLine(budgetAmount = 0.0, actualAmount = 0.0)
            )
        )
        assertTrue(opSave.first)

        // 4. Record delivery of 20 x 500ml Cartons @ Rs. 320 = Rs. 6,400 revenue
        //    Bottle Material Cost = 20 * 225 = Rs. 4,500
        //    Profit Before Operational Expenses = 6,400 - 4,500 = Rs. 1,900
        val custId = repository.addCustomer(Customer(name = "Costing Audit Mart"))
        repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_500ml",
                    variantId = "size_500ml__24_CARTON",
                    packSize = 24,
                    bottleName = "500ml (24-Carton)",
                    quantity = 20,
                    unitPrice = 320.0,
                    lineTotal = 6400.0
                )
            ),
            assignedStaffName = "Driver Usman",
            notes = "",
            immediatePaymentAmount = 5000.0,
            deliveryDate = testDate
        )

        // DAY-WISE P&L:
        val daily = repository.getCostingProfitLossReport(CostingReportPeriod.DAILY, testDate)
        assertEquals(6400.0, daily.totalSalesRevenue, 0.01)
        assertEquals(4500.0, daily.totalBottleAndPackingCost, 0.01)
        assertEquals(1900.0, daily.profitBeforeOperationalCosts, 0.01)
        assertEquals(2, daily.activeStaffCount)
        assertEquals(60000.0, daily.monthlyStaffSalariesTotal, 0.01)
        assertEquals(2000.0, daily.dailyStaffSalaryRate, 0.01)
        assertEquals(2000.0, daily.allocatedStaffSalaryCost, 0.01)
        assertEquals(33000.0, daily.monthlyOperationalCostsTotal, 0.01)
        assertEquals(1100.0, daily.dailyOperationalCostRate, 0.01)
        assertEquals(1100.0, daily.allocatedOperationalCost, 0.01)
        // Final Net Profit = 1900 - (2000 + 1100) = -1200
        assertEquals(-1200.0, daily.netProfitOrLoss, 0.01)
        val vehBreakdown = daily.operationalCostBreakdown.first { it.label == "Vehicle Maintenance" }
        assertTrue(vehBreakdown.isUsingActual)
        assertEquals(4500.0, vehBreakdown.effectiveMonthlyAmount, 0.01)

        // WEEKLY P&L (7 days): Staff = 14,000, Op = 7,700 -> Net = 1900 - 21700 = -19800
        val weekly = repository.getCostingProfitLossReport(CostingReportPeriod.WEEKLY, testDate)
        assertEquals(7, weekly.daysInPeriod)
        assertEquals(14000.0, weekly.allocatedStaffSalaryCost, 0.01)
        assertEquals(7700.0, weekly.allocatedOperationalCost, 0.01)
        assertEquals(-19800.0, weekly.netProfitOrLoss, 0.01)

        // MONTHLY P&L (30 days): Staff = 60,000, Op = 33,000 -> Net = 1900 - 93000 = -91100
        val monthly = repository.getCostingProfitLossReport(CostingReportPeriod.MONTHLY, testDate)
        assertEquals(30, monthly.daysInPeriod)
        assertEquals(60000.0, monthly.allocatedStaffSalaryCost, 0.01)
        assertEquals(33000.0, monthly.allocatedOperationalCost, 0.01)
        assertEquals(-91100.0, monthly.netProfitOrLoss, 0.01)

        // YEARLY P&L (2027): 12 months staff = 720,000; 12 months op (April=33,000 + other 11 months carry forward budget 30,500)
        val yearly = repository.getCostingProfitLossReport(CostingReportPeriod.YEARLY, testDate)
        assertEquals(CostingReportPeriod.YEARLY, yearly.period)
        assertEquals(720000.0, yearly.allocatedStaffSalaryCost, 0.01)
        assertEquals(33000.0 + (11 * 30500.0), yearly.allocatedOperationalCost, 0.01)
        assertEquals(1900.0 - 720000.0 - (33000.0 + 11 * 30500.0), yearly.netProfitOrLoss, 0.01)
    }

    @Test
    fun testDashboardDeliveredBottleBreakdownIdentifiesCartonPacketAndBottleUnits() {
        val sizes = listOf(
            BottleSize(id = "size_19l", name = "19 Litre Bottle", capacityLitres = 19.0, packQuantity = 1, deliveryUnit = DeliveryUnit.PER_BOTTLE),
            BottleSize(id = "size_6l", name = "6 Litre Bottle", capacityLitres = 6.0, packQuantity = 1, deliveryUnit = DeliveryUnit.PER_BOTTLE),
            BottleSize(id = "size_1_5l", name = "1.5 Litre", capacityLitres = 1.5, packQuantity = 6, deliveryUnit = DeliveryUnit.PER_PACKET),
            BottleSize(id = "size_500ml", name = "500ml", capacityLitres = 0.5, packQuantity = 12, deliveryUnit = DeliveryUnit.PER_PACKET)
        )

        val d1 = Delivery(
            id = "del_pkg_1",
            date = "2026-11-26",
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_500ml",
                    variantId = "size_500ml__24_CARTON",
                    packSize = 24,
                    bottleName = "500ml Carton",
                    quantity = 10
                ),
                DeliveryItem(
                    bottleSizeId = "size_500ml",
                    variantId = "size_500ml__12_PACKET",
                    packSize = 12,
                    bottleName = "500ml Packet",
                    quantity = 7
                ),
                DeliveryItem(
                    bottleSizeId = "size_6l",
                    variantId = "",
                    packSize = 1,
                    bottleName = "6L",
                    quantity = 4
                ),
                DeliveryItem(
                    bottleSizeId = "size_1_5l",
                    variantId = "size_1_5l__12_CARTON",
                    packSize = 12,
                    bottleName = "1.5L Carton",
                    quantity = 3
                ),
                DeliveryItem(
                    bottleSizeId = "size_1_5l",
                    variantId = "size_1_5l__6_PACKET",
                    packSize = 6,
                    bottleName = "1.5L Packet",
                    quantity = 5
                )
            ),
            totalFullDelivered = 29
        )
        val d2 = Delivery(
            id = "del_pkg_2",
            date = "2026-11-26",
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_500ml",
                    variantId = "size_500ml__24_CARTON",
                    packSize = 24,
                    bottleName = "500ml (24-Carton)",
                    quantity = 2
                ),
                DeliveryItem(
                    bottleSizeId = "size_6l",
                    variantId = "",
                    packSize = 1,
                    bottleName = "6 Litre Bottle",
                    quantity = 1
                )
            ),
            totalFullDelivered = 3
        )

        val rows = aggregateDeliveredBottlesBySize(listOf(d1, d2), sizes)
        val byKey = rows.associateBy { it.key }

        val ctn500 = byKey["500ml__CARTON"]
        assertNotNull(ctn500)
        assertEquals(DeliveryPackagingUnit.CARTON, ctn500!!.unit)
        assertEquals("500ml Carton", ctn500.displayLabel)
        assertEquals(12, ctn500.quantity)
        assertEquals("Cartons (کارٹن)", ctn500.unit.labelFor(ctn500.quantity))

        val pkt500 = byKey["500ml__PACKET"]
        assertNotNull(pkt500)
        assertEquals(DeliveryPackagingUnit.PACKET, pkt500!!.unit)
        assertEquals("500ml Packet", pkt500.displayLabel)
        assertEquals(7, pkt500.quantity)
        assertEquals("Packets (پیکٹ)", pkt500.unit.labelFor(pkt500.quantity))

        val btl6l = byKey["6l__BOTTLE"]
        assertNotNull(btl6l)
        assertEquals(DeliveryPackagingUnit.BOTTLE, btl6l!!.unit)
        assertEquals("6L Bottle", btl6l.displayLabel)
        assertEquals(5, btl6l.quantity)
        assertEquals("Bottles (بوتلیں)", btl6l.unit.labelFor(btl6l.quantity))

        val ctn15 = byKey["1.5l__CARTON"]
        assertNotNull(ctn15)
        assertEquals(DeliveryPackagingUnit.CARTON, ctn15!!.unit)
        assertEquals(3, ctn15.quantity)

        val pkt15 = byKey["1.5l__PACKET"]
        assertNotNull(pkt15)
        assertEquals(DeliveryPackagingUnit.PACKET, pkt15!!.unit)
        assertEquals(5, pkt15.quantity)
    }

    @Test
    fun testCustomerDistanceKmDecimalPersistence() {
        repository.switchUserRole(UserRole.ADMIN)
        val custId = repository.addCustomer(
            Customer(
                name = "Distance Test Hotel",
                phone = "03009998877",
                area = "F-8",
                address = "Main Street 5",
                distanceKm = 5.5
            )
        )
        assertTrue(custId.isNotBlank())
        val added = repository.customers.value.first { it.id == custId }
        assertEquals(5.5, added.distanceKm, 0.0001)

        // Update distance to another decimal value and verify persistence
        repository.updateCustomer(added.copy(distanceKm = 12.75))
        val updated = repository.customers.value.first { it.id == custId }
        assertEquals(12.75, updated.distanceKm, 0.0001)

        // Default distanceKm is 0.0 for backward compatibility
        val defaultCust = Customer(name = "Default Dist")
        assertEquals(0.0, defaultCust.distanceKm, 0.0001)
    }

    @Test
    fun testUdharPaymentWithDiscountSettlementAndReversal() {
        repository.switchUserRole(UserRole.ADMIN)
        val testDate = "2026-11-28"
        val custId = repository.addCustomer(
            Customer(
                name = "Discount Udhar Customer",
                phone = "03001119988",
                area = "G-11",
                currentBalance = 0.0
            )
        )

        val delNum = repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_19l",
                    bottleName = "19 Litre",
                    quantity = 10,
                    emptyCollected = 10,
                    unitPrice = 100.0,
                    lineTotal = 1000.0
                )
            ),
            assignedStaffName = "Tariq",
            notes = "Credit order for discount test",
            deliveryCharges = 0.0,
            immediatePaymentAmount = 0.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = testDate
        )
        val del = repository.deliveries.value.first { it.deliveryNumber == delNum }
        val inv = repository.invoices.value.first { it.id == del.invoiceId }
        assertEquals(1000.0, repository.getCustomerById(custId)!!.currentBalance, 0.01)

        val summaryBefore = repository.getDailyCashSummary(testDate)

        // Receive Rs. 900 cash + Rs. 100 discount = Rs. 1000 total settled
        val payment = repository.recordPayment(
            customerId = custId,
            amount = 900.0,
            method = PaymentMethod.CASH,
            manualAllocations = mapOf(inv.id to 1000.0),
            notes = "Settled with Rs. 100 discount",
            paymentDate = testDate,
            discount = 100.0
        )

        assertEquals(900.0, payment.amount, 0.01)
        assertEquals(100.0, payment.discount, 0.01)
        assertEquals(1000.0, payment.totalSettled, 0.01)

        // Customer balance & invoice & delivery must be completely cleared (Rs. 0 due)
        assertEquals(0.0, repository.getCustomerById(custId)!!.currentBalance, 0.01)
        val updatedInv = repository.invoices.value.first { it.id == inv.id }
        assertEquals(0.0, updatedInv.balanceDue, 0.01)
        assertEquals(InvoiceStatus.PAID, updatedInv.status)
        val updatedDel = repository.deliveries.value.first { it.id == del.id }
        assertEquals(1000.0, updatedDel.paymentCollected, 0.01)

        // Cash drawer must only count actual Rs. 900 cash received (not the Rs. 100 discount)
        val summaryAfter = repository.getDailyCashSummary(testDate)
        assertEquals(summaryBefore.customerCashCollected + 900.0, summaryAfter.customerCashCollected, 0.01)

        // Deleting the payment must reverse the full Rs. 1000 (amount + discount)
        assertTrue(repository.deletePayment(payment.id))
        assertEquals(1000.0, repository.getCustomerById(custId)!!.currentBalance, 0.01)
        val revertedInv = repository.invoices.value.first { it.id == inv.id }
        assertEquals(1000.0, revertedInv.balanceDue, 0.01)
    }

    @Test
    fun testPayNowDeliveryWithDiscountSettlement() {
        repository.switchUserRole(UserRole.ADMIN)
        val testDate = "2026-11-28"
        val custId = repository.addCustomer(
            Customer(
                name = "PayNow Discount Customer",
                phone = "03002223344",
                area = "F-10",
                currentBalance = 0.0
            )
        )

        val delNum = repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_19l",
                    bottleName = "19 Litre",
                    quantity = 5,
                    emptyCollected = 5,
                    unitPrice = 200.0,
                    lineTotal = 1000.0
                )
            ),
            assignedStaffName = "Bilal",
            notes = "Pay Now test",
            deliveryCharges = 0.0,
            immediatePaymentAmount = 0.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = testDate
        )
        val del = repository.deliveries.value.first { it.deliveryNumber == delNum }
        assertEquals(1000.0, repository.getCustomerById(custId)!!.currentBalance, 0.01)

        // Pay Now with Rs. 850 cash + Rs. 150 discount
        val ok = repository.markDeliveryAsPaid(
            deliveryId = del.id,
            amountPaid = 850.0,
            method = PaymentMethod.CASH,
            paymentDate = testDate,
            discount = 150.0
        )
        assertTrue(ok)

        val updatedDel = repository.deliveries.value.first { it.id == del.id }
        assertEquals(1000.0, updatedDel.paymentCollected, 0.01)
        assertEquals(0.0, repository.getCustomerById(custId)!!.currentBalance, 0.01)

        val relatedPay = repository.payments.value.first { it.customerId == custId }
        assertEquals(850.0, relatedPay.amount, 0.01)
        assertEquals(150.0, relatedPay.discount, 0.01)
        assertEquals(1000.0, relatedPay.totalSettled, 0.01)
    }

    @Test
    fun testEditedBadgeLifecycleAcrossUsersAndSubsequentEdits() {
        repository.switchUserRole(UserRole.ADMIN)
        assertTrue(repository.changeUserPassword("user_admin_01", "AdminBadge@99"))
        val adminAcc = repository.userAccounts.value.first { it.id == "user_admin_01" }
        repository.createUserAccount(
            UserAccount(
                id = "staff_edit_badge_1",
                username = "staff_edit_viewer",
                password = "passEdit123",
                name = "Staff Edit Viewer",
                phone = "0300-4445566",
                role = UserRole.INCHARGE,
                active = true
            )
        )

        val custId = repository.addCustomer(
            Customer(
                name = "Edited Tag Customer",
                phone = "03005551122",
                area = "I-8"
            )
        )
        val original = repository.getCustomerById(custId)!!

        // Admin edits customer
        repository.updateCustomer(original.copy(area = "I-9", distanceKm = 4.5))
        val edited1 = repository.getCustomerById(custId)!!
        assertTrue(edited1.lastEditedAt > 0L)

        // Editor (Admin) does NOT see EDITED badge on their own edit
        assertFalse(
            repository.isRecordEditedUnseenForCurrentUser(
                type = "customer",
                recordId = edited1.id,
                lastEditedAt = edited1.lastEditedAt,
                lastEditedByUid = edited1.lastEditedByUid,
                lastEditedByName = edited1.lastEditedBy
            )
        )

        // Switch to another user (staff_edit_viewer) -> MUST see EDITED badge
        assertTrue(repository.switchUserByCredentials("staff_edit_viewer", "passEdit123").first)
        assertTrue(
            repository.isRecordEditedUnseenForCurrentUser(
                type = "customer",
                recordId = edited1.id,
                lastEditedAt = edited1.lastEditedAt,
                lastEditedByUid = edited1.lastEditedByUid,
                lastEditedByName = edited1.lastEditedBy
            )
        )

        // Once staff views the customer, EDITED badge clears
        repository.markRecordSeen("customer", edited1.id, edited1.lastEditedAt)
        assertFalse(
            repository.isRecordEditedUnseenForCurrentUser(
                type = "customer",
                recordId = edited1.id,
                lastEditedAt = edited1.lastEditedAt,
                lastEditedByUid = edited1.lastEditedByUid,
                lastEditedByName = edited1.lastEditedBy
            )
        )

        // Admin edits again with a newer timestamp -> EDITED badge reappears for staff
        assertTrue(repository.switchUserByCredentials(adminAcc.username, "AdminBadge@99").first)
        Thread.sleep(5)
        repository.updateCustomer(edited1.copy(area = "I-10"))
        val edited2 = repository.getCustomerById(custId)!!
        assertTrue(edited2.lastEditedAt > edited1.lastEditedAt)

        assertTrue(repository.switchUserByCredentials("staff_edit_viewer", "passEdit123").first)
        assertTrue(
            repository.isRecordEditedUnseenForCurrentUser(
                type = "customer",
                recordId = edited2.id,
                lastEditedAt = edited2.lastEditedAt,
                lastEditedByUid = edited2.lastEditedByUid,
                lastEditedByName = edited2.lastEditedBy
            )
        )
    }

    @Test
    fun testEditHistoryAuditRecordedAcrossAllFourEntities() {
        repository.switchUserRole(UserRole.ADMIN)
        val testDate = "2026-11-28"

        // 1. Customer edit history
        val custId = repository.addCustomer(
            Customer(name = "Audit History Client", phone = "03007778899", area = "E-11", distanceKm = 2.0)
        )
        val c0 = repository.getCustomerById(custId)!!
        repository.updateCustomer(c0.copy(area = "F-11", distanceKm = 6.5))
        val c1 = repository.getCustomerById(custId)!!
        assertEquals(1, c1.editHistory.size)
        assertTrue(c1.editHistory.first().changes.any { it.contains("Area") && it.contains("F-11") })
        assertTrue(c1.editHistory.first().changes.any { it.contains("Distance") && it.contains("6.5") })

        // 2. Delivery edit history
        val delNum = repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_19l",
                    bottleName = "19 Litre",
                    quantity = 2,
                    emptyCollected = 2,
                    unitPrice = 150.0,
                    lineTotal = 300.0
                )
            ),
            assignedStaffName = "Usman",
            notes = "Initial note",
            deliveryCharges = 50.0,
            immediatePaymentAmount = 0.0,
            paymentMethod = PaymentMethod.CASH,
            deliveryDate = testDate
        )
        val d0 = repository.deliveries.value.first { it.deliveryNumber == delNum }
        assertTrue(
            repository.updateDelivery(
                d0.copy(
                    deliveryCharges = 100.0,
                    totalAmount = 400.0,
                    notes = "Updated note"
                )
            )
        )
        val d1 = repository.deliveries.value.first { it.id == d0.id }
        assertEquals(1, d1.editHistory.size)
        assertTrue(d1.editHistory.first().editedBy.isNotBlank())
        assertTrue(d1.editHistory.first().changes.any { it.contains("Charges") || it.contains("Total") })

        // 3. Expense edit history
        val expVoucher = repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel / Rent",
            description = "Generator Fuel",
            amount = 2000.0,
            method = PaymentMethod.CASH,
            payee = "PSO",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = testDate,
            paymentSource = PaymentSource.PAY_FROM_SALE
        )
        val e0 = repository.expenses.value.first { it.voucherNumber == expVoucher }
        assertTrue(repository.updateExpense(e0.copy(amount = 2500.0, payee = "Total Parco")))
        val e1 = repository.expenses.value.first { it.id == e0.id }
        assertEquals(1, e1.editHistory.size)
        assertTrue(e1.editHistory.first().changes.any { (it.contains("Amt") || it.contains("Amount")) && it.contains("2500") })
        assertTrue(e1.editHistory.first().changes.any { it.contains("Vendor") && it.contains("Total Parco") })

        // 4. Payment edit history
        val p0 = repository.recordPayment(
            customerId = custId,
            amount = 200.0,
            method = PaymentMethod.CASH,
            manualAllocations = null,
            notes = "Part 1",
            paymentDate = testDate,
            discount = 0.0
        )
        assertTrue(repository.updatePayment(p0.copy(amount = 250.0, discount = 50.0, notes = "Revised part 1")))
        val p1 = repository.payments.value.first { it.id == p0.id }
        assertEquals(1, p1.editHistory.size)
        assertTrue(p1.editHistory.first().changes.any { it.contains("Amount") && it.contains("250") })
        assertTrue(p1.editHistory.first().changes.any { it.contains("Discount") && it.contains("50") })
    }

    @Test
    fun testDailyCashClosingLiveCashInHandDeductsBothOpexAndCapex() {
        repository.switchUserRole(UserRole.ADMIN)
        val testDate = "2026-11-29"
        val baseline = repository.getDailyCashSummary(testDate)

        // 1. Add customer and record live Cash payment of Rs. 5000 -> liveCashInHand increases by Rs. 5000
        val custId = repository.addCustomer(
            Customer(name = "Live Meter Client", phone = "03003334455", area = "DHA", currentBalance = 5000.0)
        )
        repository.recordPayment(
            customerId = custId,
            amount = 5000.0,
            method = PaymentMethod.CASH,
            manualAllocations = null,
            notes = "Live cash in",
            paymentDate = testDate
        )
        val afterPay = repository.getDailyCashSummary(testDate)
        assertEquals(baseline.liveCashInHand + 5000.0, afterPay.liveCashInHand, 0.01)

        // 2. Add OPEX Cash expense of Rs. 1200 -> liveCashInHand drops by Rs. 1200
        repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel / Rent",
            description = "Delivery Van Petrol",
            amount = 1200.0,
            method = PaymentMethod.CASH,
            payee = "Shell",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = testDate,
            paymentSource = PaymentSource.PAY_FROM_SALE
        )
        val afterOpex = repository.getDailyCashSummary(testDate)
        assertEquals(baseline.liveOpexCashExpenses + 1200.0, afterOpex.liveOpexCashExpenses, 0.01)
        assertEquals(afterPay.liveCashInHand - 1200.0, afterOpex.liveCashInHand, 0.01)

        // 3. Add CAPEX Cash expense of Rs. 800 -> liveCashInHand ALSO drops by Rs. 800,
        //    while expectedClosingCash continues to exclude CAPEX
        repository.addExpense(
            categoryId = "cat_asset_machinery",
            categoryName = "Asset / Machinery",
            description = "RO Pressure Gauge",
            amount = 800.0,
            method = PaymentMethod.CASH,
            payee = "Machinery Mart",
            notes = "",
            type = ExpenseType.CAPEX,
            expenseDate = testDate,
            paymentSource = PaymentSource.PAY_FROM_SALE
        )
        val afterCapex = repository.getDailyCashSummary(testDate)
        assertEquals(baseline.liveCapexCashExpenses + 800.0, afterCapex.liveCapexCashExpenses, 0.01)
        assertEquals(baseline.liveAllCashExpenses + 2000.0, afterCapex.liveAllCashExpenses, 0.01)
        assertEquals(afterOpex.liveCashInHand - 800.0, afterCapex.liveCashInHand, 0.01)
        // expectedClosingCash stays equal to afterOpex.expectedClosingCash (CAPEX excluded from closing formula)
        assertEquals(afterOpex.expectedClosingCash, afterCapex.expectedClosingCash, 0.01)
    }
}


