package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppModule
import com.example.model.PermissionAction
import com.example.ui.screens.stockcost.CostingSubTab
import com.example.ui.screens.stockcost.UnifiedStockSubTab
import com.example.ui.theme.*
import com.example.viewmodel.WaterPlantViewModel

enum class StockCostSubTab(
    val title: String,
    val urduTitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val adminOnly: Boolean = false
) {
    STOCK("Stock", "اسٹاک", Icons.Default.Inventory2),
    COSTING("Costing", "لاگت و منافع", Icons.Default.MonetizationOn, adminOnly = true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreen(
    viewModel: WaterPlantViewModel,
    onManageSizesClick: () -> Unit,
    tabReselectCounter: Int = 0
) {
    val context = LocalContext.current
    val currentUser by viewModel.currentUser.collectAsState()
    val expenseCategories by viewModel.expenseCategories.collectAsState()
    val bottleSizes by viewModel.bottleSizes.collectAsState()
    val factoryMaterials by viewModel.factoryMaterials.collectAsState()

    val canViewBottles = viewModel.hasPermission(AppModule.BOTTLE_STOCK, PermissionAction.VIEW) ||
        viewModel.hasPermission(AppModule.BOTTLE_ISSUE, PermissionAction.VIEW) ||
        viewModel.hasPermission(AppModule.REFILL_BATCHES, PermissionAction.VIEW)
    val canViewMaterials = viewModel.hasPermission(AppModule.FACTORY_MATERIALS, PermissionAction.VIEW)
    val canViewCosting = viewModel.hasPermission(AppModule.COSTING_PNL, PermissionAction.VIEW)
    val canEditCosting = viewModel.hasPermission(AppModule.COSTING_PNL, PermissionAction.ADD) ||
        viewModel.hasPermission(AppModule.COSTING_PNL, PermissionAction.EDIT) ||
        viewModel.hasPermission(AppModule.COSTING_PNL, PermissionAction.MANAGE)
    val canDeleteCosting = viewModel.hasPermission(AppModule.COSTING_PNL, PermissionAction.DELETE)

    val canAddNewItem = viewModel.hasPermission(AppModule.NEW_ITEMS, PermissionAction.ADD)
    val canAddStock = viewModel.hasPermission(AppModule.BOTTLE_STOCK, PermissionAction.ADD) ||
        viewModel.hasPermission(AppModule.FACTORY_MATERIALS, PermissionAction.ADD)

    var showUnifiedAddItemDialog by remember { mutableStateOf(false) }
    var showUnifiedAddStockDialog by remember { mutableStateOf(false) }

    val availableTabs = remember(currentUser, canViewBottles, canViewMaterials, canViewCosting) {
        buildList {
            if (canViewBottles || canViewMaterials) add(StockCostSubTab.STOCK)
            if (canViewCosting) add(StockCostSubTab.COSTING)
        }
    }

    var activeTab by remember { mutableStateOf(availableTabs.firstOrNull() ?: StockCostSubTab.STOCK) }

    LaunchedEffect(availableTabs) {
        if (availableTabs.isNotEmpty() && activeTab !in availableTabs) {
            activeTab = availableTabs.first()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        Surface(
            color = WaterNavyPrimary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Clean Stock & Cost header bar (action buttons moved inside unified Stock tab)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Inventory2,
                                contentDescription = null,
                                tint = WaterMint,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Stock & Cost",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Sub-tabs Segmented Bar (Merged Stock | Costing)
                TabRow(
                    selectedTabIndex = availableTabs.indexOf(activeTab).coerceAtLeast(0),
                    containerColor = WaterNavyPrimary,
                    contentColor = Color.White,
                    indicator = { tabPositions ->
                        val index = availableTabs.indexOf(activeTab).coerceAtLeast(0)
                        if (index < tabPositions.size) {
                            TabRowDefaults.SecondaryIndicator(
                                Modifier.tabIndicatorOffset(tabPositions[index]),
                                color = WaterMint,
                                height = 2.5.dp
                            )
                        }
                    },
                    divider = {}
                ) {
                    availableTabs.forEach { tab ->
                        val isSelected = activeTab == tab
                        Tab(
                            selected = isSelected,
                            onClick = { activeTab = tab },
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("subtab_${tab.name.lowercase()}"),
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = null,
                                        tint = if (isSelected) WaterMint else Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = tab.title,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        fontSize = 10.5.sp,
                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFFF8FAFC))
        ) {
            key(tabReselectCounter) {
                when (activeTab) {
                    StockCostSubTab.STOCK -> {
                        UnifiedStockSubTab(
                            viewModel = viewModel,
                            canViewBottles = canViewBottles,
                            canViewMaterials = canViewMaterials,
                            canAddNewItem = canAddNewItem,
                            canAddStock = canAddStock,
                            onAddItemClick = { showUnifiedAddItemDialog = true },
                            onAddStockClick = { showUnifiedAddStockDialog = true }
                        )
                    }
                    StockCostSubTab.COSTING -> {
                        CostingSubTab(
                            viewModel = viewModel,
                            isAdmin = canViewCosting,
                            canEditCosting = canEditCosting,
                            canDeleteCosting = canDeleteCosting
                        )
                    }
                }
            }
        }
    }

    // Unified Add Item Dialog (same compact styling as Expense forms; Bottle category routes to Bottle Stock & Dashboard)
    if (showUnifiedAddItemDialog) {
        UnifiedAddInventoryItemDialog(
            categories = expenseCategories,
            saveButtonLabel = "Save Item",
            onDismiss = { showUnifiedAddItemDialog = false },
            onAddMaterial = { material ->
                viewModel.addFactoryMaterial(material)
                Toast.makeText(context, "${material.name} added to Materials", Toast.LENGTH_SHORT).show()
                showUnifiedAddItemDialog = false
            },
            onAddBottleSize = { name, capacity, usage, refillPrice, purchaseCost, deposit, uom, categoryName ->
                viewModel.addNewBottleSize(
                    name = name,
                    purchaseRate = purchaseCost,
                    packQty = 1,
                    uom = uom,
                    openingStock = 0,
                    usageType = usage,
                    defaultRefillPrice = refillPrice,
                    salePrice = refillPrice,
                    capacityLitres = capacity,
                    depositAmount = deposit,
                    categoryName = categoryName
                )
                Toast.makeText(context, "$name added to Bottle Stock", Toast.LENGTH_SHORT).show()
                showUnifiedAddItemDialog = false
            }
        )
    }

    // Unified Add Stock Dialog (same compact form as Inventory Expense — updates BOTH Stock & Expenses atomically)
    if (showUnifiedAddStockDialog) {
        InventoryExpenseFormDialog(
            title = "Add Stock (اسٹاک خریداری)",
            subtitle = "Updates Inventory Stock & Expenses together",
            categories = expenseCategories,
            bottleSizes = bottleSizes,
            factoryMaterials = factoryMaterials,
            initialExpense = null,
            onBack = null,
            onDismiss = { showUnifiedAddStockDialog = false },
            onAddNewMaterial = if (canAddNewItem) { mat -> viewModel.addFactoryMaterial(mat) } else null,
            onAddNewBottleSize = if (canAddNewItem) { name, cap, usage, refill, cost, uom, catName ->
                viewModel.addNewBottleSize(
                    name = name,
                    purchaseRate = cost,
                    packQty = 1,
                    uom = uom,
                    openingStock = 0,
                    usageType = usage,
                    defaultRefillPrice = refill,
                    salePrice = refill,
                    capacityLitres = cap,
                    depositAmount = 0.0,
                    categoryName = catName
                )
            } else null,
            onSubmit = { items, expType, supplier, invoiceNo, notes, date, source, method, _ ->
                viewModel.recordMultiItemInventoryExpense(
                    items = items,
                    expenseType = expType,
                    supplierName = supplier,
                    invoiceNo = invoiceNo,
                    notes = notes,
                    expenseDate = date,
                    paymentSource = source,
                    paymentMethod = method
                ) { ok, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    if (ok || msg.contains("Duplicate", ignoreCase = true)) {
                        showUnifiedAddStockDialog = false
                    }
                }
            }
        )
    }
}
