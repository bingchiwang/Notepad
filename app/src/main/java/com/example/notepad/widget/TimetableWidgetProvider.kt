package com.example.notepad.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import androidx.core.net.toUri
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.notepad.R
import com.example.notepad.data.local.entity.TimetableLogic
import com.example.notepad.data.preferences.TimetablePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 每週課表桌面小工具提供者（AppWidgetProvider）
 *
 * 支援功能：
 * - 雙模式一鍵切換：預設顯示「整週 N×7 課表網格（節數｜時間｜週一～週五，最多 15 列可捲動）」，
 *   點擊頂部按鈕可即時切換為「今日課表清單（含星期一～週五切換箭頭）」
 * - 點擊標題、統計膠囊或任一課程格皆直達主程式「課表」分頁
 * - 課表增減列、編輯課程或雲端同步完成時自動即時刷新
 */
class TimetableWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val widgetPrefs = TimetableWidgetPreferences(appContext)
                when (action) {
                    ACTION_TOGGLE_MODE -> {
                        val nextMode = widgetPrefs.getMode(appWidgetId).toggled()
                        widgetPrefs.setMode(appWidgetId, nextMode)
                        // 切換回今日模式時重置為自動對應今天星期
                        if (nextMode == TimetableWidgetMode.TODAY) {
                            widgetPrefs.setSelectedDayOverride(appWidgetId, null)
                        }
                    }

                    ACTION_PREV_DAY,
                    ACTION_NEXT_DAY -> {
                        val delta = if (action == ACTION_PREV_DAY) -1 else 1
                        val timetableState = TimetablePreferences(appContext).getTimetableOnce()
                        val currentDay = widgetPrefs.getSelectedDayOverride(appWidgetId)
                            ?: TimetableLogic.currentWeekdayIndex(includeWeekend = timetableState.includeWeekend)
                            ?: 1
                        val nextDay = TimetableWidgetLogic.shiftWeekday(currentDay, delta, timetableState.dayCount)
                        widgetPrefs.setMode(appWidgetId, TimetableWidgetMode.TODAY)
                        widgetPrefs.setSelectedDayOverride(appWidgetId, nextDay)
                    }
                }
                val manager = AppWidgetManager.getInstance(appContext)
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
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgetsInternal(appContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val widgetPrefs = TimetableWidgetPreferences(context)
        val appearancePrefs = WidgetAppearancePreferences(context)
        appWidgetIds.forEach {
            widgetPrefs.clearWidget(it)
            appearancePrefs.removeWidget(it)
        }
    }

    companion object {
        const val ACTION_TOGGLE_MODE = "com.example.notepad.ACTION_WIDGET_TIMETABLE_TOGGLE_MODE"
        const val ACTION_PREV_DAY = "com.example.notepad.ACTION_WIDGET_TIMETABLE_PREV_DAY"
        const val ACTION_NEXT_DAY = "com.example.notepad.ACTION_WIDGET_TIMETABLE_NEXT_DAY"

        private val SUPPORTED_ACTIONS = setOf(ACTION_TOGGLE_MODE, ACTION_PREV_DAY, ACTION_NEXT_DAY)

        private val WEEK_HEADER_DAY_IDS = intArrayOf(
            R.id.widget_tt_header_mon,
            R.id.widget_tt_header_tue,
            R.id.widget_tt_header_wed,
            R.id.widget_tt_header_thu,
            R.id.widget_tt_header_fri,
            R.id.widget_tt_header_sat,
            R.id.widget_tt_header_sun
        )

        private val WEEK_ROW_BOX_IDS = intArrayOf(
            R.id.widget_tt_cell_mon_box,
            R.id.widget_tt_cell_tue_box,
            R.id.widget_tt_cell_wed_box,
            R.id.widget_tt_cell_thu_box,
            R.id.widget_tt_cell_fri_box,
            R.id.widget_tt_cell_sat_box,
            R.id.widget_tt_cell_sun_box
        )

        private val WEEK_ROW_CELL_IDS = intArrayOf(
            R.id.widget_tt_cell_mon,
            R.id.widget_tt_cell_tue,
            R.id.widget_tt_cell_wed,
            R.id.widget_tt_cell_thu,
            R.id.widget_tt_cell_fri,
            R.id.widget_tt_cell_sat,
            R.id.widget_tt_cell_sun
        )

        private val WEEK_ROW_BORDER_IDS = intArrayOf(
            R.id.widget_tt_cell_mon_border,
            R.id.widget_tt_cell_tue_border,
            R.id.widget_tt_cell_wed_border,
            R.id.widget_tt_cell_thu_border,
            R.id.widget_tt_cell_fri_border,
            R.id.widget_tt_cell_sat_border,
            R.id.widget_tt_cell_sun_border
        )

        /**
         * 讀取最新課表資料並重繪指定的課表桌面小工具
         */
        suspend fun updateWidgetsInternal(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            if (appWidgetIds.isEmpty()) return

            val timetablePrefs = TimetablePreferences(context)
            val timetableState = timetablePrefs.getTimetableOnce()
            val isTimeColumnCollapsed = timetablePrefs.getTimeColumnCollapsedOnce()
            val widgetPrefs = TimetableWidgetPreferences(context)

            appWidgetIds.forEach { appWidgetId ->
                val mode = widgetPrefs.getMode(appWidgetId)
                val dayOverride = widgetPrefs.getSelectedDayOverride(appWidgetId)
                val resolved = TimetableWidgetLogic.resolveWidgetState(
                    state = timetableState,
                    mode = mode,
                    selectedDayOverride = dayOverride
                )
                val views = buildWidgetRemoteViews(
                    context = context,
                    appWidgetId = appWidgetId,
                    resolved = resolved,
                    isTimeColumnCollapsed = isTimeColumnCollapsed
                )
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private fun buildWidgetRemoteViews(
            context: Context,
            appWidgetId: Int,
            resolved: ResolvedTimetableWidgetState,
            isTimeColumnCollapsed: Boolean
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_timetable)
            val opacityPercent = WidgetAppearancePreferences(context).getOpacityPercent(appWidgetId)
            WidgetAppearanceHelper.applySurfaceOpacity(views, opacityPercent)
            WidgetAppearanceHelper.applyCardBackgroundOpacity(
                context = context,
                views = views,
                viewId = R.id.widget_tt_week_header,
                opacityPercent = opacityPercent
            )
            WidgetAppearanceHelper.applyCardBackgroundOpacity(
                context = context,
                views = views,
                viewId = R.id.widget_tt_day_nav_bar,
                opacityPercent = opacityPercent
            )

            views.setTextViewText(R.id.widget_tt_title, resolved.headerTitle)
            views.setTextViewText(R.id.widget_tt_badge, resolved.headerBadgeText)
            views.setTextViewText(R.id.widget_tt_mode_toggle, resolved.toggleButtonText)

            // 點擊標題區或統計膠囊 -> 開啟主程式「課表」分頁
            val openTimetablePendingIntent = buildOpenTimetablePendingIntent(context, appWidgetId, 0)
            views.setOnClickPendingIntent(R.id.widget_tt_title_area, openTimetablePendingIntent)
            views.setOnClickPendingIntent(R.id.widget_tt_badge, openTimetablePendingIntent)

            // 點擊右上雙模式切換鈕 -> 整週 <-> 今日
            views.setOnClickPendingIntent(
                R.id.widget_tt_mode_toggle,
                buildBroadcastPendingIntent(context, appWidgetId, ACTION_TOGGLE_MODE, 1)
            )

            // 切換表頭與外框顯示：整週方格表（含外框與縱橫格線） vs 今日星期切換列（無外框卡片清單）
            if (resolved.mode == TimetableWidgetMode.WEEK) {
                views.setInt(
                    R.id.widget_tt_grid_container,
                    "setBackgroundResource",
                    R.drawable.widget_timetable_grid_frame_bg
                )
                views.setViewVisibility(R.id.widget_tt_week_header, View.VISIBLE)
                views.setViewVisibility(R.id.widget_tt_header_divider, View.VISIBLE)
                views.setViewVisibility(R.id.widget_tt_day_nav_bar, View.GONE)
                views.setViewVisibility(
                    R.id.widget_tt_header_time,
                    if (isTimeColumnCollapsed) View.GONE else View.VISIBLE
                )

                val chipTextColor = ContextCompat.getColor(context, R.color.widget_chip_text)
                val normalHeaderColor = ContextCompat.getColor(context, R.color.widget_text_secondary)
                val headerLabels = TimetableWidgetLogic.headerDayLabels(resolved.dayCount)
                WEEK_HEADER_DAY_IDS.forEachIndexed { idx, viewId ->
                    val dayOfWeek = idx + 1
                    if (dayOfWeek > resolved.dayCount) {
                        views.setViewVisibility(viewId, View.GONE)
                        return@forEachIndexed
                    }
                    views.setViewVisibility(viewId, View.VISIBLE)
                    views.setTextViewText(viewId, headerLabels.getOrElse(idx) { "" })
                    val isToday = resolved.todayWeekday == dayOfWeek
                    if (isToday) {
                        views.setInt(viewId, "setBackgroundResource", R.drawable.widget_timetable_today_header_bg)
                        views.setTextColor(viewId, chipTextColor)
                    } else {
                        views.setInt(viewId, "setBackgroundColor", Color.TRANSPARENT)
                        views.setTextColor(viewId, normalHeaderColor)
                    }
                }
            } else {
                views.setInt(R.id.widget_tt_grid_container, "setBackgroundResource", 0)
                views.setViewVisibility(R.id.widget_tt_week_header, View.GONE)
                views.setViewVisibility(R.id.widget_tt_header_divider, View.GONE)
                views.setViewVisibility(R.id.widget_tt_day_nav_bar, View.VISIBLE)
                views.setTextViewText(R.id.widget_tt_day_label, resolved.dayHeaderText)

                views.setOnClickPendingIntent(
                    R.id.widget_tt_day_prev,
                    buildBroadcastPendingIntent(context, appWidgetId, ACTION_PREV_DAY, 2)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_tt_day_next,
                    buildBroadcastPendingIntent(context, appWidgetId, ACTION_NEXT_DAY, 3)
                )
                views.setOnClickPendingIntent(R.id.widget_tt_day_label, openTimetablePendingIntent)
            }

            // Android 12+（minSdk = 31）使用 RemoteCollectionItems 直接建構捲動清單
            val collectionBuilder = RemoteViews.RemoteCollectionItems.Builder()
            if (resolved.mode == TimetableWidgetMode.WEEK) {
                val primaryTextColor = ContextCompat.getColor(context, R.color.widget_text_primary)
                val secondaryTextColor = ContextCompat.getColor(context, R.color.widget_text_secondary)
                resolved.weekRows.forEach { row ->
                    val rowViews = RemoteViews(context.packageName, R.layout.widget_timetable_week_row)
                    rowViews.setTextViewText(R.id.widget_tt_row_period, row.periodLabel)
                    rowViews.setViewVisibility(
                        R.id.widget_tt_row_time,
                        if (isTimeColumnCollapsed) View.GONE else View.VISIBLE
                    )
                    rowViews.setTextViewText(R.id.widget_tt_row_time, row.timeDisplay)

                    WEEK_ROW_BOX_IDS.forEachIndexed { dayIdx, boxViewId ->
                        val dayOfWeek = dayIdx + 1
                        if (dayOfWeek > resolved.dayCount) {
                            rowViews.setViewVisibility(boxViewId, View.GONE)
                            return@forEachIndexed
                        }
                        rowViews.setViewVisibility(boxViewId, View.VISIBLE)
                        val isTodayCol = resolved.todayWeekday == dayOfWeek
                        rowViews.setInt(
                            boxViewId,
                            "setBackgroundResource",
                            if (isTodayCol) R.drawable.widget_timetable_today_empty_bg else 0
                        )

                        val cellViewId = WEEK_ROW_CELL_IDS[dayIdx]
                        val borderViewId = WEEK_ROW_BORDER_IDS[dayIdx]
                        val cell = row.cells.getOrNull(dayIdx)
                        if (cell != null) {
                            rowViews.setViewVisibility(cellViewId, View.VISIBLE)
                            rowViews.setViewVisibility(borderViewId, View.VISIBLE)
                            rowViews.setTextViewText(
                                cellViewId,
                                formatCourseCellText(
                                    cell = cell,
                                    primaryColor = primaryTextColor,
                                    secondaryColor = secondaryTextColor
                                )
                            )
                            WidgetAppearanceHelper.applyCardBackgroundOpacity(
                                context = context,
                                views = rowViews,
                                viewId = cellViewId,
                                opacityPercent = opacityPercent
                            )
                            rowViews.setColorStateList(
                                borderViewId,
                                "setBackgroundTintList",
                                ColorStateList.valueOf(cell.borderColorInt)
                            )
                        } else {
                            rowViews.setViewVisibility(cellViewId, View.GONE)
                            rowViews.setViewVisibility(borderViewId, View.GONE)
                        }
                    }

                    rowViews.setOnClickPendingIntent(
                        R.id.widget_tt_week_row_root,
                        buildOpenTimetablePendingIntent(context, appWidgetId, 100 + row.periodIndex)
                    )
                    collectionBuilder.addItem(1_000L + row.periodIndex, rowViews)
                }
                collectionBuilder.setHasStableIds(true).setViewTypeCount(1)
            } else {
                if (resolved.dayItems.isEmpty()) {
                    val emptyViews = RemoteViews(context.packageName, R.layout.widget_timetable_empty_row).apply {
                        setTextViewText(R.id.widget_tt_empty_text, resolved.dayEmptyMessage)
                        setOnClickPendingIntent(
                            R.id.widget_tt_empty_root,
                            buildOpenTimetablePendingIntent(context, appWidgetId, 200)
                        )
                    }
                    collectionBuilder.addItem(2_000L, emptyViews)
                    collectionBuilder.setHasStableIds(true).setViewTypeCount(1)
                } else {
                    resolved.dayItems.forEach { item ->
                        val itemViews = RemoteViews(context.packageName, R.layout.widget_timetable_day_item).apply {
                            WidgetAppearanceHelper.applyCardBackgroundOpacity(
                                context = context,
                                views = this,
                                viewId = R.id.widget_tt_day_card,
                                opacityPercent = opacityPercent
                            )
                            setInt(R.id.widget_tt_day_color_bar, "setBackgroundColor", item.accentColorInt)
                            setTextViewText(R.id.widget_tt_day_period_chip, item.periodLabel)
                            setTextViewText(R.id.widget_tt_day_time, item.timeLabel)
                            setTextViewText(R.id.widget_tt_day_course_name, item.courseName)
                            if (item.detailLine.isNotEmpty()) {
                                setViewVisibility(R.id.widget_tt_day_detail, View.VISIBLE)
                                setTextViewText(R.id.widget_tt_day_detail, item.detailLine)
                            } else {
                                setViewVisibility(R.id.widget_tt_day_detail, View.GONE)
                            }
                            setOnClickPendingIntent(
                                R.id.widget_tt_day_item_root,
                                buildOpenTimetablePendingIntent(context, appWidgetId, 300 + item.periodIndex)
                            )
                        }
                        collectionBuilder.addItem(3_000L + item.periodIndex, itemViews)
                    }
                    collectionBuilder.setHasStableIds(true).setViewTypeCount(1)
                }
            }

            views.setRemoteAdapter(R.id.widget_tt_list, collectionBuilder.build())
            return views
        }

        /**
         * 格式化單格課程文字（對齊 App 內 TimetableCourseCell：粗體主色課名＋較小次要色教室／備註副標）
         */
        private fun formatCourseCellText(
            cell: TimetableWidgetGridCell,
            primaryColor: Int,
            secondaryColor: Int
        ): CharSequence {
            val builder = SpannableStringBuilder(cell.courseName)
            builder.setSpan(StyleSpan(Typeface.BOLD), 0, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            builder.setSpan(ForegroundColorSpan(primaryColor), 0, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (cell.subtitle.isNotBlank()) {
                val subStart = builder.length
                builder.append('\n').append(cell.subtitle)
                builder.setSpan(StyleSpan(Typeface.NORMAL), subStart, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                builder.setSpan(RelativeSizeSpan(0.84f), subStart, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                builder.setSpan(ForegroundColorSpan(secondaryColor), subStart, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            return builder
        }

        private fun buildOpenTimetablePendingIntent(
            context: Context,
            appWidgetId: Int,
            slot: Int
        ): PendingIntent {
            val intent = QuickNoteWidgetContract.buildOpenTimetableTabIntent(context).apply {
                data = "notepad://widget/timetable/open/$appWidgetId/$slot".toUri()
            }
            return PendingIntent.getActivity(
                context,
                500_000 + appWidgetId * 1000 + slot,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildBroadcastPendingIntent(
            context: Context,
            appWidgetId: Int,
            action: String,
            slot: Int
        ): PendingIntent {
            val intent = Intent(context, TimetableWidgetProvider::class.java).apply {
                this.action = action
                data = "notepad://widget/timetable/action/$appWidgetId/$action".toUri()
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            return PendingIntent.getBroadcast(
                context,
                550_000 + appWidgetId * 10 + slot,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}

/**
 * 課表桌面小工具即時重新整理協調器（課表異動、雲端同步或開機復原後呼叫）
 */
object TimetableWidgetUpdater {

    fun notifyDataChanged(context: Context) {
        val appContext = context.applicationContext
        val appWidgetManager = AppWidgetManager.getInstance(appContext)
        val component = ComponentName(appContext, TimetableWidgetProvider::class.java)
        val widgetIds = appWidgetManager.getAppWidgetIds(component)
        if (widgetIds.isEmpty()) return

        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                TimetableWidgetProvider.updateWidgetsInternal(
                    context = appContext,
                    appWidgetManager = appWidgetManager,
                    appWidgetIds = widgetIds
                )
            }
        }
    }
}
