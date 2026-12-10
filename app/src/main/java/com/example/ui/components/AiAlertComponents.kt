package com.example.ui.components

import androidx.compose.animation.core.*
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.*
import com.example.ui.theme.*

val AiAuditLightRedBg = Color(0xFFFFEBEE)
val AiAuditLightRedBorder = Color(0xFFEF9A9A)
val AiAuditDarkRedText = Color(0xFFB71C1C)
val AiSuggestionAmberBg = Color(0xFFFFF8E1)
val AiSuggestionAmberIcon = Color(0xFFD97706)

fun aiAuditCardContainerColor(
    alerts: List<AiAlertItem>,
    settings: AiSettings,
    defaultColor: Color = Color.White
): Color {
    if (!settings.enabled || !settings.showRedAuditHighlights) return defaultColor
    return if (alerts.any { it.isAuditHighlight }) AiAuditLightRedBg else defaultColor
}

fun aiAuditCardBorder(
    alerts: List<AiAlertItem>,
    settings: AiSettings,
    defaultBorder: BorderStroke? = null
): BorderStroke? {
    if (!settings.enabled || !settings.showRedAuditHighlights) return defaultBorder
    return if (alerts.any { it.isAuditHighlight }) BorderStroke(1.2.dp, AiAuditLightRedBorder) else defaultBorder
}

fun aiRoleColor(role: AiRole): Color = when (role) {
    AiRole.ACCOUNTANT -> Color(0xFF1565C0)
    AiRole.AUDITOR -> Color(0xFFC62828)
    AiRole.MANAGER -> Color(0xFF00695C)
    AiRole.CEO -> Color(0xFF6A1B9A)
}

fun aiRoleIcon(role: AiRole): ImageVector = when (role) {
    AiRole.ACCOUNTANT -> Icons.Default.Calculate
    AiRole.AUDITOR -> Icons.Default.BugReport
    AiRole.MANAGER -> Icons.Default.ManageAccounts
    AiRole.CEO -> Icons.Default.TrendingUp
}

/**
 * Subtle, smoothly blinking AI suggestion icon shown inline on rows/cards.
 */
@Composable
fun BlinkingSuggestionIcon(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int = 1,
    contentDescription: String = "AI Suggestion"
) {
    val infiniteTransition = rememberInfiniteTransition(label = "ai_suggestion_blink")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.42f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ai_blink_alpha"
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.93f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ai_blink_scale"
    )

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = AiSuggestionAmberBg,
        border = BorderStroke(1.dp, AiSuggestionAmberIcon.copy(alpha = 0.7f)),
        modifier = modifier
            .scale(pulseScale)
            .alpha(pulseAlpha)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = contentDescription,
                tint = AiSuggestionAmberIcon,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = if (count > 1) "AI ($count)" else "AI Tip",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF92400E),
                maxLines = 1
            )
        }
    }
}

/**
 * Clickable light-red audit pill displayed on highlighted audit rows/cards.
 */
@Composable
fun InlineAuditAlertBadge(
    alertCount: Int,
    isCritical: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isCritical) AiAuditDarkRedText else Color(0xFFD32F2F),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "AI Audit Issue",
                tint = Color.White,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = if (alertCount > 1) "Audit ($alertCount)" else if (isCritical) "CRITICAL" else "Audit",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

/**
 * Drop-in inline row indicators for Deliveries, Expenses, Payments, Inventory, and Customers cards.
 * Displays the blinking suggestion icon and/or clickable audit badge based on AiSettings.
 */
@Composable
fun InlineAiRowIndicators(
    alerts: List<AiAlertItem>,
    settings: AiSettings,
    onOpenAlert: (AiAlertItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!settings.enabled || alerts.isEmpty()) return

    val auditAlerts = alerts.filter { it.isAuditHighlight }
    val suggestionAlerts = alerts.filter { it.isSuggestionIcon }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (auditAlerts.isNotEmpty() && settings.showRedAuditHighlights) {
            InlineAuditAlertBadge(
                alertCount = auditAlerts.size,
                isCritical = auditAlerts.any { it.severity == AiAlertSeverity.CRITICAL },
                onClick = { onOpenAlert(auditAlerts.first()) },
                modifier = Modifier.testTag("inline_ai_audit_${auditAlerts.first().targetId}")
            )
        }
        if (suggestionAlerts.isNotEmpty() && settings.showBlinkingIcons) {
            BlinkingSuggestionIcon(
                count = suggestionAlerts.size,
                onClick = { onOpenAlert(suggestionAlerts.first()) },
                modifier = Modifier.testTag("inline_ai_tip_${suggestionAlerts.first().targetId}")
            )
        }
    }
}

/**
 * Clean detail modal explaining an AI Suggestion or Audit Issue, with Role tag,
 * instant Roman Urdu / English toggle, 1-click "Apply Fix", and "Always Allow / Mark as Learned".
 */
@Composable
fun AiAlertDetailDialog(
    alert: AiAlertItem,
    settings: AiSettings,
    onToggleLanguage: () -> Unit,
    onApplyFix: (AiAlertItem) -> Unit,
    onMarkAsLearned: (AiAlertItem) -> Unit,
    onDismiss: () -> Unit,
    onAllowOnce: ((AiAlertItem) -> Unit)? = null,
    onAlwaysAllowRule: ((AiAlertItem) -> Unit)? = null
) {
    val lang = settings.language
    val roleClr = aiRoleColor(alert.role)
    val accent = if (alert.isAuditHighlight) AiAuditDarkRedText else roleClr

    MobileFormDialog(
        title = alert.title(lang),
        subtitle = "${if (lang == AiLanguage.ROMAN_URDU) alert.role.labelRomanUrdu else alert.role.labelEn} • ${if (alert.isFromOnlineAi) "Online AI" else "Offline Rules"}",
        accentColor = accent,
        onDismiss = onDismiss,
        footerContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Primary Row: Apply Fix (if available)
                if (alert.fixActionType != AiFixActionType.NONE) {
                    Button(
                        onClick = {
                            onApplyFix(alert)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .testTag("ai_alert_apply_fix_btn")
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = alert.fixLabel(lang).ifBlank { if (lang == AiLanguage.ROMAN_URDU) "Sahi Karein" else "Apply Fix" },
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Granular AI Rights Row: Allow This Once vs Always Allow Rule
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (onAllowOnce != null) onAllowOnce(alert) else onMarkAsLearned(alert)
                            onDismiss()
                        },
                        border = BorderStroke(1.dp, BorderLight),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .testTag("ai_alert_allow_once_btn")
                    ) {
                        Icon(Icons.Default.Done, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (lang == AiLanguage.ROMAN_URDU) "Sirf Is Baar" else "Allow Once",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyDark,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (onAlwaysAllowRule != null) onAlwaysAllowRule(alert) else onMarkAsLearned(alert)
                            onDismiss()
                        },
                        border = BorderStroke(1.dp, Color(0xFF7E57C2).copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .testTag("ai_alert_mark_learned_btn")
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, tint = Color(0xFF5E35B1), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (lang == AiLanguage.ROMAN_URDU) "Hamesha Ijazat" else "Always Rule",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF5E35B1),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    ) {
        // Role & Language Quick Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = roleClr.copy(alpha = 0.12f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(aiRoleIcon(alert.role), contentDescription = null, tint = roleClr, modifier = Modifier.size(14.dp))
                    Text(
                        text = if (lang == AiLanguage.ROMAN_URDU) alert.role.labelRomanUrdu else alert.role.labelEn,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = roleClr
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = WaterSkyLight,
                modifier = Modifier
                    .clickable { onToggleLanguage() }
                    .testTag("ai_dialog_toggle_lang_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.Translate, contentDescription = "Switch Language", tint = WaterNavyPrimary, modifier = Modifier.size(13.dp))
                    Text(
                        text = if (lang == AiLanguage.ROMAN_URDU) "Roman Urdu ⇄ EN" else "English ⇄ Roman Urdu",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyPrimary
                    )
                }
            }
        }

        if (alert.targetLabel.isNotBlank()) {
            Text(
                text = alert.targetLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = WaterNavyDark
            )
        }

        if (alert.metricsSummary.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (alert.isAuditHighlight) AiAuditLightRedBg else WaterSkyLight.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, if (alert.isAuditHighlight) AiAuditLightRedBorder else BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = alert.metricsSummary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (alert.isAuditHighlight) AiAuditDarkRedText else WaterNavyDark,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFF8FAFC),
            border = BorderStroke(1.dp, BorderLight),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (lang == AiLanguage.ROMAN_URDU) "Tafseel / Wajah:" else "Reason / Details:",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextSecondaryDark
                )
                Text(
                    text = alert.message(lang),
                    fontSize = 11.5.sp,
                    color = TextPrimaryDark,
                    lineHeight = 16.sp
                )
            }
        }

        if (alert.suggestion(lang).isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SuccessGreenLight.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(11.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(16.dp))
                    Column {
                        Text(
                            text = if (lang == AiLanguage.ROMAN_URDU) "Tajweez (How to Fix):" else "Recommended Action:",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = SuccessGreen
                        )
                        Text(
                            text = alert.suggestion(lang),
                            fontSize = 11.sp,
                            color = WaterNavyDark,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact live daily numbers shown at the top of the AI Assistant tab so the owner
 * has effortless daily delivery, expense, and cash oversight without manual digging.
 */
data class AiDailyBriefStats(
    val todaySales: Double = 0.0,
    val todayDeliveriesCount: Int = 0,
    val todayExpenses: Double = 0.0,
    val liveCashInHand: Double = 0.0
)

/**
 * Central "AI Business Assistant & Audit" modal with 2 clean tabs:
 * 1. Assistant: Live Daily Brief, 1-tap "Aaj ki Summary" + direct Share, Quick Chips, and Interactive AI Chat.
 * 2. Alerts: Role filter pills (All, Accountant, Auditor, Manager, CEO), Online Deep AI Analysis, and 1-click fixes.
 */
@Composable
fun AiAlertsInsightsDialog(
    alerts: List<AiAlertItem>,
    settings: AiSettings,
    onlineAiState: OnlineAiState,
    onToggleLanguage: () -> Unit,
    onRunOnlineAnalysis: () -> Unit,
    onApplyFix: (AiAlertItem) -> Unit,
    onMarkAsLearned: (AiAlertItem) -> Unit,
    onOpenAiSettings: () -> Unit,
    onDismiss: () -> Unit,
    isAdmin: Boolean = true,
    onMarkAsLearnedScoped: ((AiAlertItem, AiExceptionScope) -> Unit)? = null,
    chatMessages: List<AiChatMessage> = emptyList(),
    isChatStreaming: Boolean = false,
    todaySummaryText: String = "",
    dailyBrief: AiDailyBriefStats = AiDailyBriefStats(),
    onSendChatMessage: (String) -> Unit = {},
    onClearChat: () -> Unit = {},
    onShareText: (String) -> Unit = {}
) {
    val lang = settings.language
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Assistant, 1 = Alerts
    var selectedRoleFilter by remember { mutableStateOf<AiRole?>(null) }
    var focusedAlert by remember { mutableStateOf<AiAlertItem?>(null) }
    var chatInput by remember { mutableStateOf("") }

    val filteredAlerts = remember(alerts, selectedRoleFilter) {
        if (selectedRoleFilter == null) alerts else alerts.filter { it.role == selectedRoleFilter }
    }
    val auditCount = alerts.count { it.isAuditHighlight }
    val tipCount = alerts.count { it.isSuggestionIcon }

    fun handleScopedLearn(alert: AiAlertItem, scope: AiExceptionScope) {
        if (onMarkAsLearnedScoped != null) {
            onMarkAsLearnedScoped(alert, scope)
        } else {
            onMarkAsLearned(alert)
        }
    }

    if (focusedAlert != null) {
        AiAlertDetailDialog(
            alert = focusedAlert!!,
            settings = settings,
            onToggleLanguage = onToggleLanguage,
            onApplyFix = onApplyFix,
            onMarkAsLearned = { handleScopedLearn(it, AiExceptionScope.ONE_TIME) },
            onAllowOnce = { handleScopedLearn(it, AiExceptionScope.ONE_TIME) },
            onAlwaysAllowRule = { handleScopedLearn(it, AiExceptionScope.ALWAYS_RULE) },
            onDismiss = { focusedAlert = null }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = WaterSkySurface,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(min = 380.dp, max = 650.dp)
                .widthIn(max = 500.dp)
                .testTag("ai_insights_panel_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Compact, Smartly Aligned Header
                Surface(color = WaterNavyPrimary, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(WaterCyanBright.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = WaterCyanBright,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (lang == AiLanguage.ROMAN_URDU) "AI Plant Assistant" else "AI Plant Assistant",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = if (settings.mode == AiMode.HYBRID_ONLINE) "Hybrid AI" else "Smart Rules",
                                            color = WaterSkyLight.copy(alpha = 0.85f),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (auditCount > 0) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = Color(0xFFEF5350).copy(alpha = 0.28f)
                                            ) {
                                                Text(
                                                    text = "$auditCount Audit",
                                                    color = Color(0xFFFFCDD2),
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        if (tipCount > 0) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = WaterCyanBright.copy(alpha = 0.22f)
                                            ) {
                                                Text(
                                                    text = "$tipCount Tips",
                                                    color = WaterCyanBright,
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .clickable { onToggleLanguage() }
                                        .testTag("ai_panel_lang_toggle")
                                ) {
                                    Text(
                                        text = if (lang == AiLanguage.ROMAN_URDU) "UR" else "EN",
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                                if (isAdmin) {
                                    IconButton(
                                        onClick = {
                                            onDismiss()
                                            onOpenAiSettings()
                                        },
                                        modifier = Modifier.size(30.dp).testTag("ai_panel_open_settings_btn")
                                    ) {
                                        Icon(Icons.Default.Tune, contentDescription = "AI Settings", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                                IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        // Compact 2-Tab Switcher: Assistant vs Alerts & Audit
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color.White.copy(alpha = 0.13f))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                0 to (if (lang == AiLanguage.ROMAN_URDU) "Assistant & Summary" else "Assistant & Summary"),
                                1 to (if (alerts.isNotEmpty()) "Alerts & Audit (${alerts.size})" else "Alerts & Audit")
                            ).forEach { (idx, label) ->
                                val selected = activeTab == idx
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = if (selected) WaterCyanBright else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { activeTab = idx }
                                        .testTag(if (idx == 0) "ai_tab_assistant" else "ai_tab_alerts")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (selected) WaterNavyDark else Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        // Compact Role Filter Pills (visible on Alerts tab)
                        if (activeTab == 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                val allSelected = selectedRoleFilter == null
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (allSelected) WaterCyanBright else Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier.clickable { selectedRoleFilter = null }
                                ) {
                                    Text(
                                        text = "All (${alerts.size})",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (allSelected) WaterNavyDark else Color.White,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                                AiRole.entries.forEach { role ->
                                    val count = alerts.count { it.role == role }
                                    val isSel = selectedRoleFilter == role
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSel) WaterCyanBright else Color.White.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .clickable { selectedRoleFilter = role }
                                            .testTag("ai_filter_${role.name.lowercase()}")
                                    ) {
                                        Text(
                                            text = "${role.labelEn} ($count)",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSel) WaterNavyDark else Color.White,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (activeTab == 0) {
                    // =========================================================================
                    // TAB 1: PROACTIVE AI ASSISTANT + TODAY'S SUMMARY & SHARE + CHAT
                    // =========================================================================
                    val chatScrollState = rememberScrollState()
                    LaunchedEffect(chatMessages.size, chatMessages.lastOrNull()?.text?.length) {
                        chatScrollState.animateScrollTo(chatScrollState.maxValue)
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(chatScrollState)
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1. Live Daily Plant Brief Card (Effortless daily delivery & expense oversight)
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, WaterAqua.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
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
                                    Text(
                                        text = if (lang == AiLanguage.ROMAN_URDU) "Aaj ka Live Hisaab" else "Today's Live Overview",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = WaterNavyPrimary
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (auditCount == 0) SuccessGreenLight else AiAuditLightRedBg
                                    ) {
                                        Text(
                                            text = if (auditCount == 0) {
                                                if (lang == AiLanguage.ROMAN_URDU) "Sab Smooth Hai" else "All Clear"
                                            } else {
                                                "$auditCount Audit"
                                            },
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (auditCount == 0) SuccessGreen else AiAuditDarkRedText,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AiBriefMetricPill(
                                        label = "Sale (${dailyBrief.todayDeliveriesCount})",
                                        value = "Rs.${dailyBrief.todaySales.toInt()}",
                                        accent = WaterNavyPrimary,
                                        bg = WaterSkyLight,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AiBriefMetricPill(
                                        label = "Expenses",
                                        value = "Rs.${dailyBrief.todayExpenses.toInt()}",
                                        accent = ErrorRed,
                                        bg = ErrorRedLight.copy(alpha = 0.65f),
                                        modifier = Modifier.weight(1f)
                                    )
                                    AiBriefMetricPill(
                                        label = "Cash Hand",
                                        value = "Rs.${dailyBrief.liveCashInHand.toInt()}",
                                        accent = SuccessGreen,
                                        bg = SuccessGreenLight.copy(alpha = 0.75f),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                // Primary 1-Tap Today's Summary & Direct Share Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            onSendChatMessage(
                                                if (lang == AiLanguage.ROMAN_URDU) "Aaj ki summary do" else "Give me today's summary"
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = WaterNavyPrimary, contentColor = Color.White),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .height(34.dp)
                                            .testTag("ai_btn_today_summary")
                                    ) {
                                        Icon(Icons.Default.Summarize, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (lang == AiLanguage.ROMAN_URDU) "Aaj ki Summary" else "Today's Summary",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            if (todaySummaryText.isNotBlank()) {
                                                onShareText(todaySummaryText)
                                            }
                                        },
                                        enabled = todaySummaryText.isNotBlank(),
                                        border = BorderStroke(1.dp, SuccessGreen),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                            .testTag("ai_btn_share_today_summary")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = "Share Summary", tint = SuccessGreen, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (lang == AiLanguage.ROMAN_URDU) "Share Karein" else "Share",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = SuccessGreen,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // 2. Quick Assistant Prompt Chips
                        val quickPrompts = remember(lang) {
                            if (lang == AiLanguage.ROMAN_URDU) {
                                listOf(
                                    "Aaj ke kharchay batao",
                                    "Udhaar kis se lena hai?",
                                    "Stock check karo",
                                    "Cash closing status"
                                )
                            } else {
                                listOf(
                                    "Today's expenses",
                                    "Pending receivables",
                                    "Check low stock",
                                    "Cash status"
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            quickPrompts.forEach { prompt ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White,
                                    border = BorderStroke(0.8.dp, BorderLight),
                                    modifier = Modifier.clickable(enabled = !isChatStreaming) {
                                        onSendChatMessage(prompt)
                                    }
                                ) {
                                    Text(
                                        text = prompt,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WaterNavyPrimary,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            if (chatMessages.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = ErrorRedLight.copy(alpha = 0.6f),
                                    modifier = Modifier.clickable { onClearChat() }
                                ) {
                                    Text(
                                        text = "Clear",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ErrorRed,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }

                        // 3. Chat History Feed (with direct Share icon on every AI assistant reply!)
                        if (chatMessages.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White,
                                border = BorderStroke(0.6.dp, BorderLight),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Assistant, contentDescription = null, tint = WaterAqua, modifier = Modifier.size(20.dp))
                                    Text(
                                        text = if (lang == AiLanguage.ROMAN_URDU) {
                                            "Mujh se kuch bhi poochain — jaise 'Aaj ki summary do', 'Aaj ke kharchay', ya 'Udhaar list'. Har jawab 1-click mein share kar sakte hain."
                                        } else {
                                            "Ask me anything — e.g. 'Today's summary', 'Today's expenses', or 'Top udhaar'. Every summary can be shared in 1 tap."
                                        },
                                        fontSize = 10.sp,
                                        color = TextSecondaryDark,
                                        lineHeight = 14.sp
                                    )
                                }
                            }
                        } else {
                            chatMessages.forEach { msg ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(
                                            topStart = 12.dp,
                                            topEnd = 12.dp,
                                            bottomStart = if (msg.isUser) 12.dp else 4.dp,
                                            bottomEnd = if (msg.isUser) 4.dp else 12.dp
                                        ),
                                        color = if (msg.isUser) WaterNavyPrimary else Color.White,
                                        border = if (msg.isUser) null else BorderStroke(0.8.dp, BorderLight),
                                        modifier = Modifier.widthIn(max = 360.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (msg.isStreaming && msg.text.isBlank()) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(13.dp), color = WaterNavyPrimary)
                                                    Text(
                                                        text = if (lang == AiLanguage.ROMAN_URDU) "Jawab tayyar ho raha hai..." else "Thinking...",
                                                        fontSize = 10.sp,
                                                        color = TextSecondaryDark
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    text = msg.text,
                                                    fontSize = 10.5.sp,
                                                    color = if (msg.isUser) Color.White else TextPrimaryDark,
                                                    lineHeight = 15.sp
                                                )
                                            }

                                            // Direct Share button on every completed AI assistant reply!
                                            if (!msg.isUser && !msg.isStreaming && msg.text.isNotBlank()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.End
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = SuccessGreenLight,
                                                        modifier = Modifier
                                                            .clickable { onShareText(msg.text) }
                                                            .testTag("ai_share_msg_${msg.id}")
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                        ) {
                                                            Icon(Icons.Default.Share, contentDescription = "Share Reply", tint = SuccessGreen, modifier = Modifier.size(12.dp))
                                                            Text(
                                                                text = if (lang == AiLanguage.ROMAN_URDU) "Share" else "Share",
                                                                fontSize = 8.5.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = SuccessGreen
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

                    // 4. Compact Bottom Chat Input Bar
                    Surface(
                        color = Color.White,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = chatInput,
                                onValueChange = { chatInput = it },
                                placeholder = {
                                    Text(
                                        text = if (lang == AiLanguage.ROMAN_URDU) "Likhein: Aaj ki summary do..." else "Ask: Today's summary...",
                                        fontSize = 10.5.sp,
                                        color = TextMuted
                                    )
                                },
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_chat_input")
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (chatInput.isNotBlank() && !isChatStreaming) WaterNavyPrimary else Color(0xFFCBD5E1),
                                modifier = Modifier
                                    .size(44.dp)
                                    .clickable(enabled = chatInput.isNotBlank() && !isChatStreaming) {
                                        val q = chatInput.trim()
                                        chatInput = ""
                                        onSendChatMessage(q)
                                    }
                                    .testTag("ai_chat_send_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // =========================================================================
                    // TAB 2: AUDIT ALERTS & ONLINE DEEP INSIGHTS
                    // =========================================================================
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!settings.enabled) {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null, tint = TextMuted, modifier = Modifier.size(28.dp))
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = if (lang == AiLanguage.ROMAN_URDU) "AI Monitoring abhi OFF hai." else "AI Monitoring is currently turned OFF.",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = WaterNavyDark
                                    )
                                    if (isAdmin) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Button(
                                            onClick = {
                                                onDismiss()
                                                onOpenAiSettings()
                                            },
                                            colors = waterPrimaryButtonColors()
                                        ) {
                                            Text(if (lang == AiLanguage.ROMAN_URDU) "Settings > AI Kholen" else "Open Settings > AI", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        } else {
                            // Online AI Deep Analysis Card (Hybrid Mode)
                            if (settings.mode == AiMode.HYBRID_ONLINE) {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, WaterAqua.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Online Deep AI Analysis (CEO & Advisor)",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = WaterNavyPrimary
                                                )
                                                Text(
                                                    text = if (lang == AiLanguage.ROMAN_URDU) "Live data par deep business aur app improvement mashwaray" else "Deep live analysis, business insights & app improvements",
                                                    fontSize = 9.5.sp,
                                                    color = TextSecondaryDark
                                                )
                                            }
                                            Button(
                                                onClick = onRunOnlineAnalysis,
                                                enabled = onlineAiState !is OnlineAiState.Loading,
                                                colors = ButtonDefaults.buttonColors(containerColor = WaterNavyPrimary, contentColor = Color.White),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.height(34.dp).testTag("run_online_ai_analysis_btn")
                                            ) {
                                                if (onlineAiState is OnlineAiState.Loading) {
                                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                                } else {
                                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Analyze", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }

                                        when (onlineAiState) {
                                            is OnlineAiState.Idle -> {
                                                Text(
                                                    text = if (lang == AiLanguage.ROMAN_URDU) "Offline rules foran active hain. Deep CEO analysis ke liye 'Analyze' dabayein." else "Offline rules are active instantly. Tap 'Analyze' for deep CEO insights.",
                                                    fontSize = 10.sp,
                                                    color = TextSecondaryDark
                                                )
                                            }
                                            is OnlineAiState.Loading -> {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp), color = WaterNavyPrimary)
                                                    Text(
                                                        text = if (lang == AiLanguage.ROMAN_URDU) "Online AI aap ke live data ka jaiza le raha hai..." else "Online AI is analyzing your live plant data...",
                                                        fontSize = 10.5.sp,
                                                        color = WaterNavyPrimary,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                            is OnlineAiState.Error -> {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = AiAuditLightRedBg,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(
                                                        text = onlineAiState.message,
                                                        fontSize = 10.sp,
                                                        color = AiAuditDarkRedText,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.padding(8.dp)
                                                    )
                                                }
                                            }
                                            is OnlineAiState.Success -> {
                                                if (onlineAiState.executiveSummary.isNotBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = WaterSkyLight.copy(alpha = 0.7f),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Text(
                                                            text = onlineAiState.executiveSummary,
                                                            fontSize = 10.5.sp,
                                                            color = WaterNavyDark,
                                                            lineHeight = 15.sp,
                                                            modifier = Modifier.padding(10.dp)
                                                        )
                                                    }
                                                }
                                                if (onlineAiState.businessImprovements.isNotEmpty()) {
                                                    Text(
                                                        text = if (lang == AiLanguage.ROMAN_URDU) "Business Behtari Mashwaray:" else "Business Improvement Ideas:",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = SuccessGreen
                                                    )
                                                    onlineAiState.businessImprovements.forEach { tip ->
                                                        Text("• $tip", fontSize = 10.sp, color = TextPrimaryDark, lineHeight = 14.sp)
                                                    }
                                                }
                                                if (onlineAiState.appImprovements.isNotEmpty()) {
                                                    Text(
                                                        text = if (lang == AiLanguage.ROMAN_URDU) "App Behtari Suggestions:" else "App Improvement Suggestions:",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color(0xFF6A1B9A)
                                                    )
                                                    onlineAiState.appImprovements.forEach { tip ->
                                                        Text("• $tip", fontSize = 10.sp, color = TextPrimaryDark, lineHeight = 14.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (filteredAlerts.isEmpty()) {
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Default.Verified, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(30.dp))
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = if (lang == AiLanguage.ROMAN_URDU) "Sab theek hai! Is filter mein koi issue ya alert nahi mila." else "All clear! No alerts detected in this category.",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = SuccessGreen
                                        )
                                    }
                                }
                            } else {
                                filteredAlerts.forEach { item ->
                                    val roleColor = aiRoleColor(item.role)
                                    val bgColor = if (item.isAuditHighlight) AiAuditLightRedBg else Color.White
                                    val borderColor = if (item.isAuditHighlight) AiAuditLightRedBorder else BorderLight

                                    Card(
                                        shape = RoundedCornerShape(10.dp),
                                        colors = CardDefaults.cardColors(containerColor = bgColor),
                                        border = BorderStroke(1.dp, borderColor),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { focusedAlert = item }
                                            .testTag("ai_alert_card_${item.id}")
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Surface(
                                                        shape = RoundedCornerShape(5.dp),
                                                        color = roleColor.copy(alpha = 0.14f)
                                                    ) {
                                                        Text(
                                                            text = item.role.labelEn,
                                                            fontSize = 8.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = roleColor,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                        )
                                                    }
                                                    if (item.isFromOnlineAi) {
                                                        Surface(shape = RoundedCornerShape(5.dp), color = Color(0xFFEDE7F6)) {
                                                            Text(
                                                                text = "Online AI",
                                                                fontSize = 7.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color(0xFF5E35B1),
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(5.dp),
                                                    color = when (item.severity) {
                                                        AiAlertSeverity.CRITICAL -> AiAuditDarkRedText
                                                        AiAlertSeverity.AUDIT_WARNING -> Color(0xFFD32F2F)
                                                        AiAlertSeverity.SUGGESTION -> AiSuggestionAmberIcon
                                                    }
                                                ) {
                                                    Text(
                                                        text = when (item.severity) {
                                                            AiAlertSeverity.CRITICAL -> "CRITICAL"
                                                            AiAlertSeverity.AUDIT_WARNING -> "AUDIT"
                                                            AiAlertSeverity.SUGGESTION -> "TIP"
                                                        },
                                                        fontSize = 7.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                    )
                                                }
                                            }

                                            Text(
                                                text = item.title(lang),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (item.isAuditHighlight) AiAuditDarkRedText else WaterNavyDark
                                            )
                                            Text(
                                                text = item.message(lang),
                                                fontSize = 9.5.sp,
                                                color = TextPrimaryDark,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                lineHeight = 13.sp
                                            )
                                            if (item.metricsSummary.isNotBlank()) {
                                                Text(
                                                    text = item.metricsSummary,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = TextSecondaryDark,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                TextButton(
                                                    onClick = { handleScopedLearn(item, AiExceptionScope.ONE_TIME) },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                    modifier = Modifier.height(26.dp)
                                                ) {
                                                    Text(
                                                        text = if (lang == AiLanguage.ROMAN_URDU) "Sirf Is Baar" else "Once",
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = WaterNavyPrimary
                                                    )
                                                }
                                                TextButton(
                                                    onClick = { handleScopedLearn(item, AiExceptionScope.ALWAYS_RULE) },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                    modifier = Modifier.height(26.dp)
                                                ) {
                                                    Text(
                                                        text = if (lang == AiLanguage.ROMAN_URDU) "Hamesha" else "Always",
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF5E35B1)
                                                    )
                                                }
                                                if (item.fixActionType != AiFixActionType.NONE) {
                                                    Button(
                                                        onClick = { onApplyFix(item) },
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = if (item.isAuditHighlight) AiAuditDarkRedText else WaterNavyPrimary,
                                                            contentColor = Color.White
                                                        ),
                                                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                                                        shape = RoundedCornerShape(7.dp),
                                                        modifier = Modifier.height(26.dp)
                                                    ) {
                                                        Text(
                                                            text = item.fixLabel(lang).ifBlank { "Fix" },
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold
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
            }
        }
    }
}

@Composable
private fun AiBriefMetricPill(
    label: String,
    value: String,
    accent: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = accent.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
