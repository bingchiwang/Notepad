package com.example.notepad.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.net.toUri
import com.example.notepad.R
import com.example.notepad.data.local.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 快速記事桌面小工具提供者（AppWidgetProvider）
 *
 * 支援功能：
 * - 顯示指定分類下（或全部／未分類）的最近記事清單
 * - 點擊頂部「新增」按鈕或空狀態區塊即可直接進入新增記事編輯頁面
 * - 點擊任一記事卡片即可進入該篇記事的編輯頁面
 * - 點擊頂部分類標籤即可開啟設定頁面隨時切換顯示分類
 */
class QuickNoteWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgetsInternal(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val prefs = QuickNoteWidgetPreferences(context)
        val appearancePrefs = WidgetAppearancePreferences(context)
        appWidgetIds.forEach { appWidgetId ->
            prefs.removeWidget(appWidgetId)
            appearancePrefs.removeWidget(appWidgetId)
        }
    }

    companion object {
        /**
         * 同步／非同步從本機資料庫讀取最新分類狀態，並更新所有指定的桌面小工具視圖
         */
        suspend fun updateWidgetsInternal(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            if (appWidgetIds.isEmpty()) return

            val database = AppDatabase.getDatabase(context)
            val notes = database.noteDao().getAllNotesOnce()
            val categories = database.categoryDao().getAllCategoriesOnce()
            val prefs = QuickNoteWidgetPreferences(context)

            appWidgetIds.forEach { appWidgetId ->
                val requestedFilter = prefs.getFilter(appWidgetId)
                val resolved = QuickNoteWidgetLogic.resolveWidgetState(
                    notes = notes,
                    categories = categories,
                    requestedFilter = requestedFilter
                )
                if (resolved.isCategoryMissingFallback) {
                    prefs.setFilter(appWidgetId, resolved.effectiveFilter)
                }

                val views = buildWidgetRemoteViews(
                    context = context,
                    appWidgetId = appWidgetId,
                    filterLabel = resolved.filterLabel,
                    prefillCategoryId = resolved.prefillCategoryId,
                    notes = resolved.notes
                )
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private fun buildWidgetRemoteViews(
            context: Context,
            appWidgetId: Int,
            filterLabel: String,
            prefillCategoryId: Int?,
            notes: List<WidgetNoteItem>
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_note)
            val opacityPercent = WidgetAppearancePreferences(context).getOpacityPercent(appWidgetId)
            WidgetAppearanceHelper.applySurfaceOpacity(views, opacityPercent)
            WidgetAppearanceHelper.applyCardBackgroundOpacity(
                context = context,
                views = views,
                viewId = R.id.widget_empty_view,
                opacityPercent = opacityPercent
            )

            views.setTextViewText(R.id.widget_category_chip, "$filterLabel ▾")
            views.setTextViewText(
                R.id.widget_empty_title,
                "「$filterLabel」尚無記事"
            )

            // Android 12+（minSdk = 31）改用 RemoteCollectionItems 直接填入列表並消除 RemoteViewsService／runBlocking
            if (notes.isEmpty()) {
                views.setViewVisibility(R.id.widget_notes_list, View.GONE)
                views.setViewVisibility(R.id.widget_empty_view, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_notes_list, View.VISIBLE)
                views.setViewVisibility(R.id.widget_empty_view, View.GONE)

                val collectionBuilder = RemoteViews.RemoteCollectionItems.Builder()
                notes.forEach { item ->
                    collectionBuilder.addItem(
                        item.id.toLong(),
                        bindNoteRow(context, item, opacityPercent)
                    )
                }
                collectionBuilder.setHasStableIds(true)
                collectionBuilder.setViewTypeCount(1)
                views.setRemoteAdapter(R.id.widget_notes_list, collectionBuilder.build())
            }

            // 點擊「新增」按鈕或空狀態視圖 -> 進入新增記事畫面（若顯示指定分類則預選該分類）
            val createIntent = QuickNoteWidgetContract.buildCreateNoteIntent(context, prefillCategoryId).apply {
                data = "notepad://widget/create/$appWidgetId".toUri()
            }
            val createPendingIntent = PendingIntent.getActivity(
                context,
                10_000 + appWidgetId,
                createIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_add_button, createPendingIntent)
            views.setOnClickPendingIntent(R.id.widget_empty_view, createPendingIntent)

            // 點擊分類標籤 -> 開啟桌面小工具分類切換設定頁
            val configIntent = Intent(context, QuickNoteWidgetConfigureActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = "notepad://widget/configure/$appWidgetId".toUri()
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val configPendingIntent = PendingIntent.getActivity(
                context,
                20_000 + appWidgetId,
                configIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_category_chip, configPendingIntent)

            return views
        }

        private fun bindNoteRow(
            context: Context,
            item: WidgetNoteItem,
            opacityPercent: Int
        ): RemoteViews {
            return RemoteViews(context.packageName, R.layout.widget_quick_note_item).apply {
                WidgetAppearanceHelper.applyCardBackgroundOpacity(
                    context = context,
                    views = this,
                    viewId = R.id.widget_item_root,
                    opacityPercent = opacityPercent
                )
                setInt(R.id.widget_item_color_bar, "setBackgroundColor", item.accentColor.toInt())
                setViewVisibility(R.id.widget_item_pin, if (item.isPinned) View.VISIBLE else View.GONE)
                setTextViewText(R.id.widget_item_title, item.title)

                if (!item.categoryName.isNullOrBlank()) {
                    setViewVisibility(R.id.widget_item_category, View.VISIBLE)
                    setTextViewText(R.id.widget_item_category, item.categoryName)
                } else {
                    setViewVisibility(R.id.widget_item_category, View.GONE)
                }

                setTextViewText(R.id.widget_item_time, item.formattedTime)
                setTextViewText(R.id.widget_item_content, item.contentPreview)

                val editIntent = QuickNoteWidgetContract.buildEditNoteIntent(context, item.id).apply {
                    data = "notepad://widget/edit/${item.id}".toUri()
                }
                val editPendingIntent = PendingIntent.getActivity(
                    context,
                    30_000 + item.id,
                    editIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.widget_item_root, editPendingIntent)
            }
        }
    }
}

/**
 * 桌面小工具資料即時重新整理協調器
 * 當本機新增、修改、刪除記事／分類，或從雲端同步取得異動後呼叫，確保桌面小工具保持最新內容。
 */
object QuickNoteWidgetUpdater {
    private val updateScope = CoroutineScope(Dispatchers.IO)

    fun notifyDataChanged(context: Context) {
        val appContext = context.applicationContext
        val appWidgetManager = AppWidgetManager.getInstance(appContext) ?: return
        val componentName = ComponentName(appContext, QuickNoteWidgetProvider::class.java)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
        if (appWidgetIds.isEmpty()) return

        updateScope.launch {
            QuickNoteWidgetProvider.updateWidgetsInternal(
                context = appContext,
                appWidgetManager = appWidgetManager,
                appWidgetIds = appWidgetIds
            )
        }
    }
}
