package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.WaterPlantRepository
import com.example.model.*
import com.example.viewmodel.WaterPlantViewModel
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ModernTransactionActionsTest {

    private lateinit var context: Context
    private lateinit var repository: WaterPlantRepository

    @Before
    fun setUp() {
        WaterPlantRepository.resetInstanceForTesting()
        context = ApplicationProvider.getApplicationContext<Context>()
        repository = WaterPlantRepository.getInstance(context)
        repository.switchUserRole(UserRole.ADMIN)
    }

    @Test
    fun multiUserSeenReceiptsMergeWithoutOverwritingAndPersist() {
        val expense = repository.recordDailyPlantExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel",
            description = "Generator Diesel",
            amount = 2500.0,
            date = "2026-11-29"
        )

        // Create three distinct real user accounts (Admin + Supervisor + View-Only)
        repository.createUserAccount(
            UserAccount(
                id = "staff_admin_01",
                username = "admin_test_seen",
                password = "Password@123",
                name = "Rafiq Admin",
                phone = "0300-0001111",
                role = UserRole.ADMIN,
                active = true
            )
        )
        repository.createUserAccount(
            UserAccount(
                id = "staff_sup_01",
                username = "sup_test_seen",
                password = "Password@123",
                name = "Imran Supervisor",
                phone = "0300-1112222",
                role = UserRole.INCHARGE,
                active = true
            )
        )
        repository.createUserAccount(
            UserAccount(
                id = "staff_view_01",
                username = "viewer_test_seen",
                password = "Password@123",
                name = "Salman Auditor",
                phone = "0300-3334444",
                role = UserRole.VIEW_ONLY,
                active = true
            )
        )

        // 1. Admin logs in and views first
        assertTrue(repository.switchUserByCredentials("admin_test_seen", "Password@123").first)
        repository.recordTransactionViewed("expense", expense.id)

        // 2. Supervisor logs in and views the expense
        assertTrue(repository.switchUserByCredentials("sup_test_seen", "Password@123").first)
        repository.recordTransactionViewed("expense", expense.id)

        // 3. View-Only user logs in and views the expense
        assertTrue(repository.switchUserByCredentials("viewer_test_seen", "Password@123").first)
        repository.recordTransactionViewed("expense", expense.id)

        // 4. Admin logs back in and views again (must NOT overwrite Supervisor or View-Only receipts)
        assertTrue(repository.switchUserByCredentials("admin_test_seen", "Password@123").first)
        repository.recordTransactionViewed("expense", expense.id)

        val currentExp = repository.expenses.value.first { it.id == expense.id }
        val merged = repository.getMergedViewersForTransaction(
            type = "expense",
            recordId = expense.id,
            legacyViewedBy = currentExp.viewedBy
        )

        val viewerNames = merged.map { it.userName }.toSet()
        assertTrue("Creator should always be present in seen list: $viewerNames", "Muhammad Rafiq (Admin)" in viewerNames)
        assertTrue("Supervisor view should be present: $viewerNames", "Imran Supervisor" in viewerNames)
        assertTrue("View-Only view should be present: $viewerNames", "Salman Auditor" in viewerNames)
        assertTrue("Admin view should be present: $viewerNames", "Rafiq Admin" in viewerNames)
        assertEquals("Creator plus 3 distinct viewers should each have a distinct receipt", 4, merged.size)

        // Verify persistence across repository reload
        WaterPlantRepository.resetInstanceForTesting()
        val reloadedRepo = WaterPlantRepository.getInstance(context)
        val reloadedMerged = reloadedRepo.getMergedViewersForTransaction(
            type = "expense",
            recordId = expense.id,
            legacyViewedBy = emptyList()
        )
        assertEquals("Creator plus all 3 view receipts should survive restart", 4, reloadedMerged.size)
    }

    @Test
    fun gestureShortcutSettingsPersistLocallyWithZeroCloudWrites() {
        val beforeQueueSize = repository.syncQueueItems.value.size

        repository.updateGestureSettings {
            it.copy(
                deliverySwipeRight = SwipeShortcutAction.PAY_NOW,
                deliverySwipeLeft = SwipeShortcutAction.SHARE_PDF,
                expenseSwipeRight = SwipeShortcutAction.APPROVE,
                expenseSwipeLeft = SwipeShortcutAction.DELETE,
                hapticFeedbackEnabled = false
            )
        }

        val updated = repository.gestureSettings.value
        assertEquals(SwipeShortcutAction.PAY_NOW, updated.deliverySwipeRight)
        assertEquals(SwipeShortcutAction.SHARE_PDF, updated.deliverySwipeLeft)
        assertEquals(SwipeShortcutAction.APPROVE, updated.expenseSwipeRight)
        assertEquals(SwipeShortcutAction.DELETE, updated.expenseSwipeLeft)
        assertFalse(updated.hapticFeedbackEnabled)

        // Ensure 0 Firebase sync queue writes were triggered
        assertEquals(beforeQueueSize, repository.syncQueueItems.value.size)

        // Ensure persistence across reload
        WaterPlantRepository.resetInstanceForTesting()
        val reloaded = WaterPlantRepository.getInstance(context).gestureSettings.value
        assertEquals(SwipeShortcutAction.PAY_NOW, reloaded.deliverySwipeRight)
        assertEquals(SwipeShortcutAction.SHARE_PDF, reloaded.deliverySwipeLeft)
        assertEquals(SwipeShortcutAction.DELETE, reloaded.expenseSwipeLeft)
        assertFalse(reloaded.hapticFeedbackEnabled)
    }

    @Test
    fun bulkApproveAndDeleteExpensesRespectRbacAndUpdateState() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = WaterPlantViewModel(app)

        // Switch to Supervisor so newly created expenses start unacknowledged
        repository.switchUserRole(UserRole.INCHARGE)
        val exp1 = repository.recordDailyPlantExpense(
            categoryId = "cat_tea",
            categoryName = "Tea",
            description = "Staff Chai",
            amount = 300.0,
            date = "2026-11-29"
        )
        val exp2 = repository.recordDailyPlantExpense(
            categoryId = "cat_maint",
            categoryName = "Maintenance",
            description = "Filter Wash",
            amount = 700.0,
            date = "2026-11-29"
        )

        // Supervisor should NOT be able to bulk approve or delete
        assertEquals(0, viewModel.approveExpensesBulk(setOf(exp1.id, exp2.id)))
        assertEquals(0, viewModel.deleteExpensesBulk(setOf(exp1.id, exp2.id)))

        // Admin can bulk approve both
        repository.switchUserRole(UserRole.ADMIN)
        val approved = viewModel.approveExpensesBulk(setOf(exp1.id, exp2.id))
        assertEquals(2, approved)
        assertTrue(repository.expenses.value.first { it.id == exp1.id }.isAcknowledged)
        assertTrue(repository.expenses.value.first { it.id == exp2.id }.isAcknowledged)

        // Admin can bulk delete both
        val deleted = viewModel.deleteExpensesBulk(setOf(exp1.id, exp2.id))
        assertEquals(2, deleted)
        assertTrue(repository.expenses.value.none { it.id == exp1.id || it.id == exp2.id })
    }
}
