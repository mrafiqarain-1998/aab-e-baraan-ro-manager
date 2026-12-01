package com.example.model

enum class AiRole(val labelEn: String, val labelRomanUrdu: String) {
    ACCOUNTANT("Accountant", "Accountant (Hisaab)"),
    AUDITOR("Auditor", "Auditor (Leak & Bug Check)"),
    MANAGER("Manager", "Manager (Stock & Udhaar)"),
    CEO("CEO", "CEO (Sales & Growth)")
}

enum class AiMode(val labelEn: String, val labelRomanUrdu: String) {
    OFFLINE_ONLY("Offline Rules Only", "Sirf Offline Rules"),
    HYBRID_ONLINE("Hybrid Offline + Online AI", "Hybrid (Offline + Online AI)")
}

enum class AiLanguage(val label: String) {
    ROMAN_URDU("Roman Urdu"),
    ENGLISH("English")
}

enum class AiAlertSeverity {
    SUGGESTION,    // Shows blinking suggestion icon on matching row/card
    AUDIT_WARNING, // Shows light-red audit highlight + clickable audit detail
    CRITICAL       // Shows light-red audit highlight + urgent clickable audit detail
}

enum class AiTargetType {
    DELIVERY,
    EXPENSE,
    PAYMENT,
    INVENTORY_BOTTLE,
    INVENTORY_MATERIAL,
    CUSTOMER,
    CASH_CLOSING,
    GLOBAL
}

enum class AiFixActionType {
    NONE,
    RECLASSIFY_EXPENSE_TO_CAPEX,
    RECLASSIFY_EXPENSE_TO_OPEX,
    RECLASSIFY_EXPENSE_TO_DAILY,
    RECLASSIFY_EXPENSE_TO_MONTHLY,
    FIX_DELIVERY_RATE_AND_TOTAL,
    RECOMPUTE_DELIVERY_TOTAL,
    OPEN_CASH_CLOSING,
    OPEN_RECEIVE_PAYMENT,
    OPEN_INVENTORY
}

data class AiAlertItem(
    val id: String = "",
    val ruleKey: String = "",
    val role: AiRole = AiRole.ACCOUNTANT,
    val severity: AiAlertSeverity = AiAlertSeverity.SUGGESTION,
    val targetType: AiTargetType = AiTargetType.GLOBAL,
    val targetId: String = "",
    val targetLabel: String = "",
    val titleEn: String = "",
    val titleRomanUrdu: String = "",
    val messageEn: String = "",
    val messageRomanUrdu: String = "",
    val suggestionEn: String = "",
    val suggestionRomanUrdu: String = "",
    val fixActionType: AiFixActionType = AiFixActionType.NONE,
    val fixLabelEn: String = "",
    val fixLabelRomanUrdu: String = "",
    val fixPayload: String = "",
    val metricsSummary: String = "",
    val isFromOnlineAi: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun title(lang: AiLanguage): String =
        if (lang == AiLanguage.ROMAN_URDU) titleRomanUrdu.ifBlank { titleEn } else titleEn.ifBlank { titleRomanUrdu }

    fun message(lang: AiLanguage): String =
        if (lang == AiLanguage.ROMAN_URDU) messageRomanUrdu.ifBlank { messageEn } else messageEn.ifBlank { messageRomanUrdu }

    fun suggestion(lang: AiLanguage): String =
        if (lang == AiLanguage.ROMAN_URDU) suggestionRomanUrdu.ifBlank { suggestionEn } else suggestionEn.ifBlank { suggestionRomanUrdu }

    fun fixLabel(lang: AiLanguage): String =
        if (lang == AiLanguage.ROMAN_URDU) fixLabelRomanUrdu.ifBlank { fixLabelEn } else fixLabelEn.ifBlank { fixLabelRomanUrdu }

    val isAuditHighlight: Boolean
        get() = severity == AiAlertSeverity.AUDIT_WARNING || severity == AiAlertSeverity.CRITICAL

    val isSuggestionIcon: Boolean
        get() = severity == AiAlertSeverity.SUGGESTION
}

data class AiKeywordRule(
    val id: String = "",
    val keyword: String = "",
    val targetCategory: String = "CAPEX" // "CAPEX", "OPEX", "DAILY", "MONTHLY"
)

data class AiCustomerCycleOverride(
    val id: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val cycleDays: Int = 7
)

enum class AiExceptionScope(val labelEn: String, val labelRomanUrdu: String) {
    ONE_TIME("Allow This Once", "Sirf Is Baar Theek Hai"),
    ALWAYS_RULE("Always Allow Rule", "Hamesha Ijazat Dein")
}

data class AiIgnoredException(
    val id: String = "",
    val fingerprint: String = "",
    val ruleKey: String = "",
    val label: String = "",
    val scope: AiExceptionScope = AiExceptionScope.ONE_TIME,
    val createdAt: Long = System.currentTimeMillis()
)

data class AiChatMessage(
    val id: String = "",
    val isUser: Boolean = true,
    val text: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
    val isError: Boolean = false
)

data class AiSettings(
    val enabled: Boolean = true,
    val mode: AiMode = AiMode.HYBRID_ONLINE,
    val language: AiLanguage = AiLanguage.ROMAN_URDU,
    val accountantEnabled: Boolean = true,
    val auditorEnabled: Boolean = true,
    val managerEnabled: Boolean = true,
    val ceoEnabled: Boolean = true,
    val showBlinkingIcons: Boolean = true,
    val showRedAuditHighlights: Boolean = true,
    val dailyClosingReminderHour: Int = 20, // 8:00 PM
    val dailyClosingReminderMinute: Int = 0,
    val salesDropThresholdPercent: Int = 15,
    val lowStockThresholdBottles: Int = 20,
    val lowStockThresholdMaterial: Int = 10,
    val defaultUdhaarGraceDays: Int = 7,
    val customKeywordRules: List<AiKeywordRule> = emptyList(),
    val customerCycleOverrides: List<AiCustomerCycleOverride> = emptyList(),
    val ignoredExceptions: List<AiIgnoredException> = emptyList()
) {
    fun isRoleEnabled(role: AiRole): Boolean = when (role) {
        AiRole.ACCOUNTANT -> accountantEnabled
        AiRole.AUDITOR -> auditorEnabled
        AiRole.MANAGER -> managerEnabled
        AiRole.CEO -> ceoEnabled
    }
}

sealed interface OnlineAiState {
    data object Idle : OnlineAiState
    data object Loading : OnlineAiState
    data class Success(
        val executiveSummary: String,
        val roleInsights: List<AiAlertItem>,
        val businessImprovements: List<String>,
        val appImprovements: List<String>,
        val generatedAt: Long = System.currentTimeMillis()
    ) : OnlineAiState

    data class Error(val message: String) : OnlineAiState
}
