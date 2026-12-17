package com.example.notepad.pomodoro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 番茄鐘系統鬧鐘到期與通知列快捷動作（暫停／繼續／停止）廣播接收器
 */
class PomodoroAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_TIMER_FINISHED -> PomodoroController.reconcileAndCompleteIfExpired(appContext)
                    ACTION_PAUSE -> PomodoroController.pause(appContext)
                    ACTION_RESUME -> PomodoroController.startOrResume(appContext)
                    ACTION_STOP -> PomodoroController.reset(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TIMER_FINISHED = "com.example.notepad.ACTION_POMODORO_FINISHED"
        const val ACTION_PAUSE = "com.example.notepad.ACTION_POMODORO_PAUSE"
        const val ACTION_RESUME = "com.example.notepad.ACTION_POMODORO_RESUME"
        const val ACTION_STOP = "com.example.notepad.ACTION_POMODORO_STOP"
        const val EXTRA_SESSION_ID = "extra_pomodoro_session_id"
    }
}
