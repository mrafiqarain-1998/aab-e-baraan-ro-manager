package com.example.util

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.util.Log
import java.util.Locale

private const val VOICE_TAG = "VoiceConfirmation"

/**
 * On-device Text-to-Speech confirmation helper configured for a clear, natural
 * Pakistani male voice tone (prefers Urdu-Pakistan / English-Pakistan / South Asian male voices
 * with slightly deeper male pitch). Works 100% offline with zero network/Firebase usage.
 */
class VoiceConfirmationManager(context: Context) {

    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady: Boolean = false
    @Volatile
    private var pendingUtterance: String? = null

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    configurePakistaniMaleVoice()
                    isReady = true
                    pendingUtterance?.let { queued ->
                        pendingUtterance = null
                        speakNow(queued)
                    }
                } else {
                    Log.w(VOICE_TAG, "TTS initialization failed with status=$status")
                }
            }
        } catch (t: Throwable) {
            Log.w(VOICE_TAG, "TTS unavailable in this environment: ${t.message}")
        }
    }

    private fun configurePakistaniMaleVoice() {
        val engine = tts ?: return
        try {
            val preferredLocales = listOf(
                Locale("ur", "PK"),
                Locale("en", "PK"),
                Locale("ur"),
                Locale("hi", "IN"),
                Locale("en", "IN"),
                Locale.UK,
                Locale.US
            )

            // Try to select a Pakistani / South Asian male voice if installed on device
            val installedVoices = runCatching { engine.voices }.getOrNull().orEmpty()
            val selectedVoice: Voice? = selectBestPakistaniMaleVoice(installedVoices)

            if (selectedVoice != null) {
                engine.voice = selectedVoice
            } else {
                for (loc in preferredLocales) {
                    val res = engine.isLanguageAvailable(loc)
                    if (res >= TextToSpeech.LANG_AVAILABLE) {
                        engine.language = loc
                        break
                    }
                }
            }

            // Slightly deeper male timbre & clear steady cadence
            engine.setPitch(0.84f)
            engine.setSpeechRate(0.95f)
        } catch (t: Throwable) {
            Log.w(VOICE_TAG, "Could not customize TTS voice: ${t.message}")
        }
    }

    private fun selectBestPakistaniMaleVoice(voices: Set<Voice>): Voice? {
        if (voices.isEmpty()) return null
        val maleHints = listOf("male", "urm", "pkm", "inm", "ur-pk-x-urm", "en-in-x-end", "en-in-x-ene", "hi-in-x-hid", "hi-in-x-hie")
        val femaleHints = listOf("female", "urf", "pkf", "inf", "hia", "hic")

        fun score(v: Voice): Int {
            val lang = v.locale?.language?.lowercase(Locale.ENGLISH).orEmpty()
            val country = v.locale?.country?.uppercase(Locale.ENGLISH).orEmpty()
            val name = v.name.lowercase(Locale.ENGLISH)
            var pts = 0
            if (lang == "ur" && country == "PK") pts += 120
            else if (lang == "ur") pts += 95
            else if (lang == "en" && country == "PK") pts += 90
            else if (lang == "hi" && country == "IN") pts += 70
            else if (lang == "en" && country == "IN") pts += 65
            else if (lang == "en") pts += 20

            if (maleHints.any { it in name }) pts += 40
            if (femaleHints.any { it in name }) pts -= 35
            if (!v.isNetworkConnectionRequired) pts += 15
            return pts
        }

        return voices
            .filter { !it.isNetworkConnectionRequired || it.locale?.language.equals("ur", ignoreCase = true) }
            .maxByOrNull { score(it) }
            ?.takeIf { score(it) >= 50 }
    }

    fun speak(message: String) {
        if (message.isBlank()) return
        if (!isReady) {
            pendingUtterance = message
            return
        }
        speakNow(message)
    }

    private fun speakNow(message: String) {
        try {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "aab_voice_${System.currentTimeMillis()}")
        } catch (t: Throwable) {
            Log.w(VOICE_TAG, "TTS speak failed: ${t.message}")
        }
    }

    fun speakPaymentReceived(amount: Double = 0.0) {
        val text = if (amount > 0.0) {
            "Payment ${amount.toLong()} rupay kamyabi se receive ho gayi"
        } else {
            "Payment kamyabi se receive ho gayi"
        }
        speak(text)
    }

    fun speakExpenseSaved(amount: Double = 0.0) {
        val text = if (amount > 0.0) {
            "Expense ${amount.toLong()} rupay kamyabi se save ho gaya"
        } else {
            "Expense kamyabi se save ho gaya"
        }
        speak(text)
    }

    fun speakDeliverySaved(customerName: String = "") {
        val text = if (customerName.isNotBlank()) {
            "$customerName ki delivery kamyabi se add ho gayi"
        } else {
            "Delivery kamyabi se add ho gayi"
        }
        speak(text)
    }

    fun speakCustomerAdded(customerName: String = "") {
        val text = if (customerName.isNotBlank()) {
            "Naya customer $customerName kamyabi se add ho gaya"
        } else {
            "Customer kamyabi se add ho gaya"
        }
        speak(text)
    }

    fun speakCashClosingSaved() {
        speak("Aaj ka daily cash closing kamyabi se save ho gaya")
    }

    fun speakTestVoice() {
        speak("Assalam o Alaikum. Payment kamyabi se receive ho gayi. Voice confirmation on hai.")
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        } finally {
            tts = null
            isReady = false
        }
    }
}
