package com.example.util

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.WaterAqua
import com.example.ui.theme.WaterNavyPrimary
import com.example.ui.theme.WaterSkyLight
import java.util.Locale
import kotlin.math.min

data class SpellSuggestion(
    val originalWord: String,
    val suggestedWord: String
)

/**
 * Lightweight, instant offline spell-checker tailored for Water Plant business terms
 * in English and Roman Urdu. Zero network calls, zero Firebase usage.
 */
object SpellCheckHelper {

    private val COMMON_TYPO_MAP = mapOf(
        "delvery" to "Delivery",
        "delivry" to "Delivery",
        "dilvery" to "Delivery",
        "delevry" to "Delivery",
        "expsne" to "Expense",
        "expsen" to "Expense",
        "expsence" to "Expense",
        "expnse" to "Expense",
        "expence" to "Expense",
        "paymet" to "Payment",
        "paymets" to "Payments",
        "paymnt" to "Payment",
        "pament" to "Payment",
        "cusotmer" to "Customer",
        "cutomer" to "Customer",
        "custmer" to "Customer",
        "coustomer" to "Customer",
        "recived" to "Received",
        "recoved" to "Received",
        "receved" to "Received",
        "petorl" to "Petrol",
        "petrl" to "Petrol",
        "deisel" to "Diesel",
        "disel" to "Diesel",
        "electrcity" to "Electricity",
        "electricty" to "Electricity",
        "bijli" to "Electricity",
        "maintnance" to "Maintenance",
        "maintenence" to "Maintenance",
        "mentinance" to "Maintenance",
        "genrator" to "Generator",
        "generater" to "Generator",
        "membran" to "Membrane",
        "mambrane" to "Membrane",
        "cartn" to "Carton",
        "carton" to "Carton",
        "pakcet" to "Packet",
        "packit" to "Packet",
        "botle" to "Bottle",
        "bottel" to "Bottle",
        "bottels" to "Bottles",
        "salry" to "Salary",
        "sallery" to "Salary",
        "advnce" to "Advance",
        "discont" to "Discount",
        "discaunt" to "Discount",
        "balnce" to "Balance",
        "blnce" to "Balance",
        "udhar" to "Udhaar",
        "dispensr" to "Dispenser",
        "dispensor" to "Dispenser",
        "chiler" to "Chiller",
        "filtr" to "Filter",
        "chemcal" to "Chemical",
        "minral" to "Mineral",
        "vehical" to "Vehicle",
        "vehcle" to "Vehicle",
        "loder" to "Loader",
        "ricksha" to "Rickshaw",
        "hotl" to "Hotel",
        "ofice" to "Office",
        "marcket" to "Market",
        "staf" to "Staff",
        "suply" to "Supply",
        "suplier" to "Supplier",
        "vendr" to "Vendor",
        "invoce" to "Invoice",
        "reciept" to "Receipt",
        "recipt" to "Receipt",
        "complte" to "Complete",
        "pendng" to "Pending",
        "aproved" to "Approved",
        "refil" to "Refill",
        "damge" to "Damage",
        "damged" to "Damaged",
        "retun" to "Return",
        "retrn" to "Return",
        "emty" to "Empty",
        "empy" to "Empty",
        "chrge" to "Charge",
        "chrges" to "Charges",
        "labr" to "Labor",
        "labur" to "Labor",
        "kirya" to "Kiraya",
        "tankhwa" to "Tankhwah",
        "mazdori" to "Mazdoori",
        "punctr" to "Puncture",
        "servce" to "Service",
        "repar" to "Repair"
    )

    private val DICTIONARY = listOf(
        "Delivery", "Expense", "Payment", "Payments", "Customer", "Received",
        "Petrol", "Diesel", "Fuel", "Electricity", "Maintenance", "Generator",
        "Membrane", "Carton", "Packet", "Bottle", "Bottles", "Salary", "Advance",
        "Discount", "Balance", "Udhaar", "Dispenser", "Chiller", "Filter",
        "Chemical", "Mineral", "Vehicle", "Loader", "Rickshaw", "Hotel",
        "Office", "Market", "Staff", "Supply", "Supplier", "Vendor", "Invoice",
        "Receipt", "Complete", "Pending", "Approved", "Refill", "Damage",
        "Damaged", "Return", "Empty", "Charge", "Charges", "Labor", "Rent",
        "Repair", "Service", "Puncture", "Water", "Plant", "Cash", "Bank",
        "Online", "EasyPaisa", "JazzCash", "Closing", "Drawer", "Deposit",
        "Security", "Seal", "Label", "Tape", "Cap", "Pump", "Motor", "Tank",
        "Monthly", "Daily", "Weekly", "Urgent", "Paid", "Unpaid", "Partial"
    )

    private val DICTIONARY_LOWER = DICTIONARY.map { it.lowercase(Locale.ENGLISH) }.toSet()

    fun findSuggestions(text: String, maxSuggestions: Int = 3): List<SpellSuggestion> {
        if (text.isBlank()) return emptyList()
        val words = text.split(Regex("[\\s,.;:!?()/\\-]+"))
            .map { it.trim() }
            .filter { it.length >= 3 && it.all { ch -> ch.isLetter() } }
            .distinct()

        val out = mutableListOf<SpellSuggestion>()
        for (word in words) {
            if (out.size >= maxSuggestions) break
            val lower = word.lowercase(Locale.ENGLISH)
            if (lower in DICTIONARY_LOWER) continue

            val direct = COMMON_TYPO_MAP[lower]
            if (direct != null && !direct.equals(word, ignoreCase = true)) {
                out += SpellSuggestion(originalWord = word, suggestedWord = direct)
                continue
            }

            // Fuzzy distance <= 1 for short words (len 4-5) or <= 2 for longer words (len >= 6)
            val maxDist = if (lower.length >= 6) 2 else if (lower.length >= 4) 1 else 0
            if (maxDist > 0) {
                val best = DICTIONARY
                    .filter { kotlin.math.abs(it.length - lower.length) <= maxDist }
                    .minByOrNull { levenshtein(lower, it.lowercase(Locale.ENGLISH)) }
                if (best != null) {
                    val dist = levenshtein(lower, best.lowercase(Locale.ENGLISH))
                    if (dist in 1..maxDist) {
                        out += SpellSuggestion(originalWord = word, suggestedWord = best)
                    }
                }
            }
        }
        return out
    }

    fun applySuggestion(fullText: String, suggestion: SpellSuggestion): String {
        val pattern = Regex("\\b${Regex.escape(suggestion.originalWord)}\\b", RegexOption.IGNORE_CASE)
        return pattern.replaceFirst(fullText, suggestion.suggestedWord)
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }
}

@Composable
fun SpellCheckSuggestionBar(
    text: String,
    enabled: Boolean,
    onApplyText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!enabled || text.length < 3) return
    val suggestions = remember(text) { SpellCheckHelper.findSuggestions(text) }
    if (suggestions.isEmpty()) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(top = 2.dp)
            .testTag("spell_check_suggestion_bar"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Spellcheck,
            contentDescription = "Spelling Suggestion",
            tint = WaterNavyPrimary,
            modifier = Modifier.size(14.dp)
        )
        suggestions.forEach { s ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = WaterSkyLight,
                border = BorderStroke(1.dp, WaterAqua.copy(alpha = 0.55f)),
                modifier = Modifier
                    .clickable { onApplyText(SpellCheckHelper.applySuggestion(text, s)) }
                    .testTag("spell_chip_${s.suggestedWord.lowercase()}")
            ) {
                Text(
                    text = "${s.originalWord} → ${s.suggestedWord}",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = WaterNavyPrimary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
