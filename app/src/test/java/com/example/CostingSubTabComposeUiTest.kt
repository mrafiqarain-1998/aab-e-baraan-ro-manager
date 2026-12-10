package com.example

import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.data.WaterPlantRepository
import com.example.model.*
import com.example.ui.screens.stockcost.CostingSubTab
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.WaterPlantViewModel
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class CostingSubTabComposeUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var repository: WaterPlantRepository
    private lateinit var viewModel: WaterPlantViewModel

    @Before
    fun setUp() {
        WaterPlantRepository.resetInstanceForTesting()
        app = ApplicationProvider.getApplicationContext()
        repository = WaterPlantRepository.getInstance(app)
        repository.switchUserRole(UserRole.ADMIN)
        viewModel = WaterPlantViewModel(app)
    }

    @Test
    fun testCostingSubTabCollapsibleBreakdownBottlePickerFormAndLiveOperationalRows() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        repository.addPlantWorker(
            PlantWorker(
                id = "w_ui_1",
                name = "Usman UI",
                monthlySalary = 25000.0,
                joiningDate = "2025-01-01",
                active = true
            )
        )
        repository.addExpense(
            categoryId = "cat_maint",
            categoryName = "Plant Maintenance",
            description = "Membrane wash",
            amount = 8000.0,
            method = PaymentMethod.CASH,
            payee = "Tech",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = today
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                CostingSubTab(viewModel = viewModel, isAdmin = true)
            }
        }
        composeTestRule.waitForIdle()

        // 1. Detailed Financial Breakdown MUST be collapsed (wrapped) by default
        composeTestRule.onNodeWithTag("toggle_detailed_breakdown_btn").assertExists()
        composeTestRule.onNodeWithTag("detailed_breakdown_content").assertDoesNotExist()

        // Tap to expand Detailed Financial Breakdown
        composeTestRule.onNodeWithTag("toggle_detailed_breakdown_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detailed_breakdown_content").assertExists()

        // Tap again to collapse
        composeTestRule.onNodeWithTag("toggle_detailed_breakdown_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detailed_breakdown_content").assertDoesNotExist()

        // 2. Open Bottle Costing Size Picker -> select 1.5L Packet -> fill 10 fields -> save!
        composeTestRule.onNodeWithTag("costing_sub_tab")
            .performScrollToNode(hasTestTag("bottle_costing_section_card"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bottle_costing_open_btn").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("bottle_size_picker_dialog").assertExists()
        composeTestRule.onNodeWithTag("pick_size_size_1_5l_packet").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("bottle_costing_form_dialog").assertExists()
        composeTestRule.onNodeWithText("Individual Cost").assertExists()
        composeTestRule.onNodeWithText("Packet / Carton Cost").assertExists()
        composeTestRule.onNodeWithTag("cost_bottle_price").performTextInput("15")
        composeTestRule.onNodeWithTag("cost_label_price").performTextInput("2")
        composeTestRule.onNodeWithTag("cost_seal_price").performTextInput("1")
        composeTestRule.onNodeWithTag("cost_water_filling").performTextInput("4")
        composeTestRule.onNodeWithTag("cost_cap_price").performTextInput("2")
        composeTestRule.onNodeWithTag("cost_carton").performTextInput("10")
        composeTestRule.onNodeWithTag("cost_tape").performTextInput("2")
        composeTestRule.onNodeWithTag("cost_labor").performTextInput("6")
        composeTestRule.onNodeWithTag("cost_delivery").performTextInput("12")
        composeTestRule.onNodeWithTag("cost_misc").performTextInput("4")
        composeTestRule.waitForIdle()

        // Auto total = (15+2+1+4+2)*6 + (10+2+6+12+4) = 144 + 34 = 178
        composeTestRule.onNodeWithTag("save_bottle_costing_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bottle_costing_form_dialog").assertDoesNotExist()

        val savedPacket = repository.bottleCostings.value.find {
            it.bottleSizeId == "size_1_5l" && it.packingType == CostingPackingType.PACKET
        }
        assertNotNull("1.5L Packet costing must be saved", savedPacket)
        assertEquals(178.0, savedPacket!!.calculatedPackCost, 0.01)
        assertEquals(178.0, savedPacket.confirmedPacketCost, 0.01)

        // 3. Monthly Operational Cost shows live Staff Salary + RO Plant Maintenance actuals
        composeTestRule.onNodeWithTag("costing_sub_tab")
            .performScrollToNode(hasTestTag("monthly_operational_costs_card"))
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("op_category_row_cat_salary").assertExists()
        composeTestRule.onNodeWithTag("op_category_row_cat_fuel").assertExists()
        composeTestRule.onNodeWithTag("op_category_row_cat_vehicle_maint").assertExists()
        composeTestRule.onNodeWithTag("op_category_row_cat_maint").assertExists()
        composeTestRule.onNodeWithTag("actual_amount_cat_maint").assertTextContains("8,000", substring = true)
        composeTestRule.onNodeWithTag("actual_amount_cat_salary").assertTextContains("25,000", substring = true)
    }
}
