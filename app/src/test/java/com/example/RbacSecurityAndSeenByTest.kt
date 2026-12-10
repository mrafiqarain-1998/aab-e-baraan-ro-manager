package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.WaterPlantRepository
import com.example.model.*
import com.example.util.CashClosingReminderScheduler
import com.example.viewmodel.WaterPlantViewModel
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RbacSecurityAndSeenByTest {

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
    fun testStrictRbacForNewModulesOrdersCostingStaffAndAi() {
        // Admin creates a customer so we can test order permissions
        val custId = repository.addCustomer(
            Customer(name = "Order Test Customer", phone = "03001112222", area = "Block A")
        )
        assertTrue(custId.isNotBlank())

        // Create a restricted user with ONLY:
        // - DELIVERIES: VIEW, ADD
        // - CUSTOMER_ORDERS: VIEW, ADD (no EDIT, no DELETE)
        // - EXPENSES: VIEW, ADD (must NOT grant PLANT_STAFF access!)
        // - COSTING_PNL: VIEW (no ADD, EDIT, DELETE)
        // - PLANT_STAFF: [] (no access)
        // - AI_ASSISTANT: [] (no access, even though DASHBOARD & REPORTS are VIEW)
        val restrictedPerms = mapOf(
            AppModule.DASHBOARD.name to listOf(PermissionAction.VIEW.name),
            AppModule.REPORTS.name to listOf(PermissionAction.VIEW.name),
            AppModule.DELIVERIES.name to listOf(PermissionAction.VIEW.name, PermissionAction.ADD.name),
            AppModule.CUSTOMER_ORDERS.name to listOf(PermissionAction.VIEW.name, PermissionAction.ADD.name),
            AppModule.EXPENSES.name to listOf(PermissionAction.VIEW.name, PermissionAction.ADD.name),
            AppModule.COSTING_PNL.name to listOf(PermissionAction.VIEW.name),
            AppModule.PLANT_STAFF.name to emptyList(),
            AppModule.AI_ASSISTANT.name to emptyList()
        )
        val created = repository.createUserAccount(
            UserAccount(
                id = "user_restricted_01",
                name = "Restricted Clerk",
                username = "rclerk",
                password = "password123",
                role = UserRole.INCHARGE,
                permissions = restrictedPerms,
                hasExplicitPermissions = true,
                active = true
            )
        )
        assertTrue(created.isNotBlank())

        // Log in as restricted user
        val loginRes = repository.switchUserByCredentials("rclerk", "password123")
        assertTrue("Login should succeed: ${loginRes.second}", loginRes.first)

        // 1. CUSTOMER_ORDERS: can ADD, CANNOT edit/reschedule/cancel
        val orderItem = CustomerOrderItem(
            bottleSizeId = "size_19l",
            bottleName = "19L",
            orderedQty = 5
        )
        val addOrderRes = repository.addCustomerOrder(
            customerId = custId,
            deliveryDate = "2026-12-12",
            items = listOf(orderItem),
            deliveryInstruction = "Ring bell"
        )
        assertTrue("User with CUSTOMER_ORDERS.ADD should create order", addOrderRes.first)
        val createdOrderId = repository.customerOrders.value.first().id

        assertFalse(
            "User without CUSTOMER_ORDERS.EDIT must NOT edit order",
            repository.updateCustomerOrder(createdOrderId, custId, "2026-12-13", listOf(orderItem), "Edited").first
        )
        assertFalse(
            "User without CUSTOMER_ORDERS.EDIT must NOT reschedule order",
            repository.rescheduleCustomerOrder(createdOrderId, "2026-12-14").first
        )
        assertFalse(
            "User without CUSTOMER_ORDERS.DELETE must NOT cancel order",
            repository.cancelCustomerOrder(createdOrderId).first
        )

        // 2. PLANT_STAFF: EXPENSES.ADD must NOT leak into adding/editing/deleting plant workers
        assertFalse(
            "User with EXPENSES.ADD but no PLANT_STAFF.ADD must NOT add plant staff",
            repository.addPlantWorker(PlantWorker(name = "Unauthorized Worker", monthlySalary = 20000.0)).first
        )

        // 3. COSTING_PNL: VIEW-only user CANNOT save or delete bottle costing or budgets
        val costingRec = BottleCostingRecord(
            bottleSizeId = "size_19l",
            bottleSizeName = "19L",
            packingType = CostingPackingType.SINGLE,
            packQty = 1,
            waterFillingCost = 10.0,
            confirmedPacketCost = 15.0,
            usesDetailedCosting = true
        )
        assertFalse(
            "User with COSTING_PNL.VIEW only must NOT save bottle costing",
            repository.saveBottleCosting(costingRec).first
        )
        assertFalse(
            "User with COSTING_PNL.VIEW only must NOT save monthly budgets",
            repository.saveMonthlyCategoryBudgets("2026-12", mapOf("cat_maint" to 10000.0)).first
        )

        // 4. AI_ASSISTANT: denied even though DASHBOARD & REPORTS VIEW are enabled
        assertFalse(
            "User without AI_ASSISTANT.VIEW must NOT access AI Advisor",
            viewModel.canUseAiAdvisor()
        )
    }

    @Test
    fun testSeenByLocksFirstViewTimestampAndResetsAfterEdit() {
        // Create a second user (Supervisor) with full Expense VIEW & other-user VIEW rights
        val created = repository.createUserAccount(
            UserAccount(
                id = "user_viewer_02",
                name = "Viewer Staff",
                username = "viewer2",
                password = "password123",
                role = UserRole.INCHARGE,
                permissions = PermissionDefaults.defaultPermissionsForRole(UserRole.INCHARGE),
                otherUserDataActions = PermissionDefaults.ALL_OTHER_USER_DATA_ACTION_NAMES,
                restrictToOwnDataOnly = false,
                hasExplicitPermissions = true,
                active = true
            )
        )
        assertTrue(created.isNotBlank())

        // Admin records an expense
        val exp = repository.recordDailyPlantExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Diesel generator",
            amount = 4500.0,
            allowDuplicate = true
        )
        assertNotNull(exp)
        val expId = exp!!.id

        // Viewer Staff logs in and views the expense for the 1st time
        assertTrue(repository.switchUserByCredentials("viewer2", "password123").first)
        repository.recordTransactionViewed("expense", expId)
        val viewersAfterFirstOpen = repository.getMergedViewersForTransaction(
            "expense",
            expId,
            repository.expenses.value.first { it.id == expId }.viewedBy
        )
        val firstViewEntry = viewersAfterFirstOpen.find { it.userName == "Viewer Staff" }
        assertNotNull("Viewer Staff should appear in Seen By after 1st open", firstViewEntry)
        val firstViewTs = firstViewEntry!!.viewedAt

        // Wait a little and view the SAME expense again — timestamp MUST NOT change!
        Thread.sleep(25)
        repository.recordTransactionViewed("expense", expId)
        val viewersAfterSecondOpen = repository.getMergedViewersForTransaction(
            "expense",
            expId,
            repository.expenses.value.first { it.id == expId }.viewedBy
        )
        val secondViewEntry = viewersAfterSecondOpen.find { it.userName == "Viewer Staff" }
        assertNotNull(secondViewEntry)
        assertEquals(
            "Viewing the same unedited expense again MUST keep the 1st-view timestamp locked",
            firstViewTs,
            secondViewEntry!!.viewedAt
        )

        // Now Admin switches back and EDITS the expense after a short delay
        Thread.sleep(25)
        repository.switchUserRole(UserRole.ADMIN)
        val currentExp = repository.expenses.value.first { it.id == expId }
        val editedOk = repository.updateExpense(currentExp.copy(amount = 4800.0, notes = "Corrected bill"))
        assertTrue("Admin edit should succeed", editedOk)

        val editedExp = repository.expenses.value.first { it.id == expId }
        assertTrue("lastEditedAt must be after Viewer Staff's old view", editedExp.lastEditedAt > firstViewTs)

        // Immediately after edit: ONLY the editor has seen it; Viewer Staff MUST be unseen again!
        val viewersRightAfterEdit = repository.getMergedViewersForTransaction(
            "expense",
            expId,
            editedExp.viewedBy
        )
        assertNull(
            "Pre-edit viewer must become UNSEEN after someone edits the expense",
            viewersRightAfterEdit.find { it.userName == "Viewer Staff" }
        )

        // Viewer Staff opens the edited expense -> gets a NEW post-edit 1st-view timestamp >= lastEditedAt
        Thread.sleep(20)
        assertTrue(repository.switchUserByCredentials("viewer2", "password123").first)
        repository.recordTransactionViewed("expense", expId)
        val viewersPostEditOpen1 = repository.getMergedViewersForTransaction(
            "expense",
            expId,
            repository.expenses.value.first { it.id == expId }.viewedBy
        )
        val postEditEntry1 = viewersPostEditOpen1.find { it.userName == "Viewer Staff" }
        assertNotNull("Viewer Staff should appear as seen after opening the edited expense", postEditEntry1)
        assertTrue(
            "Post-edit view timestamp must be >= lastEditedAt",
            postEditEntry1!!.viewedAt >= editedExp.lastEditedAt
        )

        // Opening again after edit keeps the new post-edit 1st-view timestamp locked!
        Thread.sleep(20)
        repository.recordTransactionViewed("expense", expId)
        val viewersPostEditOpen2 = repository.getMergedViewersForTransaction(
            "expense",
            expId,
            repository.expenses.value.first { it.id == expId }.viewedBy
        )
        assertEquals(
            "Subsequent opens after edit MUST keep the post-edit 1st-view timestamp locked",
            postEditEntry1.viewedAt,
            viewersPostEditOpen2.find { it.userName == "Viewer Staff" }!!.viewedAt
        )
    }

    @Test
    fun testCashClosingReminderSchedulingAndTimingGuards() {
        // Configured closing time = 9:00 PM (21:00)
        // Before 9:00 PM (8:00 PM or 8:59 PM) -> MUST NOT fire!
        assertFalse(
            CashClosingReminderScheduler.shouldFireCashClosingReminderNow(
                nowHour = 20,
                nowMinute = 59,
                reminderHour = 21,
                reminderMinute = 0,
                isTodayClosed = false,
                alreadyNotifiedToday = false
            )
        )
        // Exactly at 9:00 PM and not closed -> MUST fire!
        assertTrue(
            CashClosingReminderScheduler.shouldFireCashClosingReminderNow(
                nowHour = 21,
                nowMinute = 0,
                reminderHour = 21,
                reminderMinute = 0,
                isTodayClosed = false,
                alreadyNotifiedToday = false
            )
        )
        // If today's cash closing is already submitted -> MUST NOT fire!
        assertFalse(
            CashClosingReminderScheduler.shouldFireCashClosingReminderNow(
                nowHour = 21,
                nowMinute = 15,
                reminderHour = 21,
                reminderMinute = 0,
                isTodayClosed = true,
                alreadyNotifiedToday = false
            )
        )
        // If already notified today -> MUST NOT fire duplicate!
        assertFalse(
            CashClosingReminderScheduler.shouldFireCashClosingReminderNow(
                nowHour = 21,
                nowMinute = 30,
                reminderHour = 21,
                reminderMinute = 0,
                isTodayClosed = false,
                alreadyNotifiedToday = true
            )
        )

        // Delay calculation: at 8:00 PM, delay to 9:00 PM today should be 60 minutes
        val eightPm = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 20, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val delayBeforeNine = CashClosingReminderScheduler.computeDelayMillisToNextReminder(
            nowMillis = eightPm,
            reminderHour = 21,
            reminderMinute = 0,
            alreadyClosedOrNotifiedToday = false
        )
        assertEquals(60L * 60L * 1000L, delayBeforeNine)

        // Delay calculation: if already closed at 8:00 PM, next trigger should be tomorrow 9:00 PM (25 hours)
        val delayWhenClosed = CashClosingReminderScheduler.computeDelayMillisToNextReminder(
            nowMillis = eightPm,
            reminderHour = 21,
            reminderMinute = 0,
            alreadyClosedOrNotifiedToday = true
        )
        assertEquals(25L * 60L * 60L * 1000L, delayWhenClosed)
    }
}
