package com.example.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppUpdateChecker
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.WaterPlantViewModel
import java.util.Locale

enum class SettingsSubTab(val label: String, val urduLabel: String, val icon: ImageVector) {
    AI("AI", "ذہین AI", Icons.Default.AutoAwesome),
    USERS("Users", "عملہ", Icons.Default.AdminPanelSettings),
    BACKUP("Backup", "بیک اپ", Icons.Default.Backup),
    SYNC("Sync", "سنک", Icons.Default.CloudDone),
    GENERAL("General", "عمومی", Icons.Default.Tune)
}

@Composable
fun SettingsScreen(
    viewModel: WaterPlantViewModel,
    initialSubTab: SettingsSubTab = SettingsSubTab.AI,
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

    val availableTabs = remember(isAdmin, canManageStaff, canManageBackup) {
        buildList {
            // AI Settings configuration is Admin-only; all users still see Audit/Suggestions/Chat in the app.
            if (isAdmin) add(SettingsSubTab.AI)
            if (canManageStaff) add(SettingsSubTab.USERS)
            if (canManageBackup) add(SettingsSubTab.BACKUP)
            add(SettingsSubTab.SYNC)
            add(SettingsSubTab.GENERAL)
        }
    }

    var activeSubTab by remember(initialSubTab, availableTabs) {
        mutableStateOf(if (initialSubTab in availableTabs) initialSubTab else availableTabs.first())
    }
    val scrollState = rememberScrollState()

    LaunchedEffect(tabReselectCounter) {
        if (tabReselectCounter > 0) {
            scrollState.animateScrollTo(0)
        }
    }

    LaunchedEffect(availableTabs) {
        if (activeSubTab !in availableTabs) {
            activeSubTab = availableTabs.first()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WaterSkySurface)
    ) {
        // Refined Material 3 Pill Sub-Tab Strip
        Surface(
            color = Color.White,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                availableTabs.forEach { tab ->
                    val selected = activeSubTab == tab
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) WaterNavyPrimary else Color(0xFFF3F6FA),
                        border = if (selected) null else BorderStroke(1.dp, BorderLight),
                        shadowElevation = if (selected) 2.dp else 0.dp,
                        modifier = Modifier
                            .height(40.dp)
                            .clickable { activeSubTab = tab }
                            .testTag("settings_subtab_${tab.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) Color.White else WaterNavyPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = tab.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (selected) Color.White else WaterNavyDark,
                                maxLines = 1,
                                softWrap = false,
                                letterSpacing = 0.sp
                            )
                        }
                    }
                }
            }
        }

        // Sub-Tab Content
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeSubTab) {
                SettingsSubTab.AI -> {
                    AiSettingsSubTab(
                        viewModel = viewModel,
                        scrollState = scrollState,
                        onOpenAiInsights = onOpenAiInsights
                    )
                }
                SettingsSubTab.USERS -> {
                    UserManagementScreen(viewModel = viewModel)
                }
                SettingsSubTab.BACKUP -> {
                    BackupRestoreScreen(viewModel = viewModel)
                }
                SettingsSubTab.SYNC -> {
                    SyncAndUpdatesScreen(viewModel = viewModel)
                }
                SettingsSubTab.GENERAL -> {
                    GeneralSettingsSubTab(
                        viewModel = viewModel,
                        scrollState = scrollState,
                        canViewAudit = canViewAudit,
                        canManageSizes = canManageSizes,
                        canAccessApprovals = canAccessApprovals,
                        onNavigateToAuditHistory = onNavigateToAuditHistory,
                        onNavigateToBottleSizes = onNavigateToBottleSizes,
                        onNavigateToApprovals = onNavigateToApprovals
                    )
                }
            }
        }
    }
}

@Composable
private fun AiSettingsSubTab(
    viewModel: WaterPlantViewModel,
    scrollState: androidx.compose.foundation.ScrollState,
    onOpenAiInsights: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.aiSettings.collectAsState()
    val alerts by viewModel.allAiAlerts.collectAsState()
    val onlineState by viewModel.onlineAiState.collectAsState()
    val customers by viewModel.customers.collectAsState()
    val lang = settings.language

    // Local state for adding custom keyword rules
    var newKeyword by remember { mutableStateOf("") }
    var newKeywordTarget by remember { mutableStateOf("CAPEX") }

    // Local state for adding customer payment cycle override
    var selectedCustForCycle by remember { mutableStateOf<Customer?>(null) }
    var customCycleDaysText by remember { mutableStateOf("7") }

    // Threshold text fields synced from settings
    var salesDropText by remember(settings.salesDropThresholdPercent) { mutableStateOf(settings.salesDropThresholdPercent.toString()) }
    var lowBottleText by remember(settings.lowStockThresholdBottles) { mutableStateOf(settings.lowStockThresholdBottles.toString()) }
    var lowMatText by remember(settings.lowStockThresholdMaterial) { mutableStateOf(settings.lowStockThresholdMaterial.toString()) }
    var udhaarGraceText by remember(settings.defaultUdhaarGraceDays) { mutableStateOf(settings.defaultUdhaarGraceDays.toString()) }

    val formattedTime = String.format(Locale.US, "%02d:%02d", settings.dailyClosingReminderHour, settings.dailyClosingReminderMinute)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. LIVE SUMMARY BANNER
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = WaterNavyPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (lang == AiLanguage.ROMAN_URDU) "Hybrid AI Engine" else "Hybrid AI Engine",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (lang == AiLanguage.ROMAN_URDU)
                                "Offline instant rules + Online Gemini deep analysis"
                            else
                                "Offline instant rules + Online Gemini deep analysis",
                            color = WaterSkyLight.copy(alpha = 0.85f),
                            fontSize = 10.sp
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (settings.enabled) SuccessGreen else ErrorRed
                    ) {
                        Text(
                            text = if (settings.enabled) "ACTIVE (${alerts.size})" else "OFF",
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenAiInsights,
                        colors = ButtonDefaults.buttonColors(containerColor = WaterCyanBright, contentColor = WaterNavyDark),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).height(36.dp).testTag("settings_open_ai_insights_btn")
                    ) {
                        Icon(Icons.Default.Insights, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (lang == AiLanguage.ROMAN_URDU) "Alerts (${alerts.size})" else "Alerts (${alerts.size})",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (settings.enabled && settings.mode == AiMode.HYBRID_ONLINE) {
                        OutlinedButton(
                            onClick = { viewModel.runOnlineAiAnalysis() },
                            enabled = onlineState !is OnlineAiState.Loading,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).height(36.dp).testTag("settings_run_online_ai_btn")
                        ) {
                            if (onlineState is OnlineAiState.Loading) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (lang == AiLanguage.ROMAN_URDU) "Online Scan" else "Run Online AI",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. MASTER CONTROLS
        SettingsSectionCard(
            title = if (lang == AiLanguage.ROMAN_URDU) "Master Controls (Bunyaadi Settings)" else "Master Controls",
            icon = Icons.Default.PowerSettingsNew
        ) {
            ToggleRowItem(
                title = if (lang == AiLanguage.ROMAN_URDU) "AI Monitoring On / Off" else "Enable AI Engine",
                subtitle = if (lang == AiLanguage.ROMAN_URDU) "Tamam 4 AI roles aur inline alerts chalu ya band karein" else "Turn all AI monitoring, tips & audit highlights on or off",
                checked = settings.enabled,
                onCheckedChange = { checked -> viewModel.updateAiSettings { it.copy(enabled = checked) } },
                testTag = "ai_master_toggle"
            )

            HorizontalDivider(color = BorderLight)

            Text(
                text = if (lang == AiLanguage.ROMAN_URDU) "AI Mode" else "AI Mode",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = WaterNavyDark
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AiMode.entries.forEach { mode ->
                    val sel = settings.mode == mode
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (sel) WaterNavyPrimary else WaterSkyLight,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clickable { viewModel.updateAiSettings { it.copy(mode = mode) } }
                            .testTag("ai_mode_${mode.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                            Text(
                                text = if (lang == AiLanguage.ROMAN_URDU) mode.labelRomanUrdu else mode.labelEn,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) Color.White else WaterNavyDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = if (lang == AiLanguage.ROMAN_URDU) "AI Zubaan (Language)" else "AI Message Language",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = WaterNavyDark
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AiLanguage.entries.forEach { option ->
                    val sel = settings.language == option
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (sel) WaterNavyPrimary else WaterSkyLight,
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clickable { viewModel.updateAiSettings { it.copy(language = option) } }
                            .testTag("ai_lang_${option.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = option.label,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) Color.White else WaterNavyDark
                            )
                        }
                    }
                }
            }
        }

        // 3. ROLE & VISUAL TOGGLES
        SettingsSectionCard(
            title = if (lang == AiLanguage.ROMAN_URDU) "AI Roles & Visual Indicators" else "AI Roles & Visual Indicators",
            icon = Icons.Default.Visibility
        ) {
            ToggleRowItem(
                title = "Accountant Role",
                subtitle = if (lang == AiLanguage.ROMAN_URDU) "Aj ka hisaab, cash closing, CAPEX/OPEX, Daily/Monthly & khata check" else "Daily closing, cash reconciliation, CAPEX/OPEX, Daily/Monthly & ledgers",
                checked = settings.accountantEnabled,
                onCheckedChange = { c -> viewModel.updateAiSettings { it.copy(accountantEnabled = c) } },
                testTag = "ai_role_accountant_toggle"
            )
            ToggleRowItem(
                title = "Auditor Role",
                subtitle = if (lang == AiLanguage.ROMAN_URDU) "Stock/production leaks, customer rate bugs, duplicates & expense spikes" else "Inventory/production leaks, rate mismatch bugs, duplicates & spikes",
                checked = settings.auditorEnabled,
                onCheckedChange = { c -> viewModel.updateAiSettings { it.copy(auditorEnabled = c) } },
                testTag = "ai_role_auditor_toggle"
            )
            ToggleRowItem(
                title = "Manager Role",
                subtitle = if (lang == AiLanguage.ROMAN_URDU) "Low stock warnings, smart udhaar recovery cycle & inactive customers" else "Low stock alerts, smart udhaar cycle tracking & stopped customers",
                checked = settings.managerEnabled,
                onCheckedChange = { c -> viewModel.updateAiSettings { it.copy(managerEnabled = c) } },
                testTag = "ai_role_manager_toggle"
            )
            ToggleRowItem(
                title = "CEO Role",
                subtitle = if (lang == AiLanguage.ROMAN_URDU) "Sales drop vs 7-day average, cost leaks, udhaar risk & app advice" else "7-day sales drop detection, cost leaks, udhaar risk & app suggestions",
                checked = settings.ceoEnabled,
                onCheckedChange = { c -> viewModel.updateAiSettings { it.copy(ceoEnabled = c) } },
                testTag = "ai_role_ceo_toggle"
            )
            HorizontalDivider(color = BorderLight)
            ToggleRowItem(
                title = if (lang == AiLanguage.ROMAN_URDU) "Blinking Suggestion Icons" else "Blinking Suggestion Icons",
                subtitle = if (lang == AiLanguage.ROMAN_URDU) "Rows/cards par blinking AI tip icon show karein" else "Show subtle blinking AI suggestion icon directly on rows/cards",
                checked = settings.showBlinkingIcons,
                onCheckedChange = { c -> viewModel.updateAiSettings { it.copy(showBlinkingIcons = c) } },
                testTag = "ai_blinking_icons_toggle"
            )
            ToggleRowItem(
                title = if (lang == AiLanguage.ROMAN_URDU) "Light-Red Audit Highlights" else "Light-Red Audit Highlights",
                subtitle = if (lang == AiLanguage.ROMAN_URDU) "Audit ghalti wale card ka background halka laal (light red) karein" else "Highlight rows with audit errors or discrepancies in light red",
                checked = settings.showRedAuditHighlights,
                onCheckedChange = { c -> viewModel.updateAiSettings { it.copy(showRedAuditHighlights = c) } },
                testTag = "ai_red_highlights_toggle"
            )
        }

        // 4. THRESHOLDS & REMINDERS
        SettingsSectionCard(
            title = if (lang == AiLanguage.ROMAN_URDU) "Thresholds & Reminders (Hadood)" else "Thresholds & Reminders",
            icon = Icons.Default.Schedule
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = WaterSkyLight.copy(alpha = 0.6f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        TimePickerDialog(
                            context,
                            { _, hour, minute ->
                                viewModel.updateAiSettings {
                                    it.copy(dailyClosingReminderHour = hour, dailyClosingReminderMinute = minute)
                                }
                            },
                            settings.dailyClosingReminderHour,
                            settings.dailyClosingReminderMinute,
                            false
                        ).show()
                    }
                    .testTag("ai_closing_time_picker_row")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (lang == AiLanguage.ROMAN_URDU) "Aj Ka Hisaab Reminder Time" else "Daily Cash Closing Reminder Time",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyDark
                        )
                        Text(
                            text = if (lang == AiLanguage.ROMAN_URDU) "Is waqt ke baad daily cash closing ka alert aayega" else "Alert triggers after this time if today's closing isn't submitted",
                            fontSize = 9.5.sp,
                            color = TextSecondaryDark
                        )
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = WaterNavyPrimary) {
                        Text(
                            text = formattedTime,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactFormTextField(
                    value = salesDropText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        salesDropText = digits
                        digits.toIntOrNull()?.coerceIn(5, 80)?.let { v ->
                            viewModel.updateAiSettings { it.copy(salesDropThresholdPercent = v) }
                        }
                    },
                    label = "Sales Drop Alert (%)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("ai_sales_drop_threshold_input")
                )
                CompactFormTextField(
                    value = udhaarGraceText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        udhaarGraceText = digits
                        digits.toIntOrNull()?.coerceIn(1, 90)?.let { v ->
                            viewModel.updateAiSettings { it.copy(defaultUdhaarGraceDays = v) }
                        }
                    },
                    label = "Default Udhaar Days",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("ai_udhaar_grace_days_input")
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactFormTextField(
                    value = lowBottleText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        lowBottleText = digits
                        digits.toIntOrNull()?.coerceIn(1, 5000)?.let { v ->
                            viewModel.updateAiSettings { it.copy(lowStockThresholdBottles = v) }
                        }
                    },
                    label = "Low Bottle Stock Limit",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("ai_low_bottle_limit_input")
                )
                CompactFormTextField(
                    value = lowMatText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        lowMatText = digits
                        digits.toIntOrNull()?.coerceIn(1, 5000)?.let { v ->
                            viewModel.updateAiSettings { it.copy(lowStockThresholdMaterial = v) }
                        }
                    },
                    label = "Low Material Limit",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("ai_low_material_limit_input")
                )
            }
        }

        // 5. AI LEARNING & CUSTOM RULES
        SettingsSectionCard(
            title = if (lang == AiLanguage.ROMAN_URDU) "AI Learning & Custom Rules (Yaad-Dasht)" else "AI Learning & Custom Rules",
            icon = Icons.Default.Psychology
        ) {
            // 5A. Custom CAPEX/OPEX/DAILY/MONTHLY Keyword Mapping
            Text(
                text = if (lang == AiLanguage.ROMAN_URDU) "1. Custom Expense Keyword Rules" else "1. Custom CAPEX/OPEX & Period Keywords",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = WaterNavyDark
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                CompactFormTextField(
                    value = newKeyword,
                    onValueChange = { newKeyword = it },
                    label = "Keyword (e.g. Borewell, Filter)",
                    modifier = Modifier.weight(1.2f).testTag("ai_custom_keyword_input")
                )
                CompactDropdownField(
                    label = "Type",
                    selectedText = newKeywordTarget,
                    options = listOf("CAPEX", "OPEX", "DAILY", "MONTHLY"),
                    optionLabel = { it },
                    onOptionSelected = { newKeywordTarget = it },
                    modifier = Modifier.weight(0.9f)
                )
            }
            Button(
                onClick = {
                    if (newKeyword.isNotBlank()) {
                        viewModel.addAiKeywordRule(newKeyword, newKeywordTarget)
                        newKeyword = ""
                    }
                },
                colors = waterPrimaryButtonColors(),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().height(36.dp).testTag("ai_add_keyword_rule_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (lang == AiLanguage.ROMAN_URDU) "Keyword Rule Save Karein" else "Add Custom Keyword Rule", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            }

            if (settings.customKeywordRules.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    settings.customKeywordRules.forEach { rule ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = WaterSkyLight.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "\"${rule.keyword}\" → ${rule.targetCategory}",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WaterNavyDark
                                )
                                IconButton(
                                    onClick = { viewModel.deleteAiKeywordRule(rule.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Rule", tint = ErrorRed, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = BorderLight)

            // 5B. Custom Customer Payment-Cycle Overrides
            Text(
                text = if (lang == AiLanguage.ROMAN_URDU) "2. Customer Payment-Cycle Overrides" else "2. Custom Customer Payment-Cycle Overrides",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = WaterNavyDark
            )
            CompactDropdownField(
                label = "Select Customer",
                selectedText = selectedCustForCycle?.name.orEmpty(),
                options = customers.filter { it.active },
                optionLabel = { "${it.name} (${it.area})" },
                onOptionSelected = { selectedCustForCycle = it }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CompactFormTextField(
                    value = customCycleDaysText,
                    onValueChange = { customCycleDaysText = it.filter { ch -> ch.isDigit() } },
                    label = "Payment Cycle (Days)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("ai_customer_cycle_days_input")
                )
                Button(
                    onClick = {
                        val c = selectedCustForCycle
                        val days = customCycleDaysText.toIntOrNull() ?: 0
                        if (c != null && days > 0) {
                            viewModel.upsertAiCustomerCycleOverride(c.id, c.name, days)
                            selectedCustForCycle = null
                        }
                    },
                    enabled = selectedCustForCycle != null && (customCycleDaysText.toIntOrNull() ?: 0) > 0,
                    colors = waterPrimaryButtonColors(),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(40.dp).testTag("ai_save_customer_cycle_btn")
                ) {
                    Text("Save Cycle", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (settings.customerCycleOverrides.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    settings.customerCycleOverrides.forEach { ov ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = WaterSkyLight.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${ov.customerName}: Every ${ov.cycleDays} days",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WaterNavyDark
                                )
                                IconButton(
                                    onClick = { viewModel.deleteAiCustomerCycleOverride(ov.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove Override", tint = ErrorRed, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = BorderLight)

            // 5C. Ignored / Approved Exceptions (Learned Memory)
            Text(
                text = if (lang == AiLanguage.ROMAN_URDU)
                    "3. Ignored / Approved Exceptions (${settings.ignoredExceptions.size})"
                else
                    "3. Ignored / Approved Exceptions (${settings.ignoredExceptions.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = WaterNavyDark
            )
            if (settings.ignoredExceptions.isEmpty()) {
                Text(
                    text = if (lang == AiLanguage.ROMAN_URDU)
                        "Koi exception save nahi hui. Kisi bhi alert par 'Always Allow' dabane se wo yahan save ho jayega."
                    else
                        "No learned exceptions yet. Clicking 'Always Allow' on any alert saves it here.",
                    fontSize = 10.sp,
                    color = TextSecondaryDark
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    settings.ignoredExceptions.forEach { ex ->
                        val isPermanent = ex.scope == AiExceptionScope.ALWAYS_RULE
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, BorderLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isPermanent) Color(0xFFEDE7F6) else WaterSkyLight
                                ) {
                                    Text(
                                        text = if (isPermanent) "ALWAYS" else "ONCE",
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isPermanent) Color(0xFF5E35B1) else WaterNavyPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = ex.label,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimaryDark,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { viewModel.removeAiIgnoredException(ex.id) },
                                    modifier = Modifier.size(30.dp).testTag("ai_delete_exception_${ex.id}")
                                ) {
                                    Icon(Icons.Default.Restore, contentDescription = "Restore Alert", tint = WaterNavyPrimary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun GeneralSettingsSubTab(
    viewModel: WaterPlantViewModel,
    scrollState: androidx.compose.foundation.ScrollState,
    canViewAudit: Boolean,
    canManageSizes: Boolean,
    canAccessApprovals: Boolean,
    onNavigateToAuditHistory: () -> Unit,
    onNavigateToBottleSizes: () -> Unit,
    onNavigateToApprovals: () -> Unit
) {
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val gestureSettings by viewModel.gestureSettings.collectAsState()

    // Active picker dialog state: Pair(title, Pair(options, current -> onSelect))
    var activeSwipePicker by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Voice Confirmation & Smart Spell Check (Stored Locally • 0 Cloud Quota)
        SettingsSectionCard(title = "Voice & Smart Typing (آواز اور املا)", icon = Icons.Default.RecordVoiceOver) {
            ToggleRowItem(
                title = "Voice Confirmation (Pakistani Male)",
                subtitle = "Payment, delivery, expense aur customer save honay par Pakistani mardana awaaz mein tasdeeq bolay ga",
                checked = gestureSettings.voiceConfirmationEnabled,
                onCheckedChange = { enabled ->
                    viewModel.updateGestureSettings { it.copy(voiceConfirmationEnabled = enabled) }
                },
                testTag = "settings_voice_confirmation_toggle"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (gestureSettings.voiceConfirmationEnabled) "Status: ON (آن ہے)" else "Status: OFF (بند ہے)",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (gestureSettings.voiceConfirmationEnabled) SuccessGreen else TextMuted
                )
                OutlinedButton(
                    onClick = { viewModel.testVoiceConfirmation() },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, WaterAqua),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("settings_test_voice_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = "Test Voice",
                        tint = WaterNavyPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Test Voice (آواز چیک)",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyPrimary
                    )
                }
            }

            HorizontalDivider(color = BorderLight)

            ToggleRowItem(
                title = "Spell Check & Word Suggestions",
                subtitle = "Typing ke dauran ghalat alfaz highlight karein aur sahi lafz ki suggestion chips dikhayein (املا کی درستی)",
                checked = gestureSettings.spellCheckEnabled,
                onCheckedChange = { enabled ->
                    viewModel.updateGestureSettings { it.copy(spellCheckEnabled = enabled) }
                },
                testTag = "settings_spell_check_toggle"
            )
        }

        val lastUpdateCheckMillis by viewModel.lastUpdateCheckMillis.collectAsState()
        val isCheckingAppUpdate by viewModel.isCheckingAppUpdate.collectAsState()
        val availableAppUpdate by viewModel.availableAppUpdate.collectAsState()
        val isDeviceOnline by viewModel.isDeviceOnline.collectAsState()
        SettingsSectionCard(title = "Auto App Update Check (خودکار اپڈیٹ)", icon = Icons.Default.SystemUpdate) {
            Text(
                text = "Nayi update aane par baghair click kiye screen par khud banner show ho. Schedule chunein (Daily ya Weekly):",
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
                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 3.dp),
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
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (availableAppUpdate != null) SuccessGreen else TextSecondaryDark
                    )
                    Text(
                        text = if (gestureSettings.autoUpdateSchedule == AutoUpdateSchedule.OFF) {
                            "Manual mode (auto-check band hai)"
                        } else {
                            "Auto-check: ${gestureSettings.autoUpdateSchedule.label} (0 Firebase limit)"
                        },
                        fontSize = 9.sp,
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
                        .height(34.dp)
                        .testTag("settings_check_update_now_btn")
                ) {
                    if (isCheckingAppUpdate) {
                        CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = WaterNavyPrimary)
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Check Update Now",
                            tint = WaterNavyPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isCheckingAppUpdate) "Checking..." else "Check Now",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyPrimary
                    )
                }
            }
        }

        SettingsSectionCard(title = "Swipe & Gesture Shortcuts (سوائپ شارٹ کٹ)", icon = Icons.Default.Swipe) {
            Text(
                text = "Choose quick actions when swiping Delivery or Expense cards left/right. Long-press any card for all actions or multi-select.",
                fontSize = 10.sp,
                color = TextSecondaryDark,
                lineHeight = 14.sp
            )

            // Delivery Card Swipes
            Text(
                text = "Delivery Cards (ڈیلیوری کارڈ)",
                fontSize = 10.5.sp,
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

            // Expense Card Swipes
            Text(
                text = "Expense Cards (اخراجات کارڈ)",
                fontSize = 10.5.sp,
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
                subtitle = "Subtle vibration on swipe, long-press & selection (وائبریشن فیڈبیک)",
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
                    onClick = { viewModel.updateGestureSettings { GestureShortcutSettings() } },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("settings_reset_gestures_btn")
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp), tint = WaterNavyPrimary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset Defaults", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary)
                }
            }
        }

        SettingsSectionCard(title = "App Preferences (ایپ سیٹنگز)", icon = Icons.Default.Settings) {
            ToggleRowItem(
                title = "Transaction Notifications",
                subtitle = if (notificationsEnabled) "Notifications are ON (نوٹیفکیشنز آن ہیں)" else "Notifications are OFF (نوٹیفکیشنز بند ہیں)",
                checked = notificationsEnabled,
                onCheckedChange = { viewModel.setNotificationsEnabled(it) },
                testTag = "settings_notifications_toggle"
            )
            HorizontalDivider(color = BorderLight)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Signed-in Account", fontSize = 10.sp, color = TextSecondaryDark)
                    Text(currentUser.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = WaterNavyDark)
                    Text(currentUser.role.displayName, fontSize = 10.sp, color = WaterNavyPrimary)
                }
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(22.dp))
            }
        }

        SettingsSectionCard(title = "Administration Tools (انتظامیہ)", icon = Icons.Default.AdminPanelSettings) {
            if (canManageSizes) {
                SettingsActionRow(
                    icon = Icons.Default.Tune,
                    title = "Bottle Sizes & Default Rates",
                    subtitle = "بوتل سائز، پیکٹ اور بنیادی ریٹ سیٹ کریں",
                    onClick = onNavigateToBottleSizes,
                    testTag = "settings_goto_bottle_sizes"
                )
            }
            if (canViewAudit) {
                SettingsActionRow(
                    icon = Icons.Default.History,
                    title = "Audit Trail History",
                    subtitle = "تمام تبدیلیوں اور لاگ ان کا ریکارڈ دیکھیں",
                    onClick = onNavigateToAuditHistory,
                    testTag = "settings_goto_audit_history"
                )
            }
            if (canAccessApprovals) {
                SettingsActionRow(
                    icon = Icons.Default.FactCheck,
                    title = "Admin Approvals",
                    subtitle = "پیمنٹس، اخراجات اور کیش کلوزنگ کی منظوریاں",
                    onClick = onNavigateToApprovals,
                    testTag = "settings_goto_approvals"
                )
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
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(18.dp))
                Text(title, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = WaterNavyDark)
            }
            content()
        }
    }
}

@Composable
private fun ToggleRowItem(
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
            Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = WaterNavyDark)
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

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = WaterSkyLight.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = WaterNavyDark)
                Text(subtitle, fontSize = 9.5.sp, color = TextSecondaryDark)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextSecondaryDark, modifier = Modifier.size(18.dp))
        }
    }
}
