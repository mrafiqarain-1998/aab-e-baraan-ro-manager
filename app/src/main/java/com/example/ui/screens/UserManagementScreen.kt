package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppModule
import com.example.model.PasswordResetRequest
import com.example.model.PermissionAction
import com.example.model.PermissionDefaults
import com.example.model.UserAccount
import com.example.model.UserRole
import com.example.ui.components.CompactFormTextField
import com.example.ui.components.MobileFormDialog
import com.example.ui.screens.stockcost.StaffManagementSubTab
import com.example.ui.theme.*
import com.example.util.AppHaptics
import com.example.viewmodel.WaterPlantViewModel

private enum class StaffAndUserSubTab(
    val title: String,
    val icon: ImageVector
) {
    USER_MANAGEMENT("User Management", Icons.Default.ManageAccounts),
    STAFF("Staff", Icons.Default.Badge)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserManagementScreen(
    viewModel: WaterPlantViewModel
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val canViewUsers = viewModel.hasPermission(AppModule.STAFF_MANAGEMENT, PermissionAction.VIEW)
    val canViewPlantStaff = viewModel.hasPermission(AppModule.PLANT_STAFF, PermissionAction.VIEW)

    val visibleTabs = remember(canViewUsers, canViewPlantStaff) {
        buildList {
            if (canViewUsers) add(StaffAndUserSubTab.USER_MANAGEMENT)
            if (canViewPlantStaff) add(StaffAndUserSubTab.STAFF)
        }
    }
    var activeTab by remember(visibleTabs) {
        mutableStateOf(visibleTabs.firstOrNull() ?: StaffAndUserSubTab.USER_MANAGEMENT)
    }
    LaunchedEffect(visibleTabs) {
        if (visibleTabs.isNotEmpty() && activeTab !in visibleTabs) {
            activeTab = visibleTabs.first()
        }
    }

    if (visibleTabs.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(WaterSkySurface)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "You do not have permission to view Users or Staff.",
                color = TextSecondaryDark,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WaterSkySurface)
    ) {
        if (visibleTabs.size > 1) {
            // 2-Tab Bar: 1- User Management | 2- Staff
            Surface(
                color = WaterNavyPrimary,
                modifier = Modifier.fillMaxWidth()
            ) {
                val selectedIdx = visibleTabs.indexOf(activeTab).coerceAtLeast(0)
                TabRow(
                    selectedTabIndex = selectedIdx,
                    containerColor = WaterNavyPrimary,
                    contentColor = Color.White,
                    indicator = { tabPositions ->
                        if (selectedIdx < tabPositions.size) {
                            TabRowDefaults.SecondaryIndicator(
                                Modifier.tabIndicatorOffset(tabPositions[selectedIdx]),
                                color = WaterMint,
                                height = 2.5.dp
                            )
                        }
                    },
                    divider = {}
                ) {
                    visibleTabs.forEach { tab ->
                        val isSelected = activeTab == tab
                        Tab(
                            selected = isSelected,
                            onClick = { activeTab = tab },
                            modifier = Modifier
                                .height(42.dp)
                                .testTag("staff_user_tab_${tab.name.lowercase()}"),
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = null,
                                        tint = if (isSelected) WaterMint else Color.White.copy(alpha = 0.8f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = tab.title,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.85f),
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
        ) {
            when (activeTab) {
                StaffAndUserSubTab.USER_MANAGEMENT -> {
                    UserAccountsSubTab(viewModel = viewModel)
                }
                StaffAndUserSubTab.STAFF -> {
                    val canManagePlantStaff = viewModel.hasPermission(AppModule.PLANT_STAFF, PermissionAction.MANAGE) ||
                        currentUser.isSuperAdmin || currentUser.role == UserRole.ADMIN
                    StaffManagementSubTab(
                        viewModel = viewModel,
                        isAdmin = canManagePlantStaff
                    )
                }
            }
        }
    }
}

@Composable
private fun UserAccountsSubTab(
    viewModel: WaterPlantViewModel
) {
    val context = LocalContext.current
    val view = LocalView.current
    val currentUser by viewModel.currentUser.collectAsState()
    val userAccounts by viewModel.userAccounts.collectAsState()
    val passwordResetRequests by viewModel.passwordResetRequests.collectAsState()
    val plantBranches by viewModel.plantBranches.collectAsState()
    val activePlantId by viewModel.activePlantId.collectAsState()

    val canAddUsers = viewModel.hasPermission(AppModule.STAFF_MANAGEMENT, PermissionAction.ADD) ||
        viewModel.hasPermission(AppModule.STAFF_MANAGEMENT, PermissionAction.MANAGE)
    val canEditUsers = viewModel.hasPermission(AppModule.STAFF_MANAGEMENT, PermissionAction.EDIT) ||
        viewModel.hasPermission(AppModule.STAFF_MANAGEMENT, PermissionAction.MANAGE)
    val canDeleteUsers = viewModel.hasPermission(AppModule.STAFF_MANAGEMENT, PermissionAction.DELETE)

    var showCreateDialog by remember { mutableStateOf(false) }
    var showChangeOwnPwdDialog by remember { mutableStateOf(false) }
    var selectedAccountForRights by remember { mutableStateOf<UserAccount?>(null) }
    var accountToEditProfile by remember { mutableStateOf<UserAccount?>(null) }
    var accountToChangePassword by remember { mutableStateOf<UserAccount?>(null) }
    var accountToToggleActive by remember { mutableStateOf<UserAccount?>(null) }
    var accountToDelete by remember { mutableStateOf<UserAccount?>(null) }
    var requestToResolve by remember { mutableStateOf<PasswordResetRequest?>(null) }

    val activeCount = userAccounts.count { it.active }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(WaterSkySurface)
            .testTag("user_management_sub_tab"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // User Control Banner + Change My Password button
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = WaterNavyPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "User ID & Password Control",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "یوزر اکاؤنٹس، پاس ورڈ تبدیلی، ایکٹو/ان ایکٹو اور اختیارات کنٹرول",
                                color = WaterSkyLight,
                                fontSize = 10.sp,
                                lineHeight = 13.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            Icons.Default.Security,
                            contentDescription = null,
                            tint = WaterCyanBright,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = WaterNavyDark.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Signed in: ${currentUser.name}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "@${currentUser.username} • ${currentUser.role.displayName}",
                                    color = WaterCyanBright,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }

                            FilledTonalButton(
                                onClick = { showChangeOwnPwdDialog = true },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = WaterAqua,
                                    contentColor = WaterNavyPrimary
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .testTag("change_own_password_btn")
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "My Password",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pending Password Reset Requests
        val pendingRequests = passwordResetRequests.filter { !it.isResolved }
        if (pendingRequests.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = WarningOrangeLight),
                    border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.LockReset,
                                    contentDescription = null,
                                    tint = WarningOrange,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Pending Password Resets (${pendingRequests.size})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    color = WarningOrange
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = WarningOrange.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = "Action Needed",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WarningOrange,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        pendingRequests.forEach { req ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${req.fullName} (@${req.username})",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = WaterNavyPrimary
                                        )
                                        Text(
                                            text = "${req.role.displayName} • ${req.requestTime}",
                                            fontSize = 9.5.sp,
                                            color = TextSecondaryDark
                                        )
                                    }

                                    Button(
                                        onClick = { requestToResolve = req },
                                        colors = waterPrimaryButtonColors(),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("Reset", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // User Accounts Heading + Add User Button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "User Accounts (${userAccounts.size})",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.5.sp,
                        color = WaterNavyDark
                    )
                    Text(
                        text = "$activeCount Active • ${userAccounts.size - activeCount} Inactive",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondaryDark
                    )
                }

                if (canAddUsers) {
                    Button(
                        onClick = { showCreateDialog = true },
                        colors = waterPrimaryButtonColors(),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .testTag("add_user_button")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Add User",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Clean Structured User Table (S# | Initial | Name + Email | Role | Status | 3-Dots)
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, BorderLight),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("users_table_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Table Header Bar
                    Surface(
                        color = WaterNavyPrimary.copy(alpha = 0.07f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "S#",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyPrimary,
                                modifier = Modifier.width(24.dp)
                            )
                            Text(
                                text = "User & Email",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Role",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyPrimary,
                                modifier = Modifier.width(64.dp)
                            )
                            Text(
                                text = "Status",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyPrimary,
                                modifier = Modifier.width(52.dp)
                            )
                            Spacer(modifier = Modifier.width(28.dp))
                        }
                    }

                    HorizontalDivider(color = BorderLight)

                    userAccounts.forEachIndexed { index, acc ->
                        val isProtectedAdmin = acc.isSuperAdmin ||
                            acc.id == "user_admin_01" ||
                            acc.username.equals("admin", ignoreCase = true)
                        val isPrimaryOrSelf = isProtectedAdmin || acc.id == currentUser.id
                        val canEditThisProfile = canEditUsers && (!isProtectedAdmin || currentUser.isSuperAdmin) &&
                            (acc.id != currentUser.id || currentUser.isSuperAdmin)
                        val canChangeThisPassword = canEditUsers && (!isProtectedAdmin || currentUser.isSuperAdmin)
                        var showRowMenu by remember(acc.id) { mutableStateOf(false) }

                        val initialLetter = acc.name.trim().firstOrNull()?.uppercaseChar()?.toString()
                            ?: acc.username.trim().firstOrNull()?.uppercaseChar()?.toString()
                            ?: "U"
                        val circleBg = when {
                            !acc.active -> ErrorRedLight
                            isProtectedAdmin || acc.role == UserRole.ADMIN -> Color(0xFFE0F2FE)
                            acc.role == UserRole.INCHARGE -> Color(0xFFDCFCE7)
                            else -> Color(0xFFEDE9FE)
                        }
                        val circleFg = when {
                            !acc.active -> ErrorRed
                            isProtectedAdmin || acc.role == UserRole.ADMIN -> WaterNavyPrimary
                            acc.role == UserRole.INCHARGE -> SuccessGreen
                            else -> Color(0xFF5B21B6)
                        }
                        val shortRole = when {
                            isProtectedAdmin -> "S.Admin"
                            acc.role == UserRole.ADMIN -> "Admin"
                            acc.role == UserRole.INCHARGE -> "Supervisor"
                            else -> "Viewer"
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (acc.active) Color.White else Color(0xFFFEF2F2).copy(alpha = 0.35f))
                                .clickable { selectedAccountForRights = acc }
                                .padding(horizontal = 10.dp, vertical = 9.dp)
                                .testTag("user_row_${acc.username}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 1. S#
                            Text(
                                text = "${index + 1}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondaryDark,
                                modifier = Modifier.width(22.dp)
                            )

                            // 2. Small Initial Circle (First letter of user's name)
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(circleBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initialLetter,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = circleFg
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            // 3. Name + Email stacked neatly
                            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                Text(
                                    text = acc.name,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (acc.active) WaterNavyDark else TextSecondaryDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = acc.googleEmail.ifBlank { "@${acc.username}" },
                                    fontSize = 9.sp,
                                    color = TextSecondaryDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // 4. Role Badge
                            Box(modifier = Modifier.width(64.dp), contentAlignment = Alignment.CenterStart) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = circleBg
                                ) {
                                    Text(
                                        text = shortRole,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = circleFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                                    )
                                }
                            }

                            // 5. Status Pill
                            Box(modifier = Modifier.width(52.dp), contentAlignment = Alignment.CenterStart) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (acc.active) SuccessGreenLight else ErrorRedLight
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(if (acc.active) SuccessGreen else ErrorRed)
                                        )
                                        Text(
                                            text = if (acc.active) "Active" else "Off",
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (acc.active) SuccessGreen else ErrorRed,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            // 6. Action 3-Dots Menu
                            Box(modifier = Modifier.width(28.dp), contentAlignment = Alignment.CenterEnd) {
                                IconButton(
                                    onClick = { showRowMenu = true },
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("user_action_btn_${acc.username}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "User Actions",
                                        tint = WaterNavyPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showRowMenu,
                                    onDismissRequest = { showRowMenu = false },
                                    containerColor = Color.White
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Rights", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary) },
                                        leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            showRowMenu = false
                                            selectedAccountForRights = acc
                                        }
                                    )
                                    if (canEditThisProfile) {
                                        DropdownMenuItem(
                                            text = { Text("Edit Profile", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = WaterBlueDeep) },
                                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = WaterBlueDeep, modifier = Modifier.size(16.dp)) },
                                            onClick = {
                                                showRowMenu = false
                                                accountToEditProfile = acc
                                            }
                                        )
                                    }
                                    if (canChangeThisPassword) {
                                        DropdownMenuItem(
                                            text = { Text("Change Password", fontSize = 11.sp, color = TextPrimaryDark) },
                                            leadingIcon = { Icon(Icons.Default.LockReset, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(16.dp)) },
                                            onClick = {
                                                showRowMenu = false
                                                accountToChangePassword = acc
                                            }
                                        )
                                    }
                                    if (!isPrimaryOrSelf && (canEditUsers || canDeleteUsers)) {
                                        HorizontalDivider(color = BorderLight.copy(alpha = 0.7f))
                                        if (canEditUsers) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        if (acc.active) "Mark Inactive" else "Mark Active",
                                                        fontSize = 11.sp,
                                                        color = if (acc.active) WarningOrange else SuccessGreen,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        if (acc.active) Icons.Default.PauseCircle else Icons.Default.CheckCircle,
                                                        contentDescription = null,
                                                        tint = if (acc.active) WarningOrange else SuccessGreen,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                onClick = {
                                                    showRowMenu = false
                                                    accountToToggleActive = acc
                                                }
                                            )
                                        }
                                        if (canDeleteUsers) {
                                            DropdownMenuItem(
                                                text = { Text("Delete", fontSize = 11.sp, color = ErrorRed, fontWeight = FontWeight.Bold) },
                                                leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(16.dp)) },
                                                onClick = {
                                                    showRowMenu = false
                                                    accountToDelete = acc
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (index < userAccounts.lastIndex) {
                            HorizontalDivider(color = BorderLight.copy(alpha = 0.65f), thickness = 0.6.dp)
                        }
                    }
                }
            }
        }
    }

    // 0. Unified User Rights Dialog (opened on row tap or 3-dots -> "Rights")
    selectedAccountForRights?.let { clickedAcc ->
        val liveAcc = userAccounts.find { it.id == clickedAcc.id } ?: clickedAcc
        UserDetailRightsDialog(
            account = liveAcc,
            currentUser = currentUser,
            plantBranches = plantBranches,
            activePlantId = activePlantId,
            canEditRights = canEditUsers,
            onDismiss = { selectedAccountForRights = null },
            onSaveAccount = { updated ->
                AppHaptics.performSave(view)
                viewModel.updateUserAccount(updated)
                Toast.makeText(context, "Rights updated for ${updated.name}", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // 1. Create User Account Dialog (with collapsible Assign Rights button)
    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var username by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var googleEmail by remember { mutableStateOf("") }
        var selectedRole by remember { mutableStateOf(UserRole.INCHARGE) }
        var customPerms by remember { mutableStateOf(PermissionDefaults.defaultPermissionsForRole(UserRole.INCHARGE)) }
        var otherUserDataActions by remember { mutableStateOf(PermissionDefaults.ALL_OTHER_USER_DATA_ACTION_NAMES.toSet()) }
        var selectedBranches by remember { mutableStateOf(setOf(activePlantId.ifBlank { PermissionDefaults.DEFAULT_PLANT_ID })) }
        var restrictToTodayOnly by remember { mutableStateOf(false) }
        var showAssignRights by remember { mutableStateOf(false) }
        var errorMsg by remember { mutableStateOf<String?>(null) }

        val hasUnsaved = name.isNotBlank() || username.isNotBlank() || password.isNotBlank() || phone.isNotBlank() || googleEmail.isNotBlank()

        MobileFormDialog(
            title = "Create User Account",
            subtitle = "نیا یوزر اکاؤنٹ، پاس ورڈ اور اختیارات سیٹ کریں",
            hasUnsavedChanges = hasUnsaved,
            onDismiss = { showCreateDialog = false },
            footerContent = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                }
                Button(
                    onClick = {
                        val cleanName = name.trim()
                        val cleanUser = username.trim().removePrefix("@").trim().lowercase()
                        val cleanPass = password.trim()
                        val cleanEmail = googleEmail.trim().lowercase()
                        if (cleanName.isEmpty() || cleanUser.isEmpty() || cleanPass.isEmpty()) {
                            errorMsg = "Name, Username, and Password are required."
                            return@Button
                        }
                        if (cleanPass.length < 6) {
                            errorMsg = "Password must be at least 6 characters."
                            return@Button
                        }
                        if (userAccounts.any { it.username.trim().removePrefix("@").trim().equals(cleanUser, ignoreCase = true) }) {
                            errorMsg = "Username '@$cleanUser' already exists."
                            return@Button
                        }
                        val branchList = selectedBranches.toList().ifEmpty { listOf(activePlantId.ifBlank { PermissionDefaults.DEFAULT_PLANT_ID }) }
                        val canSeeOthers = selectedRole == UserRole.ADMIN || PermissionAction.VIEW.name in otherUserDataActions
                        val finalOtherActions = if (selectedRole == UserRole.ADMIN) {
                            PermissionDefaults.ALL_OTHER_USER_DATA_ACTION_NAMES
                        } else if (canSeeOthers) {
                            PermissionDefaults.OTHER_USER_DATA_ACTIONS.map { it.name }.filter { it in otherUserDataActions }
                        } else {
                            emptyList()
                        }
                        AppHaptics.performSave(view)
                        viewModel.createUserAccount(
                            UserAccount(
                                name = cleanName,
                                username = cleanUser,
                                password = cleanPass,
                                phone = phone.trim(),
                                googleEmail = cleanEmail,
                                role = selectedRole,
                                permissions = if (selectedRole == UserRole.ADMIN) PermissionDefaults.fullAdminPermissions() else customPerms,
                                hasExplicitPermissions = true,
                                assignedBranchIds = branchList,
                                defaultBranchId = branchList.first(),
                                active = true,
                                restrictToOwnDataOnly = !canSeeOthers,
                                restrictToTodayOnly = if (selectedRole == UserRole.ADMIN) false else restrictToTodayOnly,
                                otherUserDataActions = finalOtherActions
                            )
                        )
                        showCreateDialog = false
                    },
                    colors = waterPrimaryButtonColors(),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("create_user_submit_btn")
                ) {
                    Text("Create User", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        ) {
            CompactFormTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                label = "User Full Name*",
                placeholder = "e.g. Muhammad Rashid",
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactFormTextField(
                    value = username,
                    onValueChange = { username = it; errorMsg = null },
                    label = "Username / Login ID*",
                    placeholder = "e.g. rashid1",
                    modifier = Modifier.weight(1f)
                )
                CompactFormTextField(
                    value = password,
                    onValueChange = { password = it; errorMsg = null },
                    label = "Password* (min 6)",
                    placeholder = "••••••",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactFormTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = "Mobile Phone",
                    placeholder = "03XX-XXXXXXX",
                    modifier = Modifier.weight(0.95f)
                )
                CompactFormTextField(
                    value = googleEmail,
                    onValueChange = { googleEmail = it },
                    label = "User Gmail (Optional)",
                    placeholder = "name@gmail.com",
                    modifier = Modifier.weight(1.05f)
                )
            }
            Text(
                text = "یوزر بغیر جی میل کے صرف یوزر نیم اور پاس ورڈ سے بھی لاگ ان کر سکتا ہے۔",
                fontSize = 9.sp,
                color = WaterBlueMedium
            )

            // Collapsible "Assign Rights" button — closed by default until tapped
            val enabledModulesCount = AppModule.entries.count { customPerms[it.name].orEmpty().isNotEmpty() }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (showAssignRights) WaterNavyPrimary else WaterSkyLight,
                border = BorderStroke(1.dp, if (showAssignRights) WaterNavyPrimary else WaterAqua.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAssignRights = !showAssignRights }
                    .testTag("toggle_assign_rights_btn")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = null,
                            tint = if (showAssignRights) WaterMint else WaterNavyPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Assign Rights",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (showAssignRights) Color.White else WaterNavyPrimary
                            )
                            Text(
                                text = "${selectedRole.displayName} • $enabledModulesCount/${AppModule.entries.size} modules",
                                fontSize = 8.5.sp,
                                color = if (showAssignRights) WaterSkyLight else TextSecondaryDark
                            )
                        }
                    }
                    Icon(
                        imageVector = if (showAssignRights) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (showAssignRights) "Hide Assign Rights" else "Show Assign Rights",
                        tint = if (showAssignRights) Color.White else WaterNavyPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = showAssignRights,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoleAndDataAccessCard(
                        selectedRole = selectedRole,
                        canAssignAdmin = currentUser.isSuperAdmin || currentUser.role == UserRole.ADMIN,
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

                    UnifiedModuleRightsMatrixCard(
                        permissions = customPerms,
                        onPermissionsChanged = { customPerms = it },
                        otherUserDataActions = otherUserDataActions,
                        onOtherUserDataActionsChanged = { otherUserDataActions = it },
                        isAdminRole = selectedRole == UserRole.ADMIN
                    )
                }
            }

            if (errorMsg != null) {
                Text(errorMsg!!, color = ErrorRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    // 2. Edit User Profile Dialog (all user profile fields editable cleanly)
    accountToEditProfile?.let { targetAcc ->
        val isPrimaryAdmin = targetAcc.isSuperAdmin || targetAcc.id == "user_admin_01" || targetAcc.username.equals("admin", ignoreCase = true)
        var name by remember(targetAcc.id) { mutableStateOf(targetAcc.name) }
        var username by remember(targetAcc.id) { mutableStateOf(targetAcc.username) }
        var phone by remember(targetAcc.id) { mutableStateOf(targetAcc.phone) }
        var googleEmail by remember(targetAcc.id) { mutableStateOf(targetAcc.googleEmail) }
        var selectedRole by remember(targetAcc.id) { mutableStateOf(targetAcc.role) }
        var selectedBranches by remember(targetAcc.id) {
            mutableStateOf(targetAcc.assignedBranchIds.ifEmpty { listOf(activePlantId.ifBlank { PermissionDefaults.DEFAULT_PLANT_ID }) }.toSet())
        }
        var editError by remember { mutableStateOf<String?>(null) }

        val hasUnsaved = name.trim() != targetAcc.name ||
            username.trim().lowercase() != targetAcc.username.trim().lowercase() ||
            phone.trim() != targetAcc.phone ||
            googleEmail.trim().lowercase() != targetAcc.googleEmail.trim().lowercase() ||
            selectedRole != targetAcc.role ||
            selectedBranches != targetAcc.assignedBranchIds.ifEmpty { listOf(activePlantId.ifBlank { PermissionDefaults.DEFAULT_PLANT_ID }) }.toSet()

        MobileFormDialog(
            title = "Edit User Profile",
            subtitle = "یوزر کا نام، لاگ ان آئی ڈی، فون، ای میل اور عہدہ تبدیل کریں",
            hasUnsavedChanges = hasUnsaved,
            onDismiss = { accountToEditProfile = null },
            footerContent = {
                TextButton(onClick = { accountToEditProfile = null }) {
                    Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                }
                Button(
                    onClick = {
                        val cleanName = name.trim()
                        val cleanUser = if (isPrimaryAdmin) targetAcc.username else username.trim().removePrefix("@").trim().lowercase()
                        val cleanEmail = googleEmail.trim().lowercase()
                        when {
                            cleanName.isEmpty() -> {
                                editError = "User Full Name is required."
                                return@Button
                            }
                            cleanUser.isEmpty() -> {
                                editError = "Username / Login ID is required."
                                return@Button
                            }
                            !isPrimaryAdmin && userAccounts.any {
                                it.id != targetAcc.id && it.username.trim().removePrefix("@").trim().equals(cleanUser, ignoreCase = true)
                            } -> {
                                editError = "Username '@$cleanUser' is already taken."
                                return@Button
                            }
                        }
                        val branchList = selectedBranches.toList().ifEmpty { listOf(activePlantId.ifBlank { PermissionDefaults.DEFAULT_PLANT_ID }) }
                        val finalRole = if (isPrimaryAdmin) UserRole.ADMIN else selectedRole
                        val finalPerms = when {
                            isPrimaryAdmin || finalRole == UserRole.ADMIN -> PermissionDefaults.fullAdminPermissions()
                            finalRole != targetAcc.role -> PermissionDefaults.defaultPermissionsForRole(finalRole)
                            else -> targetAcc.permissions
                        }
                        AppHaptics.performSave(view)
                        viewModel.updateUserAccount(
                            targetAcc.copy(
                                name = cleanName,
                                username = cleanUser,
                                phone = phone.trim(),
                                googleEmail = cleanEmail,
                                role = finalRole,
                                isSuperAdmin = isPrimaryAdmin,
                                permissions = finalPerms,
                                hasExplicitPermissions = true,
                                assignedBranchIds = branchList,
                                defaultBranchId = branchList.first()
                            )
                        )
                        Toast.makeText(context, "Profile updated for $cleanName", Toast.LENGTH_SHORT).show()
                        accountToEditProfile = null
                    },
                    colors = waterPrimaryButtonColors(),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("save_edit_user_profile_btn")
                ) {
                    Text("Save Profile", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        ) {
            CompactFormTextField(
                value = name,
                onValueChange = { name = it; editError = null },
                label = "User Full Name*",
                placeholder = "Full Name",
                modifier = Modifier.fillMaxWidth()
            )
            CompactFormTextField(
                value = username,
                onValueChange = { if (!isPrimaryAdmin) { username = it; editError = null } },
                label = if (isPrimaryAdmin) "Username / Login ID (Locked for Super Admin)" else "Username / Login ID*",
                placeholder = "e.g. rashid1",
                readOnly = isPrimaryAdmin,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactFormTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = "Mobile Phone",
                    placeholder = "03XX-XXXXXXX",
                    modifier = Modifier.weight(0.95f)
                )
                CompactFormTextField(
                    value = googleEmail,
                    onValueChange = { googleEmail = it },
                    label = "Email / Gmail",
                    placeholder = "user@gmail.com",
                    modifier = Modifier.weight(1.05f)
                )
            }

            if (isPrimaryAdmin) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = WaterSkyLight,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Super Admin role and full access are permanently protected.",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyPrimary,
                        modifier = Modifier.padding(9.dp)
                    )
                }
            } else {
                Text(
                    text = "Role (عہدہ):",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = WaterNavyPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val roleOptions = buildList {
                        if (currentUser.isSuperAdmin || currentUser.role == UserRole.ADMIN || selectedRole == UserRole.ADMIN) {
                            add(Triple(UserRole.ADMIN, "Admin", Icons.Default.AdminPanelSettings))
                        }
                        add(Triple(UserRole.INCHARGE, "Supervisor", Icons.Default.Engineering))
                        add(Triple(UserRole.VIEW_ONLY, "View-Only", Icons.Default.Visibility))
                    }
                    roleOptions.forEach { (role, label, icon) ->
                        val isSel = selectedRole == role
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = if (isSel) WaterNavyPrimary else WaterSkySurface,
                            border = BorderStroke(0.8.dp, if (isSel) WaterNavyPrimary else BorderLight),
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .clickable { selectedRole = role }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(icon, contentDescription = null, tint = if (isSel) Color.White else WaterNavyPrimary, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (isSel) Color.White else WaterNavyDark, maxLines = 1)
                            }
                        }
                    }
                }

                if (plantBranches.size > 1) {
                    Text(
                        text = "Assigned Branches:",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        plantBranches.forEach { branch ->
                            val sel = branch.id in selectedBranches
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = if (sel) WaterNavyPrimary else WaterSkySurface,
                                border = BorderStroke(0.8.dp, if (sel) WaterNavyPrimary else BorderLight),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(28.dp)
                                    .clickable {
                                        selectedBranches = if (sel) {
                                            if (selectedBranches.size > 1) selectedBranches - branch.id else selectedBranches
                                        } else {
                                            selectedBranches + branch.id
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                    Text(branch.name, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else WaterNavyDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            if (editError != null) {
                Text(editError!!, color = ErrorRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    // 3. Change Password for Any User Account
    accountToChangePassword?.let { targetAcc ->
        var newPassword by remember { mutableStateOf("") }
        var confirmPassword by remember { mutableStateOf("") }
        var showPwd by remember { mutableStateOf(false) }
        var resetError by remember { mutableStateOf<String?>(null) }

        MobileFormDialog(
            title = "Change Password",
            subtitle = "${targetAcc.name} (@${targetAcc.username})",
            hasUnsavedChanges = newPassword.isNotBlank() || confirmPassword.isNotBlank(),
            onDismiss = { accountToChangePassword = null },
            footerContent = {
                TextButton(onClick = { accountToChangePassword = null }) {
                    Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                }
                Button(
                    onClick = {
                        val cleanNew = newPassword.trim()
                        val cleanConfirm = confirmPassword.trim()
                        when {
                            cleanNew.length < 6 -> resetError = "Password must be at least 6 characters"
                            cleanNew != cleanConfirm -> resetError = "Passwords do not match"
                            else -> {
                                AppHaptics.performSave(view)
                                viewModel.resetUserPassword(targetAcc.id, cleanNew)
                                Toast.makeText(context, "Password changed for @${targetAcc.username}", Toast.LENGTH_SHORT).show()
                                accountToChangePassword = null
                            }
                        }
                    },
                    colors = waterPrimaryButtonColors(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Save Password", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        ) {
            Text(
                text = "Role: ${targetAcc.role.displayName}",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextSecondaryDark
            )
            OutlinedTextField(
                value = newPassword,
                onValueChange = { newPassword = it; resetError = null },
                label = { Text("New Password*", fontSize = 10.5.sp) },
                trailingIcon = {
                    IconButton(onClick = { showPwd = !showPwd }) {
                        Icon(if (showPwd) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = "Toggle visibility")
                    }
                },
                visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it; resetError = null },
                label = { Text("Confirm New Password*", fontSize = 10.5.sp) },
                visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (resetError != null) {
                Text(resetError!!, color = ErrorRed, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    // 4. Change Own Password Dialog
    if (showChangeOwnPwdDialog) {
        var currentPwd by remember { mutableStateOf("") }
        var newPwd by remember { mutableStateOf("") }
        var confirmPwd by remember { mutableStateOf("") }
        var showPwd by remember { mutableStateOf(false) }
        var errorMsg by remember { mutableStateOf<String?>(null) }

        MobileFormDialog(
            title = "Change My Password",
            subtitle = "اپنا موجودہ پاس ورڈ تبدیل کریں",
            hasUnsavedChanges = currentPwd.isNotBlank() || newPwd.isNotBlank() || confirmPwd.isNotBlank(),
            onDismiss = { showChangeOwnPwdDialog = false },
            footerContent = {
                TextButton(onClick = { showChangeOwnPwdDialog = false }) {
                    Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                }
                Button(
                    onClick = {
                        when {
                            currentPwd.isBlank() || newPwd.isBlank() -> errorMsg = "All fields are required"
                            newPwd.trim().length < 6 -> errorMsg = "New password must be at least 6 characters"
                            newPwd != confirmPwd -> errorMsg = "New passwords do not match"
                            else -> {
                                viewModel.changeOwnPassword(currentPwd, newPwd) { success, msg ->
                                    if (success) {
                                        AppHaptics.performSave(view)
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        showChangeOwnPwdDialog = false
                                    } else {
                                        errorMsg = msg
                                    }
                                }
                            }
                        }
                    },
                    colors = waterPrimaryButtonColors(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Update Password", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        ) {
            OutlinedTextField(
                value = currentPwd,
                onValueChange = { currentPwd = it; errorMsg = null },
                label = { Text("Current Password*", fontSize = 10.5.sp) },
                visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = newPwd,
                onValueChange = { newPwd = it; errorMsg = null },
                label = { Text("New Password*", fontSize = 10.5.sp) },
                trailingIcon = {
                    IconButton(onClick = { showPwd = !showPwd }) {
                        Icon(if (showPwd) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = "Toggle visibility")
                    }
                },
                visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = confirmPwd,
                onValueChange = { confirmPwd = it; errorMsg = null },
                label = { Text("Confirm New Password*", fontSize = 10.5.sp) },
                visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (errorMsg != null) {
                Text(errorMsg!!, color = ErrorRed, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    // 5. Confirmation Dialog for Mark Inactive / Mark Active
    accountToToggleActive?.let { targetAcc ->
        val willDeactivate = targetAcc.active
        AlertDialog(
            onDismissRequest = { accountToToggleActive = null },
            containerColor = Color.White,
            titleContentColor = if (willDeactivate) WarningOrange else SuccessGreen,
            textContentColor = TextPrimaryDark,
            title = {
                Text(
                    text = if (willDeactivate) "Mark User Inactive?" else "Mark User Active?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = if (willDeactivate) WarningOrange else SuccessGreen
                )
            },
            text = {
                Text(
                    text = if (willDeactivate) {
                        "Deactivate '${targetAcc.name}' (@${targetAcc.username})? They will be blocked from signing in until reactivated.\nکیا آپ اس یوزر کو ان ایکٹو کرنا چاہتے ہیں؟"
                    } else {
                        "Reactivate '${targetAcc.name}' (@${targetAcc.username}) so they can sign in again?\nکیا آپ اس یوزر کو دوبارہ ایکٹو کرنا چاہتے ہیں؟"
                    },
                    fontSize = 11.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        AppHaptics.performSave(view)
                        viewModel.toggleUserAccountActive(targetAcc.id) { _, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                        accountToToggleActive = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (willDeactivate) WarningOrange else SuccessGreen,
                        contentColor = Color.White
                    )
                ) {
                    Text(if (willDeactivate) "Mark Inactive" else "Mark Active", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { accountToToggleActive = null }) {
                    Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                }
            }
        )
    }

    // 6. Confirmation Dialog for Delete User Account
    accountToDelete?.let { targetAcc ->
        AlertDialog(
            onDismissRequest = { accountToDelete = null },
            containerColor = Color.White,
            titleContentColor = ErrorRed,
            textContentColor = TextPrimaryDark,
            title = {
                Text("Delete User Account?", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = ErrorRed)
            },
            text = {
                Text(
                    "Permanently remove '${targetAcc.name}' (@${targetAcc.username})? They will no longer be able to sign in.\nکیا آپ یہ یوزر اکاؤنٹ حذف کرنا چاہتے ہیں؟",
                    fontSize = 11.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        AppHaptics.performDelete(view)
                        viewModel.deleteUserAccount(targetAcc.id) { _, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                        accountToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White)
                ) {
                    Text("Delete", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { accountToDelete = null }) {
                    Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                }
            }
        )
    }

    // 7. Resolve Pending Password Reset Request Dialog
    requestToResolve?.let { req ->
        var inputPass by remember { mutableStateOf("123456") }

        MobileFormDialog(
            title = "Approve Password Reset",
            subtitle = "${req.fullName} (@${req.username})",
            hasUnsavedChanges = inputPass != "123456",
            onDismiss = { requestToResolve = null },
            footerContent = {
                TextButton(onClick = { requestToResolve = null }) {
                    Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                }
                Button(
                    onClick = {
                        val pass = if (inputPass.isBlank()) "123456" else inputPass.trim()
                        AppHaptics.performSave(view)
                        viewModel.resolvePasswordReset(req.id, pass)
                        requestToResolve = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Approve & Save", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        ) {
            Text(
                text = "Request Time: ${req.requestTime}",
                fontSize = 10.sp,
                color = TextSecondaryDark
            )
            OutlinedTextField(
                value = inputPass,
                onValueChange = { inputPass = it },
                label = { Text("Set New Password (نیا پاس ورڈ)*", fontSize = 10.5.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
