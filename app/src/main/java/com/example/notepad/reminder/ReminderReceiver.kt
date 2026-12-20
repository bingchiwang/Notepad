package com.example.notepad.reminder

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import com.example.notepad.data.local.AppDatabase
import com.example.notepad.data.local.entity.ReminderRecurrenceLogic
import com.example.notepad.data.local.entity.ReminderRecurrenceType
import com.example.notepad.data.local.entity.SyncStatus
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.data.preferences.QuietHoursBehavior
import com.example.notepad.widget.CalendarWidgetUpdater
import com.example.notepad.widget.QuickNoteWidgetContract
import com.example.notepad.widget.TodayScheduleWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 提醒廣播接收器（規範 3.4 / 4.4）
 * - 觸發前確認通知總開關、系統權限與勿擾時段（支援靜音送達或順延至勿擾結束）
 * - 自動附加關聯待辦之優先級與子步驟進度，並納入通知群組折疊避免多筆洗版
 * - 內建三顆免開 App 快捷按鈕（標記完成、延後 15 分、延後 1 小時）及點擊直達詳情路由
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getIntExtra(EXTRA_REMINDER_ID, 0)
        val fallbackTitle = intent.getStringExtra(EXTRA_REMINDER_TITLE) ?: "任務提醒"
        val fallbackMessage = intent.getStringExtra(EXTRA_REMINDER_MESSAGE) ?: "您的設定提醒時間到了！"
        val fallbackLinkedToDoId = intent.getIntExtra(EXTRA_LINKED_TODO_ID, -1).takeIf { it > 0 }

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getDatabase(appContext)
                val storedReminder = if (reminderId > 0) {
                    db.reminderDao().getReminderByIdOnce(reminderId)
                } else null

                val title = storedReminder?.title?.ifBlank { fallbackTitle } ?: fallbackTitle
                val message = storedReminder?.message?.ifBlank { fallbackMessage } ?: fallbackMessage
                val linkedToDoId = storedReminder?.linkedToDoId ?: fallbackLinkedToDoId
                val linkedToDo = if (linkedToDoId != null && linkedToDoId > 0) {
                    db.toDoDao().getAllToDosOnce().firstOrNull { it.id == linkedToDoId }
                } else null

                val settings = NotificationPreferences(appContext).getSettingsOnce()
                val now = System.currentTimeMillis()

                // 若關聯待辦已完成，直接結束不重複干擾
                if (linkedToDo?.isCompleted == true) {
                    if (reminderId > 0) {
                        db.reminderDao().markAsFired(reminderId, now)
                    }
                    TodayScheduleWidgetUpdater.notifyDataChanged(appContext)
                    CalendarWidgetUpdater.notifyDataChanged(appContext)
                    return@launch
                }

                // 勿擾時段處理：順延策略時直接重排至勿擾結束時刻並保持未觸發狀態
                val inQuietHours = settings.notificationsEnabled &&
                    NotificationExperienceLogic.isWithinQuietHours(now, settings)
                if (inQuietHours && settings.quietHoursBehavior == QuietHoursBehavior.DEFER && storedReminder != null) {
                    val deferTo = NotificationExperienceLogic.calculateQuietHoursEndMillis(now, settings)
                    val deferredReminder = ReminderActionLogic.buildSnoozedReminder(
                        reminder = storedReminder,
                        newTriggerAt = deferTo,
                        updatedAt = now
                    )
                    db.reminderDao().updateReminder(deferredReminder)
                    ReminderScheduler.scheduleReminder(
                        context = appContext,
                        reminder = deferredReminder,
                        notificationsEnabled = true
                    )
                    TodayScheduleWidgetUpdater.notifyDataChanged(appContext)
                    CalendarWidgetUpdater.notifyDataChanged(appContext)
                    return@launch
                }

                val deliverSilently = inQuietHours && settings.quietHoursBehavior == QuietHoursBehavior.SILENT
                if (settings.notificationsEnabled && ReminderScheduler.hasNotificationPermission(appContext)) {
                    showNotification(
                        context = appContext,
                        reminderId = reminderId,
                        title = title,
                        message = message,
                        linkedToDoId = linkedToDoId,
                        linkedToDo = linkedToDo,
                        silent = deliverSilently
                    )
                }

                // 標記資料庫狀態：若為重複提醒則自動推進至下一次觸發時刻並重新排程，否則標記已觸發
                if (storedReminder != null && storedReminder.recurrenceType != ReminderRecurrenceType.NONE) {
                    val nextTrigger = ReminderRecurrenceLogic.computeNextTriggerAt(
                        reminder = storedReminder,
                        afterMillis = maxOf(storedReminder.triggerAt, now)
                    )
                    if (nextTrigger != null) {
                        val nextReminder = storedReminder.copy(
                            triggerAt = nextTrigger,
                            isFired = false,
                            updatedAt = now,
                            syncStatus = SyncStatus.PENDING_UPLOAD
                        )
                        db.reminderDao().updateReminder(nextReminder)
                        ReminderScheduler.scheduleReminder(
                            context = appContext,
                            reminder = nextReminder,
                            notificationsEnabled = settings.notificationsEnabled
                        )
                    } else if (reminderId > 0) {
                        db.reminderDao().markAsFired(reminderId, now)
                    }
                } else if (reminderId > 0) {
                    db.reminderDao().markAsFired(reminderId, now)
                }
                TodayScheduleWidgetUpdater.notifyDataChanged(appContext)
                CalendarWidgetUpdater.notifyDataChanged(appContext)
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
        linkedToDoId: Int?,
        linkedToDo: ToDo?,
        silent: Boolean
    ) {
        if (!ReminderScheduler.hasNotificationPermission(context)) {
            return
        }

        val notificationManager = NotificationChannelManager.ensureChannels(context)
        val channelId = if (silent) {
            NotificationChannelManager.CHANNEL_REMINDER_SILENT
        } else {
            NotificationChannelManager.CHANNEL_REMINDER_DEFAULT
        }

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

        val richText = NotificationExperienceLogic.buildRichReminderText(
            baseMessage = message,
            linkedToDo = linkedToDo
        )
        val titlePrefix = if (silent) "🌙 " else "🔔 "

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("$titlePrefix$title")
            .setContentText(richText.contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(richText.bigText))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setGroup(NotificationChannelManager.GROUP_KEY_REMINDERS)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setContentIntent(pendingIntent)
            .addAction(0, "✓ 標記完成", completeActionIntent)
            .addAction(0, SnoozeOption.FIFTEEN_MINUTES.actionLabel, snooze15Intent)
            .addAction(0, SnoozeOption.ONE_HOUR.actionLabel, snooze60Intent)

        if (silent) {
            builder.setPriority(NotificationCompat.PRIORITY_LOW)
                .setSilent(true)
        } else {
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            builder.setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSound(soundUri)
                .setVibrate(longArrayOf(0, 300, 200, 300))
        }

        notificationManager.notify(reminderId, builder.build())
        NotificationChannelManager.notifyReminderGroupSummary(context, silent = silent)
    }

    companion object {
        const val EXTRA_REMINDER_ID = "EXTRA_REMINDER_ID"
        const val EXTRA_REMINDER_TITLE = "EXTRA_REMINDER_TITLE"
        const val EXTRA_REMINDER_MESSAGE = "EXTRA_REMINDER_MESSAGE"
        const val EXTRA_LINKED_TODO_ID = "EXTRA_LINKED_TODO_ID"
    }
}
