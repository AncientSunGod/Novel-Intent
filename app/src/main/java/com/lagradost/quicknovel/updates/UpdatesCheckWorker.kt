package com.lagradost.quicknovel.updates

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.quicknovel.DownloadFileWorkManager
import com.lagradost.quicknovel.MainActivity
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.fixUrl
import com.lagradost.quicknovel.mvvm.logError
import com.lagradost.quicknovel.mvvm.throwableToMessage
import com.lagradost.quicknovel.util.Apis
import com.lagradost.quicknovel.util.UIHelper.colorFromAttribute
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import java.util.concurrent.TimeUnit

object UpdatesWorkScheduler {
    private const val WORK_NAME_PERIODIC = "novel_intent_periodic_chapter_updates"
    private const val WORK_NAME_MANUAL = "novel_intent_manual_chapter_updates"

    fun syncFromSettings(context: Context) {
        val updatesPrefs = AppSettings(context).updates
        schedulePeriodicCheck(
            context = context,
            intervalHours = updatesPrefs.chapterUpdateIntervalHours.get(),
            wifiOnly = updatesPrefs.chapterUpdatesWifiOnly.get(),
            enabled = updatesPrefs.chapterUpdatesEnabled.get(),
        )
    }

    fun schedulePeriodicCheck(
        context: Context,
        intervalHours: Int,
        wifiOnly: Boolean,
        enabled: Boolean,
    ) {
        val appContext = context.applicationContext
        val workManager = DownloadFileWorkManager.getWorkerManager(appContext)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME_PERIODIC)
            return
        }

        val boundedHours = intervalHours.toLong().coerceIn(1L, 72L)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()

        val request = PeriodicWorkRequestBuilder<UpdatesCheckWorker>(boundedHours, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_NAME_PERIODIC,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun enqueueManualCheckNow(context: Context) {
        val appContext = context.applicationContext
        val workManager = DownloadFileWorkManager.getWorkerManager(appContext)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<UpdatesCheckWorker>()
            .setConstraints(constraints)
            .build()
        workManager.enqueueUniqueWork(
            WORK_NAME_MANUAL,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }
}

class UpdatesCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val CHANNEL_ID = "novel_intent.chapter_updates"
        const val SUMMARY_NOTIFICATION_ID = 7401
        const val EXTRA_OPEN_UPDATES = "extra_open_updates_center"
        private const val SOURCE_TIMEOUT_MS = 25_000L
        private const val REQUEST_DELAY_MS = 600L
        private const val SAME_PROVIDER_DELAY_MS = 1_100L
    }

    override suspend fun doWork(): Result {
        val appContext = applicationContext
        val settings = AppSettings(appContext).updates

        return try {
            UpdateCenterStore.ensureLoaded(appContext)
            if (settings.autoFollowBookmarked.get()) {
                UpdateCenterStore.syncBookmarkedAndDownloadedSeed(appContext, forceSyncAll = false)
            }
            val startSnapshot = UpdateCenterStore.markRunStarted(appContext)
            val targets = startSnapshot.followed
            val followedByKey = targets.associateBy { it.key }

            val newlyDetected = mutableListOf<ChapterUpdateEntry>()
            val notifiable = mutableListOf<ChapterUpdateEntry>()
            var lastApiName: String? = null
            for ((index, novel) in targets.withIndex()) {
                val api = Apis.getApiFromNameNull(novel.apiName)
                if (api == null) {
                    UpdateCenterStore.recordCheckResult(
                        context = appContext,
                        novelKey = novel.key,
                        response = null,
                        error = "Provider '${novel.apiName}' not available",
                    )
                    continue
                }

                try {
                    val response = withTimeout(SOURCE_TIMEOUT_MS) {
                        api.load(api.fixUrl(novel.url))
                    }
                    if (response == null) {
                        UpdateCenterStore.recordCheckResult(
                            context = appContext,
                            novelKey = novel.key,
                            response = null,
                            error = "Empty response from ${novel.apiName}",
                        )
                    } else {
                        val emitted = UpdateCenterStore.recordCheckResult(
                            context = appContext,
                            novelKey = novel.key,
                            response = response,
                            error = null,
                        )
                        if (emitted != null) {
                            newlyDetected.add(emitted)
                            val tracked = followedByKey[novel.key]
                            if (tracked != null &&
                                tracked.notifyEnabled &&
                                !tracked.isMuted &&
                                tracked.lastNotifiedEntryId != emitted.id
                            ) {
                                notifiable.add(emitted)
                            }
                        }
                    }
                } catch (t: Throwable) {
                    logError(t)
                    UpdateCenterStore.recordCheckResult(
                        context = appContext,
                        novelKey = novel.key,
                        response = null,
                        error = throwableToMessage(t),
                    )
                }

                lastApiName = novel.apiName
                if (index < targets.lastIndex) {
                    val nextApi = targets[index + 1].apiName
                    val waitMs = if (nextApi.equals(lastApiName, ignoreCase = true)) {
                        SAME_PROVIDER_DELAY_MS
                    } else {
                        REQUEST_DELAY_MS
                    }
                    delay(waitMs)
                }
            }

            UpdateCenterStore.markRunCompleted(appContext)

            if (notifiable.isNotEmpty() && settings.chapterUpdatesNotifications.get()) {
                postChapterUpdatesNotification(appContext, notifiable)
                UpdateCenterStore.markEntriesNotified(appContext, notifiable)
            }

            Result.success()
        } catch (t: Throwable) {
            logError(t)
            UpdateCenterStore.markRunCompleted(appContext, throwableToMessage(t))
            Result.retry()
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.updates_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.updates_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    private fun postChapterUpdatesNotification(
        context: Context,
        updates: List<ChapterUpdateEntry>,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_UPDATES, true)
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        val pendingIntent = PendingIntent.getActivity(context, SUMMARY_NOTIFICATION_ID, openIntent, pendingFlags)

        val totalAdded = updates.sumOf { it.addedCount.coerceAtLeast(1) }
        val title = if (updates.size == 1) {
            updates.first().novelName
        } else {
            "${updates.size} novels updated (+$totalAdded chapters)"
        }
        val summaryText = if (updates.size == 1) {
            val item = updates.first()
            val latest = item.latestChapterName?.let { " · $it" } ?: ""
            "+${item.addedCount} new chapter${if (item.addedCount == 1) "" else "s"}$latest"
        } else {
            updates.take(3).joinToString(", ") { it.novelName }
        }

        val inboxStyle = NotificationCompat.InboxStyle().setBigContentTitle(title)
        updates.take(6).forEach { entry ->
            val latestPart = entry.latestChapterName?.let { " — $it" } ?: ""
            inboxStyle.addLine("${entry.novelName}: +${entry.addedCount}$latestPart")
        }
        if (updates.size > 6) {
            inboxStyle.setSummaryText("+${updates.size - 6} more novels")
        }

        val accentColor = runCatching { context.colorFromAttribute(R.attr.colorPrimary) }
            .getOrDefault(0xFF3D50FA.toInt())

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.notifications_active_24px)
            .setColor(accentColor)
            .setContentTitle(title)
            .setContentText(summaryText)
            .setStyle(inboxStyle)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)

        runCatching {
            NotificationManagerCompat.from(context).notify(SUMMARY_NOTIFICATION_ID, builder.build())
        }.onFailure { logError(it) }
    }
}
