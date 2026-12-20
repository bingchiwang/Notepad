package com.example.notepad.reminder

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.notepad.data.local.AppDatabase
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.data.repository.TaskRepository
import com.example.notepad.ui.components.DateFormatter
import com.example.notepad.ui.components.showFeedback
import com.example.notepad.widget.CalendarWidgetUpdater
import com.example.notepad.widget.ToDoWidgetUpdater
import com.example.notepad.widget.TodayScheduleWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 通知列快捷動作廣播接收器（無需打開 App 即可直接於通知列執行「標記完成」或「延後提醒 Snooze」）
 */
class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val reminderId = intent.getIntExtra(ReminderReceiver.EXTRA_REMINDER_ID, -1)
        if (reminderId <= 0) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_COMPLETE_REMINDER -> handleCompleteAction(appContext, reminderId, intent)
                    ACTION_SNOOZE_REMINDER -> {
                        val delayMinutes = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, 15)
                        handleSnoozeAction(appContext, reminderId, delayMinutes)
                    }
                }
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleCompleteAction(
        context: Context,
        reminderId: Int,
        intent: Intent
    ) {
        ReminderScheduler.dismissNotification(context, reminderId)

        val db = AppDatabase.getDatabase(context)
        val reminderDao = db.reminderDao()
        val reminder = reminderDao.getReminderByIdOnce(reminderId)
        val linkedToDoId = reminder?.linkedToDoId
            ?: intent.getIntExtra(ReminderReceiver.EXTRA_LINKED_TODO_ID, -1).takeIf { it > 0 }

        reminderDao.markAsFired(reminderId, System.currentTimeMillis())

        var feedbackMessage = "已完成提醒「${reminder?.title?.ifBlank { "提醒" } ?: "提醒"}」"
        if (linkedToDoId != null && linkedToDoId > 0) {
            val allToDos = db.toDoDao().getAllToDosOnce()
            val targetToDo = allToDos.firstOrNull { it.id == linkedToDoId }
            if (targetToDo != null && !targetToDo.isCompleted) {
                val taskRepository = TaskRepository(
                    toDoDao = db.toDoDao(),
                    reminderDao = reminderDao,
                    timeBlockDao = db.timeBlockDao(),
                    pomodoroDao = db.pomodoroDao(),
                    syncTombstoneDao = db.syncTombstoneDao()
                )
                val outcome = ReminderScheduler.updateToDoCompletionAndSyncReminders(
                    context = context,
                    taskRepository = taskRepository,
                    toDo = targetToDo,
                    isCompleted = true
                )
                feedbackMessage = ReminderScheduler.formatCompletionFeedback(
                    title = targetToDo.title,
                    isCompleted = true,
                    outcome = outcome
                )
            }
        }

        ToDoWidgetUpdater.notifyDataChanged(context)
        TodayScheduleWidgetUpdater.notifyDataChanged(context)
        CalendarWidgetUpdater.notifyDataChanged(context)

        withContext(Dispatchers.Main) {
            showFeedback(context, feedbackMessage)
        }
    }

    private suspend fun handleSnoozeAction(
        context: Context,
        reminderId: Int,
        delayMinutes: Int
    ) {
        ReminderScheduler.dismissNotification(context, reminderId)

        val db = AppDatabase.getDatabase(context)
        val reminder = db.reminderDao().getReminderByIdOnce(reminderId) ?: return
        val now = System.currentTimeMillis()
        val newTriggerAt = ReminderActionLogic.calculateSnoozeTriggerAtMinutes(
            delayMinutes = delayMinutes,
            nowMillis = now
        )
        val snoozed = ReminderActionLogic.buildSnoozedReminder(
            reminder = reminder,
            newTriggerAt = newTriggerAt,
            updatedAt = now
        )

        db.reminderDao().updateReminder(snoozed)
        val notificationsEnabled = NotificationPreferences(context).isNotificationsEnabled()
        ReminderScheduler.scheduleReminder(
            context = context,
            reminder = snoozed,
            notificationsEnabled = notificationsEnabled
        )
        TodayScheduleWidgetUpdater.notifyDataChanged(context)
        CalendarWidgetUpdater.notifyDataChanged(context)

        val feedback = ReminderActionLogic.formatSnoozeFeedback(
            title = snoozed.title,
            newTriggerAt = newTriggerAt,
            dateTimeFormatter = DateFormatter::formatTime
        )
        withContext(Dispatchers.Main) {
            showFeedback(context, feedback)
        }
    }

    companion object {
        const val ACTION_COMPLETE_REMINDER = "com.example.notepad.ACTION_COMPLETE_REMINDER"
        const val ACTION_SNOOZE_REMINDER = "com.example.notepad.ACTION_SNOOZE_REMINDER"
        const val EXTRA_SNOOZE_MINUTES = "EXTRA_SNOOZE_MINUTES"

        fun buildCompletePendingIntent(
            context: Context,
            reminderId: Int,
            linkedToDoId: Int?
        ): PendingIntent {
            val intent = Intent(context, ReminderActionReceiver::class.java).apply {
                action = ACTION_COMPLETE_REMINDER
                putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminderId)
                putExtra(ReminderReceiver.EXTRA_LINKED_TODO_ID, linkedToDoId ?: -1)
            }
            return PendingIntent.getBroadcast(
                context,
                ReminderActionLogic.computeActionRequestCode(reminderId, ReminderActionLogic.SLOT_COMPLETE),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun buildSnoozePendingIntent(
            context: Context,
            reminderId: Int,
            delayMinutes: Int,
            slotOffset: Int
        ): PendingIntent {
            val intent = Intent(context, ReminderActionReceiver::class.java).apply {
                action = ACTION_SNOOZE_REMINDER
                putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminderId)
                putExtra(EXTRA_SNOOZE_MINUTES, delayMinutes)
            }
            return PendingIntent.getBroadcast(
                context,
                ReminderActionLogic.computeActionRequestCode(reminderId, slotOffset),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
