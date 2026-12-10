package com.example.data

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.R
import com.example.util.PendingTxAlert
import com.example.util.TransactionNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.tasks.await

/**
 * Play-policy-compliant, Spark-Free-Tier-optimized background worker (WorkManager) that runs
 * periodically (~every 15 min) even when the app is completely closed.
 *
 * Bandwidth Optimization:
 * - Reads ONLY the ultra-lightweight `plantData/$plantId/recentAlerts` rolling feed (~5 KB total,
 *   capped at 25 latest entries) instead of downloading full deliveries/payments/expenses/customers
 *   tables — cutting monthly RTDB download bandwidth by >99% so the app stays safely inside
 *   Firebase Spark's permanent 10 GB/month free quota even with many staff phones and years of data.
 * - Always checks the local Daily Cash Closing reminder (works 100% offline).
 */
class TransactionNotificationWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "TxNotifyWorker"
    }

    override suspend fun doWork(): Result {
        // Always evaluate the local daily Cash Closing reminder even if offline or own-data-only
        com.example.util.CashClosingReminderScheduler.checkAndNotifyIfDue(applicationContext)

        if (!TransactionNotificationHelper.isNotificationsEnabled(applicationContext) ||
            TransactionNotificationHelper.isRestrictOwnDataEnabled(applicationContext)
        ) {
            return Result.success()
        }
        val authUser = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        } ?: return Result.success()

        val rtdbUrl = try {
            applicationContext.getString(R.string.firebase_rtdb_url).trim()
        } catch (_: Exception) {
            ""
        }
        if (rtdbUrl.isBlank()) return Result.success()

        val db = try {
            FirebaseDatabase.getInstance(rtdbUrl)
        } catch (e: Exception) {
            Log.w(TAG, "RTDB init failed in worker: ${e.message}")
            return Result.success()
        }

        val plantId = RtdbSyncHelper.sanitizeKey(TransactionNotificationHelper.getActivePlantId(applicationContext))
        val actorUid = TransactionNotificationHelper.getActorUid(applicationContext).ifBlank { authUser.uid }
        val actorName = TransactionNotificationHelper.getActorName(applicationContext)
        val actorEmail = TransactionNotificationHelper.getActorEmail(applicationContext)
            .ifBlank { authUser.email.orEmpty().lowercase() }
        val lastCheckTs = TransactionNotificationHelper.getLastCheckTimestamp(applicationContext)

        val collectedAlerts = mutableListOf<PendingTxAlert>()
        var maxSeenTs = lastCheckTs

        try {
            // Ultra-lightweight single-node read (~5 KB max) instead of scanning 4 full collections
            val alertsRef = db.reference.child("plantData").child(plantId).child("recentAlerts")
            val alertsSnap = fetchSafe(alertsRef)

            alertsSnap?.children?.forEach { child ->
                val ts = extractEventTs(child)
                if (ts > lastCheckTs) {
                    if (ts > maxSeenTs) maxSeenTs = ts
                    val type = child.child("type").getValue(String::class.java).orEmpty().ifBlank { "delivery" }
                    val recordId = child.child("recordId").getValue(String::class.java).orEmpty()
                        .ifBlank { child.key.orEmpty() }
                    val createdByUid = child.child("createdByUid").getValue(String::class.java).orEmpty()
                    val createdByName = child.child("createdByName").getValue(String::class.java).orEmpty()

                    if (recordId.isNotBlank() &&
                        !TransactionNotificationHelper.isOwnTransaction(
                            createdByUid = createdByUid,
                            createdByName = createdByName,
                            currentActorUid = actorUid,
                            currentActorName = actorName,
                            currentActorEmail = actorEmail
                        ) &&
                        !TransactionNotificationHelper.isAlreadyNotified(applicationContext, type, recordId)
                    ) {
                        val title = child.child("title").getValue(String::class.java).orEmpty()
                            .ifBlank { "New Plant Update" }
                        val body = child.child("body").getValue(String::class.java).orEmpty()
                            .ifBlank { "Tap to view details" }
                        collectedAlerts.add(
                            PendingTxAlert(
                                type = type,
                                recordId = recordId,
                                title = title,
                                body = body,
                                createdAt = ts
                            )
                        )
                    }
                }
            }

            if (collectedAlerts.isNotEmpty()) {
                val sorted = collectedAlerts.sortedByDescending { it.createdAt }
                TransactionNotificationHelper.notifyGroupedTransactions(applicationContext, sorted)
            }
            if (maxSeenTs > lastCheckTs) {
                TransactionNotificationHelper.updateLastCheckTimestamp(applicationContext, maxSeenTs)
            }
            return Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Background alert feed poll failed: ${e.message}")
            return Result.retry()
        }
    }

    private suspend fun fetchSafe(ref: com.google.firebase.database.DatabaseReference): DataSnapshot? {
        return try {
            ref.get().await()
        } catch (e: Exception) {
            Log.w(TAG, "Skipped ${ref.key} in background worker: ${e.message}")
            null
        }
    }

    private fun extractEventTs(child: DataSnapshot): Long {
        val createdAt = extractLong(child, "createdAt")
        if (createdAt > 0L) return createdAt
        return RtdbSyncHelper.extractUpdatedAtMillis(child)
    }

    private fun extractLong(child: DataSnapshot, key: String): Long {
        val raw = child.child(key).value
        return when (raw) {
            is Number -> raw.toLong()
            is String -> raw.toLongOrNull() ?: 0L
            else -> 0L
        }
    }
}
