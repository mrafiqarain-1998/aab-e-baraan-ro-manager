package com.example.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.WaterPlantViewModel
import java.util.Locale

@Composable
internal fun AiSettingsMenuPage(
    viewModel: WaterPlantViewModel,
    onOpenAiInsights: () -> Unit,
    onOpenMaster: () -> Unit,
    onOpenRoles: () -> Unit,
    onOpenThresholds: () -> Unit,
    onOpenRules: () -> Unit
) {
    val settings by viewModel.aiSettings.collectAsState()
    val alerts by viewModel.allAiAlerts.collectAsState()
    val onlineState by viewModel.onlineAiState.collectAsState()
    val lang = settings.language

    val activeRolesCount = listOf(
        settings.accountantEnabled,
        settings.auditorEnabled,
        settings.managerEnabled,
        settings.ceoEnabled
    ).count { it }
    val formattedTime = String.format(
        Locale.US,
        "%02d:%02d",
        settings.dailyClosingReminderHour,
        settings.dailyClosingReminderMinute
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live AI Status Summary Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = WaterNavyPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hybrid AI Audit Engine",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Offline instant rules + Online Gemini analysis",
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
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WaterCyanBright,
                            contentColor = WaterNavyDark
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .testTag("settings_open_ai_insights_btn")
                    ) {
                        Icon(Icons.Default.Insights, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Alerts (${alerts.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (settings.enabled && settings.mode == AiMode.HYBRID_ONLINE) {
                        OutlinedButton(
                            onClick = { viewModel.runOnlineAiAnalysis() },
                            enabled = onlineState !is OnlineAiState.Loading,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .testTag("settings_run_online_ai_btn")
                        ) {
                            if (onlineState is OnlineAiState.Loading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (lang == AiLanguage.ROMAN_URDU) "Online Scan" else "Run Online AI",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Android Settings Sub-Categories for AI
        AndroidSettingsGroupCard {
            AndroidSettingsRow(
                icon = Icons.Default.PowerSettingsNew,
                iconBgColor = Color(0xFFE0F2FE),
                iconTint = Color(0xFF0284C7),
                title = "Master Controls & Mode",
                subtitle = "${if (settings.enabled) "ON" else "OFF"} • ${settings.mode.labelEn} • ${settings.language.label}",
                onClick = onOpenMaster,
                testTag = "ai_sub_master"
            )
            AndroidSettingsRowDivider()
            AndroidSettingsRow(
                icon = Icons.Default.Visibility,
                iconBgColor = Color(0xFFEDE9FE),
                iconTint = Color(0xFF7C3AED),
                title = "AI Roles & Visual Alerts",
                subtitle = "$activeRolesCount/4 roles active • Blinking & audit highlights",
                onClick = onOpenRoles,
                testTag = "ai_sub_roles"
            )
            AndroidSettingsRowDivider()
            AndroidSettingsRow(
                icon = Icons.Default.Schedule,
                iconBgColor = Color(0xFFFEF3C7),
                iconTint = Color(0xFFD97706),
                title = "Thresholds & Reminders",
                subtitle = "Closing $formattedTime • Drop ${settings.salesDropThresholdPercent}% • Udhaar ${settings.defaultUdhaarGraceDays}d",
                onClick = onOpenThresholds,
                testTag = "ai_sub_thresholds"
            )
            AndroidSettingsRowDivider()
            AndroidSettingsRow(
                icon = Icons.Default.Psychology,
                iconBgColor = Color(0xFFDCFCE7),
                iconTint = Color(0xFF15803D),
                title = "AI Learning & Custom Rules",
                subtitle = "${settings.customKeywordRules.size} keywords • ${settings.customerCycleOverrides.size} cycles • ${settings.ignoredExceptions.size} exceptions",
                onClick = onOpenRules,
                testTag = "ai_sub_rules"
            )
        }
    }
}

@Composable
internal fun AiMasterSettingsPage(viewModel: WaterPlantViewModel) {
    val settings by viewModel.aiSettings.collectAsState()
    val lang = settings.language

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                text = "AI Mode",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = WaterNavyDark
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AiMode.entries.forEach { mode ->
                    val sel = settings.mode == mode
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (sel) WaterNavyPrimary else WaterSkyLight,
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clickable { viewModel.updateAiSettings { it.copy(mode = mode) } }
                            .testTag("ai_mode_${mode.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                            Text(
                                text = if (lang == AiLanguage.ROMAN_URDU) mode.labelRomanUrdu else mode.labelEn,
                                fontSize = 10.sp,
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
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = WaterNavyDark
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AiLanguage.entries.forEach { option ->
                    val sel = settings.language == option
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (sel) WaterNavyPrimary else WaterSkyLight,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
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
    }
}

@Composable
internal fun AiRolesSettingsPage(viewModel: WaterPlantViewModel) {
    val settings by viewModel.aiSettings.collectAsState()
    val lang = settings.language

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsSectionCard(
            title = "AI Roles",
            icon = Icons.Default.AutoAwesome
        ) {
            ToggleRowItem(
                title = "Accountant Role",
                subtitle = if (lang == AiLanguage.ROMAN_URDU) "Aj ka hisaab, cash closing, CAPEX/OPEX, Daily/Monthly & khata check" else "Daily closing, cash reconciliation, CAPEX/OPEX, Daily/Monthly & ledgers",
                checked = settings.accountantEnabled,
                onCheckedChange = { c -> viewModel.updateAiSettings { it.copy(accountantEnabled = c) } },
                testTag = "ai_role_accountant_toggle"
            )
            HorizontalDivider(color = BorderLight)
            ToggleRowItem(
                title = "Auditor Role",
                subtitle = if (lang == AiLanguage.ROMAN_URDU) "Stock/production leaks, customer rate bugs, duplicates & expense spikes" else "Inventory/production leaks, rate mismatch bugs, duplicates & spikes",
                checked = settings.auditorEnabled,
                onCheckedChange = { c -> viewModel.updateAiSettings { it.copy(auditorEnabled = c) } },
                testTag = "ai_role_auditor_toggle"
            )
            HorizontalDivider(color = BorderLight)
            ToggleRowItem(
                title = "Manager Role",
                subtitle = if (lang == AiLanguage.ROMAN_URDU) "Low stock warnings, smart udhaar recovery cycle & inactive customers" else "Low stock alerts, smart udhaar cycle tracking & stopped customers",
                checked = settings.managerEnabled,
                onCheckedChange = { c -> viewModel.updateAiSettings { it.copy(managerEnabled = c) } },
                testTag = "ai_role_manager_toggle"
            )
            HorizontalDivider(color = BorderLight)
            ToggleRowItem(
                title = "CEO Role",
                subtitle = if (lang == AiLanguage.ROMAN_URDU) "Sales drop vs 7-day average, cost leaks, udhaar risk & app advice" else "7-day sales drop detection, cost leaks, udhaar risk & app suggestions",
                checked = settings.ceoEnabled,
                onCheckedChange = { c -> viewModel.updateAiSettings { it.copy(ceoEnabled = c) } },
                testTag = "ai_role_ceo_toggle"
            )
        }

        SettingsSectionCard(
            title = "Visual Indicators",
            icon = Icons.Default.Visibility
        ) {
            ToggleRowItem(
                title = "Blinking Suggestion Icons",
                subtitle = if (lang == AiLanguage.ROMAN_URDU) "Rows/cards par blinking AI tip icon show karein" else "Show subtle blinking AI suggestion icon directly on rows/cards",
                checked = settings.showBlinkingIcons,
                onCheckedChange = { c -> viewModel.updateAiSettings { it.copy(showBlinkingIcons = c) } },
                testTag = "ai_blinking_icons_toggle"
            )
            HorizontalDivider(color = BorderLight)
            ToggleRowItem(
                title = "Light-Red Audit Highlights",
                subtitle = if (lang == AiLanguage.ROMAN_URDU) "Audit ghalti wale card ka background halka laal (light red) karein" else "Highlight rows with audit errors or discrepancies in light red",
                checked = settings.showRedAuditHighlights,
                onCheckedChange = { c -> viewModel.updateAiSettings { it.copy(showRedAuditHighlights = c) } },
                testTag = "ai_red_highlights_toggle"
            )
        }
    }
}

@Composable
internal fun AiThresholdsSettingsPage(viewModel: WaterPlantViewModel) {
    val context = LocalContext.current
    val settings by viewModel.aiSettings.collectAsState()
    val lang = settings.language

    var salesDropText by remember(settings.salesDropThresholdPercent) { mutableStateOf(settings.salesDropThresholdPercent.toString()) }
    var lowBottleText by remember(settings.lowStockThresholdBottles) { mutableStateOf(settings.lowStockThresholdBottles.toString()) }
    var lowMatText by remember(settings.lowStockThresholdMaterial) { mutableStateOf(settings.lowStockThresholdMaterial.toString()) }
    var udhaarGraceText by remember(settings.defaultUdhaarGraceDays) { mutableStateOf(settings.defaultUdhaarGraceDays.toString()) }
    val formattedTime = String.format(Locale.US, "%02d:%02d", settings.dailyClosingReminderHour, settings.dailyClosingReminderMinute)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                            fontSize = 11.5.sp,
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
    }
}

@Composable
internal fun AiRulesSettingsPage(viewModel: WaterPlantViewModel) {
    val settings by viewModel.aiSettings.collectAsState()
    val customers by viewModel.customers.collectAsState()
    val lang = settings.language

    var newKeyword by remember { mutableStateOf("") }
    var newKeywordTarget by remember { mutableStateOf("CAPEX") }
    var selectedCustForCycle by remember { mutableStateOf<Customer?>(null) }
    var customCycleDaysText by remember { mutableStateOf("7") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Custom Expense Keywords
        SettingsSectionCard(
            title = if (lang == AiLanguage.ROMAN_URDU) "Custom Expense Keywords" else "Custom CAPEX/OPEX Keywords",
            icon = Icons.Default.Label
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                modifier = Modifier.fillMaxWidth().height(38.dp).testTag("ai_add_keyword_rule_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    if (lang == AiLanguage.ROMAN_URDU) "Keyword Rule Save Karein" else "Add Custom Keyword Rule",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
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
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WaterNavyDark
                                )
                                IconButton(
                                    onClick = { viewModel.deleteAiKeywordRule(rule.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Rule", tint = ErrorRed, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Customer Payment Cycle Overrides
        SettingsSectionCard(
            title = "Customer Payment-Cycle Overrides",
            icon = Icons.Default.EventRepeat
        ) {
            CompactDropdownField(
                label = "Select Customer",
                selectedText = selectedCustForCycle?.name.orEmpty(),
                options = customers.filter { it.active },
                optionLabel = { "${it.name} (${it.area})" },
                onOptionSelected = { selectedCustForCycle = it }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WaterNavyDark
                                )
                                IconButton(
                                    onClick = { viewModel.deleteAiCustomerCycleOverride(ov.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove Override", tint = ErrorRed, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Learned Exceptions
        SettingsSectionCard(
            title = "Ignored / Approved Exceptions (${settings.ignoredExceptions.size})",
            icon = Icons.Default.VerifiedUser
        ) {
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
        Spacer(modifier = Modifier.height(12.dp))
    }
}
