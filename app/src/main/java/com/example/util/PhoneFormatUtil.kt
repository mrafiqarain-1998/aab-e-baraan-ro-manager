package com.example.util

/**
 * Normalizes phone numbers for WhatsApp deep links (`https://wa.me/<number>`)
 * and Android dialer intents (`tel:<number>`), with special handling for
 * Pakistani mobile numbers (e.g. `0300-1234567` -> `923001234567`).
 */
object PhoneFormatUtil {

    fun normalizeWhatsAppNumber(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return when {
            digits.startsWith("0092") && digits.length >= 14 -> "92" + digits.drop(4)
            digits.length == 11 && digits.startsWith("03") -> "92" + digits.drop(1)
            digits.length == 10 && digits.startsWith("3") -> "92$digits"
            else -> digits
        }
    }

    fun normalizeDialNumber(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val hasLeadingPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return if (hasLeadingPlus) "+$digits" else digits
    }
}
