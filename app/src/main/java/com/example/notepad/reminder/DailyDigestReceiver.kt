package com.example.notepad.reminder

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.notepad.data.local.AppDatabase
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.widget.QuickNoteWidgetContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 每日摘要通知廣播接收器
 * - 每日固定時間彙整逾期任務、今日到期任務與今日時間規劃，透過 InboxStyle 精簡推送
 * - 每次觸發後自動排定次日同一時刻的每日摘要鬧鐘
 */
class DailyDigestReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_DAILY_DIGEST) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = NotificationPreferences(appContext).getSettingsOnce()
                if (!settings.notificationsEnabled || !settings.dailyDigestEnabled) {
                    return@launch
                }

                val now = System.currentTimeMillis()
                if (ReminderScheduler.hasNotificationPermission(appContext)) {
                    val db = AppDatabase.getDatabase(appContext)
                    val todos = db.toDoDao().getAllToDosOnce()
                    val timeBlocks = db.timeBlockDao().getAllTimeBlocksOnce()
                    val digest = NotificationExperienceLogic.buildDailyDigestContent(
                        todos = todos,
                        timeBlocks = timeBlocks,
                        nowMillis = now
                    )
                    showDailyDigestNotification(appContext, digest)
                }

                // 排定明天的每日摘要（以 now + 60 秒為基準，確保不會在同一分鐘內重複觸發）
                ReminderScheduler.scheduleDailyDigest(
                    context = appContext,
                    settings = settings,
                    nowMillis = now + 60_000L
                )
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun showDailyDigestNotification(
        context: Context,
        digest: DailyDigestContent
    ) {
        if (!ReminderScheduler.hasNotificationPermission(context)) return
        val manager = NotificationChannelManager.ensureChannels(context)

        val openToDoIntent = QuickNoteWidgetContract.buildOpenToDoTabIntent(
            context = context,
            openAddDialog = false
        )
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_DIGEST_TAP,
            openToDoIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openScheduleIntent = QuickNoteWidgetContract.buildOpenScheduleTabIntent(context)
        val scheduleActionIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_DIGEST_SCHEDULE_ACTION,
            openScheduleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle(digest.title)
            .setSummaryText(digest.summaryText)
        if (digest.inboxLines.isEmpty()) {
            inboxStyle.addLine(digest.summaryText)
        } else {
            digest.inboxLines.forEach { line ->
                inboxStyle.addLine(line)
            }
        }

        val notification = NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_DAILY_DIGEST)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(digest.title)
            .setContentText(digest.summaryText)
            .setStyle(inboxStyle)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "查看今日行程", scheduleActionIntent)
            .build()

        manager.notify(NotificationChannelManager.DAILY_DIGEST_NOTIFICATION_ID, notification)
    }

    companion object {
        const val ACTION_DAILY_DIGEST = "com.example.notepad.ACTION_DAILY_DIGEST_NOTIFICATION"
        const val REQUEST_CODE_DIGEST_ALARM = 900_200
        private const val REQUEST_CODE_DIGEST_TAP = 900_201
        private const val REQUEST_CODE_DIGEST_SCHEDULE_ACTION = 900_202
    }
}
