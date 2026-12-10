package com.example.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.ai.OfflineAiRulesEngine
import com.example.data.PlantDataStorage
import com.example.model.Delivery
import com.example.model.DeliveryStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Play-Policy-compliant Daily Cash Closing Reminder Scheduler.
 *
 * - Runs reliably even when the app is completely closed and even when offline (no network constraint).
 * - Uses WorkManager OneTimeWorkRequest (chained daily) + best-effort inexact AlarmManager
 *   (no restricted SCHEDULE_EXACT_ALARM / USE_EXACT_ALARM permissions needed).
 * - Respects the user's configured closing reminder hour & minute from [AiSettings]
 *   (default 9:00 PM / 21:00).
 * - Never notifies early and suppresses notification if today's Cash Closing is already submitted.
 */
object CashClosingReminderScheduler {

    private const val TAG = "CashClosingReminder"
    private const val WORK_NAME = "aab_daily_cash_closing_reminder"
    private const val ALARM_REQUEST_CODE = 90421
    const val NOTIFICATION_ID_CASH_CLOSING = 90422
    private const val NOTIFIED_TYPE = "cash_closing_reminder"
    private const val PROMISED_PAY_NOTIFIED_TYPE = "promised_payment_due"

    /**
     * Pure helper: returns all non-cancelled credit/partial deliveries whose scheduled payment date
     * is today or overdue (YYYY-MM-DD <= todayIso) and still have an unpaid balance.
     */
    fun findDeliveriesDueForPaymentReminder(
        deliveries: List<Delivery>,
        todayIso: String
    ): List<Delivery> {
        if (todayIso.isBlank()) return emptyList()
        return deliveries.filter { del ->
            val dueDate = del.promisedPaymentDate.trim()
            val remaining = (del.totalAmount - del.paymentCollected).coerceAtLeast(0.0)
            del.status != DeliveryStatus.CANCELLED &&
                dueDate.length == 10 &&
                dueDate <= todayIso &&
                remaining > 0.01
        }
    }

    /**
     * Checks locally stored deliveries for scheduled payment dates due today or overdue,
     * firing a reminder notification once per (deliveryId, promisedPaymentDate) pair.
     * Rescheduling to a new date creates a new key so the user gets reminded again on the new date.
     */
    fun checkAndNotifyDuePromisedPayments(context: Context): Int {
        val appCtx = context.applicationContext
        if (!TransactionNotificationHelper.isNotificationsEnabled(appCtx)) return 0
        return try {
            val storage = PlantDataStorage(appCtx)
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val deliveries = storage.loadDeliveries() ?: emptyList()
            val dueList = findDeliveriesDueForPaymentReminder(deliveries, todayStr)
            var postedCount = 0
            dueList.forEach { del ->
                val reminderKey = "${del.id}_${del.promisedPaymentDate.trim()}"
                if (!TransactionNotificationHelper.isAlreadyNotified(appCtx, PROMISED_PAY_NOTIFIED_TYPE, reminderKey)) {
                    val remaining = (del.totalAmount - del.paymentCollected).coerceAtLeast(0.0)
                    val posted = TransactionNotificationHelper.postPromisedPaymentDueNotification(
                        context = appCtx,
                        deliveryId = del.id,
                        deliveryNumber = del.deliveryNumber,
                        customerName = del.customerName.ifBlank { "Customer" },
                        amountDue = remaining,
                        promisedDate = del.promisedPaymentDate.trim()
                    )
                    if (posted) {
                        TransactionNotificationHelper.markAlreadyNotified(appCtx, PROMISED_PAY_NOTIFIED_TYPE, reminderKey)
                        postedCount++
                    }
                }
            }
            postedCount
        } catch (e: Exception) {
            Log.w(TAG, "Promised payment reminder check failed: ${e.message}")
            0
        }
    }

    /**
     * Pure helper: returns true only when current time has reached/passed the configured
     * closing reminder time AND today's closing has not been submitted AND we haven't already
     * sent today's reminder notification.
     */
    fun shouldFireCashClosingReminderNow(
        nowHour: Int,
        nowMinute: Int,
        reminderHour: Int,
        reminderMinute: Int,
        isTodayClosed: Boolean,
        alreadyNotifiedToday: Boolean
    ): Boolean {
        if (isTodayClosed || alreadyNotifiedToday) return false
        val safeRemHour = reminderHour.coerceIn(0, 23)
        val safeRemMin = reminderMinute.coerceIn(0, 59)
        val nowTotalMinutes = (nowHour.coerceIn(0, 23) * 60) + nowMinute.coerceIn(0, 59)
        val targetTotalMinutes = (safeRemHour * 60) + safeRemMin
        return nowTotalMinutes >= targetTotalMinutes
    }

    /**
     * Pure helper: computes milliseconds from [nowMillis] until the next reminder trigger
     * at [reminderHour]:[reminderMinute]. If today's time has already passed OR today is already
     * closed/notified, schedules for tomorrow at the same hour/minute.
     */
    fun computeDelayMillisToNextReminder(
        nowMillis: Long,
        reminderHour: Int,
        reminderMinute: Int,
        alreadyClosedOrNotifiedToday: Boolean
    ): Long {
        val safeHour = reminderHour.coerceIn(0, 23)
        val safeMinute = reminderMinute.coerceIn(0, 59)
        val target = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, safeHour)
            set(Calendar.MINUTE, safeMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (alreadyClosedOrNotifiedToday || target.timeInMillis <= nowMillis) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return (target.timeInMillis - nowMillis).coerceAtLeast(60_000L)
    }

    fun scheduleDailyReminder(context: Context) {
        val appCtx = context.applicationContext
        if (!TransactionNotificationHelper.isNotificationsEnabled(appCtx)) {
            cancelScheduledReminder(appCtx)
            return
        }
        try {
            val storage = PlantDataStorage(appCtx)
            val settings = storage.loadAiSettings()
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val isTodayClosed = (storage.loadCashClosings() ?: emptyList()).any { it.date == todayStr }
            val alreadyNotifiedToday = TransactionNotificationHelper.isAlreadyNotified(appCtx, NOTIFIED_TYPE, todayStr)

            val now = System.currentTimeMillis()
            val nowCal = Calendar.getInstance().apply { timeInMillis = now }
            val isDueRightNow = shouldFireCashClosingReminderNow(
                nowHour = nowCal.get(Calendar.HOUR_OF_DAY),
                nowMinute = nowCal.get(Calendar.MINUTE),
                reminderHour = settings.dailyClosingReminderHour,
                reminderMinute = settings.dailyClosingReminderMinute,
                isTodayClosed = isTodayClosed,
                alreadyNotifiedToday = alreadyNotifiedToday
            )

            // If it's already past closing time today and we haven't notified yet, check shortly (15s) or schedule next day
            val delayMs = if (isDueRightNow) {
                15_000L
            } else {
                computeDelayMillisToNextReminder(
                    nowMillis = now,
                    reminderHour = settings.dailyClosingReminderHour,
                    reminderMinute = settings.dailyClosingReminderMinute,
                    alreadyClosedOrNotifiedToday = isTodayClosed || alreadyNotifiedToday
                )
            }

            // 1. Primary: WorkManager OneTimeWorkRequest (no network required — survives app close & offline)
            val workRequest = OneTimeWorkRequestBuilder<CashClosingReminderWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(appCtx).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                workRequest
            )

            // 2. Backup: Inexact Doze-friendly AlarmManager wakeup (Play-Policy compliant, no exact alarm permission)
            val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            if (alarmManager != null) {
                val triggerAt = now + delayMs
                val intent = Intent(appCtx, CashClosingAlarmReceiver::class.java)
                val pi = PendingIntent.getBroadcast(
                    appCtx,
                    ALARM_REQUEST_CODE,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to schedule daily cash closing reminder: ${e.message}")
        }
    }

    fun cancelScheduledReminder(context: Context) {
        val appCtx = context.applicationContext
        try {
            WorkManager.getInstance(appCtx).cancelUniqueWork(WORK_NAME)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to cancel cash closing work: ${e.message}")
        }
        try {
            val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            val intent = Intent(appCtx, CashClosingAlarmReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                appCtx,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager?.cancel(pi)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to cancel cash closing alarm: ${e.message}")
        }
    }

    /**
     * Checks local Cash Closing records against the configured closing reminder time.
     * Fires a high-priority notification if today's closing is pending and time >= configured time,
     * then schedules tomorrow's reminder automatically.
     */
    fun checkAndNotifyIfDue(context: Context): Boolean {
        val appCtx = context.applicationContext
        if (!TransactionNotificationHelper.isNotificationsEnabled(appCtx)) {
            return false
        }
        return try {
            val storage = PlantDataStorage(appCtx)
            val settings = storage.loadAiSettings()
            val nowCal = Calendar.getInstance()
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(nowCal.time)
            val isTodayClosed = (storage.loadCashClosings() ?: emptyList()).any { it.date == todayStr }
            val alreadyNotifiedToday = TransactionNotificationHelper.isAlreadyNotified(appCtx, NOTIFIED_TYPE, todayStr)

            var notified = false
            if (shouldFireCashClosingReminderNow(
                    nowHour = nowCal.get(Calendar.HOUR_OF_DAY),
                    nowMinute = nowCal.get(Calendar.MINUTE),
                    reminderHour = settings.dailyClosingReminderHour,
                    reminderMinute = settings.dailyClosingReminderMinute,
                    isTodayClosed = isTodayClosed,
                    alreadyNotifiedToday = alreadyNotifiedToday
                )
            ) {
                val timeLabel = OfflineAiRulesEngine.formatHourMinute12h(
                    settings.dailyClosingReminderHour,
                    settings.dailyClosingReminderMinute
                )
                val posted = TransactionNotificationHelper.postCashClosingReminderNotification(
                    context = appCtx,
                    dateStr = todayStr,
                    closingTimeLabel = timeLabel
                )
                if (posted) {
                    TransactionNotificationHelper.markAlreadyNotified(appCtx, NOTIFIED_TYPE, todayStr)
                    notified = true
                }
            }
            // Also check any customer credit/partial payments scheduled for today or overdue
            val promisedPosted = checkAndNotifyDuePromisedPayments(appCtx)
            // Always ensure the next day's reminder is queued
            scheduleDailyReminder(appCtx)
            notified || promisedPosted > 0
        } catch (e: Exception) {
            Log.w(TAG, "Cash closing reminder check failed: ${e.message}")
            false
        }
    }

    /**
     * Called when today's Cash Closing is submitted: clears any active closing reminder notification
     * and schedules tomorrow's reminder.
     */
    fun cancelTodayNotification(context: Context, dateStr: String) {
        val appCtx = context.applicationContext
        try {
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            if (dateStr == todayStr) {
                TransactionNotificationHelper.markAlreadyNotified(appCtx, NOTIFIED_TYPE, todayStr)
                NotificationManagerCompat.from(appCtx).cancel(NOTIFICATION_ID_CASH_CLOSING)
                scheduleDailyReminder(appCtx)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to clear today's cash closing notification: ${e.message}")
        }
    }
}

class CashClosingReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        CashClosingReminderScheduler.checkAndNotifyIfDue(applicationContext)
        return Result.success()
    }
}

class CashClosingAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        CashClosingReminderScheduler.checkAndNotifyIfDue(context.applicationContext)
    }
}

class NotificationBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val appCtx = context.applicationContext
            TransactionNotificationHelper.createNotificationChannel(appCtx)
            TransactionNotificationHelper.scheduleBackgroundSyncWorker(appCtx)
            CashClosingReminderScheduler.scheduleDailyReminder(appCtx)
        }
    }
}
