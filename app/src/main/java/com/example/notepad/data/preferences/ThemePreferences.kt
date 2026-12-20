package com.example.notepad.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 應用程式主題模式列舉（規範 4.5：支援淺色模式、深色模式、跟隨系統模式）
 */
enum class ThemeMode(val label: String) {
    SYSTEM("跟隨系統"),
    LIGHT("淺色模式"),
    DARK("深色模式");

    /**
     * 判斷當前主題設定是否應顯示深色介面
     */
    fun shouldUseDarkTheme(isSystemInDarkTheme: Boolean): Boolean {
        return when (this) {
            LIGHT -> false
            DARK -> true
            SYSTEM -> isSystemInDarkTheme
        }
    }

    companion object {
        /**
         * 依據儲存字串還原主題模式，若格式無效則預設跟隨系統
         */
        fun fromString(value: String?): ThemeMode {
            if (value.isNullOrBlank()) return SYSTEM
            return entries.find { it.name.equals(value.trim(), ignoreCase = true) } ?: SYSTEM
        }
    }
}

/**
 * 全應用整套主題配色列舉（皆具備完整 M3 多層表面色與深／淺色 WCAG AA 對比保護）
 */
enum class AppColorPalette(
    val label: String,
    val description: String,
    val previewCanvasLong: Long,
    val previewSurfaceLong: Long,
    val previewPrimaryLong: Long,
    val previewAccentLong: Long
) {
    DAYFLOW_PAPER(
        label = "DayFlow 暖紙",
        description = "米白柔紙底搭配深靛墨與暖金點綴",
        previewCanvasLong = 0xFFF8F5EFL,
        previewSurfaceLong = 0xFFFFFFFFL,
        previewPrimaryLong = 0xFF1F4AB8L,
        previewAccentLong = 0xFFFBBF24L
    ),
    MORNING_INDIGO(
        label = "晨曦靛藍",
        description = "清爽冷灰畫布與經典靛藍主色",
        previewCanvasLong = 0xFFF6F8FCL,
        previewSurfaceLong = 0xFFFFFFFFL,
        previewPrimaryLong = 0xFF2563EBL,
        previewAccentLong = 0xFFF59E0BL
    ),
    MATCHA_FOREST(
        label = "森境抹茶",
        description = "護眼微綠紙底與溫潤深松綠主色",
        previewCanvasLong = 0xFFF4F7F3L,
        previewSurfaceLong = 0xFFFFFFFFL,
        previewPrimaryLong = 0xFF2B6A4BL,
        previewAccentLong = 0xFFEAB308L
    ),
    AMBER_DUSK(
        label = "暮色琥珀",
        description = "暖杏暮光紙底與赤陶琥珀主色",
        previewCanvasLong = 0xFFFAF5F0L,
        previewSurfaceLong = 0xFFFFFFFFL,
        previewPrimaryLong = 0xFFB45309L,
        previewAccentLong = 0xFF2563EBL
    ),
    MINIMAL_GRAPHITE(
        label = "極簡石墨",
        description = "靜謐中性灰底與俐落石墨高對比",
        previewCanvasLong = 0xFFF7F7F8L,
        previewSurfaceLong = 0xFFFFFFFFL,
        previewPrimaryLong = 0xFF27272AL,
        previewAccentLong = 0xFFF59E0BL
    );

    companion object {
        fun fromString(value: String?): AppColorPalette {
            if (value.isNullOrBlank()) return DAYFLOW_PAPER
            return entries.find { it.name.equals(value.trim(), ignoreCase = true) } ?: DAYFLOW_PAPER
        }
    }
}

/**
 * 個人化月曆外觀樣式
 */
enum class CalendarStyle(val label: String, val description: String) {
    CLASSIC("經典簡約", "標準圓角卡片與主題清爽配色"),
    INK_WASH("水墨東方", "宣紙暖底搭配硃砂選日圓章，典雅柔和"),
    FOREST_ZEN("青翠森境", "森綠襯底與膠囊日格，自然護眼"),
    OCEAN_NIGHT("湛藍晴空", "海洋晴藍標題搭配正圓選框，明確醒目"),
    SUNSET_WARM("暖陽暮靄", "暖杏暮光卡片與格線框邊，溫暖突出"),
    HIGH_CONTRAST("極簡高對比", "高反差黑白墨線設計，極致清晰可辨");

    companion object {
        fun fromString(value: String?): CalendarStyle {
            if (value.isNullOrBlank()) return CLASSIC
            return entries.find { it.name.equals(value.trim(), ignoreCase = true) } ?: CLASSIC
        }
    }
}

/**
 * 全局字體大小倍率設定
 */
enum class AppFontScale(val label: String, val scaleFactor: Float) {
    SMALL("精巧小 (85%)", 0.85f),
    MEDIUM("標準中 (100%)", 1.0f),
    LARGE("舒適大 (115%)", 1.15f),
    EXTRA_LARGE("特大清晰 (130%)", 1.30f);

    companion object {
        fun fromString(value: String?): AppFontScale {
            if (value.isNullOrBlank()) return MEDIUM
            return entries.find { it.name.equals(value.trim(), ignoreCase = true) } ?: MEDIUM
        }
    }
}

/**
 * 個人化色彩預設選項（涵蓋高亮、高對比與深色色系，測試並展現文字自動反色防護）
 */
data class PersonalizationColorPreset(val name: String, val colorLong: Long)

val PERSONALIZATION_COLOR_PRESETS = listOf(
    PersonalizationColorPreset("經典藍", 0xFF2196F3L),
    PersonalizationColorPreset("深靛藍", 0xFF1A237EL),
    PersonalizationColorPreset("蒂芬妮", 0xFF009688L),
    PersonalizationColorPreset("森林綠", 0xFF2E7D32L),
    PersonalizationColorPreset("琥珀橙", 0xFFFF9800L),
    PersonalizationColorPreset("珊瑚紅", 0xFFF44336L),
    PersonalizationColorPreset("典雅紫", 0xFF9C27B0L),
    PersonalizationColorPreset("明亮黃", 0xFFFFEB3BL),
    PersonalizationColorPreset("櫻花粉", 0xFFF8BBD0L),
    PersonalizationColorPreset("冰雪藍", 0xFF81D4FAL),
    PersonalizationColorPreset("極簡白", 0xFFFFFFFFL),
    PersonalizationColorPreset("曜石黑", 0xFF212121L)
)

/**
 * 主介面底部導覽分頁列舉
 *
 * - [TIMETABLE] 為可選分頁，使用者可自由決定是否於主介面顯示或移除（隱藏期間保留原課表資料）
 * - [NOTES]、[TASK]、[CALENDAR]、[SCHEDULE] 為核心必備分頁，不可移除
 * - 全部 5 個分頁（包含課表）皆支援自由調整順序與交換位置
 */
enum class MainNavTab(
    val label: String,
    val isRemovable: Boolean
) {
    NOTES("記事", isRemovable = false),
    TASK("待辦", isRemovable = false),
    TIMETABLE("課表", isRemovable = true),
    CALENDAR("月曆", isRemovable = false),
    SCHEDULE("時間規畫表", isRemovable = false);

    companion object {
        /** 預設主介面底部導覽分頁順序 */
        val DEFAULT_ORDER: List<MainNavTab> = listOf(
            NOTES,
            TASK,
            TIMETABLE,
            CALENDAR,
            SCHEDULE
        )

        fun fromNameOrNull(value: String?): MainNavTab? {
            if (value.isNullOrBlank()) return null
            return entries.find { it.name.equals(value.trim(), ignoreCase = true) }
        }
    }
}

/**
 * 主介面導覽分頁順序、課表顯示開關與交換位置純業務邏輯（供 UI 與單元測試共用）
 */
object MainNavTabLogic {

    /**
     * 正規化分頁順序清單：移除重複項目並補齊任何缺漏的分頁，保證恆包含完整 5 個分頁
     */
    fun normalizeOrder(rawOrder: List<MainNavTab>): List<MainNavTab> {
        val result = mutableListOf<MainNavTab>()
        rawOrder.forEach { tab ->
            if (tab !in result) {
                result.add(tab)
            }
        }
        MainNavTab.DEFAULT_ORDER.forEach { fallbackTab ->
            if (fallbackTab !in result) {
                result.add(fallbackTab)
            }
        }
        return result
    }

    /**
     * 依目前排序與課表顯示狀態計算主介面實際可見之導覽分頁清單（4 個不可移除核心分頁恆保留）
     */
    fun resolveVisibleTabs(
        order: List<MainNavTab>,
        showTimetableTab: Boolean
    ): List<MainNavTab> {
        return normalizeOrder(order).filter { tab ->
            showTimetableTab || !tab.isRemovable
        }
    }

    /**
     * 直接交換兩個分頁在排序清單中的位置（支援含課表在內之任意兩分頁互換）
     */
    fun swapTabs(
        order: List<MainNavTab>,
        first: MainNavTab,
        second: MainNavTab
    ): List<MainNavTab> {
        val normalized = normalizeOrder(order).toMutableList()
        val firstIndex = normalized.indexOf(first)
        val secondIndex = normalized.indexOf(second)
        if (firstIndex < 0 || secondIndex < 0 || firstIndex == secondIndex) {
            return normalized
        }
        normalized[firstIndex] = second
        normalized[secondIndex] = first
        return normalized
    }

    /**
     * 在「目前可見分頁」中將指定分頁向前（direction = -1）或向後（direction = +1）移動一格
     *
     * 當課表被隱藏時，直接與相鄰可見分頁交換，避免出現點擊移動卻看似無變化的操作斷層；
     * 同時保留課表原本在完整順序中的記憶位置。
     */
    fun moveVisibleTab(
        order: List<MainNavTab>,
        showTimetableTab: Boolean,
        tab: MainNavTab,
        direction: Int
    ): List<MainNavTab> {
        val normalized = normalizeOrder(order)
        if (direction == 0) return normalized
        val visible = resolveVisibleTabs(normalized, showTimetableTab)
        val currentVisibleIndex = visible.indexOf(tab)
        if (currentVisibleIndex < 0) return normalized
        val targetVisibleIndex = currentVisibleIndex + direction
        if (targetVisibleIndex !in visible.indices) return normalized
        return swapTabs(normalized, tab, visible[targetVisibleIndex])
    }

    /**
     * 將分頁順序編碼為逗號分隔字串（供 DataStore 與雲端同步使用）
     */
    fun encodeOrder(order: List<MainNavTab>): String {
        return normalizeOrder(order).joinToString(",") { it.name }
    }

    /**
     * 將儲存的順序字串解碼並正規化為完整 5 分頁清單，遇到缺漏或無效名稱時安全回退預設值
     */
    fun decodeOrder(raw: String?): List<MainNavTab> {
        if (raw.isNullOrBlank()) return MainNavTab.DEFAULT_ORDER
        val parsed = raw.split(",").mapNotNull { MainNavTab.fromNameOrNull(it) }
        return normalizeOrder(parsed)
    }

    /**
     * 產生設定中心摺疊摘要文字
     */
    fun buildSettingsSummary(
        order: List<MainNavTab>,
        showTimetableTab: Boolean
    ): String {
        val visible = resolveVisibleTabs(order, showTimetableTab)
        val names = visible.joinToString("・") { it.label }
        return if (showTimetableTab) {
            "顯示 ${visible.size} 項：$names"
        } else {
            "顯示 ${visible.size} 項（已移除課表）：$names"
        }
    }
}

/**
 * 完整個人化外觀與偏好資料模型
 */
data class PersonalizationSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val buttonColorLong: Long? = null,
    val calendarStyle: CalendarStyle = CalendarStyle.CLASSIC,
    val calendarAccentColorLong: Long? = null,
    val fontScale: AppFontScale = AppFontScale.MEDIUM,
    val showTimetableTab: Boolean = true,
    val navTabOrder: List<MainNavTab> = MainNavTab.DEFAULT_ORDER,
    val dynamicColorEnabled: Boolean = false,
    val colorPalette: AppColorPalette = AppColorPalette.DAYFLOW_PAPER
) {
    /** 經正規化與課表開關過濾後，實際顯示於主介面底部導覽列的分頁順序 */
    val visibleNavTabs: List<MainNavTab>
        get() = MainNavTabLogic.resolveVisibleTabs(
            order = navTabOrder,
            showTimetableTab = showTimetableTab
        )
}

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "theme_preferences"
)

/**
 * DataStore 主題與個人化設定持久化管理（規範 4.5 & 個人化設定管理）
 *
 * 確保使用者調整主題模式、按鍵顏色、月曆樣式與字體大小後跨所有頁面保持一致，
 * 並於重新開啟 App 後維持設定。
 */
class ThemePreferences(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.themeDataStore)

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_BUTTON_COLOR = longPreferencesKey("button_color_long")
        private val KEY_CALENDAR_STYLE = stringPreferencesKey("calendar_style")
        private val KEY_CALENDAR_ACCENT_COLOR = longPreferencesKey("calendar_accent_color_long")
        private val KEY_FONT_SCALE = stringPreferencesKey("font_scale")
        private val KEY_SHOW_TIMETABLE_TAB = booleanPreferencesKey("show_timetable_tab")
        private val KEY_NAV_TAB_ORDER = stringPreferencesKey("nav_tab_order")
        private val KEY_DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        private val KEY_COLOR_PALETTE = stringPreferencesKey("color_palette")
        private val KEY_NOTES_GRID_LAYOUT = booleanPreferencesKey("notes_grid_layout")
    }

    /**
     * 響應式取得當前主題模式串流（預設跟隨系統）
     */
    val themeModeFlow: Flow<ThemeMode> = dataStore.data.map { preferences ->
        ThemeMode.fromString(preferences[KEY_THEME_MODE])
    }

    /**
     * 響應式取得完整個人化外觀與主導覽設定串流
     */
    val personalizationFlow: Flow<PersonalizationSettings> = dataStore.data.map { preferences ->
        PersonalizationSettings(
            themeMode = ThemeMode.fromString(preferences[KEY_THEME_MODE]),
            buttonColorLong = preferences[KEY_BUTTON_COLOR],
            calendarStyle = CalendarStyle.fromString(preferences[KEY_CALENDAR_STYLE]),
            calendarAccentColorLong = preferences[KEY_CALENDAR_ACCENT_COLOR],
            fontScale = AppFontScale.fromString(preferences[KEY_FONT_SCALE]),
            showTimetableTab = preferences[KEY_SHOW_TIMETABLE_TAB] ?: true,
            navTabOrder = MainNavTabLogic.decodeOrder(preferences[KEY_NAV_TAB_ORDER]),
            dynamicColorEnabled = preferences[KEY_DYNAMIC_COLOR_ENABLED] ?: false,
            colorPalette = AppColorPalette.fromString(preferences[KEY_COLOR_PALETTE])
        )
    }

    /**
     * 記事列表是否啟用雙欄網格檢視（僅保存於本機，不觸發雲端同步）
     */
    val notesGridLayoutFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[KEY_NOTES_GRID_LAYOUT] ?: false
    }

    /**
     * 儲存主題模式至 DataStore 持久化檔案
     */
    suspend fun setThemeMode(themeMode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[KEY_THEME_MODE] = themeMode.name
        }
    }

    /**
     * 設定是否跟隨 Android 12+ 系統桌布動態色彩（Material You）
     */
    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_DYNAMIC_COLOR_ENABLED] = enabled
        }
    }

    /**
     * 儲存整套主題配色方案
     */
    suspend fun setColorPalette(palette: AppColorPalette) {
        dataStore.edit { preferences ->
            preferences[KEY_COLOR_PALETTE] = palette.name
        }
    }

    /**
     * 設定記事頁是否使用雙欄網格檢視（本機介面偏好）
     */
    suspend fun setNotesGridLayout(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTES_GRID_LAYOUT] = enabled
        }
    }

    /**
     * 儲存自訂按鍵顏色（傳入 null 代表恢復主題預設）
     */
    suspend fun setButtonColor(colorLong: Long?) {
        dataStore.edit { preferences ->
            if (colorLong != null) {
                preferences[KEY_BUTTON_COLOR] = colorLong
            } else {
                preferences.remove(KEY_BUTTON_COLOR)
            }
        }
    }

    /**
     * 儲存自訂月曆外觀樣式
     */
    suspend fun setCalendarStyle(style: CalendarStyle) {
        dataStore.edit { preferences ->
            preferences[KEY_CALENDAR_STYLE] = style.name
        }
    }

    /**
     * 儲存自訂月曆強調與選日顏色（傳入 null 代表跟隨月曆樣式預設配色）
     */
    suspend fun setCalendarAccentColor(colorLong: Long?) {
        dataStore.edit { preferences ->
            if (colorLong != null) {
                preferences[KEY_CALENDAR_ACCENT_COLOR] = colorLong
            } else {
                preferences.remove(KEY_CALENDAR_ACCENT_COLOR)
            }
        }
    }

    /**
     * 儲存全域字體大小倍率
     */
    suspend fun setFontScale(fontScale: AppFontScale) {
        dataStore.edit { preferences ->
            preferences[KEY_FONT_SCALE] = fontScale.name
        }
    }

    /**
     * 設定是否於主介面底部導覽顯示「課表」分頁（其餘四項核心分頁恆顯示不可移除）
     */
    suspend fun setShowTimetableTab(show: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_SHOW_TIMETABLE_TAB] = show
        }
    }

    /**
     * 儲存主介面底部導覽分頁自訂順序（自動正規化確保完整包含 5 項分頁）
     */
    suspend fun setNavTabOrder(order: List<MainNavTab>) {
        dataStore.edit { preferences ->
            preferences[KEY_NAV_TAB_ORDER] = MainNavTabLogic.encodeOrder(order)
        }
    }

    /**
     * 僅將主介面底部導覽列恢復為預設顯示與順序
     */
    suspend fun resetNavBarDefaults() {
        dataStore.edit { preferences ->
            preferences[KEY_SHOW_TIMETABLE_TAB] = true
            preferences[KEY_NAV_TAB_ORDER] = MainNavTabLogic.encodeOrder(MainNavTab.DEFAULT_ORDER)
        }
    }

    /**
     * 批次寫入完整個人化設定（主要供雲端同步下載套用）
     */
    suspend fun applyPersonalization(settings: PersonalizationSettings) {
        dataStore.edit { preferences ->
            preferences[KEY_THEME_MODE] = settings.themeMode.name
            if (settings.buttonColorLong != null) {
                preferences[KEY_BUTTON_COLOR] = settings.buttonColorLong
            } else {
                preferences.remove(KEY_BUTTON_COLOR)
            }
            preferences[KEY_CALENDAR_STYLE] = settings.calendarStyle.name
            if (settings.calendarAccentColorLong != null) {
                preferences[KEY_CALENDAR_ACCENT_COLOR] = settings.calendarAccentColorLong
            } else {
                preferences.remove(KEY_CALENDAR_ACCENT_COLOR)
            }
            preferences[KEY_FONT_SCALE] = settings.fontScale.name
            preferences[KEY_SHOW_TIMETABLE_TAB] = settings.showTimetableTab
            preferences[KEY_NAV_TAB_ORDER] = MainNavTabLogic.encodeOrder(settings.navTabOrder)
            preferences[KEY_DYNAMIC_COLOR_ENABLED] = settings.dynamicColorEnabled
            preferences[KEY_COLOR_PALETTE] = settings.colorPalette.name
        }
    }

    /**
     * 重設自訂按鍵顏色、月曆樣式、月曆配色、字體大小與主導覽列為系統預設值
     */
    suspend fun resetPersonalizationDefaults() {
        dataStore.edit { preferences ->
            preferences.remove(KEY_BUTTON_COLOR)
            preferences[KEY_CALENDAR_STYLE] = CalendarStyle.CLASSIC.name
            preferences.remove(KEY_CALENDAR_ACCENT_COLOR)
            preferences[KEY_FONT_SCALE] = AppFontScale.MEDIUM.name
            preferences[KEY_SHOW_TIMETABLE_TAB] = true
            preferences[KEY_NAV_TAB_ORDER] = MainNavTabLogic.encodeOrder(MainNavTab.DEFAULT_ORDER)
            preferences[KEY_DYNAMIC_COLOR_ENABLED] = false
            preferences[KEY_COLOR_PALETTE] = AppColorPalette.DAYFLOW_PAPER.name
        }
    }
}
