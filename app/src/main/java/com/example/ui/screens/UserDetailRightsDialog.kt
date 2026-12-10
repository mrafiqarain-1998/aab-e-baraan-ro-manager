package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.example.ui.theme.*

/**
 * Clean, smartly aligned Rights Dialog opened from "Rights" in the User Management tab.
 * Uses one unified pill-matrix style across Role Preset, See Other Users' Data
 * (View / Edit / Delete / Manage / Approve), Date Range Access, and Module Rights Matrix,
 * with zero duplicate permission switches.
 */
@Composable
fun UserDetailRightsDialog(
    account: UserAccount,
    currentUser: UserProfile,
    plantBranches: List<PlantBranch>,
    activePlantId: String,
    canEditRights: Boolean = true,
    onDismiss: () -> Unit,
    onSaveAccount: (UserAccount) -> Unit
) {
    val isProtectedAdmin = account.isSuperAdmin ||
        account.id == "user_admin_01" ||
        account.username.equals("admin", ignoreCase = true)
    val isSelf = account.id == currentUser.id && !currentUser.isSuperAdmin
    val isReadOnly = isProtectedAdmin || isSelf || !canEditRights

    var selectedRole by remember(account.id) { mutableStateOf(account.role) }
    val initialPerms = remember(account.id, account.permissions, account.role, isProtectedAdmin) {
        PermissionDefaults.normalizePermissions(account.permissions, account.role, isProtectedAdmin)
    }
    var customPerms by remember(account.id) { mutableStateOf(initialPerms) }

    val initialOtherDataActions = remember(account.id, account.otherUserDataActions, account.restrictToOwnDataOnly, account.role, isProtectedAdmin) {
        PermissionDefaults.resolveOtherUserDataActions(
            input = account.otherUserDataActions,
            restrictToOwnDataOnly = account.restrictToOwnDataOnly,
            role = account.role,
            isSuperAdmin = isProtectedAdmin
        ).toSet()
    }
    var otherUserDataActions by remember(account.id) { mutableStateOf(initialOtherDataActions) }
    var restrictToTodayOnly by remember(account.id) { mutableStateOf(account.restrictToTodayOnly) }

    val initialBranches = remember(account.id, account.assignedBranchIds, activePlantId) {
        account.assignedBranchIds.ifEmpty { listOf(activePlantId.ifBlank { PermissionDefaults.DEFAULT_PLANT_ID }) }.toSet()
    }
    var selectedBranches by remember(account.id) { mutableStateOf(initialBranches) }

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

    val hasChanges = !isReadOnly && (
        selectedRole != account.role ||
            customPerms != initialPerms ||
            otherUserDataActions != initialOtherDataActions ||
            restrictToTodayOnly != account.restrictToTodayOnly ||
            selectedBranches != initialBranches
        )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = WaterSkySurface,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .widthIn(max = 540.dp)
                .testTag("user_detail_rights_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 1. Compact Header Banner
                Surface(color = WaterNavyPrimary, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(avatarBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initialChar,
                                fontSize = 16.sp,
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
                                    text = "${account.name} • Rights",
                                    fontSize = 13.sp,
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
                                        fontSize = 7.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                            Text(
                                text = "@${account.username} • ${if (isProtectedAdmin) "Super Admin" else selectedRole.displayName}",
                                fontSize = 9.5.sp,
                                color = WaterCyanBright,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("close_user_rights_btn")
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

                // 2. Scrollable Unified Rights Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = WaterNavyPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column {
                                    Text(
                                        text = "Super Admin — Full Access Locked",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = WaterNavyPrimary
                                    )
                                    Text(
                                        text = "All modules, other users' data actions, reports, backups, and permissions are permanently enabled.",
                                        fontSize = 9.5.sp,
                                        color = TextSecondaryDark,
                                        lineHeight = 13.sp
                                    )
                                }
                            }
                        }
                    } else {
                        if (isSelf) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = WarningOrangeLight,
                                border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "You cannot modify your own permissions. Ask Super Admin to change your access.",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WarningOrange,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        // Role Preset + Data Visibility Switch Card
                        RoleAndDataAccessCard(
                            selectedRole = selectedRole,
                            canAssignAdmin = currentUser.isSuperAdmin || currentUser.role == UserRole.ADMIN,
                            enabled = !isReadOnly,
                            onRoleSelected = { role ->
                                selectedRole = role
                                customPerms = PermissionDefaults.defaultPermissionsForRole(role)
                                otherUserDataActions = when (role) {
                                    UserRole.ADMIN -> PermissionDefaults.ALL_OTHER_USER_DATA_ACTION_NAMES.toSet()
                                    UserRole.INCHARGE -> PermissionDefaults.ALL_OTHER_USER_DATA_ACTION_NAMES.toSet()
                                    UserRole.VIEW_ONLY -> setOf(PermissionAction.VIEW.name)
                                }
                            },
                            restrictToTodayOnly = restrictToTodayOnly,
                            onRestrictTodayOnlyChanged = { restrictToTodayOnly = it },
                            plantBranches = plantBranches,
                            selectedBranches = selectedBranches,
                            onToggleBranch = { bId ->
                                selectedBranches = if (bId in selectedBranches) {
                                    if (selectedBranches.size > 1) selectedBranches - bId else selectedBranches
                                } else {
                                    selectedBranches + bId
                                }
                            }
                        )

                        // Unified Module Rights Matrix (includes See Other Users' Data in identical matrix style)
                        UnifiedModuleRightsMatrixCard(
                            permissions = customPerms,
                            enabled = !isReadOnly,
                            onPermissionsChanged = { customPerms = it },
                            otherUserDataActions = otherUserDataActions,
                            onOtherUserDataActionsChanged = { otherUserDataActions = it },
                            isAdminRole = selectedRole == UserRole.ADMIN
                        )
                    }
                }

                // 3. Sticky Footer
                HorizontalDivider(color = BorderLight)
                Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Close", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                        }
                        if (!isReadOnly) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Button(
                                enabled = hasChanges,
                                onClick = {
                                    val branchList = selectedBranches.toList().ifEmpty {
                                        listOf(activePlantId.ifBlank { PermissionDefaults.DEFAULT_PLANT_ID })
                                    }
                                    val finalRole = selectedRole
                                    val finalPerms = if (finalRole == UserRole.ADMIN) {
                                        PermissionDefaults.fullAdminPermissions()
                                    } else {
                                        customPerms
                                    }
                                    val canSeeOthers = finalRole == UserRole.ADMIN || PermissionAction.VIEW.name in otherUserDataActions
                                    val finalOtherActions = if (finalRole == UserRole.ADMIN) {
                                        PermissionDefaults.ALL_OTHER_USER_DATA_ACTION_NAMES
                                    } else if (canSeeOthers) {
                                        PermissionDefaults.OTHER_USER_DATA_ACTIONS
                                            .map { it.name }
                                            .filter { it in otherUserDataActions }
                                    } else {
                                        emptyList()
                                    }
                                    onSaveAccount(
                                        account.copy(
                                            role = finalRole,
                                            isSuperAdmin = false,
                                            permissions = finalPerms,
                                            hasExplicitPermissions = true,
                                            assignedBranchIds = branchList,
                                            defaultBranchId = branchList.first(),
                                            restrictToOwnDataOnly = !canSeeOthers,
                                            restrictToTodayOnly = if (finalRole == UserRole.ADMIN) false else restrictToTodayOnly,
                                            otherUserDataActions = finalOtherActions
                                        )
                                    )
                                    onDismiss()
                                },
                                colors = waterPrimaryButtonColors(),
                                shape = RoundedCornerShape(9.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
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
}

/**
 * Compact Role Preset + Data Visibility Switch (All Data ⇄ Today Only) Card.
 * See Other Users' Data lives directly inside [UnifiedModuleRightsMatrixCard] in the exact same matrix style.
 */
@Composable
internal fun RoleAndDataAccessCard(
    selectedRole: UserRole,
    canAssignAdmin: Boolean = true,
    enabled: Boolean = true,
    onRoleSelected: (UserRole) -> Unit,
    restrictToTodayOnly: Boolean,
    onRestrictTodayOnlyChanged: (Boolean) -> Unit,
    plantBranches: List<PlantBranch> = emptyList(),
    selectedBranches: Set<String> = emptySet(),
    onToggleBranch: (String) -> Unit = {}
) {
    val isAdminRole = selectedRole == UserRole.ADMIN
    val todayOnlyEffective = restrictToTodayOnly && !isAdminRole

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, BorderLight),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("role_and_data_access_card")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Role & Data Visibility",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = WaterNavyPrimary
                    )
                    Text(
                        text = "عہدہ اور تاریخ کی حد منتخب کریں",
                        fontSize = 8.5.sp,
                        color = TextSecondaryDark
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (todayOnlyEffective) WarningOrangeLight else WaterSkyLight
                ) {
                    Text(
                        text = if (todayOnlyEffective) "Today Only" else "All Data",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (todayOnlyEffective) WarningOrange else WaterNavyPrimary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                    )
                }
            }

            // Sub-box 1: Role Preset
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(0.8.dp, WaterAqua.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Role Preset",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyDark
                        )
                        Text(
                            text = "عہدہ منتخب کریں",
                            fontSize = 8.5.sp,
                            color = TextSecondaryDark
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val roleOptions = buildList {
                            if (canAssignAdmin || selectedRole == UserRole.ADMIN) {
                                add(Triple(UserRole.ADMIN, "Admin", Icons.Default.AdminPanelSettings))
                            }
                            add(Triple(UserRole.INCHARGE, "Supervisor", Icons.Default.Engineering))
                            add(Triple(UserRole.VIEW_ONLY, "View-Only", Icons.Default.Visibility))
                        }
                        roleOptions.forEach { (role, label, icon) ->
                            val isSel = selectedRole == role
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = if (isSel) WaterNavyPrimary else Color.White,
                                border = if (isSel) null else BorderStroke(0.8.dp, BorderLight),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(30.dp)
                                    .clickable(enabled = enabled) { onRoleSelected(role) }
                                    .testTag("role_pill_${role.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (isSel) Color.White else WaterNavyPrimary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = label,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSel) Color.White else WaterNavyDark,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sub-box 2: Compact Data Visibility Switch (All Data ⇄ Today Only)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(
                    0.8.dp,
                    if (todayOnlyEffective) WarningOrange.copy(alpha = 0.5f) else BorderLight
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Data Visibility",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyDark
                        )
                        Text(
                            text = if (todayOnlyEffective) "صرف آج کا ڈیٹا نظر آئے گا" else "تمام تاریخوں کا ڈیٹا نظر آئے گا",
                            fontSize = 8.sp,
                            color = TextSecondaryDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "All Data",
                            fontSize = 8.5.sp,
                            fontWeight = if (!todayOnlyEffective) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (!todayOnlyEffective) WaterNavyPrimary else TextMuted,
                            maxLines = 1
                        )
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(
                                    when {
                                        !enabled || isAdminRole -> BorderLight
                                        todayOnlyEffective -> WarningOrange
                                        else -> WaterNavyPrimary
                                    }
                                )
                                .clickable(enabled = enabled && !isAdminRole) {
                                    onRestrictTodayOnlyChanged(!todayOnlyEffective)
                                }
                                .padding(2.dp)
                                .testTag("date_visibility_switch"),
                            contentAlignment = if (todayOnlyEffective) Alignment.CenterEnd else Alignment.CenterStart
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                        }
                        Text(
                            text = "Today Only",
                            fontSize = 8.5.sp,
                            fontWeight = if (todayOnlyEffective) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (todayOnlyEffective) WarningOrange else TextMuted,
                            maxLines = 1
                        )
                    }
                }
            }

            // Optional Multi-branch selector in the same pill style
            if (plantBranches.size > 1) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(0.8.dp, BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "Assigned Branches",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyDark
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            plantBranches.forEach { branch ->
                                val sel = branch.id in selectedBranches
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = if (sel) WaterNavyPrimary else Color.White,
                                    border = if (sel) null else BorderStroke(0.8.dp, BorderLight),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(27.dp)
                                        .clickable(enabled = enabled) { onToggleBranch(branch.id) }
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                        Text(
                                            text = branch.name,
                                            fontSize = 8.5.sp,
                                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (sel) Color.White else TextSecondaryDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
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

/**
 * Clean, smart-sized Module Rights Matrix card.
 * Includes "See Other Users' Data" as the first matrix row in the exact same pill-matrix style,
 * followed by all AppModule rows so every single right is controlled in one unified place.
 */
@Composable
internal fun UnifiedModuleRightsMatrixCard(
    permissions: Map<String, List<String>>,
    enabled: Boolean = true,
    onPermissionsChanged: (Map<String, List<String>>) -> Unit,
    otherUserDataActions: Set<String> = PermissionDefaults.ALL_OTHER_USER_DATA_ACTION_NAMES.toSet(),
    onOtherUserDataActionsChanged: ((Set<String>) -> Unit)? = null,
    isAdminRole: Boolean = false
) {
    val enabledCount = AppModule.entries.count { permissions[it.name].orEmpty().isNotEmpty() }
    val effectiveOtherActions = if (isAdminRole) {
        PermissionDefaults.ALL_OTHER_USER_DATA_ACTION_NAMES.toSet()
    } else {
        otherUserDataActions
    }
    val otherNone = effectiveOtherActions.isEmpty()
    val otherAll = effectiveOtherActions.size == PermissionDefaults.OTHER_USER_DATA_ACTIONS.size

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, BorderLight),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("module_rights_matrix_card")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Module Rights Matrix",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = WaterNavyPrimary
                    )
                    Text(
                        text = "$enabledCount / ${AppModule.entries.size} modules enabled",
                        fontSize = 8.5.sp,
                        color = TextSecondaryDark
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MatrixQuickPill(
                        label = "All",
                        selected = enabledCount == AppModule.entries.size && AppModule.entries.all {
                            permissions[it.name].orEmpty().size == PermissionAction.entries.size
                        } && (onOtherUserDataActionsChanged == null || otherAll),
                        activeColor = SuccessGreen,
                        enabled = enabled && !isAdminRole,
                        onClick = {
                            onPermissionsChanged(PermissionDefaults.fullAdminPermissions())
                            onOtherUserDataActionsChanged?.invoke(PermissionDefaults.ALL_OTHER_USER_DATA_ACTION_NAMES.toSet())
                        }
                    )
                    MatrixQuickPill(
                        label = "None",
                        selected = enabledCount == 0 && (onOtherUserDataActionsChanged == null || otherNone),
                        activeColor = ErrorRed,
                        enabled = enabled && !isAdminRole,
                        onClick = {
                            onPermissionsChanged(AppModule.entries.associate { it.name to emptyList() })
                            onOtherUserDataActionsChanged?.invoke(emptySet())
                        }
                    )
                }
            }

            val actionWeights = remember {
                mapOf(
                    PermissionAction.VIEW to 0.86f,
                    PermissionAction.ADD to 0.76f,
                    PermissionAction.EDIT to 0.78f,
                    PermissionAction.DELETE to 1.04f,
                    PermissionAction.MANAGE to 1.15f,
                    PermissionAction.APPROVE to 1.22f
                )
            }

            // Row 0: See Other Users' Data — styled identically inside Module Rights Matrix
            if (onOtherUserDataActionsChanged != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (otherNone) Color(0xFFFAFAFA) else Color(0xFFF8FAFC),
                    border = BorderStroke(
                        0.8.dp,
                        if (otherNone) WarningOrange.copy(alpha = 0.45f) else WaterAqua.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("other_user_data_matrix_box")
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            ) {
                                Text(
                                    text = "See Other Users' Data",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (otherNone) WarningOrange else WaterNavyDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (otherNone) WarningOrangeLight else SuccessGreenLight
                                ) {
                                    Text(
                                        text = if (otherNone) "Own Only" else "${effectiveOtherActions.size}/5",
                                        fontSize = 7.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (otherNone) WarningOrange else SuccessGreen,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            if (!isAdminRole) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    MatrixQuickPill(
                                        label = "All",
                                        selected = otherAll,
                                        activeColor = SuccessGreen,
                                        enabled = enabled,
                                        onClick = {
                                            onOtherUserDataActionsChanged(PermissionDefaults.ALL_OTHER_USER_DATA_ACTION_NAMES.toSet())
                                        }
                                    )
                                    MatrixQuickPill(
                                        label = "None",
                                        selected = otherNone,
                                        activeColor = ErrorRed,
                                        enabled = enabled,
                                        onClick = { onOtherUserDataActionsChanged(emptySet()) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            PermissionDefaults.OTHER_USER_DATA_ACTIONS.forEach { action ->
                                val checked = action.name in effectiveOtherActions
                                val chipColor = actionPillColor(action)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (checked) chipColor else Color.White,
                                    border = if (checked) null else BorderStroke(0.75.dp, BorderLight),
                                    modifier = Modifier
                                        .weight(actionWeights[action] ?: 1f)
                                        .height(25.dp)
                                        .clickable(enabled = enabled && !isAdminRole) {
                                            val next = when {
                                                checked && action == PermissionAction.VIEW -> emptySet()
                                                checked -> effectiveOtherActions - action.name
                                                else -> effectiveOtherActions + action.name + PermissionAction.VIEW.name
                                            }
                                            onOtherUserDataActionsChanged(next)
                                        }
                                        .testTag("other_data_pill_${action.name.lowercase()}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 1.dp)
                                    ) {
                                        Text(
                                            text = action.label,
                                            fontSize = 8.sp,
                                            fontWeight = if (checked) FontWeight.Bold else FontWeight.Medium,
                                            color = if (checked) Color.White else TextSecondaryDark,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AppModule.entries.forEach { module ->
                val actions = permissions[module.name].orEmpty().toSet()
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
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isOff) TextMuted else WaterNavyDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                MatrixQuickPill(
                                    label = "All",
                                    selected = isFull,
                                    activeColor = SuccessGreen,
                                    enabled = enabled,
                                    onClick = {
                                        val next = permissions.toMutableMap()
                                        next[module.name] = PermissionAction.entries.map { it.name }
                                        onPermissionsChanged(next)
                                    }
                                )
                                MatrixQuickPill(
                                    label = "None",
                                    selected = isOff,
                                    activeColor = ErrorRed,
                                    enabled = enabled,
                                    onClick = {
                                        val next = permissions.toMutableMap()
                                        next[module.name] = emptyList()
                                        onPermissionsChanged(next)
                                    }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            PermissionAction.entries.forEach { action ->
                                val checked = action.name in actions
                                val chipColor = actionPillColor(action)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (checked) chipColor else Color.White,
                                    border = if (checked) null else BorderStroke(0.75.dp, BorderLight),
                                    modifier = Modifier
                                        .weight(actionWeights[action] ?: 1f)
                                        .height(25.dp)
                                        .clickable(enabled = enabled) {
                                            val nextSet = when {
                                                checked && action == PermissionAction.VIEW -> emptySet()
                                                checked -> actions - action.name
                                                else -> actions + action.name + PermissionAction.VIEW.name
                                            }
                                            val updated = permissions.toMutableMap()
                                            updated[module.name] = nextSet.toList()
                                            onPermissionsChanged(updated)
                                        }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 1.dp)
                                    ) {
                                        Text(
                                            text = action.label,
                                            fontSize = 8.sp,
                                            fontWeight = if (checked) FontWeight.Bold else FontWeight.Medium,
                                            color = if (checked) Color.White else TextSecondaryDark,
                                            maxLines = 1,
                                            softWrap = false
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

private fun actionPillColor(action: PermissionAction): Color = when (action) {
    PermissionAction.DELETE -> ErrorRed
    PermissionAction.APPROVE -> SuccessGreen
    PermissionAction.MANAGE -> Color(0xFF5E35B1)
    else -> WaterNavyPrimary
}

@Composable
internal fun MatrixQuickPill(
    label: String,
    selected: Boolean,
    activeColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = if (selected) activeColor else Color.White,
        border = BorderStroke(0.75.dp, if (selected) activeColor else BorderLight),
        modifier = Modifier
            .height(22.dp)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 7.dp)
        ) {
            Text(
                text = label,
                fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (selected) Color.White else TextSecondaryDark,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
