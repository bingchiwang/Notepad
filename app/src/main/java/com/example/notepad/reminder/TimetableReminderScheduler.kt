package com.example.notepad.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.edit
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.data.preferences.TimetablePreferences

/**
 * 課表課前提醒排程器（單一滾動 `AlarmManager.RTC_WAKEUP`，於觸發後自動排定下一堂課）
 */
object TimetableReminderScheduler {

    private const val TAG = "TimetableReminderSched"
    private const val PREFS_NAME = "dayflow_timetable_reminder_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LEAD_MINUTES = "lead_minutes"
    private const val REQUEST_CODE_CLASS_ALARM = 900_210

    const val ACTION_CLASS_REMINDER = "com.example.notepad.ACTION_TIMETABLE_CLASS_REMINDER"
    const val EXTRA_COURSE_NAME = "extra_course_name"
    const val EXTRA_LOCATION = "extra_location"
    const val EXTRA_START_TIME = "extra_start_time"
    const val EXTRA_LEAD_MINUTES = "extra_lead_minutes"

    fun readSettings(context: Context): TimetableReminderSettings {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return TimetableReminderSettings(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            leadMinutes = prefs.getInt(KEY_LEAD_MINUTES, TimetableReminderSettings.DEFAULT_LEAD_MINUTES)
        ).normalized()
    }

    fun saveSettings(context: Context, settings: TimetableReminderSettings): TimetableReminderSettings {
        val clean = settings.normalized()
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ENABLED, clean.enabled)
            putInt(KEY_LEAD_MINUTES, clean.leadMinutes)
        }
        return clean
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, TimetableReminderReceiver::class.java).apply {
            action = ACTION_CLASS_REMINDER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_CLASS_ALARM,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    /**
     * 依目前啟用狀態、全域通知總開關與目前學期課表同步下一次課前提醒鬧鐘
     */
    suspend fun syncSchedule(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): UpcomingClassOccurrence? {
        val appContext = context.applicationContext
        val settings = readSettings(appContext)
        if (!settings.enabled) {
            cancel(appContext)
            return null
        }
        val masterEnabled = runCatching {
            NotificationPreferences(appContext).isNotificationsEnabled()
        }.getOrDefault(true)
        if (!masterEnabled) {
            cancel(appContext)
            return null
        }
        val timetableState = runCatching {
            TimetablePreferences(appContext).getTimetableOnce()
        }.getOrNull() ?: run {
            cancel(appContext)
            return null
        }
        val next = TimetableReminderLogic.findNextClassOccurrence(
            semester = timetableState.activeSemester,
            leadMinutes = settings.leadMinutes,
            nowMillis = nowMillis
        )
        if (next == null) {
            cancel(appContext)
            return null
        }

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return null
        val intent = Intent(appContext, TimetableReminderReceiver::class.java).apply {
            action = ACTION_CLASS_REMINDER
            putExtra(EXTRA_COURSE_NAME, next.courseName)
            putExtra(EXTRA_LOCATION, next.location)
            putExtra(EXTRA_START_TIME, next.startTimeText)
            putExtra(EXTRA_LEAD_MINUTES, settings.leadMinutes)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_CLASS_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.triggerAtMillis, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.triggerAtMillis, pendingIntent)
            }
        }.onFailure { err ->
            Log.w(TAG, "排定課表課前提醒失敗: ${err.message}")
        }
        return next
    }
}
