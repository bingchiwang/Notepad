package com.example.notepad.reminder

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import com.example.notepad.data.local.AppDatabase
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.widget.QuickNoteWidgetContract
import com.example.notepad.widget.TodayScheduleWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 提醒廣播接收器（規範 4.4）
 * - 觸發前再次確認通知總開關與系統通知權限，確保關閉通知或無權限時不發送干擾
 * - 通知內建三顆免開 App 快捷按鈕（標記完成、延後 15 分、延後 1 小時），並支援點擊通知直達對應待辦詳情或提醒分頁
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getIntExtra(EXTRA_REMINDER_ID, 0)
        val fallbackTitle = intent.getStringExtra(EXTRA_REMINDER_TITLE) ?: "任務提醒"
        val fallbackMessage = intent.getStringExtra(EXTRA_REMINDER_MESSAGE) ?: "您的設定提醒時間到了！"
        val fallbackLinkedToDoId = intent.getIntExtra(EXTRA_LINKED_TODO_ID, -1).takeIf { it > 0 }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getDatabase(context)
                val storedReminder = if (reminderId > 0) {
                    db.reminderDao().getReminderByIdOnce(reminderId)
                } else null

                val title = storedReminder?.title?.ifBlank { fallbackTitle } ?: fallbackTitle
                val message = storedReminder?.message?.ifBlank { fallbackMessage } ?: fallbackMessage
                val linkedToDoId = storedReminder?.linkedToDoId ?: fallbackLinkedToDoId

                val notificationPrefs = NotificationPreferences(context)
                val isEnabled = notificationPrefs.isNotificationsEnabled()

                if (isEnabled && ReminderScheduler.hasNotificationPermission(context)) {
                    showNotification(
                        context = context,
                        reminderId = reminderId,
                        title = title,
                        message = message,
                        linkedToDoId = linkedToDoId
                    )
                }

                // 標記資料庫狀態為已處理並同步刷新今日行程小工具
                db.reminderDao().markAsFired(reminderId)
                TodayScheduleWidgetUpdater.notifyDataChanged(context)
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun showNotification(
        context: Context,
        reminderId: Int,
        title: String,
        message: String,
        linkedToDoId: Int?
    ) {
        if (!ReminderScheduler.hasNotificationPermission(context)) {
            return
        }

        val channelId = "notepad_reminder_channel"
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // minSdk = 31 (Android 12) 起一律建立 NotificationChannel 以確保通知正常顯示
        val channel = NotificationChannel(
            channelId,
            "任務提醒通知",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "提供即時事件與待辦通知"
            enableVibration(true)
        }
        notificationManager.createNotificationChannel(channel)

        // 點擊通知本體：若有關聯待辦則直達任務詳情頁，否則開啟提醒事項分頁
        val tapIntent = if (linkedToDoId != null && linkedToDoId > 0) {
            QuickNoteWidgetContract.buildOpenToDoDetailIntent(context, linkedToDoId)
        } else {
            QuickNoteWidgetContract.buildOpenRemindersTrackIntent(context)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            ReminderActionLogic.computeActionRequestCode(reminderId, ReminderActionLogic.SLOT_CONTENT_TAP),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val completeActionIntent = ReminderActionReceiver.buildCompletePendingIntent(
            context = context,
            reminderId = reminderId,
            linkedToDoId = linkedToDoId
        )
        val snooze15Intent = ReminderActionReceiver.buildSnoozePendingIntent(
            context = context,
            reminderId = reminderId,
            delayMinutes = SnoozeOption.FIFTEEN_MINUTES.delayMinutes,
            slotOffset = ReminderActionLogic.SLOT_SNOOZE_15M
        )
        val snooze60Intent = ReminderActionReceiver.buildSnoozePendingIntent(
            context = context,
            reminderId = reminderId,
            delayMinutes = SnoozeOption.ONE_HOUR.delayMinutes,
            slotOffset = ReminderActionLogic.SLOT_SNOOZE_60M
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("🔔 $title")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 300, 200, 300))
            .setContentIntent(pendingIntent)
            .addAction(0, "✓ 標記完成", completeActionIntent)
            .addAction(0, SnoozeOption.FIFTEEN_MINUTES.actionLabel, snooze15Intent)
            .addAction(0, SnoozeOption.ONE_HOUR.actionLabel, snooze60Intent)
            .build()

        notificationManager.notify(reminderId, notification)
    }

    companion object {
        const val EXTRA_REMINDER_ID = "EXTRA_REMINDER_ID"
        const val EXTRA_REMINDER_TITLE = "EXTRA_REMINDER_TITLE"
        const val EXTRA_REMINDER_MESSAGE = "EXTRA_REMINDER_MESSAGE"
        const val EXTRA_LINKED_TODO_ID = "EXTRA_LINKED_TODO_ID"
    }
}
