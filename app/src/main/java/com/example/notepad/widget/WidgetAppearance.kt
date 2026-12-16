package com.example.notepad.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.annotation.IdRes
import androidx.core.content.ContextCompat
import com.example.notepad.R
import kotlin.math.roundToInt

/**
 * 桌面小工具背景不透明度純邏輯（無 Android 依賴，便於單元測試）
 *
 * - 以「不透明度百分比 (`0`..`100`)」表示：`100%` 為完全不透明、`0%` 為完全透明
 * - 外層底板與內層卡片分開換算 Alpha，確保半透明時保有柔和層次且 `0%` 完全通透
 */
object WidgetOpacityLogic {

    const val MIN_OPACITY_PERCENT: Int = 0
    const val MAX_OPACITY_PERCENT: Int = 100
    const val DEFAULT_OPACITY_PERCENT: Int = 100
    const val STEP_PERCENT: Int = 5

    /** 快捷一鍵不透明度百分比選項 */
    val PRESET_PERCENTS: List<Int> = listOf(0, 25, 50, 75, 100)

    /** 內層卡片相對於外層底板的透明度倍率，避免多層疊加後顯得過厚 */
    private const val INNER_CARD_ALPHA_RATIO: Double = 0.85

    /**
     * 將輸入百分比限制於 `0..100` 合法區間
     */
    fun normalizePercent(rawPercent: Int): Int {
        return rawPercent.coerceIn(MIN_OPACITY_PERCENT, MAX_OPACITY_PERCENT)
    }

    /**
     * 將滑桿浮點值對齊至最接近的 5% 刻度並限制於 `0..100`
     */
    fun snapToStep(rawValue: Float): Int {
        val snapped = (rawValue / STEP_PERCENT).roundToInt() * STEP_PERCENT
        return normalizePercent(snapped)
    }

    /**
     * 計算外層小工具背景圖層之 `ImageView.setImageAlpha` 數值（`0..255`）
     */
    fun toSurfaceAlphaInt(opacityPercent: Int): Int {
        val normalized = normalizePercent(opacityPercent)
        return (normalized * 255.0 / 100.0).roundToInt().coerceIn(0, 255)
    }

    /**
     * 計算內層卡片（`widget_card_bg`）著色用 Alpha 數值（`0..255`）
     *
     * `100%` 維持完全不透明（`255`），`0%` 完全透明（`0`），其餘區間柔和縮放。
     */
    fun toCardAlphaInt(opacityPercent: Int): Int {
        val normalized = normalizePercent(opacityPercent)
        return when {
            normalized <= MIN_OPACITY_PERCENT -> 0
            normalized >= MAX_OPACITY_PERCENT -> 255
            else -> (normalized * INNER_CARD_ALPHA_RATIO * 255.0 / 100.0).roundToInt().coerceIn(0, 255)
        }
    }

    /**
     * 將指定 `0..255` Alpha 套用至 ARGB／RGB 色彩整數
     */
    fun withAlpha(colorInt: Int, alpha: Int): Int {
        return (alpha.coerceIn(0, 255) shl 24) or (colorInt and 0x00FFFFFF)
    }

    /**
     * 產生淺顯易懂的繁體中文透明度等級說明（避免「透明度 vs 不透明度」語意混淆）
     */
    fun describeOpacity(opacityPercent: Int): String {
        return when (val normalized = normalizePercent(opacityPercent)) {
            0 -> "完全透明"
            in 1..35 -> "高透明"
            in 36..65 -> "半透明"
            in 66..99 -> "微透明"
            else -> if (normalized >= 100) "完全不透明" else "微透明"
        }
    }

    /**
     * 產生摘要文字（例如 `100%（完全不透明）`、`50%（半透明）`）
     */
    fun formatSummary(opacityPercent: Int): String {
        val normalized = normalizePercent(opacityPercent)
        return "$normalized%（${describeOpacity(normalized)}）"
    }
}

/**
 * 五大桌面小工具共用的外觀透明度偏好儲存（SharedPreferences）
 *
 * 支援全域預設值（供設定中心一次調整全部小工具）與單一 `appWidgetId` 個別覆寫值。
 */
class WidgetAppearancePreferences(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * 讀取全域預設背景不透明度（預設 `100%`）
     */
    fun getGlobalOpacityPercent(): Int {
        val raw = prefs.getInt(KEY_GLOBAL_OPACITY_PERCENT, WidgetOpacityLogic.DEFAULT_OPACITY_PERCENT)
        return WidgetOpacityLogic.normalizePercent(raw)
    }

    /**
     * 讀取指定小工具實例的背景不透明度（若無個別覆寫則回退全域預設值）
     */
    fun getOpacityPercent(appWidgetId: Int): Int {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            return getGlobalOpacityPercent()
        }
        val key = instanceKey(appWidgetId)
        return if (prefs.contains(key)) {
            WidgetOpacityLogic.normalizePercent(prefs.getInt(key, WidgetOpacityLogic.DEFAULT_OPACITY_PERCENT))
        } else {
            getGlobalOpacityPercent()
        }
    }

    /**
     * 儲存單一小工具實例的背景不透明度（不影響其他已放置於桌面的小工具）
     */
    fun setInstanceOpacityPercent(appWidgetId: Int, opacityPercent: Int) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        prefs.edit()
            .putInt(instanceKey(appWidgetId), WidgetOpacityLogic.normalizePercent(opacityPercent))
            .apply()
    }

    /**
     * 更新全域背景不透明度並清除既有個別覆寫，讓所有小工具同步一致套用
     */
    fun setGlobalOpacityPercent(opacityPercent: Int) {
        val normalized = WidgetOpacityLogic.normalizePercent(opacityPercent)
        val editor = prefs.edit()
        prefs.all.keys
            .filter { it.startsWith(KEY_INSTANCE_PREFIX) }
            .forEach { editor.remove(it) }
        editor.putInt(KEY_GLOBAL_OPACITY_PERCENT, normalized)
        editor.apply()
    }

    /**
     * 移除已從桌面刪除之小工具實例透明度設定，避免殘留孤兒鍵值
     */
    fun removeWidget(appWidgetId: Int) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        prefs.edit()
            .remove(instanceKey(appWidgetId))
            .apply()
    }

    private fun instanceKey(appWidgetId: Int): String = "$KEY_INSTANCE_PREFIX$appWidgetId"

    companion object {
        private const val PREFS_NAME = "dayflow_widget_appearance_prefs"
        private const val KEY_GLOBAL_OPACITY_PERCENT = "global_opacity_percent"
        private const val KEY_INSTANCE_PREFIX = "instance_opacity_"
    }
}

/**
 * Android 12+（`minSdk = 31`）桌面小工具 `RemoteViews` 背景透明度套用與統一刷新工具（DRY）
 */
object WidgetAppearanceHelper {

    /**
     * 套用外層底板背景不透明度（透過獨立 `widget_bg_image` 調整 `setImageAlpha`，
     * 確保文字與圖示維持 100% 不透明且完整保留圓角邊框與系統淺／深色即時切換）
     */
    fun applySurfaceOpacity(views: RemoteViews, opacityPercent: Int) {
        views.setInt(
            R.id.widget_bg_image,
            "setImageAlpha",
            WidgetOpacityLogic.toSurfaceAlphaInt(opacityPercent)
        )
    }

    /**
     * 套用內層卡片（`widget_card_bg`）之淺／深色自適應半透明背景著色
     *
     * 當不透明度為 `100%` 時清除 `backgroundTintList`，保留原始細緻邊框；
     * 其餘數值透過 API 31 `setColorStateList(notNight, night)` 同步相容淺／深色模式切換。
     */
    fun applyCardBackgroundOpacity(
        context: Context,
        views: RemoteViews,
        @IdRes viewId: Int,
        opacityPercent: Int
    ) {
        val normalized = WidgetOpacityLogic.normalizePercent(opacityPercent)
        if (normalized >= WidgetOpacityLogic.MAX_OPACITY_PERCENT) {
            views.setColorStateList(viewId, "setBackgroundTintList", null as ColorStateList?)
            return
        }
        val cardAlpha = WidgetOpacityLogic.toCardAlphaInt(normalized)
        val lightColor = resolveModeColor(context, R.color.widget_card_bg, isNight = false)
        val darkColor = resolveModeColor(context, R.color.widget_card_bg, isNight = true)
        views.setColorStateList(
            viewId,
            "setBackgroundTintList",
            ColorStateList.valueOf(WidgetOpacityLogic.withAlpha(lightColor, cardAlpha)),
            ColorStateList.valueOf(WidgetOpacityLogic.withAlpha(darkColor, cardAlpha))
        )
    }

    /**
     * 更新全域背景不透明度並立即觸發全部五大桌面小工具重新繪製
     */
    fun updateAllWidgetsOpacity(context: Context, opacityPercent: Int) {
        val appContext = context.applicationContext
        WidgetAppearancePreferences(appContext).setGlobalOpacityPercent(opacityPercent)
        refreshAllWidgets(appContext)
    }

    /**
     * 觸發桌面上所有五款小工具即時重繪
     */
    fun refreshAllWidgets(context: Context) {
        val appContext = context.applicationContext
        QuickNoteWidgetUpdater.notifyDataChanged(appContext)
        ToDoWidgetUpdater.notifyDataChanged(appContext)
        TodayScheduleWidgetUpdater.notifyDataChanged(appContext)
        CalendarWidgetUpdater.notifyDataChanged(appContext)
        TimetableWidgetUpdater.notifyDataChanged(appContext)
    }

    private fun resolveModeColor(context: Context, @ColorRes colorRes: Int, isNight: Boolean): Int {
        val config = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (isNight) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
        return ContextCompat.getColor(context.createConfigurationContext(config), colorRes)
    }
}
