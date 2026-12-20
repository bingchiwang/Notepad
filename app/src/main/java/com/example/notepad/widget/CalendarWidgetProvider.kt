package com.example.notepad.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.notepad.R
import com.example.notepad.data.local.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 月曆桌面小工具提供者（AppWidgetProvider）
 *
 * 支援功能：
 * - 顯示完整月份與星期標題，並以藍色背景／外框明顯標示今天日期
 * - 直接於日期格內顯示最多 2 筆雙行記事／待辦／提醒文字標籤（去除前綴圖示以保留更完整標題），不同底色區分三類事件
 * - 同一天超過 2 筆時顯示「＋N 項」，超長標題自動換行並於第二行尾省略呈現
 * - 支援上一個月／下一個月切換與點擊年月標題回到當月
 * - 完整點擊互動：點擊日期或提醒看該日清單、點擊記事進編輯頁、點擊待辦看詳情／編輯、點擊新增快速建立記事或待辦
 */
class CalendarWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val deltaMonths = when (intent.action) {
            ACTION_PREV_MONTH -> -1
            ACTION_NEXT_MONTH -> 1
            ACTION_RESET_MONTH -> 0
            ACTION_TOGGLE_LUNAR -> null
            else -> return
        }

        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val preferences = CalendarWidgetPreferences(appContext)
                when (deltaMonths) {
                    null -> preferences.toggleShowLunarDate(appWidgetId)
                    0 -> preferences.resetToCurrentMonth(appWidgetId)
                    else -> preferences.shiftDisplayedMonth(appWidgetId, deltaMonths)
                }
                val manager = AppWidgetManager.getInstance(appContext) ?: return@launch
                updateWidgetsInternal(appContext, manager, intArrayOf(appWidgetId))
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgetsInternal(appContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val preferences = CalendarWidgetPreferences(context)
        val appearancePrefs = WidgetAppearancePreferences(context)
        appWidgetIds.forEach { appWidgetId ->
            preferences.removeWidget(appWidgetId)
            appearancePrefs.removeWidget(appWidgetId)
        }
        super.onDeleted(context, appWidgetIds)
    }

    companion object {
        const val ACTION_PREV_MONTH = "com.example.notepad.ACTION_WIDGET_CAL_PREV_MONTH"
        const val ACTION_NEXT_MONTH = "com.example.notepad.ACTION_WIDGET_CAL_NEXT_MONTH"
        const val ACTION_RESET_MONTH = "com.example.notepad.ACTION_WIDGET_CAL_RESET_MONTH"
        const val ACTION_TOGGLE_LUNAR = "com.example.notepad.ACTION_WIDGET_CAL_TOGGLE_LUNAR"

        private val WEEK_ROW_IDS = intArrayOf(
            R.id.widget_cal_week_0,
            R.id.widget_cal_week_1,
            R.id.widget_cal_week_2,
            R.id.widget_cal_week_3,
            R.id.widget_cal_week_4,
            R.id.widget_cal_week_5
        )

        private val WEEK_DIVIDER_IDS = intArrayOf(
            0,
            R.id.widget_cal_divider_1,
            R.id.widget_cal_divider_2,
            R.id.widget_cal_divider_3,
            R.id.widget_cal_divider_4,
            R.id.widget_cal_divider_5
        )

        /**
         * 讀取本地記事、待辦任務與提醒事項並重新繪製指定月曆桌面小工具
         */
        suspend fun updateWidgetsInternal(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            if (appWidgetIds.isEmpty()) return

            val database = AppDatabase.getDatabase(context)
            val notes = database.noteDao().getAllNotesOnce()
            val todos = database.toDoDao().getAllToDosOnce()
            val reminders = database.reminderDao().getAllRemindersOnce()
            val preferences = CalendarWidgetPreferences(context)
            val nowMillis = System.currentTimeMillis()

            appWidgetIds.forEach { appWidgetId ->
                val (displayYear, displayMonth) = preferences.getDisplayedMonth(
                    appWidgetId = appWidgetId,
                    defaultTodayMillis = nowMillis
                )
                val showLunarDate = preferences.getShowLunarDate(appWidgetId)
                val dateFontSize = preferences.getDateFontSize(appWidgetId)
                val resolvedState = CalendarWidgetLogic.resolveMonthGrid(
                    year = displayYear,
                    month = displayMonth,
                    notes = notes,
                    todos = todos,
                    reminders = reminders,
                    todayMillis = nowMillis,
                    showLunarDate = showLunarDate,
                    dateFontSize = dateFontSize
                )
                val views = buildWidgetRemoteViews(
                    context = context,
                    appWidgetId = appWidgetId,
                    resolved = resolvedState
                )
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private fun buildWidgetRemoteViews(
            context: Context,
            appWidgetId: Int,
            resolved: ResolvedCalendarWidgetState
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_calendar)
            val opacityPercent = WidgetAppearancePreferences(context).getOpacityPercent(appWidgetId)
            WidgetAppearanceHelper.applySurfaceOpacity(views, opacityPercent)

            views.setTextViewText(R.id.widget_cal_month_title, resolved.headerTitle)

            // 點擊左上角月曆圖示 -> 直接開啟該小工具的日期字體大小與農曆顯示設定頁
            val configIntent = Intent(context, CalendarWidgetConfigureActivity::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = "notepad://widget/calendar/config/$appWidgetId".toUri()
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val configPendingIntent = PendingIntent.getActivity(
                context,
                205_000 + appWidgetId,
                configIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_cal_config_button, configPendingIntent)

            // 左右切換月份與點擊年月標題回到當月
            views.setOnClickPendingIntent(
                R.id.widget_cal_prev_button,
                buildMonthActionPendingIntent(
                    context = context,
                    appWidgetId = appWidgetId,
                    action = ACTION_PREV_MONTH,
                    requestCode = 200_000 + appWidgetId * 10 + 1,
                    uriSuffix = "prev"
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_cal_next_button,
                buildMonthActionPendingIntent(
                    context = context,
                    appWidgetId = appWidgetId,
                    action = ACTION_NEXT_MONTH,
                    requestCode = 200_000 + appWidgetId * 10 + 2,
                    uriSuffix = "next"
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_cal_month_title,
                buildMonthActionPendingIntent(
                    context = context,
                    appWidgetId = appWidgetId,
                    action = ACTION_RESET_MONTH,
                    requestCode = 200_000 + appWidgetId * 10 + 3,
                    uriSuffix = "reset"
                )
            )

            // 頂部一鍵切換是否顯示農曆日期／節氣節慶
            val lunarToggleBg = if (resolved.showLunarDate) {
                R.drawable.widget_chip_bg
            } else {
                R.drawable.widget_cal_nav_bg
            }
            val lunarToggleTextColor = if (resolved.showLunarDate) {
                R.color.widget_chip_text
            } else {
                R.color.widget_text_secondary
            }
            views.setInt(R.id.widget_cal_lunar_toggle, "setBackgroundResource", lunarToggleBg)
            views.setTextColor(
                R.id.widget_cal_lunar_toggle,
                ContextCompat.getColor(context, lunarToggleTextColor)
            )
            views.setTextViewText(
                R.id.widget_cal_lunar_toggle,
                if (resolved.showLunarDate) "農曆 ✓" else "農曆"
            )
            views.setOnClickPendingIntent(
                R.id.widget_cal_lunar_toggle,
                buildMonthActionPendingIntent(
                    context = context,
                    appWidgetId = appWidgetId,
                    action = ACTION_TOGGLE_LUNAR,
                    requestCode = 200_000 + appWidgetId * 10 + 4,
                    uriSuffix = "lunar"
                )
            )

            // 點擊「+ 新增」按鈕 -> 開啟月曆頁快速建立記事或待辦對話框
            val quickAddIntent = QuickNoteWidgetContract.buildOpenCalendarDayIntent(
                context = context,
                dateMillis = resolved.quickAddDefaultDateMillis,
                openQuickAdd = true
            ).apply {
                data = "notepad://widget/calendar/add/$appWidgetId".toUri()
            }
            val quickAddPendingIntent = PendingIntent.getActivity(
                context,
                210_000 + appWidgetId,
                quickAddIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_cal_add_button, quickAddPendingIntent)

            // 依當月實際週數（4~6 週）動態顯示或隱藏週次列與週隔橫線
            WEEK_ROW_IDS.forEachIndexed { weekIndex, weekRowId ->
                views.removeAllViews(weekRowId)
                val dividerId = WEEK_DIVIDER_IDS[weekIndex]
                if (weekIndex < resolved.weekCount) {
                    views.setViewVisibility(weekRowId, View.VISIBLE)
                    if (dividerId != 0) {
                        views.setViewVisibility(dividerId, View.VISIBLE)
                    }
                    for (dayInWeek in 0 until 7) {
                        val cellIndex = weekIndex * 7 + dayInWeek
                        val cellState = resolved.cells.getOrNull(cellIndex) ?: continue
                        val cellViews = buildDayCellRemoteViews(
                            context = context,
                            appWidgetId = appWidgetId,
                            cellIndex = cellIndex,
                            cell = cellState,
                            dateFontSize = resolved.dateFontSize
                        )
                        views.addView(weekRowId, cellViews)
                    }
                } else {
                    views.setViewVisibility(weekRowId, View.GONE)
                    if (dividerId != 0) {
                        views.setViewVisibility(dividerId, View.GONE)
                    }
                }
            }

            return views
        }

        private fun buildDayCellRemoteViews(
            context: Context,
            appWidgetId: Int,
            cellIndex: Int,
            cell: CalendarDayCellState,
            dateFontSize: CalendarWidgetDateFontSize
        ): RemoteViews {
            val cellViews = RemoteViews(context.packageName, R.layout.widget_calendar_day_cell)

            // 今天以藍色底＋外框標示，一般日期不畫方框（僅以每週橫線區隔）；星期日數字為紅色
            val cellBackgroundRes = when {
                cell.isToday -> R.drawable.widget_cal_today_bg
                cell.isCurrentMonth -> R.drawable.widget_cal_cell_bg
                else -> R.drawable.widget_cal_cell_other_bg
            }
            val isSundayCell = cell.isSunday || (cellIndex % 7 == 0)
            val dayNumberColorRes = when {
                isSundayCell && cell.isCurrentMonth -> R.color.widget_cal_sunday_text
                isSundayCell && !cell.isCurrentMonth -> R.color.widget_cal_sunday_other_text
                cell.isToday -> R.color.widget_cal_today_text
                cell.isCurrentMonth -> R.color.widget_text_primary
                else -> R.color.widget_cal_text_other
            }
            cellViews.setInt(R.id.widget_cal_cell_root, "setBackgroundResource", cellBackgroundRes)
            cellViews.setTextViewText(R.id.widget_cal_day_number, cell.dayOfMonth.toString())
            cellViews.setTextViewTextSize(
                R.id.widget_cal_day_number,
                TypedValue.COMPLEX_UNIT_SP,
                dateFontSize.dayNumberSp
            )
            cellViews.setTextColor(
                R.id.widget_cal_day_number,
                ContextCompat.getColor(context, dayNumberColorRes)
            )

            // 依設定顯示或隱藏至中靠上的農曆日期／節慶／節氣文字，並同步套用對應字級
            val lunarText = cell.lunarLabel
            if (lunarText != null) {
                val lunarColorRes = when {
                    !cell.isCurrentMonth -> R.color.widget_cal_text_other
                    cell.isLunarHighlight -> R.color.widget_cal_today_text
                    else -> R.color.widget_text_secondary
                }
                cellViews.setViewVisibility(R.id.widget_cal_lunar_date, View.VISIBLE)
                cellViews.setTextViewText(R.id.widget_cal_lunar_date, lunarText)
                cellViews.setTextViewTextSize(
                    R.id.widget_cal_lunar_date,
                    TypedValue.COMPLEX_UNIT_SP,
                    dateFontSize.lunarSp
                )
                cellViews.setTextColor(
                    R.id.widget_cal_lunar_date,
                    ContextCompat.getColor(context, lunarColorRes)
                )
            } else {
                cellViews.setViewVisibility(R.id.widget_cal_lunar_date, View.GONE)
            }

            // 點擊日期格 -> 開啟該日期的記事與待辦清單
            val openDayIntent = QuickNoteWidgetContract.buildOpenCalendarDayIntent(
                context = context,
                dateMillis = cell.dayStartMillis,
                openQuickAdd = false
            ).apply {
                data = "notepad://widget/calendar/day/$appWidgetId/${cell.dayStartMillis}".toUri()
            }
            val openDayPendingIntent = PendingIntent.getActivity(
                context,
                300_000 + appWidgetId * 64 + cellIndex,
                openDayIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            cellViews.setOnClickPendingIntent(R.id.widget_cal_cell_root, openDayPendingIntent)

            // 最多直接顯示 2 筆文字標籤；點擊記事進編輯頁，點擊待辦看詳情／編輯
            bindEventPill(
                context = context,
                cellViews = cellViews,
                pillViewId = R.id.widget_cal_event_1,
                appWidgetId = appWidgetId,
                cellIndex = cellIndex,
                slotIndex = 0,
                dayStartMillis = cell.dayStartMillis,
                event = cell.visibleEvents.getOrNull(0)
            )
            bindEventPill(
                context = context,
                cellViews = cellViews,
                pillViewId = R.id.widget_cal_event_2,
                appWidgetId = appWidgetId,
                cellIndex = cellIndex,
                slotIndex = 1,
                dayStartMillis = cell.dayStartMillis,
                event = cell.visibleEvents.getOrNull(1)
            )

            // 超過 2 筆時顯示「＋N 項」（例如「＋3 項」），點擊同樣開啟該日完整清單
            val overflowLabel = cell.overflowLabel
            if (overflowLabel != null) {
                cellViews.setViewVisibility(R.id.widget_cal_more_badge, View.VISIBLE)
                cellViews.setTextViewText(R.id.widget_cal_more_badge, overflowLabel)
                cellViews.setOnClickPendingIntent(R.id.widget_cal_more_badge, openDayPendingIntent)
            } else {
                cellViews.setViewVisibility(R.id.widget_cal_more_badge, View.GONE)
            }

            return cellViews
        }

        private fun bindEventPill(
            context: Context,
            cellViews: RemoteViews,
            pillViewId: Int,
            appWidgetId: Int,
            cellIndex: Int,
            slotIndex: Int,
            dayStartMillis: Long,
            event: CalendarDayEvent?
        ) {
            if (event == null) {
                cellViews.setViewVisibility(pillViewId, View.GONE)
                return
            }

            cellViews.setViewVisibility(pillViewId, View.VISIBLE)
            cellViews.setTextViewText(pillViewId, event.title)

            val (bgRes, textColorRes) = when (event.type) {
                CalendarEventType.NOTE ->
                    R.drawable.widget_cal_note_pill_bg to R.color.widget_cal_note_text
                CalendarEventType.TODO -> if (event.isCompleted) {
                    R.drawable.widget_cal_todo_done_pill_bg to R.color.widget_cal_todo_done_text
                } else {
                    R.drawable.widget_cal_todo_pill_bg to R.color.widget_cal_todo_text
                }
                CalendarEventType.REMINDER -> if (event.isCompleted) {
                    R.drawable.widget_cal_reminder_done_pill_bg to R.color.widget_cal_reminder_done_text
                } else {
                    R.drawable.widget_cal_reminder_pill_bg to R.color.widget_cal_reminder_text
                }
            }
            cellViews.setInt(pillViewId, "setBackgroundResource", bgRes)
            cellViews.setTextColor(pillViewId, ContextCompat.getColor(context, textColorRes))

            val clickIntent = when (event.type) {
                CalendarEventType.NOTE -> QuickNoteWidgetContract.buildEditNoteIntent(
                    context = context,
                    noteId = event.id
                ).apply {
                    data = "notepad://widget/calendar/note/$appWidgetId/$dayStartMillis/${event.id}/$slotIndex".toUri()
                }
                CalendarEventType.TODO -> QuickNoteWidgetContract.buildOpenToDoDetailIntent(
                    context = context,
                    taskId = event.id
                ).apply {
                    data = "notepad://widget/calendar/todo/$appWidgetId/$dayStartMillis/${event.id}/$slotIndex".toUri()
                }
                CalendarEventType.REMINDER -> QuickNoteWidgetContract.buildOpenCalendarDayIntent(
                    context = context,
                    dateMillis = dayStartMillis,
                    openQuickAdd = false
                ).apply {
                    data = "notepad://widget/calendar/reminder/$appWidgetId/$dayStartMillis/${event.id}/$slotIndex".toUri()
                }
            }
            val clickPendingIntent = PendingIntent.getActivity(
                context,
                500_000 + (appWidgetId % 50) * 200 + cellIndex * 2 + slotIndex,
                clickIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            cellViews.setOnClickPendingIntent(pillViewId, clickPendingIntent)
        }

        private fun buildMonthActionPendingIntent(
            context: Context,
            appWidgetId: Int,
            action: String,
            requestCode: Int,
            uriSuffix: String
        ): PendingIntent {
            val intent = Intent(context, CalendarWidgetProvider::class.java).apply {
                this.action = action
                data = "notepad://widget/calendar/$uriSuffix/$appWidgetId".toUri()
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}

/**
 * 月曆桌面小工具即時重新整理協調器
 */
object CalendarWidgetUpdater {
    private val updateScope = CoroutineScope(Dispatchers.IO)

    /**
     * 記事、待辦與提醒資料變動時非同步觸發月曆桌面小工具更新
     */
    fun notifyDataChanged(context: Context) {
        val appContext = context.applicationContext
        val appWidgetManager = AppWidgetManager.getInstance(appContext) ?: return
        val componentName = ComponentName(appContext, CalendarWidgetProvider::class.java)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
        if (appWidgetIds.isEmpty()) return

        updateScope.launch {
            CalendarWidgetProvider.updateWidgetsInternal(
                context = appContext,
                appWidgetManager = appWidgetManager,
                appWidgetIds = appWidgetIds
            )
        }
    }

    /**
     * 當使用者於 App 內月曆切換瀏覽年月時，同步更新桌面月曆小工具顯示之年月與內容
     */
    fun syncDisplayedMonth(context: Context, year: Int, month: Int) {
        val appContext = context.applicationContext
        val appWidgetManager = AppWidgetManager.getInstance(appContext) ?: return
        val componentName = ComponentName(appContext, CalendarWidgetProvider::class.java)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
        if (appWidgetIds.isEmpty()) return

        CalendarWidgetPreferences(appContext).syncAllWidgetsDisplayedMonth(
            appWidgetIds = appWidgetIds,
            year = year,
            month = month
        )
        updateScope.launch {
            CalendarWidgetProvider.updateWidgetsInternal(
                context = appContext,
                appWidgetManager = appWidgetManager,
                appWidgetIds = appWidgetIds
            )
        }
    }

    /**
     * 更新全域預設小工具月曆日期字體大小，並立即套用刷新桌面所有月曆小工具實例
     */
    fun updateAllWidgetsDateFontSize(context: Context, fontSize: CalendarWidgetDateFontSize) {
        val appContext = context.applicationContext
        val appWidgetManager = AppWidgetManager.getInstance(appContext)
        val appWidgetIds = if (appWidgetManager != null) {
            val componentName = ComponentName(appContext, CalendarWidgetProvider::class.java)
            appWidgetManager.getAppWidgetIds(componentName)
        } else {
            IntArray(0)
        }
        CalendarWidgetPreferences(appContext).setGlobalDateFontSize(
            appWidgetIds = appWidgetIds,
            fontSize = fontSize
        )
        if (appWidgetManager != null && appWidgetIds.isNotEmpty()) {
            updateScope.launch {
                CalendarWidgetProvider.updateWidgetsInternal(
                    context = appContext,
                    appWidgetManager = appWidgetManager,
                    appWidgetIds = appWidgetIds
                )
            }
        }
    }

    /**
     * 供桌面小工具背景動作於結束 Broadcast 前同步等待月曆小工具刷新完成
     */
    suspend fun refreshAllBlocking(context: Context) {
        val appContext = context.applicationContext
        val appWidgetManager = AppWidgetManager.getInstance(appContext) ?: return
        val componentName = ComponentName(appContext, CalendarWidgetProvider::class.java)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
        if (appWidgetIds.isEmpty()) return

        CalendarWidgetProvider.updateWidgetsInternal(
            context = appContext,
            appWidgetManager = appWidgetManager,
            appWidgetIds = appWidgetIds
        )
    }
}
