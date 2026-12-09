package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.AppModule
import com.example.model.PermissionAction
import com.example.model.PermissionDefaults
import com.example.model.PlantBranch
import com.example.model.UserAccount
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.components.CompactFormTextField
import com.example.ui.theme.*

/**
 * Modern User Detail & Rights Dialog opened when tapping any user row in User & Permissions.
 * Shows user profile summary, quick account controls (Edit, Password, Mark Inactive/Active, Delete),
 * and a clean, categorized Rights & Permissions section directly underneath.
 */
@Composable
fun UserDetailRightsDialog(
    account: UserAccount,
    currentUser: UserProfile,
    plantBranches: List<PlantBranch>,
    activePlantId: String,
    onDismiss: () -> Unit,
    onSaveAccount: (UserAccount) -> Unit,
    onChangePassword: (UserAccount) -> Unit,
    onToggleActive: (UserAccount) -> Unit,
    onRequestDelete: (UserAccount) -> Unit
) {
    val isProtectedAdmin = account.isSuperAdmin ||
        account.id == "user_admin_01" ||
        account.username.equals("admin", ignoreCase = true)
    val isPrimaryOrSelf = isProtectedAdmin || account.id == currentUser.id

    var isEditingProfile by remember(account.id) { mutableStateOf(false) }
    var name by remember(account.id) { mutableStateOf(account.name) }
    var phone by remember(account.id) { mutableStateOf(account.phone) }
    var googleEmail by remember(account.id) { mutableStateOf(account.googleEmail) }
    var selectedRole by remember(account.id) { mutableStateOf(account.role) }
    var customPerms by remember(account.id) {
        mutableStateOf(PermissionDefaults.normalizePermissions(account.permissions, account.role, isProtectedAdmin))
    }
    var selectedBranches by remember(account.id) {
        mutableStateOf(
            account.assignedBranchIds.ifEmpty { listOf(activePlantId.ifBlank { PermissionDefaults.DEFAULT_PLANT_ID }) }.toSet()
        )
    }
    var restrictToOwnDataOnly by remember(account.id) { mutableStateOf(account.restrictToOwnDataOnly) }
    var restrictToTodayOnly by remember(account.id) { mutableStateOf(account.restrictToTodayOnly) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val initialChar = account.name.trim().firstOrNull()?.uppercaseChar()?.toString()
        ?: account.username.trim().firstOrNull()?.uppercaseChar()?.toString()
        ?: "U"
    val avatarBg = when {
        !account.active -> ErrorRedLight
        selectedRole == UserRole.ADMIN -> Color(0xFFE0F2FE)
        selectedRole == UserRole.INCHARGE -> Color(0xFFDCFCE7)
        else -> Color(0xFFEDE9FE)
    }
    val avatarFg = when {
        !account.active -> ErrorRed
        selectedRole == UserRole.ADMIN -> WaterNavyPrimary
        selectedRole == UserRole.INCHARGE -> SuccessGreen
        else -> Color(0xFF5B21B6)
    }

    val hasChanges = name.trim() != account.name ||
        phone.trim() != account.phone ||
        googleEmail.trim().lowercase() != account.googleEmail.trim().lowercase() ||
        selectedRole != account.role ||
        customPerms != PermissionDefaults.normalizePermissions(account.permissions, account.role, isProtectedAdmin) ||
        restrictToOwnDataOnly != account.restrictToOwnDataOnly ||
        restrictToTodayOnly != account.restrictToTodayOnly ||
        selectedBranches != account.assignedBranchIds.ifEmpty { listOf(activePlantId.ifBlank { PermissionDefaults.DEFAULT_PLANT_ID }) }.toSet()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = WaterSkySurface,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f)
                .widthIn(max = 520.dp)
                .testTag("user_detail_rights_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 1. Top Profile Header
                Surface(color = WaterNavyPrimary, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(avatarBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initialChar,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = avatarFg
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = name.ifBlank { account.name },
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = if (account.active) SuccessGreen else ErrorRed
                                ) {
                                    Text(
                                        text = if (account.active) "Active" else "Inactive",
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (googleEmail.isNotBlank()) googleEmail else "@${account.username} • ${account.phone.ifBlank { "No phone" }}",
                                fontSize = 10.sp,
                                color = WaterSkyLight,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "ID: @${account.username} • ${if (isProtectedAdmin) "Super Admin" else selectedRole.displayName}",
                                fontSize = 9.sp,
                                color = WaterCyanBright,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // 2. Scrollable Body: Quick Action Buttons + Profile Edit + Modern Rights Section
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Quick Account Actions Card (Edit, Password, Mark Inactive/Active, Delete)
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // Edit Info Toggle
                                OutlinedButton(
                                    onClick = { isEditingProfile = !isEditingProfile },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, WaterNavyPrimary.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .testTag("edit_user_btn_${account.username}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Profile", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary, maxLines = 1)
                                }

                                // Password
                                OutlinedButton(
                                    onClick = { onChangePassword(account) },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, WaterNavyPrimary.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .testTag("reset_password_btn_${account.username}")
                                ) {
                                    Icon(Icons.Default.LockReset, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Password", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary, maxLines = 1)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // Mark Inactive / Mark Active
                                FilledTonalButton(
                                    enabled = !isPrimaryOrSelf,
                                    onClick = { onToggleActive(account) },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = if (account.active) WarningOrangeLight else SuccessGreenLight,
                                        contentColor = if (account.active) WarningOrange else SuccessGreen
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .height(36.dp)
                                        .testTag("toggle_active_btn_${account.username}")
                                ) {
                                    Icon(
                                        imageVector = if (account.active) Icons.Default.PauseCircle else Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (account.active) "Mark Inactive" else "Mark Active",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                }

                                // Delete User
                                FilledTonalButton(
                                    enabled = !isPrimaryOrSelf,
                                    onClick = { onRequestDelete(account) },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = if (!isPrimaryOrSelf) ErrorRedLight else Color(0xFFF1F5F9),
                                        contentColor = if (!isPrimaryOrSelf) ErrorRed else TextMuted
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .height(36.dp)
                                        .testTag("delete_user_btn_${account.username}")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete User", modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Delete", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                }
                            }

                            if (isEditingProfile) {
                                HorizontalDivider(color = BorderLight)
                                CompactFormTextField(
                                    value = name,
                                    onValueChange = { name = it; errorMsg = null },
                                    label = "Full Name*",
                                    height = 38.dp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CompactFormTextField(
                                        value = phone,
                                        onValueChange = { phone = it },
                                        label = "Phone",
                                        height = 38.dp,
                                        modifier = Modifier.weight(0.95f)
                                    )
                                    CompactFormTextField(
                                        value = googleEmail,
                                        onValueChange = { googleEmail = it },
                                        label = "Email / Gmail",
                                        height = 38.dp,
                                        modifier = Modifier.weight(1.05f)
                                    )
                                }
                            }
                        }
                    }

                    // 3. Modern Rights & Permissions Section
                    if (isProtectedAdmin) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = WaterSkyLight,
                            border = BorderStroke(1.dp, WaterAqua.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(22.dp))
                                Column {
                                    Text("Super Admin — Full Access Locked", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = WaterNavyPrimary)
                                    Text(
                                        "All modules, approvals, reports, backups, and user controls are permanently enabled.",
                                        fontSize = 9.5.sp,
                                        color = TextSecondaryDark,
                                        lineHeight = 13.sp
                                    )
                                }
                            }
                        }
                    } else {
                        // Role Preset Selector Card
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, BorderLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Role & Quick Rights Preset", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = WaterNavyPrimary)
                                    Text("عہدہ منتخب کریں", fontSize = 9.sp, color = TextSecondaryDark)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        Triple(UserRole.ADMIN, "Admin", Icons.Default.AdminPanelSettings),
                                        Triple(UserRole.INCHARGE, "Supervisor", Icons.Default.Engineering),
                                        Triple(UserRole.VIEW_ONLY, "View-Only", Icons.Default.Visibility)
                                    ).forEach { (role, label, icon) ->
                                        val isSel = selectedRole == role
                                        Surface(
                                            shape = RoundedCornerShape(9.dp),
                                            color = if (isSel) WaterNavyPrimary else WaterSkySurface,
                                            border = BorderStroke(1.dp, if (isSel) WaterNavyPrimary else BorderLight),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(34.dp)
                                                .clickable {
                                                    selectedRole = role
                                                    customPerms = PermissionDefaults.defaultPermissionsForRole(role)
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = null,
                                                    tint = if (isSel) Color.White else WaterNavyPrimary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = label,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isSel) Color.White else WaterNavyDark,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }

                                // Quick Guardrail Switches
                                HorizontalDivider(color = BorderLight)
                                val canChangeRates = PermissionAction.EDIT.name in customPerms[AppModule.CUSTOMER_RATES.name].orEmpty()
                                val canAddStock = PermissionAction.ADD.name in customPerms[AppModule.BOTTLE_STOCK.name].orEmpty() ||
                                    PermissionAction.ADD.name in customPerms[AppModule.FACTORY_MATERIALS.name].orEmpty()
                                val canAddNewItems = PermissionAction.ADD.name in customPerms[AppModule.NEW_ITEMS.name].orEmpty()

                                ModernCompactRightRow(
                                    title = "Change Customer Rates",
                                    subtitle = "Edit customer bottle pricing",
                                    checked = canChangeRates,
                                    onCheckedChange = { allowed ->
                                        val next = customPerms.toMutableMap()
                                        next[AppModule.CUSTOMER_RATES.name] = if (allowed) {
                                            listOf(PermissionAction.VIEW.name, PermissionAction.ADD.name, PermissionAction.EDIT.name)
                                        } else listOf(PermissionAction.VIEW.name)
                                        customPerms = next
                                    }
                                )
                                ModernCompactRightRow(
                                    title = "Add Stock (Bottles & Materials)",
                                    subtitle = "Record new bottle or factory stock",
                                    checked = canAddStock,
                                    onCheckedChange = { allowed ->
                                        val next = customPerms.toMutableMap()
                                        val bSet = next[AppModule.BOTTLE_STOCK.name].orEmpty().toMutableSet()
                                        val mSet = next[AppModule.FACTORY_MATERIALS.name].orEmpty().toMutableSet()
                                        if (allowed) {
                                            bSet.addAll(listOf(PermissionAction.VIEW.name, PermissionAction.ADD.name))
                                            mSet.addAll(listOf(PermissionAction.VIEW.name, PermissionAction.ADD.name))
                                        } else {
                                            bSet.remove(PermissionAction.ADD.name)
                                            mSet.remove(PermissionAction.ADD.name)
                                        }
                                        next[AppModule.BOTTLE_STOCK.name] = bSet.toList()
                                        next[AppModule.FACTORY_MATERIALS.name] = mSet.toList()
                                        customPerms = next
                                    }
                                )
                                ModernCompactRightRow(
                                    title = "Add New Items & Sizes",
                                    subtitle = "Create bottle sizes, materials & categories",
                                    checked = canAddNewItems,
                                    onCheckedChange = { allowed ->
                                        val next = customPerms.toMutableMap()
                                        next[AppModule.NEW_ITEMS.name] = if (allowed) {
                                            listOf(PermissionAction.VIEW.name, PermissionAction.ADD.name, PermissionAction.EDIT.name)
                                        } else listOf(PermissionAction.VIEW.name)
                                        customPerms = next
                                    }
                                )
                                ModernCompactRightRow(
                                    title = "Own Data Only",
                                    subtitle = "Show only entries created by this user",
                                    checked = restrictToOwnDataOnly,
                                    isWarning = true,
                                    onCheckedChange = { restrictToOwnDataOnly = it }
                                )
                                ModernCompactRightRow(
                                    title = "Today Only Visibility",
                                    subtitle = "Hide past dates from this user",
                                    checked = restrictToTodayOnly,
                                    isWarning = true,
                                    onCheckedChange = { restrictToTodayOnly = it }
                                )
                            }
                        }

                        // Module-by-Module Rights Grid (Expanded & Clean)
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, BorderLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val enabledCount = AppModule.entries.count { customPerms[it.name].orEmpty().isNotEmpty() }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Module Rights Matrix", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = WaterNavyPrimary)
                                        Text(
                                            "$enabledCount / ${AppModule.entries.size} modules enabled",
                                            fontSize = 9.sp,
                                            color = TextSecondaryDark
                                        )
                                    }
                                    Surface(shape = RoundedCornerShape(6.dp), color = WaterSkyLight) {
                                        Text(
                                            text = "Tap pills to toggle",
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = WaterNavyPrimary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                AppModule.entries.forEach { module ->
                                    val actions = customPerms[module.name].orEmpty().toSet()
                                    val isOff = actions.isEmpty()
                                    val isFull = actions.size == PermissionAction.entries.size

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isOff) Color(0xFFFAFAFA) else Color(0xFFF8FAFC),
                                        border = BorderStroke(0.8.dp, if (isOff) BorderLight else WaterAqua.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = module.title,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isOff) TextMuted else WaterNavyDark,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Surface(
                                                        shape = RoundedCornerShape(5.dp),
                                                        color = if (isFull) SuccessGreen else Color.White,
                                                        border = BorderStroke(0.7.dp, if (isFull) SuccessGreen else BorderLight),
                                                        modifier = Modifier.clickable {
                                                            val next = customPerms.toMutableMap()
                                                            next[module.name] = PermissionAction.entries.map { it.name }
                                                            customPerms = next
                                                        }
                                                    ) {
                                                        Text(
                                                            "All",
                                                            fontSize = 8.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = if (isFull) Color.White else TextSecondaryDark,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(5.dp),
                                                        color = if (isOff) ErrorRed else Color.White,
                                                        border = BorderStroke(0.7.dp, if (isOff) ErrorRed else BorderLight),
                                                        modifier = Modifier.clickable {
                                                            val next = customPerms.toMutableMap()
                                                            next[module.name] = emptyList()
                                                            customPerms = next
                                                        }
                                                    ) {
                                                        Text(
                                                            "None",
                                                            fontSize = 8.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = if (isOff) Color.White else TextSecondaryDark,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                PermissionAction.entries.forEach { action ->
                                                    val checked = action.name in actions
                                                    val chipColor = when (action) {
                                                        PermissionAction.DELETE -> ErrorRed
                                                        PermissionAction.APPROVE -> SuccessGreen
                                                        PermissionAction.MANAGE -> Color(0xFF5E35B1)
                                                        else -> WaterNavyPrimary
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(7.dp),
                                                        color = if (checked) chipColor else Color.White,
                                                        border = if (checked) null else BorderStroke(0.8.dp, BorderLight),
                                                        modifier = Modifier
                                                            .height(26.dp)
                                                            .clickable {
                                                                val nextSet = when {
                                                                    checked && action == PermissionAction.VIEW -> emptySet()
                                                                    checked -> actions - action.name
                                                                    else -> actions + action.name + PermissionAction.VIEW.name
                                                                }
                                                                val updated = customPerms.toMutableMap()
                                                                updated[module.name] = nextSet.toList()
                                                                customPerms = updated
                                                            }
                                                    ) {
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier.padding(horizontal = 8.dp)
                                                        ) {
                                                            Text(
                                                                text = action.name.lowercase().replaceFirstChar { it.uppercase() },
                                                                fontSize = 8.5.sp,
                                                                fontWeight = if (checked) FontWeight.Bold else FontWeight.Medium,
                                                                color = if (checked) Color.White else TextSecondaryDark,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (errorMsg != null) {
                        Text(errorMsg!!, color = ErrorRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // 4. Sticky Footer
                HorizontalDivider(color = BorderLight)
                Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Close", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            enabled = hasChanges || isEditingProfile,
                            onClick = {
                                val cleanName = name.trim()
                                if (cleanName.isEmpty()) {
                                    errorMsg = "Full Name is required."
                                    return@Button
                                }
                                val branchList = selectedBranches.toList().ifEmpty {
                                    listOf(activePlantId.ifBlank { PermissionDefaults.DEFAULT_PLANT_ID })
                                }
                                val finalRole = if (isProtectedAdmin) UserRole.ADMIN else selectedRole
                                val finalPerms = if (isProtectedAdmin) PermissionDefaults.fullAdminPermissions() else customPerms
                                onSaveAccount(
                                    account.copy(
                                        name = cleanName,
                                        phone = phone.trim(),
                                        googleEmail = googleEmail.trim().lowercase(),
                                        role = finalRole,
                                        isSuperAdmin = isProtectedAdmin,
                                        permissions = finalPerms,
                                        hasExplicitPermissions = true,
                                        assignedBranchIds = branchList,
                                        defaultBranchId = branchList.first(),
                                        restrictToOwnDataOnly = if (isProtectedAdmin) false else restrictToOwnDataOnly,
                                        restrictToTodayOnly = if (isProtectedAdmin) false else restrictToTodayOnly
                                    )
                                )
                                onDismiss()
                            },
                            colors = waterPrimaryButtonColors(),
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier.testTag("save_user_detail_rights_btn")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Save Rights", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModernCompactRightRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    isWarning: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    val accent = if (isWarning) WarningOrange else SuccessGreen
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = WaterNavyDark)
            Text(subtitle, fontSize = 8.5.sp, color = TextSecondaryDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = BorderLight
            )
        )
    }
}
