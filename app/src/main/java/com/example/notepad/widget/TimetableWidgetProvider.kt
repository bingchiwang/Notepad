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
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.example.notepad.R
import com.example.notepad.data.local.entity.TimetableLogic
import com.example.notepad.data.preferences.TimetablePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 每週課表桌面小工具提供者（AppWidgetProvider）
 *
 * 重新設計架構：
 * - **整週模式（預設）**：採仿月曆小工具之無外框靜態完整格網（15 組動態列槽均分高度、不依賴 ListView 捲動），
 *   僅以清晰 `1dp` 縱橫線條分隔欄與列，一屏完整顯示全部節次並隨小工具尺寸自動縮放與自適應字級；
 *   課程格以內嵌 `1.5dp` 課程主題色細圓角框線搭配粗體主色課名與較小次要色教室／備註副標呈現。
 * - **今日模式**：點擊頂部「今日／整週」按鈕切換至單日課程卡片清單（支援左右切換星期與週末預覽）。
 * - 完整支援時間欄折疊同步、週六／週日欄位切換、多學期名稱顯示與霧面背景透明度調節。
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

        private val WEEK_ROW_SLOT_IDS = intArrayOf(
            R.id.widget_tt_row_0,
            R.id.widget_tt_row_1,
            R.id.widget_tt_row_2,
            R.id.widget_tt_row_3,
            R.id.widget_tt_row_4,
            R.id.widget_tt_row_5,
            R.id.widget_tt_row_6,
            R.id.widget_tt_row_7,
            R.id.widget_tt_row_8,
            R.id.widget_tt_row_9,
            R.id.widget_tt_row_10,
            R.id.widget_tt_row_11,
            R.id.widget_tt_row_12,
            R.id.widget_tt_row_13,
            R.id.widget_tt_row_14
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

            views.setTextViewText(R.id.widget_tt_title, resolved.headerTitle)
            views.setTextViewText(R.id.widget_tt_badge, resolved.headerBadgeText)
            views.setTextViewText(R.id.widget_tt_mode_toggle, resolved.toggleButtonText)

            val openTimetablePendingIntent = buildOpenTimetablePendingIntent(context, appWidgetId, 0)
            views.setOnClickPendingIntent(R.id.widget_tt_title_area, openTimetablePendingIntent)
            views.setOnClickPendingIntent(R.id.widget_tt_badge, openTimetablePendingIntent)
            views.setOnClickPendingIntent(
                R.id.widget_tt_mode_toggle,
                buildBroadcastPendingIntent(context, appWidgetId, ACTION_TOGGLE_MODE, 1)
            )

            if (resolved.mode == TimetableWidgetMode.WEEK) {
                bindStaticWeekGrid(
                    context = context,
                    views = views,
                    appWidgetId = appWidgetId,
                    resolved = resolved,
                    isTimeColumnCollapsed = isTimeColumnCollapsed,
                    openTimetablePendingIntent = openTimetablePendingIntent
                )
            } else {
                bindTodayList(
                    context = context,
                    views = views,
                    appWidgetId = appWidgetId,
                    resolved = resolved,
                    opacityPercent = opacityPercent,
                    openTimetablePendingIntent = openTimetablePendingIntent
                )
            }

            return views
        }

        /**
         * 繪製無外框靜態完整課表格網（直接透過 15 個均分高度列槽呈現，不依賴 ListView）
         */
        private fun bindStaticWeekGrid(
            context: Context,
            views: RemoteViews,
            appWidgetId: Int,
            resolved: ResolvedTimetableWidgetState,
            isTimeColumnCollapsed: Boolean,
            openTimetablePendingIntent: PendingIntent
        ) {
            views.setViewVisibility(R.id.widget_tt_week_grid, View.VISIBLE)
            views.setViewVisibility(R.id.widget_tt_day_nav_bar, View.GONE)
            views.setViewVisibility(R.id.widget_tt_day_list, View.GONE)

            views.setViewVisibility(
                R.id.widget_tt_header_time,
                if (isTimeColumnCollapsed) View.GONE else View.VISIBLE
            )
            views.setOnClickPendingIntent(R.id.widget_tt_week_header, openTimetablePendingIntent)

            val chipTextColor = ContextCompat.getColor(context, R.color.widget_chip_text)
            val secondaryTextColor = ContextCompat.getColor(context, R.color.widget_text_secondary)
            val primaryTextColor = ContextCompat.getColor(context, R.color.widget_text_primary)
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
                    views.setTextColor(viewId, secondaryTextColor)
                }
            }

            val density = TimetableWidgetLogic.resolveGridDensity(
                periodCount = resolved.periodCount,
                dayCount = resolved.dayCount
            )

            WEEK_ROW_SLOT_IDS.forEachIndexed { rowIdx, slotId ->
                views.removeAllViews(slotId)
                val row = resolved.weekRows.getOrNull(rowIdx)
                if (row == null) {
                    views.setViewVisibility(slotId, View.GONE)
                    return@forEachIndexed
                }

                views.setViewVisibility(slotId, View.VISIBLE)
                val rowViews = RemoteViews(context.packageName, R.layout.widget_timetable_week_row)

                rowViews.setTextViewText(R.id.widget_tt_row_period, row.periodLabel)
                rowViews.setTextViewTextSize(
                    R.id.widget_tt_row_period,
                    TypedValue.COMPLEX_UNIT_SP,
                    density.periodTextSp
                )

                if (isTimeColumnCollapsed) {
                    rowViews.setViewVisibility(R.id.widget_tt_row_time, View.GONE)
                } else {
                    rowViews.setViewVisibility(R.id.widget_tt_row_time, View.VISIBLE)
                    rowViews.setTextViewText(
                        R.id.widget_tt_row_time,
                        if (density.showTwoLineTime) row.timeDisplay else row.startTimeLine
                    )
                    rowViews.setTextViewTextSize(
                        R.id.widget_tt_row_time,
                        TypedValue.COMPLEX_UNIT_SP,
                        density.timeTextSp
                    )
                }

                WEEK_ROW_CELL_IDS.forEachIndexed { dayIdx, cellViewId ->
                    val dayOfWeek = dayIdx + 1
                    if (dayOfWeek > resolved.dayCount) {
                        rowViews.setViewVisibility(cellViewId, View.GONE)
                        return@forEachIndexed
                    }
                    rowViews.setViewVisibility(cellViewId, View.VISIBLE)
                    rowViews.setTextViewTextSize(
                        cellViewId,
                        TypedValue.COMPLEX_UNIT_SP,
                        density.courseTextSp
                    )

                    val cell = row.cells.getOrNull(dayIdx)
                    if (cell != null) {
                        rowViews.setTextViewText(
                            cellViewId,
                            formatCourseCellText(
                                cell = cell,
                                primaryColor = primaryTextColor,
                                secondaryColor = secondaryTextColor,
                                includeSubtitle = density.showSubtitle
                            )
                        )
                        rowViews.setInt(
                            cellViewId,
                            "setBackgroundResource",
                            R.drawable.widget_timetable_cell_bg
                        )
                        rowViews.setColorStateList(
                            cellViewId,
                            "setBackgroundTintList",
                            ColorStateList.valueOf(cell.borderColorInt)
                        )
                    } else {
                        val isTodayCol = resolved.todayWeekday == dayOfWeek
                        rowViews.setTextViewText(cellViewId, "")
                        rowViews.setInt(
                            cellViewId,
                            "setBackgroundResource",
                            if (isTodayCol) R.drawable.widget_timetable_today_empty_bg else 0
                        )
                        rowViews.setColorStateList(cellViewId, "setBackgroundTintList", null)
                    }
                }

                rowViews.setOnClickPendingIntent(
                    R.id.widget_tt_week_row_root,
                    buildOpenTimetablePendingIntent(context, appWidgetId, 100 + row.periodIndex)
                )
                views.addView(slotId, rowViews)
            }
        }

        /**
         * 繪製今日模式單日課程清單（保留左右切換星期與卡片霧面透明度）
         */
        private fun bindTodayList(
            context: Context,
            views: RemoteViews,
            appWidgetId: Int,
            resolved: ResolvedTimetableWidgetState,
            opacityPercent: Int,
            openTimetablePendingIntent: PendingIntent
        ) {
            views.setViewVisibility(R.id.widget_tt_week_grid, View.GONE)
            views.setViewVisibility(R.id.widget_tt_day_nav_bar, View.VISIBLE)
            views.setViewVisibility(R.id.widget_tt_day_list, View.VISIBLE)

            WidgetAppearanceHelper.applyCardBackgroundOpacity(
                context = context,
                views = views,
                viewId = R.id.widget_tt_day_nav_bar,
                opacityPercent = opacityPercent
            )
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

            val collectionBuilder = RemoteViews.RemoteCollectionItems.Builder()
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
            views.setRemoteAdapter(R.id.widget_tt_day_list, collectionBuilder.build())
        }

        /**
         * 格式化單格課程文字：粗體主色課名，空間充裕時附帶較小次要色教室／備註副標
         */
        private fun formatCourseCellText(
            cell: TimetableWidgetGridCell,
            primaryColor: Int,
            secondaryColor: Int,
            includeSubtitle: Boolean
        ): CharSequence {
            val builder = SpannableStringBuilder(cell.courseName)
            builder.setSpan(StyleSpan(Typeface.BOLD), 0, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            builder.setSpan(ForegroundColorSpan(primaryColor), 0, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (includeSubtitle && cell.subtitle.isNotBlank()) {
                val subStart = builder.length
                builder.append('\n').append(cell.subtitle)
                builder.setSpan(StyleSpan(Typeface.NORMAL), subStart, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                builder.setSpan(RelativeSizeSpan(0.82f), subStart, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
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
