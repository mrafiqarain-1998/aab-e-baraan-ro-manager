package com.example.util

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.max

/**
 * Category-level breakdown for the Firebase Spark Free-Tier Storage Guard.
 */
data class SparkStorageCategoryMetric(
    val key: String,
    val label: String,
    val urduLabel: String,
    val recordCount: Int,
    val estimatedBytes: Long
)

/**
 * Live health summary showing how comfortably the plant's data fits inside
 * Firebase Realtime Database's permanent Spark Free Tier (1 GB storage / 10 GB monthly download).
 */
data class SparkStorageHealthReport(
    val totalRecords: Int,
    val estimatedLiveBytes: Long,
    val estimatedCloudBackupsBytes: Long,
    val totalEstimatedCloudBytes: Long,
    val sparkLimitBytes: Long = SparkStorageOptimizer.SPARK_STORAGE_LIMIT_BYTES,
    val usagePercent: Double,
    val estimatedYearsRemaining: Double,
    val cloudBackupCount: Int,
    val categories: List<SparkStorageCategoryMetric>,
    val statusLabel: String,
    val statusUrdu: String,
    val isHealthy: Boolean
)

/**
 * Result of running the one-tap zero-data-loss Cloud Space Optimizer.
 */
data class CloudOptimizationResult(
    val success: Boolean,
    val message: String,
    val backupsCompressed: Int = 0,
    val surplusCloudBackupsRemoved: Int = 0,
    val oldAlertsTrimmed: Int = 0,
    val bytesSavedEstimate: Long = 0L
)

/**
 * Pure, zero-data-loss Firebase Spark Free-Tier storage & bandwidth optimization utilities.
 *
 * Guarantees:
 * - Never deletes or modifies live business data (customers, deliveries, payments, expenses, stock, staff, costing).
 * - GZIP+Base64 compression shrinks cloud backups by ~80-90% with bit-for-bit lossless restoration.
 * - Rolling retention keeps the latest 7 cloud backups while keeping all local phone backups untouched.
 * - Lightweight recentAlerts feed keeps background notifications under ~6 KB/poll (>99% bandwidth reduction).
 */
object SparkStorageOptimizer {

    /** Firebase Realtime Database Spark Free Tier storage limit: 1 GB */
    const val SPARK_STORAGE_LIMIT_BYTES: Long = 1024L * 1024L * 1024L

    /** Max rolling cloud backup snapshots retained in RTDB (local phone backups are never pruned). */
    const val MAX_CLOUD_BACKUPS_TO_KEEP: Int = 7
    const val MAX_AUTO_CLOUD_BACKUPS_TO_KEEP: Int = 4
    const val MAX_MANUAL_CLOUD_BACKUPS_TO_KEEP: Int = 3

    /** Max raw JSON backup size allowed for GZIP cloud upload (~12 MB raw -> ~1.5 MB compressed). */
    const val MAX_RAW_BACKUP_BYTES_FOR_CLOUD: Int = 12_000_000

    /** Max compressed Base64 payload written to RTDB single backup node (~2.2 MB safety ceiling). */
    const val MAX_COMPRESSED_BACKUP_CHARS_FOR_CLOUD: Int = 2_200_000

    /** Max lightweight alert summaries kept in plantData/$plantId/recentAlerts for background notifications. */
    const val MAX_RECENT_ALERTS_TO_KEEP: Int = 25

    const val COMPRESSION_GZIP_BASE64 = "GZIP_B64"

    private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    /**
     * Losslessly compresses a UTF-8 JSON string using GZIP and encodes it to RFC 4648 Base64.
     * Works identically on all Android API levels, Robolectric, and plain JVM unit tests.
     */
    fun compressJsonToGzipBase64(json: String): String {
        if (json.isEmpty()) return ""
        val baos = ByteArrayOutputStream(max(256, json.length / 5))
        GZIPOutputStream(baos).use { gzip ->
            gzip.write(json.toByteArray(Charsets.UTF_8))
        }
        return encodeBase64(baos.toByteArray())
    }

    /**
     * Losslessly decodes a Base64 GZIP string back to the exact original UTF-8 JSON.
     */
    fun decompressGzipBase64(encoded: String): String {
        if (encoded.isBlank()) return ""
        val compressedBytes = decodeBase64(encoded)
        if (compressedBytes.isEmpty()) return ""
        GZIPInputStream(ByteArrayInputStream(compressedBytes)).use { gzip ->
            return gzip.readBytes().toString(Charsets.UTF_8)
        }
    }

    /**
     * Determines which surplus older cloud backup IDs can be safely pruned from RTDB
     * while preserving up to [maxManual] latest MANUAL backups and [maxAuto] latest AUTOMATIC
     * backups (filling up to [maxTotal] newest overall).
     *
     * Never returns any ID when total count <= [maxTotal].
     */
    fun selectCloudBackupIdsToPrune(
        backups: List<Pair<String, Long>>,
        backupTypes: Map<String, String> = emptyMap(),
        maxTotal: Int = MAX_CLOUD_BACKUPS_TO_KEEP,
        maxAuto: Int = MAX_AUTO_CLOUD_BACKUPS_TO_KEEP,
        maxManual: Int = MAX_MANUAL_CLOUD_BACKUPS_TO_KEEP
    ): List<String> {
        if (backups.size <= maxTotal) return emptyList()
        val sortedDesc = backups
            .filter { it.first.isNotBlank() }
            .distinctBy { it.first }
            .sortedByDescending { it.second }

        val keepIds = linkedSetOf<String>()

        // 1. Keep latest MANUAL backups up to maxManual
        sortedDesc.filter { (id, _) ->
            backupTypes[id].equals("MANUAL", ignoreCase = true)
        }.take(maxManual).forEach { keepIds.add(it.first) }

        // 2. Keep latest AUTOMATIC backups up to maxAuto
        sortedDesc.filter { (id, _) ->
            backupTypes[id].equals("AUTOMATIC", ignoreCase = true)
        }.take(maxAuto).forEach { keepIds.add(it.first) }

        // 3. Fill any remaining slots up to maxTotal with the newest overall backups
        for ((id, _) in sortedDesc) {
            if (keepIds.size >= maxTotal) break
            keepIds.add(id)
        }

        return sortedDesc.map { it.first }.filterNot { it in keepIds }
    }

    /**
     * Returns older alert keys beyond the newest [maxKeep] entries in the lightweight `recentAlerts` node.
     */
    fun selectRecentAlertKeysToPrune(
        alerts: List<Pair<String, Long>>,
        maxKeep: Int = MAX_RECENT_ALERTS_TO_KEEP
    ): List<String> {
        if (alerts.size <= maxKeep) return emptyList()
        val sortedDesc = alerts
            .filter { it.first.isNotBlank() }
            .distinctBy { it.first }
            .sortedByDescending { it.second }
        return sortedDesc.drop(maxKeep).map { it.first }
    }

    /**
     * Builds a transparent, human-friendly Spark Free-Tier Health Report from live counts & sizes.
     */
    fun buildStorageHealthReport(
        categories: List<SparkStorageCategoryMetric>,
        cloudBackupCount: Int,
        estimatedCloudBackupsBytes: Long,
        dailyBusinessTxRate: Double
    ): SparkStorageHealthReport {
        val totalRecords = categories.sumOf { it.recordCount }
        val liveBytes = categories.sumOf { it.estimatedBytes }
        val backupBytes = estimatedCloudBackupsBytes.coerceAtLeast(0L)
        val totalBytes = liveBytes + backupBytes
        val usagePct = (totalBytes.toDouble() / SPARK_STORAGE_LIMIT_BYTES.toDouble()) * 100.0

        // Conservative lean average size per new transaction (~550 bytes after Lean Sync optimization)
        val effectiveDailyTx = dailyBusinessTxRate.coerceIn(5.0, 2000.0)
        val annualGrowthBytes = (effectiveDailyTx * 365.0 * 550.0) + (250_000.0) // +250 KB/yr buffer
        val remainingBytes = (SPARK_STORAGE_LIMIT_BYTES - totalBytes).coerceAtLeast(0L)
        val yearsRemaining = (remainingBytes.toDouble() / annualGrowthBytes).coerceIn(0.0, 99.0)

        val (statusLabel, statusUrdu, healthy) = when {
            usagePct < 50.0 -> Triple(
                "EXCELLENT • 100% Free-Tier Safe",
                "بہترین حالت — فری پلان پر طویل مدت محفوظ",
                true
            )
            usagePct < 80.0 -> Triple(
                "GOOD • Monitor Cloud Backups",
                "اچھی حالت — کلاؤڈ بیک اپ آپٹمائز رکھیں",
                true
            )
            else -> Triple(
                "HIGH USAGE • Tap Optimize Now",
                "اسپیس زیادہ ہو رہی ہے — Optimize بٹن دبائیں",
                false
            )
        }

        return SparkStorageHealthReport(
            totalRecords = totalRecords,
            estimatedLiveBytes = liveBytes,
            estimatedCloudBackupsBytes = backupBytes,
            totalEstimatedCloudBytes = totalBytes,
            sparkLimitBytes = SPARK_STORAGE_LIMIT_BYTES,
            usagePercent = usagePct,
            estimatedYearsRemaining = yearsRemaining,
            cloudBackupCount = cloudBackupCount,
            categories = categories.sortedByDescending { it.estimatedBytes },
            statusLabel = statusLabel,
            statusUrdu = statusUrdu,
            isHealthy = healthy
        )
    }

    fun formatBytesCompact(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.2f MB", safe / (1024.0 * 1024.0))
            else -> String.format(java.util.Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    // Pure RFC 4648 Base64 implementation (no Android SDK version dependencies)
    private fun encodeBase64(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val sb = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val hasB1 = (i + 1) < data.size
            val hasB2 = (i + 2) < data.size
            val b1 = if (hasB1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) data[i + 2].toInt() and 0xFF else 0

            sb.append(B64_ALPHABET[(b0 ushr 2) and 0x3F])
            sb.append(B64_ALPHABET[((b0 and 0x03) shl 4) or ((b1 ushr 4) and 0x0F)])
            sb.append(if (hasB1) B64_ALPHABET[((b1 and 0x0F) shl 2) or ((b2 ushr 6) and 0x03)] else '=')
            sb.append(if (hasB2) B64_ALPHABET[b2 and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }

    private fun decodeBase64(input: String): ByteArray {
        val clean = input.filter { !it.isWhitespace() }
        if (clean.isEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream((clean.length * 3) / 4)
        var buffer = 0
        var bitsCollected = 0
        for (ch in clean) {
            if (ch == '=') break
            val val6 = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in 'a'..'z' -> (ch - 'a') + 26
                in '0'..'9' -> (ch - '0') + 52
                '+' -> 62
                '/' -> 63
                else -> continue
            }
            buffer = (buffer shl 6) or val6
            bitsCollected += 6
            if (bitsCollected >= 8) {
                bitsCollected -= 8
                out.write((buffer ushr bitsCollected) and 0xFF)
            }
        }
        return out.toByteArray()
    }
}
