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
    onAlwaysAllowRule: ((AiAlertItem) -> Unit)? = null,
    onAskAi: ((AiAlertItem) -> Unit)? = null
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
                // Primary Row: Apply Fix (if available) + Ask AI Chat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                                .weight(1f)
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
                    if (onAskAi != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onAskAi(alert)
                            },
                            border = BorderStroke(1.dp, WaterNavyPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .testTag("ai_alert_ask_ai_btn")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (lang == AiLanguage.ROMAN_URDU) "AI se Poochain" else "Ask AI",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = WaterNavyPrimary,
                                maxLines = 1
                            )
                        }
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
 * Central "AI Alerts & Insights" summary drawer/modal with role filter chips
 * (All, Accountant, Auditor, Manager, CEO), Roman Urdu / English toggle,
 * 1-click fixes, and Online Gemini Deep Analysis trigger.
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
    chatMessages: List<AiChatMessage> = emptyList(),
    isChatStreaming: Boolean = false,
    spellCheckEnabled: Boolean = true,
    onSendChatMessage: (String) -> Unit = {},
    onClearChat: () -> Unit = {},
    onMarkAsLearnedScoped: ((AiAlertItem, AiExceptionScope) -> Unit)? = null
) {
    val lang = settings.language
    var activeTab by remember { mutableStateOf(0) } // 0 = Alerts & Audit, 1 = Ask AI Chat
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

    fun jumpToChatWithAlert(alert: AiAlertItem) {
        activeTab = 1
        val prompt = if (lang == AiLanguage.ROMAN_URDU) {
            "Is alert ko detail mein samjhao aur best hal batao: \"${alert.title(lang)}\" — ${alert.message(lang)}"
        } else {
            "Explain this alert in detail and recommend the best solution: \"${alert.title(lang)}\" — ${alert.message(lang)}"
        }
        onSendChatMessage(prompt)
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
            onAskAi = { jumpToChatWithAlert(it) },
            onDismiss = { focusedAlert = null }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = WaterSkySurface,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .widthIn(max = 540.dp)
                .testTag("ai_insights_panel_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = WaterNavyPrimary, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(WaterCyanBright.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = WaterCyanBright, modifier = Modifier.size(20.dp))
                                }
                                Column {
                                    Text(
                                        text = "AI Business Partner",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "${if (settings.mode == AiMode.HYBRID_ONLINE) "Gemini Hybrid" else "Offline Rules"} • $auditCount Audit, $tipCount Tips",
                                        color = WaterSkyLight.copy(alpha = 0.85f),
                                        fontSize = 9.5.sp
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .clickable { onToggleLanguage() }
                                        .testTag("ai_panel_lang_toggle")
                                ) {
                                    Text(
                                        text = if (lang == AiLanguage.ROMAN_URDU) "Roman Urdu" else "English",
                                        color = Color.White,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                                // AI Settings gear is strictly Admin-only; other users still use Audit, Tips & AI Chat!
                                if (isAdmin) {
                                    IconButton(
                                        onClick = {
                                            onDismiss()
                                            onOpenAiSettings()
                                        },
                                        modifier = Modifier.size(34.dp).testTag("ai_panel_open_settings_btn")
                                    ) {
                                        Icon(Icons.Default.Tune, contentDescription = "AI Settings", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Modern 2-Tab Switcher: Audit & Alerts | Ask AI Chat (Gemini)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (activeTab == 0) WaterCyanBright else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clickable { activeTab = 0 }
                                    .testTag("ai_tab_audit_alerts")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Insights,
                                        contentDescription = null,
                                        tint = if (activeTab == 0) WaterNavyDark else Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Audit & Tips (${alerts.size})",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (activeTab == 0) WaterNavyDark else Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (activeTab == 1) WaterCyanBright else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clickable { activeTab = 1 }
                                    .testTag("ai_tab_gemini_chat")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Forum,
                                        contentDescription = null,
                                        tint = if (activeTab == 1) WaterNavyDark else Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (lang == AiLanguage.ROMAN_URDU) "Ask AI (Chat)" else "Ask AI Chat",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (activeTab == 1) WaterNavyDark else Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        if (activeTab == 0) {
                            Spacer(modifier = Modifier.height(8.dp))
                            // Role Filter Chips
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val allSelected = selectedRoleFilter == null
                                FilterChip(
                                    selected = allSelected,
                                    onClick = { selectedRoleFilter = null },
                                    label = { Text("All (${alerts.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = WaterCyanBright,
                                        selectedLabelColor = WaterNavyDark,
                                        containerColor = Color.White.copy(alpha = 0.14f),
                                        labelColor = Color.White
                                    ),
                                    border = null,
                                    modifier = Modifier.height(30.dp)
                                )
                                AiRole.entries.forEach { role ->
                                    val count = alerts.count { it.role == role }
                                    val isSel = selectedRoleFilter == role
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { selectedRoleFilter = role },
                                        label = { Text("${role.labelEn} ($count)", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = WaterCyanBright,
                                            selectedLabelColor = WaterNavyDark,
                                            containerColor = Color.White.copy(alpha = 0.14f),
                                            labelColor = Color.White
                                        ),
                                        border = null,
                                        modifier = Modifier.height(30.dp).testTag("ai_filter_${role.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }

                if (activeTab == 1) {
                    // =============================================================
                    // TAB 1: GEMINI / CHATGPT-GRADE INTERACTIVE AI CHAT
                    // =============================================================
                    val chatScroll = rememberScrollState()
                    LaunchedEffect(chatMessages.size, chatMessages.lastOrNull()?.text?.length) {
                        chatScroll.animateScrollTo(chatScroll.maxValue)
                    }

                    val quickPrompts = remember(lang) {
                        if (lang == AiLanguage.ROMAN_URDU) {
                            listOf(
                                "Aaj ka mukammal hisaab aur profit batao",
                                "Kis customer ka udhaar sab se zyada overdue hai?",
                                "Expenses kam karne ke 3 smart mashwaray do",
                                "Stock aur bottles ki live halat check karo"
                            )
                        } else {
                            listOf(
                                "Summarize today's sales, cash & profit",
                                "Which customers have the highest overdue udhaar?",
                                "Give 3 practical ways to cut plant expenses",
                                "Check current bottle & material stock health"
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        // Messages list
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(chatScroll)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (chatMessages.isEmpty()) {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, WaterAqua.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(20.dp))
                                            Text(
                                                text = if (lang == AiLanguage.ROMAN_URDU) "Gemini AI Business Assistant" else "Gemini AI Business Assistant",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = WaterNavyDark
                                            )
                                        }
                                        Text(
                                            text = if (lang == AiLanguage.ROMAN_URDU)
                                                "Apne plant ke live data (sales, cash, udhaar, expenses, stock) ke baaray mein koi bhi sawaal poochain — bilkul Gemini / ChatGPT ki tarah foran jawab milega."
                                            else
                                                "Ask anything about your live plant data — sales, cash drawer, udhaar recovery, expenses, or stock — and get instant Gemini-powered guidance.",
                                            fontSize = 10.5.sp,
                                            color = TextSecondaryDark,
                                            lineHeight = 15.sp
                                        )
                                        HorizontalDivider(color = BorderLight)
                                        Text(
                                            text = if (lang == AiLanguage.ROMAN_URDU) "Quick Sawaalat:" else "Quick Prompts:",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = WaterNavyPrimary
                                        )
                                        quickPrompts.forEach { prompt ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = WaterSkyLight.copy(alpha = 0.7f),
                                                border = BorderStroke(1.dp, WaterAqua.copy(alpha = 0.3f)),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable(enabled = !isChatStreaming) {
                                                        onSendChatMessage(prompt)
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = prompt,
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = WaterNavyDark,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                                        contentDescription = null,
                                                        tint = WaterNavyPrimary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = onClearChat,
                                        enabled = !isChatStreaming,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("ai_chat_clear_btn")
                                    ) {
                                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Chat", tint = TextSecondaryDark, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (lang == AiLanguage.ROMAN_URDU) "Nayi Chat" else "New Chat",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextSecondaryDark
                                        )
                                    }
                                }

                                chatMessages.forEach { msg ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(
                                                topStart = 14.dp,
                                                topEnd = 14.dp,
                                                bottomStart = if (msg.isUser) 14.dp else 4.dp,
                                                bottomEnd = if (msg.isUser) 4.dp else 14.dp
                                            ),
                                            color = when {
                                                msg.isUser -> WaterNavyPrimary
                                                msg.isError -> AiAuditLightRedBg
                                                else -> Color.White
                                            },
                                            border = if (msg.isUser) null else BorderStroke(
                                                1.dp,
                                                if (msg.isError) AiAuditLightRedBorder else BorderLight
                                            ),
                                            modifier = Modifier.widthIn(max = 360.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (!msg.isUser) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.AutoAwesome,
                                                            contentDescription = null,
                                                            tint = if (msg.isError) AiAuditDarkRedText else WaterAqua,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Text(
                                                            text = "Gemini AI",
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = if (msg.isError) AiAuditDarkRedText else WaterNavyPrimary
                                                        )
                                                    }
                                                }
                                                if (msg.isStreaming && msg.text.isBlank()) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp), color = WaterNavyPrimary)
                                                        Text(
                                                            text = if (lang == AiLanguage.ROMAN_URDU) "Soch raha hai..." else "Thinking...",
                                                            fontSize = 10.5.sp,
                                                            color = TextSecondaryDark
                                                        )
                                                    }
                                                } else {
                                                    Text(
                                                        text = msg.text + if (msg.isStreaming) " ▍" else "",
                                                        fontSize = 11.5.sp,
                                                        color = when {
                                                            msg.isUser -> Color.White
                                                            msg.isError -> AiAuditDarkRedText
                                                            else -> TextPrimaryDark
                                                        },
                                                        lineHeight = 16.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Chat Input Bar + Spell Check Bar
                        Surface(
                            color = Color.White,
                            shadowElevation = 6.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                com.example.util.SpellCheckSuggestionBar(
                                    text = chatInput,
                                    enabled = spellCheckEnabled,
                                    onApplyText = { chatInput = it }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = chatInput,
                                        onValueChange = { chatInput = it },
                                        placeholder = {
                                            Text(
                                                text = if (lang == AiLanguage.ROMAN_URDU) "AI se kuch bhi poochain..." else "Ask Gemini AI anything...",
                                                fontSize = 11.5.sp,
                                                maxLines = 1
                                            )
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = TextPrimaryDark,
                                            unfocusedTextColor = TextPrimaryDark,
                                            focusedBorderColor = WaterNavyPrimary,
                                            unfocusedBorderColor = BorderLight
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("ai_chat_input_field")
                                    )
                                    FilledIconButton(
                                        onClick = {
                                            val q = chatInput.trim()
                                            if (q.isNotEmpty() && !isChatStreaming) {
                                                chatInput = ""
                                                onSendChatMessage(q)
                                            }
                                        },
                                        enabled = chatInput.isNotBlank() && !isChatStreaming,
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = WaterNavyPrimary,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("ai_chat_send_btn")
                                    ) {
                                        if (isChatStreaming) {
                                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                        } else {
                                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // =============================================================
                    // TAB 0: AUDIT ALERTS & ONLINE DEEP INSIGHTS
                    // =============================================================
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                                    text = if (lang == AiLanguage.ROMAN_URDU) "Offline rules foran active hain. Deep CEO analysis ke liye 'Analyze' dabayein ya 'Ask AI' tab mein direct sawaal poochain." else "Offline rules are active instantly. Tap 'Analyze' for deep CEO insights or switch to 'Ask AI Chat'.",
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
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = bgColor),
                                        border = BorderStroke(1.dp, borderColor),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { focusedAlert = item }
                                            .testTag("ai_alert_card_${item.id}")
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = roleColor.copy(alpha = 0.14f)
                                                    ) {
                                                        Text(
                                                            text = item.role.labelEn,
                                                            fontSize = 8.5.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = roleColor,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                    if (item.isFromOnlineAi) {
                                                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFEDE7F6)) {
                                                            Text(
                                                                text = "Online AI",
                                                                fontSize = 8.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color(0xFF5E35B1),
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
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
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }

                                            Text(
                                                text = item.title(lang),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (item.isAuditHighlight) AiAuditDarkRedText else WaterNavyDark
                                            )
                                            Text(
                                                text = item.message(lang),
                                                fontSize = 10.sp,
                                                color = TextPrimaryDark,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis,
                                                lineHeight = 14.sp
                                            )
                                            if (item.metricsSummary.isNotBlank()) {
                                                Text(
                                                    text = item.metricsSummary,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextSecondaryDark
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                TextButton(
                                                    onClick = { handleScopedLearn(item, AiExceptionScope.ONE_TIME) },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(28.dp)
                                                ) {
                                                    Text(
                                                        text = if (lang == AiLanguage.ROMAN_URDU) "Sirf Is Baar" else "Once",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = WaterNavyPrimary
                                                    )
                                                }
                                                TextButton(
                                                    onClick = { handleScopedLearn(item, AiExceptionScope.ALWAYS_RULE) },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(28.dp)
                                                ) {
                                                    Text(
                                                        text = if (lang == AiLanguage.ROMAN_URDU) "Hamesha" else "Always",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF5E35B1)
                                                    )
                                                }
                                                TextButton(
                                                    onClick = { jumpToChatWithAlert(item) },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(28.dp)
                                                ) {
                                                    Text(
                                                        text = "Ask AI",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = WaterAqua
                                                    )
                                                }
                                                if (item.fixActionType != AiFixActionType.NONE) {
                                                    Button(
                                                        onClick = { onApplyFix(item) },
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = if (item.isAuditHighlight) AiAuditDarkRedText else WaterNavyPrimary,
                                                            contentColor = Color.White
                                                        ),
                                                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                                                        shape = RoundedCornerShape(7.dp),
                                                        modifier = Modifier.height(28.dp)
                                                    ) {
                                                        Text(
                                                            text = item.fixLabel(lang).ifBlank { "Fix" },
                                                            fontSize = 9.5.sp,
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
