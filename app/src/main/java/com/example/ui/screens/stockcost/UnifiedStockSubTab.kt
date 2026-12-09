package com.example.ui.screens.stockcost

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.*
import com.example.ui.components.AiAlertDetailDialog
import com.example.ui.theme.*
import com.example.viewmodel.WaterPlantViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedStockSubTab(
    viewModel: WaterPlantViewModel,
    canViewBottles: Boolean,
    canViewMaterials: Boolean,
    canAddNewItem: Boolean,
    canAddStock: Boolean,
    onAddItemClick: () -> Unit,
    onAddStockClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentUser by viewModel.currentUser.collectAsState()
    val bottleSizes by viewModel.bottleSizes.collectAsState()
    val inventory by viewModel.inventory.collectAsState()
    val customers by viewModel.customers.collectAsState()
    val customerAllocations by viewModel.customerAllocations.collectAsState()
    val movements by viewModel.bottleMovements.collectAsState()
    val materials by viewModel.factoryMaterials.collectAsState()
    val materialTransactions by viewModel.materialTransactions.collectAsState()
    val allInventoryCategories by viewModel.allInventoryCategories.collectAsState()
    val aiSettings by viewModel.aiSettings.collectAsState()
    val allAiAlerts by viewModel.allAiAlerts.collectAsState()

    val isBottleAdmin = viewModel.hasPermission(AppModule.BOTTLE_STOCK, PermissionAction.EDIT) ||
        viewModel.hasPermission(AppModule.BOTTLE_STOCK, PermissionAction.DELETE)
    val isMaterialAdmin = viewModel.hasPermission(AppModule.FACTORY_MATERIALS, PermissionAction.EDIT) ||
        viewModel.hasPermission(AppModule.FACTORY_MATERIALS, PermissionAction.DELETE)

    val canAddBottleStock = viewModel.hasPermission(AppModule.BOTTLE_STOCK, PermissionAction.ADD)
    val canIssueBottle = viewModel.hasPermission(AppModule.BOTTLE_ISSUE, PermissionAction.ADD)
    val canRefillBatch = viewModel.hasPermission(AppModule.REFILL_BATCHES, PermissionAction.ADD)
    val canEditBottleStock = viewModel.hasPermission(AppModule.BOTTLE_STOCK, PermissionAction.EDIT) || canAddBottleStock

    val canAddMaterialStock = viewModel.hasPermission(AppModule.FACTORY_MATERIALS, PermissionAction.ADD)
    val canEditMaterials = viewModel.hasPermission(AppModule.FACTORY_MATERIALS, PermissionAction.EDIT) || canAddMaterialStock
    val isMaterialViewOnly = !canAddMaterialStock && !viewModel.hasPermission(AppModule.FACTORY_MATERIALS, PermissionAction.EDIT)

    // Dialog states
    var showIssueTypePicker by remember { mutableStateOf(false) }
    var showDamageTypePicker by remember { mutableStateOf(false) }
    var showIssueBottleDialog by remember { mutableStateOf(false) }
    var showIssueMaterialDialog by remember { mutableStateOf(false) }
    var showRefillBatchDialog by remember { mutableStateOf(false) }
    var showBottleLossDamageDialog by remember { mutableStateOf(false) }
    var showMaterialDamageDialog by remember { mutableStateOf(false) }
    var showMaterialMalfunctionDialog by remember { mutableStateOf(false) }

    var sizeToEdit by remember { mutableStateOf<BottleSize?>(null) }
    var sizeToDelete by remember { mutableStateOf<BottleSize?>(null) }
    var materialToEdit by remember { mutableStateOf<FactoryMaterial?>(null) }
    var materialForHistory by remember { mutableStateOf<FactoryMaterial?>(null) }
    var materialToDelete by remember { mutableStateOf<FactoryMaterial?>(null) }
    var activeAiAlert by remember { mutableStateOf<AiAlertItem?>(null) }

    var selectedCategoryFilter by remember { mutableStateOf<String?>(null) }
    var isBottleMovementsExpanded by remember { mutableStateOf(false) }
    var isMaterialActivityExpanded by remember { mutableStateOf(false) }

    val activeSizes = remember(bottleSizes) { bottleSizes.filter { it.active } }
    val singleUseSizes = remember(activeSizes) {
        activeSizes.filter {
            it.usageType == BottleUsageType.ONE_TIME ||
                (it.usageType == BottleUsageType.CUSTOM && !it.isReturnableBottle)
        }
    }
    val activeMaterials = remember(materials) { materials.filter { it.active } }
    val uncategorizedCount = remember(activeMaterials) { activeMaterials.count { it.itemCategory.isBlank() } }
    val displayedMaterials = remember(activeMaterials, selectedCategoryFilter) {
        when (selectedCategoryFilter) {
            null -> activeMaterials
            "__UNCATEGORIZED__" -> activeMaterials.filter { it.itemCategory.isBlank() }
            else -> activeMaterials.filter { it.itemCategory.equals(selectedCategoryFilter, ignoreCase = true) }
        }
    }

    val canIssueAnything = (canViewBottles && canIssueBottle && activeSizes.isNotEmpty()) ||
        (canViewMaterials && canEditMaterials && activeMaterials.isNotEmpty())
    val canDamageAnything = (canViewBottles && canEditBottleStock && activeSizes.isNotEmpty()) ||
        (canViewMaterials && canEditMaterials && activeMaterials.isNotEmpty())

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("unified_stock_sub_tab"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Top 4 Unified Stock Action Buttons: Issue | Add Stock | Damage/Loss | Add Items
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UnifiedStockActionTile(
                        label = "Issue",
                        icon = Icons.Default.Upload,
                        containerColor = WaterSkyButton,
                        contentColor = WaterSkyButtonContent,
                        enabled = canIssueAnything,
                        onClick = { showIssueTypePicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_stock_issue")
                    )
                    UnifiedStockActionTile(
                        label = "Add Stock",
                        icon = Icons.Default.AddShoppingCart,
                        containerColor = SuccessGreenLight,
                        contentColor = SuccessGreen,
                        enabled = canAddStock,
                        onClick = onAddStockClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_stock_add_stock")
                    )
                    UnifiedStockActionTile(
                        label = "Damage/Loss",
                        icon = Icons.Default.BrokenImage,
                        containerColor = ErrorRedLight,
                        contentColor = ErrorRed,
                        enabled = canDamageAnything,
                        onClick = { showDamageTypePicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_stock_damage_loss")
                    )
                    UnifiedStockActionTile(
                        label = "Add Items",
                        icon = Icons.Default.AddBox,
                        containerColor = Color(0xFFE0F2FE),
                        contentColor = WaterNavyPrimary,
                        enabled = canAddNewItem,
                        onClick = onAddItemClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_stock_add_items")
                    )
                }
            }
        }

        // 2. BOTTLES SECTION (Compact Heading + Small Refill Batch Button across from it)
        if (canViewBottles) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(WaterSkyLight),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.WaterDrop,
                                contentDescription = null,
                                tint = WaterNavyPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Bottles (${activeSizes.size})",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.5.sp,
                                color = WaterNavyPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = "بوتل اسٹاک اور سائز",
                                fontSize = 9.sp,
                                color = TextSecondaryDark,
                                maxLines = 1
                            )
                        }
                    }

                    // Small Refill Batch button right across from Bottles heading
                    val refillEnabled = canRefillBatch && singleUseSizes.isNotEmpty()
                    Surface(
                        onClick = { showRefillBatchDialog = true },
                        enabled = refillEnabled,
                        shape = RoundedCornerShape(8.dp),
                        color = if (refillEnabled) SuccessGreenLight else Color(0xFFF1F5F9),
                        border = BorderStroke(
                            0.8.dp,
                            if (refillEnabled) SuccessGreen.copy(alpha = 0.45f) else BorderLight
                        ),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .testTag("btn_heading_refill_batch")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Autorenew,
                                contentDescription = "Refill Batch",
                                tint = if (refillEnabled) SuccessGreen else TextMuted,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Refill Batch",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (refillEnabled) SuccessGreen else TextMuted,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (activeSizes.isEmpty()) {
                item {
                    EmptyStateCard(
                        message = "No bottle sizes registered yet.",
                        urduMessage = "نیا بوتل سائز شامل کرنے کے لیے Add Items دبائیں"
                    )
                }
            } else {
                items(activeSizes, key = { "bottle_${it.id}" }) { size ->
                    val inv = inventory.find { it.bottleSizeId == size.id } ?: BottleInventory(
                        bottleSizeId = size.id,
                        sizeName = size.name
                    )
                    val bottleAiAlerts = remember(allAiAlerts, size.id) {
                        allAiAlerts.filter { it.targetType == AiTargetType.INVENTORY_BOTTLE && it.targetId == size.id }
                    }
                    UnifiedBottleSizeCard(
                        size = size,
                        inventory = inv,
                        inUseCount = inv.inUse,
                        canEditOrDelete = isBottleAdmin,
                        aiAlerts = bottleAiAlerts,
                        aiSettings = aiSettings,
                        onOpenAiAlert = { activeAiAlert = it },
                        onEditClick = { sizeToEdit = size },
                        onDeleteClick = { sizeToDelete = size }
                    )
                }
            }
        }

        // 3. OTHER MATERIALS SECTION (Directly below all Bottle Sizes)
        if (canViewMaterials) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFFE0F2FE)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Category,
                            contentDescription = null,
                            tint = WaterBlueDeep,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Other Materials (${displayedMaterials.size})",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp,
                            color = WaterNavyPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "فیکٹری میٹریل، قیمت اور دستیاب اسٹاک",
                            fontSize = 9.sp,
                            color = TextSecondaryDark,
                            maxLines = 1
                        )
                    }
                }
            }

            if (activeMaterials.isNotEmpty()) {
                item {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = selectedCategoryFilter == null,
                                onClick = { selectedCategoryFilter = null },
                                colors = waterFilterChipColors(),
                                label = {
                                    Text(
                                        "All (${activeMaterials.size})",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                        if (uncategorizedCount > 0) {
                            item {
                                FilterChip(
                                    selected = selectedCategoryFilter == "__UNCATEGORIZED__",
                                    onClick = {
                                        selectedCategoryFilter = if (selectedCategoryFilter == "__UNCATEGORIZED__") null else "__UNCATEGORIZED__"
                                    },
                                    colors = waterFilterChipColors(),
                                    label = {
                                        Text(
                                            "Uncategorized ($uncategorizedCount)",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                        items(allInventoryCategories) { cat ->
                            val count = activeMaterials.count { it.itemCategory.equals(cat, ignoreCase = true) }
                            if (count > 0) {
                                FilterChip(
                                    selected = selectedCategoryFilter == cat,
                                    onClick = { selectedCategoryFilter = if (selectedCategoryFilter == cat) null else cat },
                                    colors = waterFilterChipColors(),
                                    label = {
                                        Text(
                                            "$cat ($count)",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (displayedMaterials.isEmpty()) {
                item {
                    EmptyStateCard(
                        message = "No other materials registered yet.",
                        urduMessage = "نیا سامان شامل کرنے کے لیے Add Items دبائیں"
                    )
                }
            } else {
                items(displayedMaterials, key = { "mat_${it.id}" }) { material ->
                    val matAiAlerts = remember(allAiAlerts, material.id) {
                        allAiAlerts.filter { it.targetType == AiTargetType.INVENTORY_MATERIAL && it.targetId == material.id }
                    }
                    CompactMaterialCard(
                        material = material,
                        canEditOrDelete = isMaterialAdmin,
                        aiAlerts = matAiAlerts,
                        aiSettings = aiSettings,
                        onOpenAiAlert = { activeAiAlert = it },
                        onEditClick = { materialToEdit = material },
                        onHistoryClick = { materialForHistory = material },
                        onDeleteClick = { materialToDelete = material }
                    )
                }
            }
        }

        // 4. Collapsible Audit Logs (Bottle Movements & Material Activity)
        if (canViewBottles) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                CollapsibleLogHeader(
                    title = "Recent Bottle Movements (${movements.size})",
                    subtitle = if (isBottleMovementsExpanded) "ریکارڈ چھپانے کے لیے کلک کریں" else "تفصیل دیکھنے کے لیے کلک کریں",
                    expanded = isBottleMovementsExpanded,
                    showClear = isBottleAdmin && isBottleMovementsExpanded && movements.isNotEmpty(),
                    onToggle = { isBottleMovementsExpanded = !isBottleMovementsExpanded },
                    onClear = {
                        viewModel.clearAllBottleMovements()
                        Toast.makeText(context, "All bottle movements cleared", Toast.LENGTH_SHORT).show()
                    },
                    testTag = "toggle_recent_stock_movements"
                )
            }

            if (isBottleMovementsExpanded) {
                val recentMovements = movements.take(15)
                if (recentMovements.isEmpty()) {
                    item {
                        EmptyStateCard(
                            message = "No bottle movements recorded yet.",
                            urduMessage = "ابھی تک کوئی لاگ ریکارڈ نہیں ہوا"
                        )
                    }
                } else {
                    items(recentMovements, key = { "bmov_${it.id}" }) { mov ->
                        MovementAuditRow(
                            movement = mov,
                            isAdmin = isBottleAdmin,
                            onDeleteClick = {
                                viewModel.deleteBottleMovement(mov.id)
                                Toast.makeText(context, "Movement record deleted", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }
            }
        }

        if (canViewMaterials) {
            item {
                CollapsibleLogHeader(
                    title = "Recent Material Activity (${materialTransactions.size})",
                    subtitle = if (isMaterialActivityExpanded) "ریکارڈ چھپانے کے لیے کلک کریں" else "سامان کے اجرا اور خریداری کا ریکارڈ دیکھیں",
                    expanded = isMaterialActivityExpanded,
                    showClear = isMaterialAdmin && isMaterialActivityExpanded && materialTransactions.isNotEmpty(),
                    onToggle = { isMaterialActivityExpanded = !isMaterialActivityExpanded },
                    onClear = {
                        viewModel.clearAllMaterialTransactions()
                        Toast.makeText(context, "Material transactions cleared", Toast.LENGTH_SHORT).show()
                    },
                    testTag = "toggle_recent_material_activity"
                )
            }

            if (isMaterialActivityExpanded) {
                val recentTx = materialTransactions.take(15)
                if (recentTx.isEmpty()) {
                    item {
                        EmptyStateCard(
                            message = "No material transactions logged yet.",
                            urduMessage = "ابھی تک کوئی ٹرانزیکشن درج نہیں ہوئی"
                        )
                    }
                } else {
                    items(recentTx, key = { "mtx_${it.id}" }) { tx ->
                        MaterialTransactionRow(tx = tx)
                    }
                }
            }
        }
    }

    // --- PICKER DIALOGS ---

    // 1. Issue Picker: Bottle vs Other Material
    if (showIssueTypePicker) {
        StockDualOptionPickerDialog(
            title = "Issue Stock",
            subtitle = "منتخب کریں کہ آپ کیا جاری کرنا چاہتے ہیں",
            accentColor = WaterNavyPrimary,
            options = listOf(
                StockPickerOption(
                    title = "Bottle",
                    subtitle = "بوتل جاری کریں (RO Plant یا Customer کو)",
                    icon = Icons.Default.WaterDrop,
                    bgColor = WaterSkyLight,
                    iconTint = WaterNavyPrimary,
                    enabled = canViewBottles && canIssueBottle && activeSizes.isNotEmpty(),
                    testTag = "picker_issue_bottle",
                    onClick = {
                        showIssueTypePicker = false
                        showIssueBottleDialog = true
                    }
                ),
                StockPickerOption(
                    title = "Other Material",
                    subtitle = "دیگر سامان جاری کریں (Production / Driver / Repair)",
                    icon = Icons.Default.Category,
                    bgColor = Color(0xFFE0F2FE),
                    iconTint = WaterBlueDeep,
                    enabled = canViewMaterials && canEditMaterials && activeMaterials.isNotEmpty(),
                    testTag = "picker_issue_material",
                    onClick = {
                        showIssueTypePicker = false
                        showIssueMaterialDialog = true
                    }
                )
            ),
            onDismiss = { showIssueTypePicker = false }
        )
    }

    // 2. Damage/Loss Picker: Bottle Loss/Damage vs Material Damage vs Material Malfunction
    if (showDamageTypePicker) {
        StockDualOptionPickerDialog(
            title = "Damage / Loss",
            subtitle = "ٹوٹ پھوٹ یا نقصان کی قسم منتخب کریں",
            accentColor = ErrorRed,
            options = listOf(
                StockPickerOption(
                    title = "Bottle Damage / Loss",
                    subtitle = "بوتل ٹوٹ پھوٹ یا گم ہونے کا اندراج",
                    icon = Icons.Default.WaterDrop,
                    bgColor = ErrorRedLight,
                    iconTint = ErrorRed,
                    enabled = canViewBottles && canEditBottleStock && activeSizes.isNotEmpty(),
                    testTag = "picker_damage_bottle",
                    onClick = {
                        showDamageTypePicker = false
                        showBottleLossDamageDialog = true
                    }
                ),
                StockPickerOption(
                    title = "Other Material Damage",
                    subtitle = "دیگر میٹریل کے خراب یا ٹوٹنے کا اندراج",
                    icon = Icons.Default.BrokenImage,
                    bgColor = WarningOrangeLight,
                    iconTint = WarningOrange,
                    enabled = canViewMaterials && canEditMaterials && activeMaterials.isNotEmpty(),
                    testTag = "picker_damage_material",
                    onClick = {
                        showDamageTypePicker = false
                        showMaterialDamageDialog = true
                    }
                ),
                StockPickerOption(
                    title = "Material Malfunction",
                    subtitle = "ناکارہ یا خراب پرزہ جات کی رپورٹ",
                    icon = Icons.Default.ReportProblem,
                    bgColor = ErrorRedLight,
                    iconTint = ErrorRed,
                    enabled = canViewMaterials && !isMaterialViewOnly && activeMaterials.isNotEmpty(),
                    testTag = "picker_malfunction_material",
                    onClick = {
                        showDamageTypePicker = false
                        showMaterialMalfunctionDialog = true
                    }
                )
            ),
            onDismiss = { showDamageTypePicker = false }
        )
    }

    // --- OPERATIONAL DIALOGS ---

    if (activeAiAlert != null) {
        AiAlertDetailDialog(
            alert = activeAiAlert!!,
            settings = aiSettings,
            onToggleLanguage = { viewModel.toggleAiLanguage() },
            onApplyFix = { alert -> viewModel.applyAiAlertFix(alert) },
            onAllowOnce = { alert -> viewModel.ignoreAiAlertException(alert, AiExceptionScope.ONE_TIME) },
            onAlwaysAllowRule = { alert -> viewModel.ignoreAiAlertException(alert, AiExceptionScope.ALWAYS_RULE) },
            onMarkAsLearned = { alert -> viewModel.ignoreAiAlertException(alert, AiExceptionScope.ONE_TIME) },
            onDismiss = { activeAiAlert = null }
        )
    }

    if (showIssueBottleDialog) {
        IssueBottleFormDialog(
            bottleSizes = activeSizes,
            customers = customers.filter { it.active },
            inventory = inventory,
            onDismiss = { showIssueBottleDialog = false },
            onConfirmIssue = { target, customerId, sizeId, qty, note ->
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                viewModel.issueBottleStock(
                    bottleSizeId = sizeId,
                    target = target,
                    customerId = customerId,
                    quantity = qty,
                    issueDate = today,
                    deposit = 0.0,
                    notes = note
                ) { success, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    if (success) showIssueBottleDialog = false
                }
            }
        )
    }

    if (showIssueMaterialDialog) {
        IssueMaterialFormDialog(
            materials = activeMaterials,
            onDismiss = { showIssueMaterialDialog = false },
            onConfirmIssue = { matId, qty, issueFor, remarks ->
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                viewModel.issueFactoryMaterial(
                    materialId = matId,
                    category = issueFor,
                    quantity = qty,
                    date = today,
                    responsiblePerson = currentUser.name,
                    remarks = remarks
                ) { success, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    if (success) showIssueMaterialDialog = false
                }
            }
        )
    }

    if (showRefillBatchDialog) {
        RefillBatchSingleUseDialog(
            singleUseSizes = singleUseSizes,
            inventory = inventory,
            onDismiss = { showRefillBatchDialog = false },
            onConfirmRefill = { sizeId, qty, packetSize, damagedQty, date, notes, containerType, returnLooseToInUse ->
                viewModel.refillSingleUseBatchWithConversion(
                    bottleSizeId = sizeId,
                    refillQuantity = qty,
                    packetSize = packetSize,
                    damagedQuantity = damagedQty,
                    date = date,
                    notes = notes,
                    containerType = containerType,
                    returnLooseToInUse = returnLooseToInUse
                ) { success, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    if (success) showRefillBatchDialog = false
                }
            }
        )
    }

    if (showBottleLossDamageDialog) {
        BottleLossDamageFormDialog(
            bottleSizes = activeSizes,
            customers = customers.filter { it.active },
            inventory = inventory,
            customerAllocations = customerAllocations,
            onDismiss = { showBottleLossDamageDialog = false },
            onConfirmLoss = { source, customerId, sizeId, qty, remarks ->
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                viewModel.recordBottleLossOrDamage(
                    source = source,
                    bottleSizeId = sizeId,
                    quantity = qty,
                    date = today,
                    remarks = remarks,
                    customerId = customerId
                ) { success, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    if (success) showBottleLossDamageDialog = false
                }
            }
        )
    }

    if (showMaterialDamageDialog) {
        MaterialLossActionDialog(
            title = "Mark Material Damage",
            subtitle = "خراب یا ٹوٹے ہوئے سامان کا اندراج",
            confirmLabel = "Confirm Damage",
            accentColor = WarningOrange,
            materials = activeMaterials,
            onDismiss = { showMaterialDamageDialog = false },
            onConfirm = { matId, qty, remarks ->
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                viewModel.recordMaterialDamageOrMalfunction(
                    materialId = matId,
                    actionType = MaterialActionType.DAMAGE,
                    quantity = qty,
                    date = today,
                    remarks = remarks
                ) { success, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    if (success) showMaterialDamageDialog = false
                }
            }
        )
    }

    if (showMaterialMalfunctionDialog) {
        MaterialLossActionDialog(
            title = "Material Malfunction",
            subtitle = "ناکارہ یا خراب پرزہ جات کی رپورٹ",
            confirmLabel = "Confirm Malfunction",
            accentColor = ErrorRed,
            materials = activeMaterials,
            onDismiss = { showMaterialMalfunctionDialog = false },
            onConfirm = { matId, qty, remarks ->
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                viewModel.recordMaterialDamageOrMalfunction(
                    materialId = matId,
                    actionType = MaterialActionType.MALFUNCTION,
                    quantity = qty,
                    date = today,
                    remarks = remarks
                ) { success, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    if (success) showMaterialMalfunctionDialog = false
                }
            }
        )
    }

    // Edit Bottle Size Form (compact)
    sizeToEdit?.let { editing ->
        BottleSizeFormDialog(
            existingSize = editing,
            categories = allInventoryCategories,
            onDismiss = { sizeToEdit = null },
            onSave = { name, capacity, usageType, refillPrice, purchaseCost, deposit, uom, categoryName ->
                viewModel.updateBottleSizeDetails(
                    bottleSizeId = editing.id,
                    name = name,
                    capacityLitres = capacity,
                    usageType = usageType,
                    defaultRefillPrice = refillPrice,
                    purchaseCost = purchaseCost,
                    depositAmount = deposit,
                    uom = uom,
                    categoryName = categoryName
                ) { success, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    if (success) sizeToEdit = null
                }
            }
        )
    }

    // Delete Bottle Size Confirmation Dialog
    sizeToDelete?.let { size ->
        val inv = inventory.find { it.bottleSizeId == size.id }
        val plantStock = (inv?.atPlantFull ?: 0) + (inv?.atPlantEmpty ?: 0) + (inv?.inUse ?: 0)
        val heldCount = customerAllocations.filter { it.bottleSizeId == size.id }.sumOf { it.emptyHeld }

        AlertDialog(
            onDismissRequest = { sizeToDelete = null },
            containerColor = Color.White,
            titleContentColor = ErrorRed,
            textContentColor = TextPrimaryDark,
            title = {
                Text("Delete ${size.name}?", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = ErrorRed)
            },
            text = {
                if (heldCount > 0 || plantStock > 0) {
                    Text(
                        "Active stock: $plantStock at plant, $heldCount with customers. Clear stock first or use Admin Force Delete.",
                        color = ErrorRed,
                        fontSize = 11.sp
                    )
                } else {
                    Text(
                        "Delete or archive '${size.name}'? Historical orders remain safe.",
                        fontSize = 11.sp,
                        color = TextPrimaryDark
                    )
                }
            },
            confirmButton = {
                if (isBottleAdmin && (plantStock > 0 || heldCount > 0)) {
                    Button(
                        onClick = {
                            viewModel.forceDeleteBottleSize(size.id) { success, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                if (success) sizeToDelete = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White)
                    ) {
                        Text("Force Delete", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        enabled = plantStock == 0 && heldCount == 0,
                        onClick = {
                            viewModel.deleteOrArchiveBottleSize(size.id) { success, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                if (success) sizeToDelete = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White)
                    ) {
                        Text("Delete", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { sizeToDelete = null }) {
                    Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                }
            }
        )
    }

    // Edit Material Form (compact)
    materialToEdit?.let { mat ->
        EditMaterialDialog(
            material = mat,
            categories = allInventoryCategories,
            onDismiss = { materialToEdit = null },
            onSave = { updated ->
                viewModel.updateFactoryMaterial(updated) {
                    materialToEdit = null
                    Toast.makeText(context, "Item updated", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    // Material History Dialog
    materialForHistory?.let { mat ->
        val matHistory = materialTransactions.filter { it.materialId == mat.id }
        MaterialHistoryDialog(
            material = mat,
            transactions = matHistory,
            onDismiss = { materialForHistory = null }
        )
    }

    // Delete Material Confirmation Dialog
    materialToDelete?.let { mat ->
        AlertDialog(
            onDismissRequest = { materialToDelete = null },
            containerColor = Color.White,
            titleContentColor = ErrorRed,
            textContentColor = TextPrimaryDark,
            title = {
                Text("Delete ${mat.name}?", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = ErrorRed)
            },
            text = {
                if (mat.currentStock > 0.0) {
                    Text(
                        "Cannot delete: ${mat.currentStock} ${mat.uom} still in stock. Reduce stock to 0 first.",
                        color = ErrorRed,
                        fontSize = 11.sp
                    )
                } else {
                    Text(
                        "Delete or archive '${mat.name}'? Transaction history remains intact.",
                        fontSize = 11.sp,
                        color = TextPrimaryDark
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = mat.currentStock <= 0.0,
                    onClick = {
                        viewModel.deleteOrArchiveFactoryMaterial(mat.id) { success, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            if (success) materialToDelete = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White)
                ) {
                    Text("Delete", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { materialToDelete = null }) {
                    Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                }
            }
        )
    }
}

@Composable
private fun UnifiedStockActionTile(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = if (enabled) containerColor else Color(0xFFF1F5F9),
        modifier = modifier.height(56.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) contentColor else TextMuted,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (enabled) contentColor else TextMuted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

private data class StockPickerOption(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val bgColor: Color,
    val iconTint: Color,
    val enabled: Boolean,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
private fun StockDualOptionPickerDialog(
    title: String,
    subtitle: String,
    accentColor: Color,
    options: List<StockPickerOption>,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Compact Header
                Surface(
                    color = accentColor,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = subtitle,
                                fontSize = 9.5.sp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    options.forEach { opt ->
                        Surface(
                            onClick = opt.onClick,
                            enabled = opt.enabled,
                            shape = RoundedCornerShape(12.dp),
                            color = if (opt.enabled) Color(0xFFF8FAFC) else Color(0xFFF1F5F9),
                            border = BorderStroke(
                                1.dp,
                                if (opt.enabled) opt.iconTint.copy(alpha = 0.25f) else BorderLight
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(opt.testTag)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (opt.enabled) opt.bgColor else Color(0xFFE2E8F0)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = opt.icon,
                                        contentDescription = opt.title,
                                        tint = if (opt.enabled) opt.iconTint else TextMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = opt.title,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (opt.enabled) WaterNavyPrimary else TextMuted
                                    )
                                    Text(
                                        text = opt.subtitle,
                                        fontSize = 9.5.sp,
                                        color = if (opt.enabled) TextSecondaryDark else TextMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = if (opt.enabled) opt.iconTint else TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsibleLogHeader(
    title: String,
    subtitle: String,
    expanded: Boolean,
    showClear: Boolean,
    onToggle: () -> Unit,
    onClear: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.History, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = title,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.5.sp,
                        color = WaterNavyPrimary
                    )
                    Text(
                        text = subtitle,
                        fontSize = 9.sp,
                        color = TextSecondaryDark
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showClear) {
                    TextButton(
                        onClick = onClear,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear All", tint = ErrorRed, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("Clear", color = ErrorRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = WaterSkyLight,
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "Hide" else "Show",
                            tint = WaterNavyPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
