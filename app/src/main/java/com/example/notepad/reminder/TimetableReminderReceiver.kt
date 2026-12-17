package com.example.notepad.reminder

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.widget.QuickNoteWidgetContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 課表課前提醒廣播接收器：
 * 沿用全域通知總開關與勿擾時段（勿擾期間改由靜音頻道送達，避免延後至下課才通知），
 * 並於觸發後自動滾動排定下一堂課。
 */
class TimetableReminderReceiver : BroadcastReceiver() {

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != TimetableReminderScheduler.ACTION_CLASS_REMINDER) return
        val appContext = context.applicationContext
        val courseName = intent.getStringExtra(TimetableReminderScheduler.EXTRA_COURSE_NAME).orEmpty()
        val location = intent.getStringExtra(TimetableReminderScheduler.EXTRA_LOCATION).orEmpty()
        val startTime = intent.getStringExtra(TimetableReminderScheduler.EXTRA_START_TIME).orEmpty()
        val leadMinutes = intent.getIntExtra(
            TimetableReminderScheduler.EXTRA_LEAD_MINUTES,
            TimetableReminderSettings.DEFAULT_LEAD_MINUTES
        )

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val nowMillis = System.currentTimeMillis()
                val notifSettings = NotificationPreferences(appContext).getSettingsOnce()
                val classSettings = TimetableReminderScheduler.readSettings(appContext)
                if (
                    notifSettings.notificationsEnabled &&
                    classSettings.enabled &&
                    courseName.isNotBlank() &&
                    ReminderScheduler.hasNotificationPermission(appContext)
                ) {
                    val isQuiet = NotificationExperienceLogic.isWithinQuietHours(nowMillis, notifSettings)
                    val channelId = if (isQuiet) {
                        NotificationChannelManager.CHANNEL_REMINDER_SILENT
                    } else {
                        NotificationChannelManager.CHANNEL_REMINDER_DEFAULT
                    }
                    val manager = NotificationChannelManager.ensureChannels(appContext)
                    val tapIntent = QuickNoteWidgetContract.buildOpenTimetableTabIntent(appContext)
                    val tapPending = PendingIntent.getActivity(
                        appContext,
                        REQUEST_CODE_TAP,
                        tapIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val body = buildString {
                        append("將於 $leadMinutes 分鐘後（$startTime）上課")
                        if (location.isNotBlank()) append(" · 地點：$location")
                    }
                    val notification = NotificationCompat.Builder(appContext, channelId)
                        .setSmallIcon(android.R.drawable.ic_popup_reminder)
                        .setContentTitle("📚 即將上課：$courseName")
                        .setContentText(body)
                        .setAutoCancel(true)
                        .setSilent(isQuiet)
                        .setCategory(NotificationCompat.CATEGORY_EVENT)
                        .setPriority(if (isQuiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
                        .setContentIntent(tapPending)
                        .build()
                    manager.notify(NotificationChannelManager.CLASS_REMINDER_NOTIFICATION_ID, notification)
                }
                TimetableReminderScheduler.syncSchedule(appContext, nowMillis = nowMillis + 1_000L)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val REQUEST_CODE_TAP = 900_211
    }
}
