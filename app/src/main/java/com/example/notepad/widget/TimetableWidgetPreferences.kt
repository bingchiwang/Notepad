package com.example.notepad.widget

import android.content.Context

/**
 * 依 appWidgetId 獨立儲存課表桌面小工具的顯示模式（整週／今日）與今日模式檢視星期
 */
class TimetableWidgetPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun getMode(appWidgetId: Int): TimetableWidgetMode {
        val raw = prefs.getString(keyMode(appWidgetId), null)
        return TimetableWidgetMode.fromString(raw)
    }

    fun setMode(appWidgetId: Int, mode: TimetableWidgetMode) {
        prefs.edit()
            .putString(keyMode(appWidgetId), mode.name)
            .apply()
    }

    fun getSelectedDayOverride(appWidgetId: Int): Int? {
        val value = prefs.getInt(keyDayOverride(appWidgetId), DAY_OVERRIDE_AUTO)
        return value.takeIf { it in 1..5 }
    }

    fun setSelectedDayOverride(appWidgetId: Int, dayOfWeek: Int?) {
        prefs.edit().apply {
            if (dayOfWeek == null) {
                remove(keyDayOverride(appWidgetId))
            } else {
                putInt(keyDayOverride(appWidgetId), dayOfWeek.coerceIn(1, 5))
            }
        }.apply()
    }

    fun clearWidget(appWidgetId: Int) {
        prefs.edit()
            .remove(keyMode(appWidgetId))
            .remove(keyDayOverride(appWidgetId))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "timetable_widget_prefs"
        private const val DAY_OVERRIDE_AUTO = -1

        private fun keyMode(appWidgetId: Int) = "mode_$appWidgetId"
        private fun keyDayOverride(appWidgetId: Int) = "day_override_$appWidgetId"
    }
}
