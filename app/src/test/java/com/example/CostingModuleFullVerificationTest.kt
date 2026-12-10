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
class CostingModuleFullVerificationTest {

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
    fun testBottleCostingSinglePacketCartonCalculationOverrideEditAndPnlLinkage() {
        // 1. Save 1.5L Single Bottle costing:
        //    Individual: Bottle(15) + Label(2) + Seal(1) + Water(4) + Cap(2) = 24 * 1 = 24
        //    Pack/Extra: Carton/Poly(0) + Tape(0) + Labor(2) + Delivery(3) + Misc(1) = 6 -> Auto = 30
        val singleRec = BottleCostingRecord(
            bottleSizeId = "size_1_5l",
            bottleSizeName = "1.5L",
            packingType = CostingPackingType.SINGLE,
            packQty = 1,
            bottlePrice = 15.0,
            labelPrice = 2.0,
            sealPrice = 1.0,
            waterFillingCost = 4.0,
            capCost = 2.0,
            cartonCost = 0.0,
            tapeCost = 0.0,
            labourCost = 2.0,
            deliveryCost = 3.0,
            miscCost = 1.0,
            confirmedPacketCost = 30.0,
            usesDetailedCosting = true
        )
        assertEquals(30.0, singleRec.computeDetailedPackCost(), 0.01)
        assertTrue(repository.saveBottleCosting(singleRec).first)

        // 2. Save 1.5L Packet costing (6 bottles) with manual Confirm Packet Price override:
        //    Individual: (15 + 2 + 1 + 4 + 2) = 24 * 6 = 144
        //    Packet: Poly(12) + Tape(4) + Labor(8) + Delivery(15) + Misc(3) = 42 -> Auto = 186
        //    User overrides Confirm Packet Price to Rs. 195
        val packetRec = BottleCostingRecord(
            bottleSizeId = "size_1_5l",
            bottleSizeName = "1.5L",
            packingType = CostingPackingType.PACKET,
            packQty = 6,
            bottlePrice = 15.0,
            labelPrice = 2.0,
            sealPrice = 1.0,
            waterFillingCost = 4.0,
            capCost = 2.0,
            cartonCost = 12.0,
            tapeCost = 4.0,
            labourCost = 8.0,
            deliveryCost = 15.0,
            miscCost = 3.0,
            confirmedPacketCost = 195.0,
            usesDetailedCosting = true
        )
        assertEquals(186.0, packetRec.computeDetailedPackCost(), 0.01)
        assertEquals(195.0, packetRec.effectiveUnitCostForPnl(), 0.01)
        assertTrue(repository.saveBottleCosting(packetRec).first)

        // 3. Save 1.5L Carton costing (12 bottles) — all 3 (Single, Packet, Carton) MUST coexist!
        val cartonRec = BottleCostingRecord(
            bottleSizeId = "size_1_5l",
            bottleSizeName = "1.5L",
            packingType = CostingPackingType.CARTON,
            packQty = 12,
            bottlePrice = 15.0,
            labelPrice = 2.0,
            sealPrice = 1.0,
            waterFillingCost = 4.0,
            capCost = 2.0,
            cartonCost = 35.0,
            tapeCost = 6.0,
            labourCost = 12.0,
            deliveryCost = 20.0,
            miscCost = 5.0,
            confirmedPacketCost = 370.0,
            usesDetailedCosting = true
        )
        assertEquals(366.0, cartonRec.computeDetailedPackCost(), 0.01)
        assertTrue(repository.saveBottleCosting(cartonRec).first)

        val saved15L = repository.bottleCostings.value.filter { it.bottleSizeId == "size_1_5l" }
        assertEquals("Single, Packet, and Carton must be saved separately", 3, saved15L.size)

        // 4. Record delivery of 10 x 1.5L Packets @ Rs. 360 = Rs. 3,600
        //    Cost should use confirmed Packet cost: 10 * 195 = Rs. 1,950
        val testDate = "2026-12-08"
        val custId = repository.addCustomer(Customer(name = "Super Mart"))
        repository.recordDelivery(
            customerId = custId,
            items = listOf(
                DeliveryItem(
                    bottleSizeId = "size_1_5l",
                    variantId = "size_1_5l__6_PACKET",
                    packSize = 6,
                    bottleName = "1.5L Packet",
                    quantity = 10,
                    unitPrice = 360.0,
                    lineTotal = 3600.0
                )
            ),
            assignedStaffName = "Rider",
            notes = "",
            immediatePaymentAmount = 3600.0,
            deliveryDate = testDate
        )

        val reportBeforeEdit = viewModel.getCostingProfitLossReport(CostingReportPeriod.DAILY, testDate)
        assertEquals(3600.0, reportBeforeEdit.totalSalesRevenue, 0.01)
        assertEquals(1950.0, reportBeforeEdit.totalBottleAndPackingCost, 0.01)
        assertEquals(1650.0, reportBeforeEdit.profitBeforeOperationalCosts, 0.01)

        // 5. Edit/Change saved 1.5L Packet costing from Rs. 195 -> Rs. 210 and verify immediate update!
        val existingPacket = saved15L.first { it.packingType == CostingPackingType.PACKET }
        val updatedPacket = existingPacket.copy(confirmedPacketCost = 210.0)
        assertTrue(repository.saveBottleCosting(updatedPacket).first)
        assertEquals(3, repository.bottleCostings.value.count { it.bottleSizeId == "size_1_5l" })

        val reportAfterEdit = viewModel.getCostingProfitLossReport(CostingReportPeriod.DAILY, testDate)
        assertEquals(2100.0, reportAfterEdit.totalBottleAndPackingCost, 0.01)
        assertEquals(1500.0, reportAfterEdit.profitBeforeOperationalCosts, 0.01)
    }

    @Test
    fun testMonthlyOperationalCostRoMaintenanceBudgetThenLiveExpenseActualOverridesEverywhere() {
        val month = "2026-12" // 31 days
        val date1 = "2026-12-05"
        val date2 = "2026-12-12"

        // 1. User sets RO Plant Maintenance budget = Rs. 10,000
        var savedOk = false
        viewModel.saveMonthlyCategoryBudgets(month, mapOf("cat_maint" to 10000.0)) { ok, _ -> savedOk = ok }
        assertTrue("Saving RO Maintenance budget should succeed", savedOk)

        // Before actual expense -> ALL calculations use Budget (10,000)
        val rowsBefore = viewModel.getMonthlyOperationalCategorySummary(month)
        val roRowBefore = rowsBefore.first { it.categoryId == "cat_maint" }
        assertEquals(10000.0, roRowBefore.budgetAmount, 0.01)
        assertEquals(0.0, roRowBefore.actualAmount, 0.01)
        assertEquals(10000.0, roRowBefore.effectiveAmount, 0.01)
        assertFalse(roRowBefore.isUsingActual)

        val monthlyBefore = viewModel.getCostingProfitLossReport(CostingReportPeriod.MONTHLY, date1)
        val dailyBefore = viewModel.getCostingProfitLossReport(CostingReportPeriod.DAILY, date1)
        val weeklyBefore = viewModel.getCostingProfitLossReport(CostingReportPeriod.WEEKLY, date1)
        assertEquals(10000.0, monthlyBefore.allocatedOperationalCost, 0.01)
        assertEquals(10000.0 / 31.0, dailyBefore.allocatedOperationalCost, 0.05)
        assertEquals(10000.0 * 7.0 / 31.0, weeklyBefore.allocatedOperationalCost, 0.05)

        // 2. Actual RO Plant Maintenance expense of Rs. 8,000 recorded in Expenses tab!
        repository.addExpense(
            categoryId = "cat_maint",
            categoryName = "Plant Maintenance",
            description = "RO Membrane & Service",
            amount = 8000.0,
            method = PaymentMethod.CASH,
            payee = "RO Tech",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = date1
        )

        // Immediately ALL calculations MUST switch from Rs. 10,000 budget to Rs. 8,000 actual!
        val rowsAfter = viewModel.getMonthlyOperationalCategorySummary(month)
        val roRowAfter = rowsAfter.first { it.categoryId == "cat_maint" }
        assertEquals(10000.0, roRowAfter.budgetAmount, 0.01)
        assertEquals(8000.0, roRowAfter.actualAmount, 0.01)
        assertEquals(8000.0, roRowAfter.effectiveAmount, 0.01)
        assertTrue(roRowAfter.isUsingActual)
        assertEquals(1, roRowAfter.expenseCount)

        val monthlyAfter = viewModel.getCostingProfitLossReport(CostingReportPeriod.MONTHLY, date1)
        val dailyAfter = viewModel.getCostingProfitLossReport(CostingReportPeriod.DAILY, date1)
        val weeklyAfter = viewModel.getCostingProfitLossReport(CostingReportPeriod.WEEKLY, date1)
        assertEquals(8000.0, monthlyAfter.allocatedOperationalCost, 0.01)
        assertEquals(8000.0 / 31.0, dailyAfter.allocatedOperationalCost, 0.05)
        assertEquals(8000.0 * 7.0 / 31.0, weeklyAfter.allocatedOperationalCost, 0.05)

        // 3. Second RO Plant Maintenance expense of Rs. 1,500 -> Actual becomes Rs. 9,500 live!
        repository.addExpense(
            categoryId = "cat_maint",
            categoryName = "Plant Maintenance",
            description = "Filter housing seal",
            amount = 1500.0,
            method = PaymentMethod.CASH,
            payee = "Parts Shop",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = date2
        )
        val monthlyAfter2 = viewModel.getCostingProfitLossReport(CostingReportPeriod.MONTHLY, date2)
        assertEquals(9500.0, monthlyAfter2.allocatedOperationalCost, 0.01)

        // 4. Next month (2027-01) carries forward Rs. 10,000 budget with Rs. 0 actual!
        val nextMonthRows = viewModel.getMonthlyOperationalCategorySummary("2027-01")
        val nextRoRow = nextMonthRows.first { it.categoryId == "cat_maint" }
        assertEquals(10000.0, nextRoRow.budgetAmount, 0.01)
        assertEquals(0.0, nextRoRow.actualAmount, 0.01)
        assertEquals(10000.0, nextRoRow.effectiveAmount, 0.01)
        assertFalse(nextRoRow.isUsingActual)
    }

    @Test
    fun testAllOperationalCategoriesStaffSalaryFuelNoDoubleCountAndExclusions() {
        val month = "2026-11" // 30 days
        val date = "2026-11-15"

        // 1. Add active staff worker (Rs. 30,000/mo, joined before Nov)
        repository.addPlantWorker(
            PlantWorker(
                id = "w_cost_1",
                name = "Bilal Operator",
                designation = "Operator",
                monthlySalary = 30000.0,
                joiningDate = "2026-10-01",
                active = true
            )
        )
        // Pay Rs. 15,000 salary expense in Expenses tab -> MUST NOT double-count into operational costs!
        repository.addExpense(
            categoryId = "cat_salary",
            categoryName = "Staff Salary",
            description = "Advance salary",
            amount = 15000.0,
            method = PaymentMethod.CASH,
            payee = "Bilal Operator",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = date,
            staffMemberId = "w_cost_1",
            staffMemberName = "Bilal Operator",
            salaryMonth = month
        )

        // 2. Set Budgets for Fuel/Vehicle Rent (15,000), Vehicle Maint (6,000), Electricity (12,000)
        viewModel.saveMonthlyCategoryBudgets(
            month,
            mapOf(
                "cat_fuel" to 15000.0,
                "cat_vehicle_maint" to 6000.0,
                "cat_electricity" to 12000.0
            )
        )

        // Before actual fuel/veh/elec expenses:
        // Staff = 30,000 + OpEx Budgets (15,000 + 6,000 + 12,000 = 33,000) => Total = 63,000
        val monthlyBudgetsOnly = viewModel.getCostingProfitLossReport(CostingReportPeriod.MONTHLY, date)
        assertEquals(30000.0, monthlyBudgetsOnly.allocatedStaffSalaryCost, 0.01)
        assertEquals(33000.0, monthlyBudgetsOnly.allocatedOperationalCost, 0.01)
        assertEquals(0.0, monthlyBudgetsOnly.dailyFuelCost, 0.01)
        assertEquals(63000.0, monthlyBudgetsOnly.totalOperationalAndStaffCost, 0.01)

        // 3. Add actual Fuel expense (Rs. 9,000) & actual Vehicle Maint expense (Rs. 4,000)
        repository.addExpense(
            categoryId = "cat_fuel",
            categoryName = "Fuel / Rent",
            description = "Diesel & van rent",
            amount = 9000.0,
            method = PaymentMethod.CASH,
            payee = "PSO",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = date
        )
        repository.addExpense(
            categoryId = "cat_vehicle_maint",
            categoryName = "Vehicle Maintenance",
            description = "Brake service",
            amount = 4000.0,
            method = PaymentMethod.CASH,
            payee = "Mechanic",
            notes = "",
            type = ExpenseType.OPEX,
            expenseDate = date
        )
        // Add CAPEX expense (Rs. 50,000) -> MUST be excluded from Monthly Operational Cost!
        repository.addExpense(
            categoryId = "cat_asset_machinery",
            categoryName = "Asset / Machinery",
            description = "New Motor",
            amount = 50000.0,
            method = PaymentMethod.BANK_TRANSFER,
            payee = "Vendor",
            notes = "",
            type = ExpenseType.CAPEX,
            expenseDate = date
        )

        // Now expected Monthly total:
        // Staff = 30,000 (from Staff module, NOT +15,000)
        // Vehicle Maint = 4,000 (Actual overrides 6,000 budget)
        // Electricity = 12,000 (Budget, no actual yet)
        // Fuel = 9,000 (Actual overrides 15,000 budget, via dailyFuelCost, ZERO double-count!)
        // CAPEX = excluded!
        // Total = 30,000 + 4,000 + 12,000 + 9,000 = 55,000!
        val monthlyWithActuals = viewModel.getCostingProfitLossReport(CostingReportPeriod.MONTHLY, date)
        assertEquals(30000.0, monthlyWithActuals.allocatedStaffSalaryCost, 0.01)
        assertEquals(16000.0, monthlyWithActuals.allocatedOperationalCost, 0.01)
        assertEquals(9000.0, monthlyWithActuals.dailyFuelCost, 0.01)
        assertEquals(55000.0, monthlyWithActuals.totalOperationalAndStaffCost, 0.01)
        assertEquals(50000.0, monthlyWithActuals.excludedCapexExpenses, 0.01)

        // Verify category rows directly
        val rows = viewModel.getMonthlyOperationalCategorySummary(month)
        val staffRow = rows.first { it.categoryId == "cat_salary" }
        assertTrue(staffRow.isStaffAuto)
        assertEquals(30000.0, staffRow.actualAmount, 0.01)

        val fuelRow = rows.first { it.categoryId == "cat_fuel" }
        assertEquals(15000.0, fuelRow.budgetAmount, 0.01)
        assertEquals(9000.0, fuelRow.actualAmount, 0.01)
        assertTrue(fuelRow.isUsingActual)

        val vehRow = rows.first { it.categoryId == "cat_vehicle_maint" }
        assertEquals(6000.0, vehRow.budgetAmount, 0.01)
        assertEquals(4000.0, vehRow.actualAmount, 0.01)
        assertTrue(vehRow.isUsingActual)
    }
}
