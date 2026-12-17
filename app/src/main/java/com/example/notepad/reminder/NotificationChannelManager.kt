package com.example.notepad.reminder

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import com.example.notepad.data.local.entity.Priority
import com.example.notepad.data.local.entity.Subtask
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.widget.QuickNoteWidgetContract

/**
 * 通知頻道、群組折疊摘要與測試通知集中管理器（遵守 DRY 原則）
 *
 * 維護三個用途明確的系統通知頻道：
 * 1. [CHANNEL_REMINDER_DEFAULT]：重要任務提醒（高重要度、音效與震動，保留既有 ID 確保向下相容）
 * 2. [CHANNEL_REMINDER_SILENT]：勿擾靜音提醒（低重要度、無音效與無震動）
 * 3. [CHANNEL_DAILY_DIGEST]：每日摘要推播（預設重要度，彙整當日待辦與行程）
 */
object NotificationChannelManager {

    const val CHANNEL_REMINDER_DEFAULT = "notepad_reminder_channel"
    const val CHANNEL_REMINDER_SILENT = "notepad_reminder_silent_channel"
    const val CHANNEL_DAILY_DIGEST = "notepad_daily_digest_channel"
    const val CHANNEL_POMODORO_ONGOING = "notepad_pomodoro_ongoing_channel"
    const val CHANNEL_POMODORO_COMPLETE = "notepad_pomodoro_complete_channel"
    const val CHANNEL_POMODORO_COMPLETE_SOUND_ONLY = "notepad_pomodoro_complete_sound_only_channel"
    const val CHANNEL_POMODORO_COMPLETE_SILENT = "notepad_pomodoro_complete_silent_channel"

    const val GROUP_KEY_REMINDERS = "com.example.notepad.REMINDER_GROUP"

    const val SUMMARY_NOTIFICATION_ID = 900_001
    const val DAILY_DIGEST_NOTIFICATION_ID = 900_002
    const val TEST_NOTIFICATION_ID = 900_003
    const val POMODORO_ONGOING_NOTIFICATION_ID = 900_010
    const val POMODORO_COMPLETE_NOTIFICATION_ID = 900_011
    const val CLASS_REMINDER_NOTIFICATION_ID = 900_012

    private const val REQUEST_CODE_GROUP_SUMMARY = 900_101
    private const val REQUEST_CODE_TEST_TAP = 900_102

    /**
     * 確保所有系統通知頻道均已建立（minSdk = 31，Android 12+ 皆支援 NotificationChannel）
     */
    fun ensureChannels(context: Context): NotificationManager {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val defaultChannel = NotificationChannel(
            CHANNEL_REMINDER_DEFAULT,
            "任務提醒通知",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "提供即時事件與待辦通知（含音效與震動）"
            enableVibration(true)
        }

        val silentChannel = NotificationChannel(
            CHANNEL_REMINDER_SILENT,
            "勿擾靜音提醒",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "於勿擾時段以無聲無震動方式送達的提醒通知"
            setSound(null, null)
            enableVibration(false)
        }

        val digestChannel = NotificationChannel(
            CHANNEL_DAILY_DIGEST,
            "每日摘要通知",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "每日定時彙整逾期、今日到期任務與時間規劃"
            enableVibration(false)
        }

        val pomodoroOngoingChannel = NotificationChannel(
            CHANNEL_POMODORO_ONGOING,
            "番茄鐘倒數進度",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "顯示正在進行或已暫停的番茄鐘常駐倒數（無聲）"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        val pomodoroCompleteChannel = NotificationChannel(
            CHANNEL_POMODORO_COMPLETE,
            "番茄鐘完成提醒（音效與震動）",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "番茄鐘專注或休息結束時提醒（含音效與震動）"
            enableVibration(true)
        }

        val pomodoroCompleteSoundOnlyChannel = NotificationChannel(
            CHANNEL_POMODORO_COMPLETE_SOUND_ONLY,
            "番茄鐘完成提醒（僅音效）",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "番茄鐘專注或休息結束時提醒（僅音效、不震動）"
            enableVibration(false)
        }

        val pomodoroCompleteSilentChannel = NotificationChannel(
            CHANNEL_POMODORO_COMPLETE_SILENT,
            "番茄鐘完成提醒（無音效）",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "番茄鐘專注或休息結束時以無音效方式顯示"
            setSound(null, null)
            enableVibration(false)
        }

        manager.createNotificationChannel(defaultChannel)
        manager.createNotificationChannel(silentChannel)
        manager.createNotificationChannel(digestChannel)
        manager.createNotificationChannel(pomodoroOngoingChannel)
        manager.createNotificationChannel(pomodoroCompleteChannel)
        manager.createNotificationChannel(pomodoroCompleteSoundOnlyChannel)
        manager.createNotificationChannel(pomodoroCompleteSilentChannel)
        return manager
    }

    /**
     * 當通知列中有多則提醒同時存在時，建立或更新群組折疊摘要卡片，避免通知洗版
     */
    @SuppressLint("MissingPermission")
    fun notifyReminderGroupSummary(
        context: Context,
        silent: Boolean = false
    ) {
        if (!ReminderScheduler.hasNotificationPermission(context)) return
        val manager = ensureChannels(context)
        val activeReminderCount = countActiveGroupedReminders(manager)
        if (activeReminderCount < 2) return

        val tapIntent = QuickNoteWidgetContract.buildOpenRemindersTrackIntent(context)
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_GROUP_SUMMARY,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = if (silent) CHANNEL_REMINDER_SILENT else CHANNEL_REMINDER_DEFAULT
        val summaryNotification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("待處理提醒（$activeReminderCount 則）")
            .setContentText("點擊展開或檢視所有提醒事項")
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setSummaryText("共有 $activeReminderCount 則提醒通知")
            )
            .setGroup(GROUP_KEY_REMINDERS)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(SUMMARY_NOTIFICATION_ID, summaryNotification)
    }

    /**
     * 當最後一則群組子提醒被清除或操作完成後，自動移除空的群組折疊摘要通知
     */
    fun cleanupReminderGroupSummaryIfEmpty(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val activeReminderCount = countActiveGroupedReminders(manager)
        if (activeReminderCount == 0) {
            manager.cancel(SUMMARY_NOTIFICATION_ID)
        }
    }

    /**
     * 一鍵發送測試通知，協助使用者於設定頁即時確認系統權限、頻道音效與豐富樣式
     * @return true 表示已成功送出，false 表示缺少通知權限
     */
    @SuppressLint("MissingPermission")
    fun sendTestNotification(context: Context): Boolean {
        if (!ReminderScheduler.hasNotificationPermission(context)) return false
        val manager = ensureChannels(context)

        val sampleToDo = ToDo(
            id = 0,
            title = "測試通知樣本",
            priority = Priority.HIGH,
            subtasks = listOf(
                Subtask(id = "sample-1", title = "檢查權限", isCompleted = true),
                Subtask(id = "sample-2", title = "確認鈴聲", isCompleted = false)
            )
        )
        val richText = NotificationExperienceLogic.buildRichReminderText(
            baseMessage = "通知權限、頻道音效與樣式皆正常運作！",
            linkedToDo = sampleToDo
        )
        val tapIntent = QuickNoteWidgetContract.buildOpenRemindersTrackIntent(context)
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_TEST_TAP,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDER_DEFAULT)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("🔔 測試提醒通知")
            .setContentText(richText.contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(richText.bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(TEST_NOTIFICATION_ID, notification)
        return true
    }

    private fun countActiveGroupedReminders(manager: NotificationManager): Int {
        return try {
            manager.activeNotifications.count { sbn ->
                sbn.id != SUMMARY_NOTIFICATION_ID &&
                    sbn.notification.group == GROUP_KEY_REMINDERS
            }
        } catch (_: Exception) {
            0
        }
    }
}
