package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppUpdateChecker
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.WaterPlantViewModel

enum class SettingsSubTab(val label: String, val urduLabel: String, val icon: ImageVector) {
    AI("AI", "ذہین AI", Icons.Default.AutoAwesome),
    USERS("Users", "عملہ", Icons.Default.AdminPanelSettings),
    BACKUP("Backup", "بیک اپ", Icons.Default.Backup),
    SYNC("Sync", "سنک", Icons.Default.CloudDone),
    GENERAL("General", "عمومی", Icons.Default.Tune)
}

private enum class SettingsPage(val title: String, val subtitle: String = "") {
    HOME("Settings", "App preferences & controls"),
    AI_MENU("AI Engine & Smart Audit", "Hybrid offline + online monitoring"),
    AI_MASTER("Master Controls & Mode", "AI Engine & Smart Audit"),
    AI_ROLES("AI Roles & Visual Alerts", "AI Engine & Smart Audit"),
    AI_THRESHOLDS("Thresholds & Reminders", "AI Engine & Smart Audit"),
    AI_RULES("AI Learning & Custom Rules", "AI Engine & Smart Audit"),
    VOICE_TYPING("Voice & Smart Typing", "Pakistani male voice & spell check"),
    GESTURES("Gestures & Swipe Shortcuts", "Delivery & expense card swipes"),
    NOTIFICATIONS_UPDATES("Notifications & Updates", "Alerts & automatic app updates"),
    SYNC("Cloud Sync & App Updates", "Real-time cloud sync & APK updates"),
    BACKUP("Backup & Excel Export", "Export filtered Excel & restore"),
    USERS("Staff & User Permission", "User accounts, plant staff & access rights"),
    PLANT_ADMIN("Plant Administration", "Bottle rates, audit log & approvals")
}

@Composable
fun SettingsScreen(
    viewModel: WaterPlantViewModel,
    initialSubTab: SettingsSubTab? = null,
    settingsNavNonce: Int = 0,
    tabReselectCounter: Int = 0,
    canManageStaff: Boolean,
    canManageBackup: Boolean,
    canViewAudit: Boolean,
    canManageSizes: Boolean,
    canAccessApprovals: Boolean,
    onOpenAiInsights: () -> Unit,
    onNavigateToAuditHistory: () -> Unit,
    onNavigateToBottleSizes: () -> Unit,
    onNavigateToApprovals: () -> Unit
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val isAdmin = currentUser.isSuperAdmin || currentUser.role == UserRole.ADMIN
    val aiSettings by viewModel.aiSettings.collectAsState()
    val aiAlerts by viewModel.allAiAlerts.collectAsState()
    val gestureSettings by viewModel.gestureSettings.collectAsState()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    val isDeviceOnline by viewModel.isDeviceOnline.collectAsState()
    val availableAppUpdate by viewModel.availableAppUpdate.collectAsState()

    fun resolveInitialStack(tab: SettingsSubTab?): List<SettingsPage> = when (tab) {
        SettingsSubTab.AI -> if (isAdmin) listOf(SettingsPage.HOME, SettingsPage.AI_MENU) else listOf(SettingsPage.HOME)
        SettingsSubTab.USERS -> if (canManageStaff) listOf(SettingsPage.HOME, SettingsPage.USERS) else listOf(SettingsPage.HOME)
        SettingsSubTab.BACKUP -> if (canManageBackup) listOf(SettingsPage.HOME, SettingsPage.BACKUP) else listOf(SettingsPage.HOME)
        SettingsSubTab.SYNC -> listOf(SettingsPage.HOME, SettingsPage.SYNC)
        SettingsSubTab.GENERAL, null -> listOf(SettingsPage.HOME)
    }

    var pageStack by remember(initialSubTab, settingsNavNonce, isAdmin, canManageStaff, canManageBackup) {
        mutableStateOf(resolveInitialStack(initialSubTab))
    }
    val currentPage = pageStack.lastOrNull() ?: SettingsPage.HOME
    val homeScrollState = rememberScrollState()

    fun pushPage(page: SettingsPage) {
        if (currentPage != page) {
            pageStack = pageStack + page
        }
    }

    fun popPage() {
        if (pageStack.size > 1) {
            pageStack = pageStack.dropLast(1)
        }
    }

    LaunchedEffect(tabReselectCounter) {
        if (tabReselectCounter > 0) {
            pageStack = listOf(SettingsPage.HOME)
            homeScrollState.animateScrollTo(0)
        }
    }

    BackHandler(enabled = pageStack.size > 1) {
        popPage()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WaterSkySurface)
    ) {
        // Android Mobile Settings Sub-Page Header Bar (shown on Level 1 & Level 2)
        if (currentPage != SettingsPage.HOME) {
            Surface(
                color = Color.White,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { popPage() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_subpage_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Settings",
                            tint = WaterNavyPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = currentPage.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = WaterNavyDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (currentPage.subtitle.isNotBlank()) {
                            Text(
                                text = currentPage.subtitle,
                                fontSize = 10.sp,
                                color = TextSecondaryDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (currentPage) {
                SettingsPage.HOME -> {
                    val hasPlantAdminTools = canManageSizes || canViewAudit || canAccessApprovals
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(homeScrollState)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Signed-in Profile Header (Android Settings Account Card)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            shadowElevation = 1.dp,
                            border = BorderStroke(0.6.dp, BorderLight.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_profile_header")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(WaterNavyPrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = currentUser.name.trim().take(1).uppercase().ifBlank { "A" },
                                        color = Color.White,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = currentUser.name.ifBlank { "Account" },
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = WaterNavyDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${currentUser.role.displayName} • ${if (isDeviceOnline) "Online" else "Offline"}",
                                        fontSize = 10.5.sp,
                                        color = TextSecondaryDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SuccessGreenLight
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VerifiedUser,
                                            contentDescription = "Verified",
                                            tint = SuccessGreen,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "Active",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = SuccessGreen
                                        )
                                    }
                                }
                            }
                        }

                        // Group 1: Smart Controls & Experience
                        AndroidSettingsGroupLabel("Smart Controls & Experience")
                        AndroidSettingsGroupCard {
                            if (isAdmin) {
                                AndroidSettingsRow(
                                    icon = Icons.Default.AutoAwesome,
                                    iconBgColor = Color(0xFFE0E7FF),
                                    iconTint = Color(0xFF4F46E5),
                                    title = "AI Engine & Smart Audit",
                                    subtitle = if (aiSettings.enabled)
                                        "Active • ${aiSettings.mode.labelEn} • ${aiAlerts.size} alerts"
                                    else
                                        "Off • Tap to configure",
                                    onClick = { pushPage(SettingsPage.AI_MENU) },
                                    testTag = "settings_row_ai"
                                )
                                AndroidSettingsRowDivider()
                            }
                            AndroidSettingsRow(
                                icon = Icons.Default.RecordVoiceOver,
                                iconBgColor = Color(0xFFE0F2FE),
                                iconTint = Color(0xFF0284C7),
                                title = "Voice & Smart Typing",
                                subtitle = "Voice ${if (gestureSettings.voiceConfirmationEnabled) "ON" else "OFF"} • Spell check ${if (gestureSettings.spellCheckEnabled) "ON" else "OFF"}",
                                onClick = { pushPage(SettingsPage.VOICE_TYPING) },
                                testTag = "settings_row_voice_typing"
                            )
                            AndroidSettingsRowDivider()
                            AndroidSettingsRow(
                                icon = Icons.Default.Swipe,
                                iconBgColor = Color(0xFFF3E8FF),
                                iconTint = Color(0xFF7C3AED),
                                title = "Gestures & Swipe Shortcuts",
                                subtitle = "Delivery & Expense card swipe actions",
                                onClick = { pushPage(SettingsPage.GESTURES) },
                                testTag = "settings_row_gestures"
                            )
                            AndroidSettingsRowDivider()
                            AndroidSettingsRow(
                                icon = Icons.Default.NotificationsActive,
                                iconBgColor = Color(0xFFFEF3C7),
                                iconTint = Color(0xFFD97706),
                                title = "Notifications & App Updates",
                                subtitle = "${if (notificationsEnabled) "Alerts ON" else "Alerts OFF"} • Auto-update: ${gestureSettings.autoUpdateSchedule.label}",
                                badgeText = if (availableAppUpdate != null) "NEW" else null,
                                onClick = { pushPage(SettingsPage.NOTIFICATIONS_UPDATES) },
                                testTag = "settings_row_notifications_updates"
                            )
                        }

                        // Group 2: Cloud Sync & Data
                        AndroidSettingsGroupLabel("Cloud Sync & Data")
                        AndroidSettingsGroupCard {
                            AndroidSettingsRow(
                                icon = Icons.Default.CloudDone,
                                iconBgColor = Color(0xFFDCFCE7),
                                iconTint = Color(0xFF15803D),
                                title = "Cloud Sync & APK Updates",
                                subtitle = if (isDeviceOnline) "Connected • Real-time sync & release check" else "Offline • Changes queued locally",
                                onClick = { pushPage(SettingsPage.SYNC) },
                                testTag = "settings_row_sync"
                            )
                            if (canManageBackup) {
                                AndroidSettingsRowDivider()
                                AndroidSettingsRow(
                                    icon = Icons.Default.Backup,
                                    iconBgColor = Color(0xFFDBEAFE),
                                    iconTint = Color(0xFF1D4ED8),
                                    title = "Backup & Excel Export",
                                    subtitle = "Date-filtered Excel workbook & restore",
                                    onClick = { pushPage(SettingsPage.BACKUP) },
                                    testTag = "settings_row_backup"
                                )
                            }
                        }

                        // Group 3: Team & Administration
                        if (canManageStaff || hasPlantAdminTools) {
                            AndroidSettingsGroupLabel("Team & Administration")
                            AndroidSettingsGroupCard {
                                if (canManageStaff) {
                                    AndroidSettingsRow(
                                        icon = Icons.Default.ManageAccounts,
                                        iconBgColor = Color(0xFFE0F2FE),
                                        iconTint = WaterNavyPrimary,
                                        title = "Staff & User Permission",
                                        subtitle = "User accounts, plant staff & access rights",
                                        onClick = { pushPage(SettingsPage.USERS) },
                                        testTag = "settings_row_users"
                                    )
                                    if (hasPlantAdminTools) {
                                        AndroidSettingsRowDivider()
                                    }
                                }
                                if (hasPlantAdminTools) {
                                    AndroidSettingsRow(
                                        icon = Icons.Default.AdminPanelSettings,
                                        iconBgColor = Color(0xFFFEE2E2),
                                        iconTint = Color(0xFFDC2626),
                                        title = "Plant Administration",
                                        subtitle = "Bottle rates, audit log & admin approvals",
                                        onClick = { pushPage(SettingsPage.PLANT_ADMIN) },
                                        testTag = "settings_row_plant_admin"
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }

                SettingsPage.AI_MENU -> {
                    AiSettingsMenuPage(
                        viewModel = viewModel,
                        onOpenAiInsights = onOpenAiInsights,
                        onOpenMaster = { pushPage(SettingsPage.AI_MASTER) },
                        onOpenRoles = { pushPage(SettingsPage.AI_ROLES) },
                        onOpenThresholds = { pushPage(SettingsPage.AI_THRESHOLDS) },
                        onOpenRules = { pushPage(SettingsPage.AI_RULES) }
                    )
                }

                SettingsPage.AI_MASTER -> AiMasterSettingsPage(viewModel = viewModel)
                SettingsPage.AI_ROLES -> AiRolesSettingsPage(viewModel = viewModel)
                SettingsPage.AI_THRESHOLDS -> AiThresholdsSettingsPage(viewModel = viewModel)
                SettingsPage.AI_RULES -> AiRulesSettingsPage(viewModel = viewModel)
                SettingsPage.VOICE_TYPING -> VoiceAndTypingSettingsPage(viewModel = viewModel)
                SettingsPage.GESTURES -> GestureShortcutsSettingsPage(viewModel = viewModel)
                SettingsPage.NOTIFICATIONS_UPDATES -> NotificationsAndUpdatesSettingsPage(viewModel = viewModel)
                SettingsPage.SYNC -> SyncAndUpdatesScreen(viewModel = viewModel)
                SettingsPage.BACKUP -> BackupRestoreScreen(viewModel = viewModel)
                SettingsPage.USERS -> UserManagementScreen(viewModel = viewModel)
                SettingsPage.PLANT_ADMIN -> {
                    PlantAdministrationSettingsPage(
                        canManageSizes = canManageSizes,
                        canViewAudit = canViewAudit,
                        canAccessApprovals = canAccessApprovals,
                        onNavigateToBottleSizes = onNavigateToBottleSizes,
                        onNavigateToAuditHistory = onNavigateToAuditHistory,
                        onNavigateToApprovals = onNavigateToApprovals
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceAndTypingSettingsPage(viewModel: WaterPlantViewModel) {
    val gestureSettings by viewModel.gestureSettings.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsSectionCard(title = "Voice Confirmation (Pakistani Male)", icon = Icons.Default.RecordVoiceOver) {
            ToggleRowItem(
                title = "Voice Confirmation",
                subtitle = "Payment, delivery, expense aur customer save honay par Pakistani mardana awaaz mein tasdeeq bolay ga",
                checked = gestureSettings.voiceConfirmationEnabled,
                onCheckedChange = { enabled ->
                    viewModel.updateGestureSettings { it.copy(voiceConfirmationEnabled = enabled) }
                },
                testTag = "settings_voice_confirmation_toggle"
            )
            HorizontalDivider(color = BorderLight)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (gestureSettings.voiceConfirmationEnabled) "Status: ON (آن ہے)" else "Status: OFF (بند ہے)",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (gestureSettings.voiceConfirmationEnabled) SuccessGreen else TextMuted
                )
                OutlinedButton(
                    onClick = { viewModel.testVoiceConfirmation() },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, WaterAqua),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("settings_test_voice_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = "Test Voice",
                        tint = WaterNavyPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Test Voice",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyPrimary
                    )
                }
            }
        }

        SettingsSectionCard(title = "Spell Check & Smart Suggestions", icon = Icons.Default.Spellcheck) {
            ToggleRowItem(
                title = "Spell Check & Word Suggestions",
                subtitle = "Typing ke dauran ghalat alfaz highlight karein aur sahi lafz ki suggestion chips dikhayein",
                checked = gestureSettings.spellCheckEnabled,
                onCheckedChange = { enabled ->
                    viewModel.updateGestureSettings { it.copy(spellCheckEnabled = enabled) }
                },
                testTag = "settings_spell_check_toggle"
            )
        }
    }
}

@Composable
private fun NotificationsAndUpdatesSettingsPage(viewModel: WaterPlantViewModel) {
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    val gestureSettings by viewModel.gestureSettings.collectAsState()
    val lastUpdateCheckMillis by viewModel.lastUpdateCheckMillis.collectAsState()
    val isCheckingAppUpdate by viewModel.isCheckingAppUpdate.collectAsState()
    val availableAppUpdate by viewModel.availableAppUpdate.collectAsState()
    val isDeviceOnline by viewModel.isDeviceOnline.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsSectionCard(title = "Notifications", icon = Icons.Default.Notifications) {
            ToggleRowItem(
                title = "Transaction Notifications",
                subtitle = if (notificationsEnabled) "Notifications are ON (نوٹیفکیشنز آن ہیں)" else "Notifications are OFF (نوٹیفکیشنز بند ہیں)",
                checked = notificationsEnabled,
                onCheckedChange = { viewModel.setNotificationsEnabled(it) },
                testTag = "settings_notifications_toggle"
            )
        }

        SettingsSectionCard(title = "Auto App Update Check", icon = Icons.Default.SystemUpdate) {
            Text(
                text = "Nayi update aane par baghair click kiye screen par khud banner show ho. Schedule chunein:",
                fontSize = 10.sp,
                color = TextSecondaryDark,
                lineHeight = 14.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AutoUpdateSchedule.entries.forEach { option ->
                    val selected = gestureSettings.autoUpdateSchedule == option
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) WaterNavyPrimary else WaterSkySurface,
                        border = BorderStroke(
                            1.dp,
                            if (selected) WaterNavyPrimary else BorderLight
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { viewModel.setAutoUpdateSchedule(option) }
                            .testTag("settings_auto_update_${option.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = option.label,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (selected) Color.White else WaterNavyDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = option.urduLabel,
                                fontSize = 8.sp,
                                color = if (selected) Color.White.copy(alpha = 0.85f) else TextSecondaryDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = BorderLight)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (availableAppUpdate != null) {
                            "Update Ready: v${availableAppUpdate!!.versionName.ifBlank { availableAppUpdate!!.versionCode.toString() }}"
                        } else {
                            "Last checked: ${AppUpdateChecker.formatLastCheckedLabel(lastUpdateCheckMillis)}"
                        },
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (availableAppUpdate != null) SuccessGreen else TextSecondaryDark
                    )
                    Text(
                        text = if (gestureSettings.autoUpdateSchedule == AutoUpdateSchedule.OFF) {
                            "Manual mode (auto-check band hai)"
                        } else {
                            "Auto-check: ${gestureSettings.autoUpdateSchedule.label}"
                        },
                        fontSize = 9.5.sp,
                        color = TextMuted
                    )
                }
                OutlinedButton(
                    enabled = !isCheckingAppUpdate && isDeviceOnline,
                    onClick = { viewModel.checkForAppUpdate(force = true) },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, WaterAqua),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("settings_check_update_now_btn")
                ) {
                    if (isCheckingAppUpdate) {
                        CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = WaterNavyPrimary)
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Check Update Now",
                            tint = WaterNavyPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isCheckingAppUpdate) "Checking..." else "Check Now",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun GestureShortcutsSettingsPage(viewModel: WaterPlantViewModel) {
    val gestureSettings by viewModel.gestureSettings.collectAsState()
    var activeSwipePicker by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsSectionCard(title = "Swipe & Gesture Shortcuts", icon = Icons.Default.Swipe) {
            Text(
                text = "Choose quick actions when swiping Delivery or Expense cards left/right. Long-press any card for all actions or multi-select.",
                fontSize = 10.sp,
                color = TextSecondaryDark,
                lineHeight = 14.sp
            )

            Text(
                text = "Delivery Cards",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = WaterNavyPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SwipeShortcutSelectorTile(
                    directionLabel = "Swipe Right →",
                    selectedAction = gestureSettings.deliverySwipeRight,
                    onClick = { activeSwipePicker = "DELIVERY_RIGHT" },
                    testTag = "settings_delivery_swipe_right",
                    modifier = Modifier.weight(1f)
                )
                SwipeShortcutSelectorTile(
                    directionLabel = "← Swipe Left",
                    selectedAction = gestureSettings.deliverySwipeLeft,
                    onClick = { activeSwipePicker = "DELIVERY_LEFT" },
                    testTag = "settings_delivery_swipe_left",
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = BorderLight)

            Text(
                text = "Expense Cards",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = WaterNavyPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SwipeShortcutSelectorTile(
                    directionLabel = "Swipe Right →",
                    selectedAction = gestureSettings.expenseSwipeRight,
                    onClick = { activeSwipePicker = "EXPENSE_RIGHT" },
                    testTag = "settings_expense_swipe_right",
                    modifier = Modifier.weight(1f)
                )
                SwipeShortcutSelectorTile(
                    directionLabel = "← Swipe Left",
                    selectedAction = gestureSettings.expenseSwipeLeft,
                    onClick = { activeSwipePicker = "EXPENSE_LEFT" },
                    testTag = "settings_expense_swipe_left",
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = BorderLight)

            ToggleRowItem(
                title = "Haptic Touch Feedback",
                subtitle = "Subtle vibration on swipe, long-press & selection",
                checked = gestureSettings.hapticFeedbackEnabled,
                onCheckedChange = { enabled ->
                    viewModel.updateGestureSettings { it.copy(hapticFeedbackEnabled = enabled) }
                },
                testTag = "settings_haptic_toggle"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        val defaults = GestureShortcutSettings()
                        viewModel.updateGestureSettings { cur ->
                            cur.copy(
                                deliverySwipeRight = defaults.deliverySwipeRight,
                                deliverySwipeLeft = defaults.deliverySwipeLeft,
                                expenseSwipeRight = defaults.expenseSwipeRight,
                                expenseSwipeLeft = defaults.expenseSwipeLeft,
                                hapticFeedbackEnabled = defaults.hapticFeedbackEnabled
                            )
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("settings_reset_gestures_btn")
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp), tint = WaterNavyPrimary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset Defaults", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary)
                }
            }
        }
    }

    if (activeSwipePicker != null) {
        val pickerKey = activeSwipePicker!!
        val (pickerTitle, options, currentSelected) = when (pickerKey) {
            "DELIVERY_RIGHT" -> Triple("Delivery • Swipe Right →", SwipeShortcutAction.deliveryOptions(), gestureSettings.deliverySwipeRight)
            "DELIVERY_LEFT" -> Triple("Delivery • ← Swipe Left", SwipeShortcutAction.deliveryOptions(), gestureSettings.deliverySwipeLeft)
            "EXPENSE_RIGHT" -> Triple("Expense • Swipe Right →", SwipeShortcutAction.expenseOptions(), gestureSettings.expenseSwipeRight)
            else -> Triple("Expense • ← Swipe Left", SwipeShortcutAction.expenseOptions(), gestureSettings.expenseSwipeLeft)
        }
        AlertDialog(
            onDismissRequest = { activeSwipePicker = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(pickerTitle, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = WaterNavyDark)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { option ->
                        val isChosen = option == currentSelected
                        val accent = swipeActionColor(option)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isChosen) accent.copy(alpha = 0.14f) else Color(0xFFF8FAFC),
                            border = BorderStroke(
                                width = if (isChosen) 1.5.dp else 1.dp,
                                color = if (isChosen) accent else BorderLight
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.updateGestureSettings { cur ->
                                        when (pickerKey) {
                                            "DELIVERY_RIGHT" -> cur.copy(deliverySwipeRight = option)
                                            "DELIVERY_LEFT" -> cur.copy(deliverySwipeLeft = option)
                                            "EXPENSE_RIGHT" -> cur.copy(expenseSwipeRight = option)
                                            else -> cur.copy(expenseSwipeLeft = option)
                                        }
                                    }
                                    activeSwipePicker = null
                                }
                                .testTag("swipe_option_${option.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = swipeActionIcon(option),
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = option.label,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = WaterNavyDark
                                        )
                                        Text(
                                            text = option.urduLabel,
                                            fontSize = 9.5.sp,
                                            color = TextSecondaryDark
                                        )
                                    }
                                }
                                if (isChosen) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = accent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeSwipePicker = null }) {
                    Text("Close", fontWeight = FontWeight.Bold, color = WaterNavyPrimary)
                }
            }
        )
    }
}

@Composable
private fun PlantAdministrationSettingsPage(
    canManageSizes: Boolean,
    canViewAudit: Boolean,
    canAccessApprovals: Boolean,
    onNavigateToBottleSizes: () -> Unit,
    onNavigateToAuditHistory: () -> Unit,
    onNavigateToApprovals: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AndroidSettingsGroupCard {
            var hasPrevious = false
            if (canManageSizes) {
                AndroidSettingsRow(
                    icon = Icons.Default.Tune,
                    iconBgColor = Color(0xFFE0F2FE),
                    iconTint = WaterNavyPrimary,
                    title = "Bottle Sizes & Default Rates",
                    subtitle = "Bottle sizes, packs & default refill rates",
                    onClick = onNavigateToBottleSizes,
                    testTag = "settings_goto_bottle_sizes"
                )
                hasPrevious = true
            }
            if (canViewAudit) {
                if (hasPrevious) AndroidSettingsRowDivider()
                AndroidSettingsRow(
                    icon = Icons.Default.History,
                    iconBgColor = Color(0xFFEDE9FE),
                    iconTint = Color(0xFF6D28D9),
                    title = "Audit Trail History",
                    subtitle = "All activity logs, edits & login history",
                    onClick = onNavigateToAuditHistory,
                    testTag = "settings_goto_audit_history"
                )
                hasPrevious = true
            }
            if (canAccessApprovals) {
                if (hasPrevious) AndroidSettingsRowDivider()
                AndroidSettingsRow(
                    icon = Icons.Default.FactCheck,
                    iconBgColor = Color(0xFFDCFCE7),
                    iconTint = SuccessGreen,
                    title = "Admin Approvals",
                    subtitle = "Approve payments, expenses & cash closings",
                    onClick = onNavigateToApprovals,
                    testTag = "settings_goto_approvals"
                )
            }
        }
    }
}

@Composable
internal fun AndroidSettingsGroupLabel(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = WaterNavyPrimary,
        modifier = Modifier.padding(start = 6.dp, top = 2.dp)
    )
}

@Composable
internal fun AndroidSettingsGroupCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        shadowElevation = 1.dp,
        border = BorderStroke(0.6.dp, BorderLight.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
internal fun AndroidSettingsRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 64.dp, end = 14.dp),
        thickness = 0.7.dp,
        color = Color(0xFFEEF2F6)
    )
}

@Composable
internal fun AndroidSettingsRow(
    icon: ImageVector,
    iconBgColor: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(iconBgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = WaterNavyDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = SuccessGreen
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Text(
                text = subtitle,
                fontSize = 10.5.sp,
                color = TextSecondaryDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SwipeShortcutSelectorTile(
    directionLabel: String,
    selectedAction: SwipeShortcutAction,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val accent = swipeActionColor(selectedAction)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = directionLabel,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = TextSecondaryDark,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = swipeActionIcon(selectedAction),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = selectedAction.label,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(18.dp))
                Text(title, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = WaterNavyDark)
            }
            content()
        }
    }
}

@Composable
internal fun ToggleRowItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = WaterNavyDark)
            Text(subtitle, fontSize = 9.5.sp, color = TextSecondaryDark, lineHeight = 13.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SuccessGreen
            )
        )
    }
}
