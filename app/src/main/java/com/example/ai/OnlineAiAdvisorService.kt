package com.example.ai

import android.util.Log
import com.example.model.*
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "OnlineAiAdvisor"

/**
 * Server-side Online AI Engine powered by Firebase AI Logic (`gemini-3.8-flash`).
 * Provides deep business analysis, natural Roman Urdu / English explanations,
 * cross-role audit summaries, and actionable app & operations improvement advice.
 */
class OnlineAiAdvisorService {

    private val responseSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "executiveSummary" to Schema.string(
                    description = "Concise 2-4 sentence executive overview of the water plant's current health, cash flow, and urgent priorities."
                ),
                "roleInsights" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "role" to Schema.enumeration(
                                values = listOf("ACCOUNTANT", "AUDITOR", "MANAGER", "CEO"),
                                description = "AI perspective role"
                            ),
                            "severity" to Schema.enumeration(
                                values = listOf("SUGGESTION", "AUDIT_WARNING", "CRITICAL"),
                                description = "Severity level"
                            ),
                            "title" to Schema.string(description = "Short punchy headline"),
                            "message" to Schema.string(description = "Detailed explanation citing real numbers from the business snapshot"),
                            "recommendation" to Schema.string(description = "Concrete next action to take today")
                        )
                    ),
                    description = "3 to 6 high-value insights distributed across enabled AI roles."
                ),
                "businessImprovements" to Schema.array(
                    items = Schema.string(),
                    description = "3 practical business growth, cost control, or udhaar collection tips tailored to this RO water plant."
                ),
                "appImprovements" to Schema.array(
                    items = Schema.string(),
                    description = "2 to 3 practical suggestions to improve the water delivery app workflow itself based on observed patterns."
                )
            )
        )
    }

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@OnlineAiAdvisorService.responseSchema
                temperature = 0.35f
            }
        )
    }

    private val chatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                temperature = 0.55f
            }
        )
    }

    /**
     * Real-time streaming Gemini 3.8 Flash assistant (ChatGPT / Gemini experience)
     * grounded on the water plant's live financial, delivery, expense, udhaar, and inventory data.
     */
    suspend fun streamChatReply(
        settings: AiSettings,
        businessSnapshot: String,
        history: List<AiChatMessage>,
        userQuestion: String,
        onChunk: (accumulatedText: String) -> Unit
    ): Result<String> {
        if (!settings.enabled || settings.mode != AiMode.HYBRID_ONLINE) {
            return Result.failure(
                IllegalStateException(
                    if (settings.language == AiLanguage.ROMAN_URDU) {
                        "Online AI Chat ke liye Hybrid Mode ON hona zaroori hai (Admin Settings > AI)."
                    } else {
                        "Hybrid Online Mode must be enabled to use Gemini Chat."
                    }
                )
            )
        }

        val langPrompt = if (settings.language == AiLanguage.ROMAN_URDU) {
            "Respond in natural, smart, friendly Pakistani Roman Urdu (mix clear English business terms like Cash, Profit, OPEX, CAPEX, Udhaar where natural). Use Rs. for Pakistani Rupees."
        } else {
            "Respond in crisp, authoritative business English with exact figures in Rs."
        }

        val conversationContext = history.takeLast(8).joinToString("\n") { msg ->
            val speaker = if (msg.isUser) "Owner/Staff" else "AI Advisor"
            "$speaker: ${msg.text}"
        }

        val fullPrompt = buildString {
            appendLine("You are the Senior AI Business Partner (Accountant + Auditor + Operations Manager + CEO) for 'Aab e Baraan RO Water Plant' in Pakistan.")
            appendLine("Be as sharp, helpful, structured, and accurate as Gemini / ChatGPT.")
            appendLine("IMPORTANT DOMAIN FACTS:")
            appendLine("- 19L and 12L bottles are MULTIPLE-TIME REUSABLE bottles: a fixed pool (e.g., 50 purchased) is returned and refilled hundreds of times; NEVER treat cumulative refills > purchased as a leak for reusable bottles.")
            appendLine("- 500ml and 1.5L cartons/packets are ONE-TIME disposable bottles.")
            appendLine("- Never suggest WhatsApp automation.")
            appendLine("Language style: $langPrompt")
            appendLine("Keep answers clear, structured with short bullet points when helpful, and always cite real numbers from the live plant snapshot below.")
            appendLine()
            appendLine("=== LIVE WATER PLANT DATA SNAPSHOT ===")
            appendLine(businessSnapshot)
            if (conversationContext.isNotBlank()) {
                appendLine()
                appendLine("=== RECENT CONVERSATION ===")
                appendLine(conversationContext)
            }
            appendLine()
            appendLine("=== USER QUESTION ===")
            appendLine(userQuestion)
        }

        val accumulated = StringBuilder()
        return try {
            withTimeout(60_000L) {
                chatModel.generateContentStream(fullPrompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        onChunk(accumulated.toString())
                    }
                }
            }
            val finalOutput = accumulated.toString().trim()
            if (finalOutput.isBlank()) {
                Result.failure(IllegalStateException("AI returned an empty response. Please try again."))
            } else {
                Result.success(finalOutput)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Chat timed out after 60s", e)
            Result.failure(
                IllegalStateException(
                    if (settings.language == AiLanguage.ROMAN_URDU) {
                        "AI jawab 60 seconds mein mukammal nahi ho saka. Internet check kar ke dobara poochain."
                    } else {
                        "AI response timed out after 60 seconds. Please retry."
                    }
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Chat failed", e)
            Result.failure(e)
        }
    }

    suspend fun runDeepAnalysis(
        settings: AiSettings,
        businessSnapshotPrompt: String
    ): OnlineAiState {
        if (!settings.enabled || settings.mode != AiMode.HYBRID_ONLINE) {
            return OnlineAiState.Error(
                if (settings.language == AiLanguage.ROMAN_URDU) {
                    "Online AI band hai. Settings > AI mein ja kar Hybrid Mode ON karein."
                } else {
                    "Online AI is disabled. Enable Hybrid Mode in Settings > AI."
                }
            )
        }

        val languageInstruction = if (settings.language == AiLanguage.ROMAN_URDU) {
            "Respond strictly in natural, clear, polite Pakistani Roman Urdu (e.g., 'Aaj ki sale pichle 7 din ki average se kam hai...'). Use Rs. for Pakistani Rupees."
        } else {
            "Respond in clear, concise, practical business English. Use Rs. for Pakistani Rupees."
        }

        val enabledRoles = buildList {
            if (settings.accountantEnabled) add("ACCOUNTANT")
            if (settings.auditorEnabled) add("AUDITOR")
            if (settings.managerEnabled) add("MANAGER")
            if (settings.ceoEnabled) add("CEO")
        }.ifEmpty { listOf("CEO") }

        val fullPrompt = buildString {
            appendLine("You are the Hybrid AI Business & Technical Advisor for 'Aab e Baraan RO Water Plant' in Pakistan.")
            appendLine("Language requirement: $languageInstruction")
            appendLine("Enabled roles to cover: ${enabledRoles.joinToString(", ")}. Do NOT suggest WhatsApp automation.")
            appendLine("Domain rule: 19L & 12L bottles are multiple-time reusable; cumulative refills exceeding purchased count is normal for reusable bottles.")
            appendLine("Analyze the live operational snapshot below carefully. Cite exact figures, customer names, and issues from the data.")
            appendLine()
            appendLine("=== LIVE WATER PLANT SNAPSHOT ===")
            appendLine(businessSnapshotPrompt)
        }

        return try {
            val response = withTimeout(60_000L) {
                model.generateContent(fullPrompt)
            }
            val jsonText = response.text
            if (jsonText.isNullOrBlank()) {
                OnlineAiState.Error("AI returned an empty response. Please try again.")
            } else {
                parseStructuredResponse(jsonText, settings.language)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Online AI analysis timed out after 60s", e)
            OnlineAiState.Error(
                if (settings.language == AiLanguage.ROMAN_URDU) {
                    "Online AI analysis 60 seconds mein mukammal nahi ho saka. Internet check kar ke dobara koshish karein."
                } else {
                    "Online AI analysis timed out after 60 seconds. Please check connection and retry."
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Online AI analysis failed", e)
            OnlineAiState.Error(
                e.localizedMessage ?: "Online AI service error. Offline rules are still active."
            )
        }
    }

    private fun parseStructuredResponse(jsonText: String, language: AiLanguage): OnlineAiState.Success {
        val root = JSONObject(jsonText)
        val summary = root.optString("executiveSummary", "").trim()

        val insightsArray = root.optJSONArray("roleInsights")
        val insights = mutableListOf<AiAlertItem>()
        if (insightsArray != null) {
            for (i in 0 until insightsArray.length()) {
                val obj = insightsArray.optJSONObject(i) ?: continue
                val roleStr = obj.optString("role", "CEO").uppercase()
                val role = AiRole.entries.firstOrNull { it.name == roleStr } ?: AiRole.CEO
                val sevStr = obj.optString("severity", "SUGGESTION").uppercase()
                val severity = AiAlertSeverity.entries.firstOrNull { it.name == sevStr } ?: AiAlertSeverity.SUGGESTION
                val title = obj.optString("title", "").trim()
                val msg = obj.optString("message", "").trim()
                val rec = obj.optString("recommendation", "").trim()
                if (title.isNotBlank() || msg.isNotBlank()) {
                    insights += AiAlertItem(
                        id = "online_${role.name.lowercase()}_${i}_${title.hashCode()}",
                        ruleKey = "online_ai_${role.name.lowercase()}",
                        role = role,
                        severity = severity,
                        targetType = AiTargetType.GLOBAL,
                        targetLabel = "Online AI • ${role.labelEn}",
                        titleEn = if (language == AiLanguage.ENGLISH) title else title,
                        titleRomanUrdu = title,
                        messageEn = msg,
                        messageRomanUrdu = msg,
                        suggestionEn = rec,
                        suggestionRomanUrdu = rec,
                        isFromOnlineAi = true
                    )
                }
            }
        }

        val businessTips = mutableListOf<String>()
        root.optJSONArray("businessImprovements")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optString(i, "").trim().takeIf { it.isNotBlank() }?.let { businessTips += it }
            }
        }

        val appTips = mutableListOf<String>()
        root.optJSONArray("appImprovements")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optString(i, "").trim().takeIf { it.isNotBlank() }?.let { appTips += it }
            }
        }

        return OnlineAiState.Success(
            executiveSummary = summary,
            roleInsights = insights,
            businessImprovements = businessTips,
            appImprovements = appTips,
            generatedAt = System.currentTimeMillis()
        )
    }

    companion object {
        fun buildCompactSnapshot(
            todayDateStr: String,
            customers: List<Customer>,
            deliveries: List<Delivery>,
            payments: List<Payment>,
            expenses: List<Expense>,
            todayCashSummary: CashClosingSummary,
            inventory: List<BottleInventory>,
            factoryMaterials: List<FactoryMaterial>,
            offlineAlerts: List<AiAlertItem>,
            customRulesCount: Int
        ): String {
            val activeDels = deliveries.filter { it.status != DeliveryStatus.CANCELLED }
            val todayDels = activeDels.filter { it.date == todayDateStr }
            val todayRev = todayDels.sumOf { it.totalAmount }
            val todayBottles = todayDels.sumOf { it.totalFullDelivered }
            val totalUdhaar = customers.sumOf { it.currentBalance.coerceAtLeast(0.0) }
            val topUdhaar = customers.filter { it.currentBalance > 0 }
                .sortedByDescending { it.currentBalance }
                .take(5)
                .joinToString("; ") { "${it.name}: Rs.${it.currentBalance.toInt()}" }

            val todayExp = expenses.filter { it.date == todayDateStr }.sumOf { it.amount }
            val topExpCats = expenses.take(60)
                .groupBy { it.categoryName.ifBlank { "General" } }
                .mapValues { (_, list) -> list.sumOf { it.amount } }
                .entries.sortedByDescending { it.value }
                .take(5)
                .joinToString("; ") { "${it.key}: Rs.${it.value.toInt()}" }

            val stockSummary = inventory.joinToString("; ") {
                "${it.sizeName}(Full:${it.atPlantFull},Empty:${it.atPlantEmpty},InUse:${it.inUse})"
            }
            val lowMaterials = factoryMaterials.filter { it.active && it.currentStock <= (if (it.minStockLevel > 0) it.minStockLevel else 10.0) }
                .take(5)
                .joinToString("; ") { "${it.name}:${it.currentStock.toInt()} ${it.uom}" }

            val offlineAlertSummary = offlineAlerts.take(12).joinToString("\n") {
                "- [${it.role.name}/${it.severity.name}] ${it.titleEn}: ${it.messageEn}"
            }

            return buildString {
                appendLine("Date: $todayDateStr")
                appendLine("Active Customers: ${customers.count { it.active }} | Total Udhaar Receivables: Rs.${totalUdhaar.toInt()}")
                appendLine("Top Udhaar Customers: ${topUdhaar.ifBlank { "None" }}")
                appendLine("Today Deliveries: ${todayDels.size} orders, $todayBottles units, Revenue Rs.${todayRev.toInt()}")
                appendLine("Today Cash Summary: Opening Rs.${todayCashSummary.openingCash.toInt()}, Cash In Rs.${todayCashSummary.customerCashCollected.toInt()}, OPEX Cash Exp Rs.${todayCashSummary.liveOpexCashExpenses.toInt()}, CAPEX Cash Exp Rs.${todayCashSummary.liveCapexCashExpenses.toInt()}, Live Cash-in-Hand Rs.${todayCashSummary.liveCashInHand.toInt()}")
                appendLine("Today Total Expenses: Rs.${todayExp.toInt()} | Recent Top Expense Categories: ${topExpCats.ifBlank { "None" }}")
                appendLine("Bottle Stock: ${stockSummary.ifBlank { "None" }}")
                appendLine("Low Factory Materials: ${lowMaterials.ifBlank { "None" }}")
                appendLine("User Custom AI Learning Rules Configured: $customRulesCount")
                appendLine("Offline Engine Detected Alerts (${offlineAlerts.size} total):")
                appendLine(offlineAlertSummary.ifBlank { "None" })
            }
        }
    }
}
