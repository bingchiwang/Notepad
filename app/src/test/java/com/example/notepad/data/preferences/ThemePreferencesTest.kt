package com.example.notepad.data.preferences

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * ThemePreferences 與 ThemeMode 單元測試（規範 4.5）
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ThemePreferencesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `default theme mode is SYSTEM`() = runTest {
        val dataStoreFile = File(tempFolder.root, "test_default.preferences_pb")
        val dataStore = TestPreferenceDataStore.create(
            scope = backgroundScope,
            produceFile = { dataStoreFile }
        )
        val preferences = ThemePreferences(dataStore)

        assertEquals(ThemeMode.SYSTEM, preferences.themeModeFlow.first())
    }

    @Test
    fun `setThemeMode persists DARK and LIGHT`() = runTest {
        val dataStoreFile = File(tempFolder.root, "test_persist.preferences_pb")
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val storeScope1 = CoroutineScope(Job() + testDispatcher)
        val dataStore1 = TestPreferenceDataStore.create(
            scope = storeScope1,
            produceFile = { dataStoreFile }
        )
        val preferences1 = ThemePreferences(dataStore1)

        preferences1.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, preferences1.themeModeFlow.first())

        preferences1.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, preferences1.themeModeFlow.first())
        storeScope1.cancel()

        // 建立新實例讀取同一持久化檔案，驗證重開 App 後設定仍有效
        val storeScope2 = CoroutineScope(Job() + testDispatcher)
        val dataStore2 = TestPreferenceDataStore.create(
            scope = storeScope2,
            produceFile = { dataStoreFile }
        )
        val preferences2 = ThemePreferences(dataStore2)
        assertEquals(ThemeMode.LIGHT, preferences2.themeModeFlow.first())
        storeScope2.cancel()
    }

    @Test
    fun `shouldUseDarkTheme respects LIGHT DARK and SYSTEM`() {
        assertFalse(ThemeMode.LIGHT.shouldUseDarkTheme(isSystemInDarkTheme = false))
        assertFalse(ThemeMode.LIGHT.shouldUseDarkTheme(isSystemInDarkTheme = true))

        assertTrue(ThemeMode.DARK.shouldUseDarkTheme(isSystemInDarkTheme = false))
        assertTrue(ThemeMode.DARK.shouldUseDarkTheme(isSystemInDarkTheme = true))

        assertFalse(ThemeMode.SYSTEM.shouldUseDarkTheme(isSystemInDarkTheme = false))
        assertTrue(ThemeMode.SYSTEM.shouldUseDarkTheme(isSystemInDarkTheme = true))
    }

    @Test
    fun `ThemeMode fromString handles invalid and case-insensitive values`() {
        assertEquals(ThemeMode.DARK, ThemeMode.fromString("dark"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromString(" LIGHT "))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromString("unknown"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromString(null))
    }

    @Test
    fun `personalization settings persist button color calendar style and font scale and reset cleanly`() = runTest {
        val file = File(tempFolder.root, "personalization_persist.preferences_pb")
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val storeScope1 = CoroutineScope(Job() + testDispatcher)
        val prefs1 = ThemePreferences(
            TestPreferenceDataStore.create(scope = storeScope1, produceFile = { file })
        )

        val initial = prefs1.personalizationFlow.first()
        assertEquals(ThemeMode.SYSTEM, initial.themeMode)
        assertNull(initial.buttonColorLong)
        assertEquals(CalendarStyle.CLASSIC, initial.calendarStyle)
        assertNull(initial.calendarAccentColorLong)
        assertEquals(AppFontScale.MEDIUM, initial.fontScale)

        prefs1.setThemeMode(ThemeMode.DARK)
        prefs1.setButtonColor(0xFFFFEB3BL)
        prefs1.setCalendarStyle(CalendarStyle.FOREST_ZEN)
        prefs1.setCalendarAccentColor(0xFFF44336L)
        prefs1.setFontScale(AppFontScale.EXTRA_LARGE)
        storeScope1.cancel()

        val storeScope2 = CoroutineScope(Job() + testDispatcher)
        val prefs2 = ThemePreferences(
            TestPreferenceDataStore.create(scope = storeScope2, produceFile = { file })
        )
        val restored = prefs2.personalizationFlow.first()
        assertEquals(ThemeMode.DARK, restored.themeMode)
        assertEquals(0xFFFFEB3BL, restored.buttonColorLong)
        assertEquals(CalendarStyle.FOREST_ZEN, restored.calendarStyle)
        assertEquals(0xFFF44336L, restored.calendarAccentColorLong)
        assertEquals(AppFontScale.EXTRA_LARGE, restored.fontScale)

        prefs2.resetPersonalizationDefaults()
        val afterReset = prefs2.personalizationFlow.first()
        assertEquals(ThemeMode.DARK, afterReset.themeMode)
        assertNull(afterReset.buttonColorLong)
        assertEquals(CalendarStyle.CLASSIC, afterReset.calendarStyle)
        assertNull(afterReset.calendarAccentColorLong)
        assertEquals(AppFontScale.MEDIUM, afterReset.fontScale)
        storeScope2.cancel()
    }

    @Test
    fun `CalendarStyle and AppFontScale fromString handle invalid values cleanly`() {
        assertEquals(CalendarStyle.INK_WASH, CalendarStyle.fromString("ink_wash"))
        assertEquals(CalendarStyle.CLASSIC, CalendarStyle.fromString("non_existent"))
        assertEquals(CalendarStyle.CLASSIC, CalendarStyle.fromString(null))

        assertEquals(AppFontScale.LARGE, AppFontScale.fromString(" large "))
        assertEquals(AppFontScale.MEDIUM, AppFontScale.fromString("invalid"))
        assertEquals(AppFontScale.MEDIUM, AppFontScale.fromString(null))
    }

    @Test
    fun `MainNavTabLogic enforces timetable-only removability and supports swapping and moving across all tabs`() {
        // 僅課表可移除，其餘四項核心分頁皆不可移除
        assertTrue(MainNavTab.TIMETABLE.isRemovable)
        assertFalse(MainNavTab.NOTES.isRemovable)
        assertFalse(MainNavTab.TASK.isRemovable)
        assertFalse(MainNavTab.CALENDAR.isRemovable)
        assertFalse(MainNavTab.SCHEDULE.isRemovable)

        // 關閉課表時僅隱藏課表，必保留四個核心分頁
        val visibleWithoutTimetable = MainNavTabLogic.resolveVisibleTabs(
            order = MainNavTab.DEFAULT_ORDER,
            showTimetableTab = false
        )
        assertEquals(
            listOf(MainNavTab.NOTES, MainNavTab.TASK, MainNavTab.CALENDAR, MainNavTab.SCHEDULE),
            visibleWithoutTimetable
        )

        // 任意兩分頁皆可直接交換位置（含課表與核心分頁互換）
        val swappedWithTimetable = MainNavTabLogic.swapTabs(
            order = MainNavTab.DEFAULT_ORDER,
            first = MainNavTab.TIMETABLE,
            second = MainNavTab.NOTES
        )
        assertEquals(
            listOf(MainNavTab.TIMETABLE, MainNavTab.TASK, MainNavTab.NOTES, MainNavTab.CALENDAR, MainNavTab.SCHEDULE),
            swappedWithTimetable
        )

        // 課表隱藏時移動可見分頁會直接越過隱藏課表，與相鄰可見分頁互換並保留課表記憶位置
        val movedWhileHidden = MainNavTabLogic.moveVisibleTab(
            order = MainNavTab.DEFAULT_ORDER,
            showTimetableTab = false,
            tab = MainNavTab.CALENDAR,
            direction = -1
        )
        assertEquals(
            listOf(MainNavTab.NOTES, MainNavTab.CALENDAR, MainNavTab.TIMETABLE, MainNavTab.TASK, MainNavTab.SCHEDULE),
            movedWhileHidden
        )
        assertEquals(
            listOf(MainNavTab.NOTES, MainNavTab.CALENDAR, MainNavTab.TASK, MainNavTab.SCHEDULE),
            MainNavTabLogic.resolveVisibleTabs(movedWhileHidden, showTimetableTab = false)
        )

        // 編碼／解碼遇到殘缺、重複或無效資料時仍安全正規化為完整 5 項
        val decoded = MainNavTabLogic.decodeOrder("SCHEDULE,INVALID,NOTES,SCHEDULE")
        assertEquals(
            listOf(MainNavTab.SCHEDULE, MainNavTab.NOTES, MainNavTab.TASK, MainNavTab.TIMETABLE, MainNavTab.CALENDAR),
            decoded
        )
        assertEquals(MainNavTab.DEFAULT_ORDER, MainNavTabLogic.decodeOrder(null))
    }

    @Test
    fun `nav bar showTimetableTab and custom order persist across restarts and reset cleanly`() = runTest {
        val file = File(tempFolder.root, "nav_bar_persist.preferences_pb")
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val storeScope1 = CoroutineScope(Job() + testDispatcher)
        val prefs1 = ThemePreferences(
            TestPreferenceDataStore.create(scope = storeScope1, produceFile = { file })
        )

        val initial = prefs1.personalizationFlow.first()
        assertTrue(initial.showTimetableTab)
        assertEquals(MainNavTab.DEFAULT_ORDER, initial.navTabOrder)
        assertEquals(5, initial.visibleNavTabs.size)

        val customOrder = listOf(
            MainNavTab.CALENDAR,
            MainNavTab.TIMETABLE,
            MainNavTab.NOTES,
            MainNavTab.SCHEDULE,
            MainNavTab.TASK
        )
        prefs1.setNavTabOrder(customOrder)
        prefs1.setShowTimetableTab(false)
        storeScope1.cancel()

        // 重新建立 DataStore 實例確認持久化生效
        val storeScope2 = CoroutineScope(Job() + testDispatcher)
        val prefs2 = ThemePreferences(
            TestPreferenceDataStore.create(scope = storeScope2, produceFile = { file })
        )
        val restored = prefs2.personalizationFlow.first()
        assertFalse(restored.showTimetableTab)
        assertEquals(customOrder, restored.navTabOrder)
        assertEquals(
            listOf(MainNavTab.CALENDAR, MainNavTab.NOTES, MainNavTab.SCHEDULE, MainNavTab.TASK),
            restored.visibleNavTabs
        )

        // 恢復導覽列預設值後，課表恢復顯示且順序回到預設
        prefs2.resetNavBarDefaults()
        val afterReset = prefs2.personalizationFlow.first()
        assertTrue(afterReset.showTimetableTab)
        assertEquals(MainNavTab.DEFAULT_ORDER, afterReset.navTabOrder)
        storeScope2.cancel()
    }

    @Test
    fun `dynamicColorEnabled defaults false, persists, applies, and resets to false`() = runTest {
        val file = File(tempFolder.root, "dynamic_color_persist.preferences_pb")
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val storeScope1 = CoroutineScope(Job() + testDispatcher)
        val prefs1 = ThemePreferences(
            TestPreferenceDataStore.create(scope = storeScope1, produceFile = { file })
        )

        assertFalse(prefs1.personalizationFlow.first().dynamicColorEnabled)
        prefs1.setDynamicColorEnabled(true)
        storeScope1.cancel()

        val storeScope2 = CoroutineScope(Job() + testDispatcher)
        val prefs2 = ThemePreferences(
            TestPreferenceDataStore.create(scope = storeScope2, produceFile = { file })
        )
        assertTrue(prefs2.personalizationFlow.first().dynamicColorEnabled)

        prefs2.applyPersonalization(PersonalizationSettings(dynamicColorEnabled = false))
        assertFalse(prefs2.personalizationFlow.first().dynamicColorEnabled)

        prefs2.setDynamicColorEnabled(true)
        prefs2.resetNavBarDefaults()
        assertTrue(prefs2.personalizationFlow.first().dynamicColorEnabled)
        prefs2.resetPersonalizationDefaults()
        assertFalse(prefs2.personalizationFlow.first().dynamicColorEnabled)
        storeScope2.cancel()
    }

    @Test
    fun `colorPalette and local notesGridLayout persist independently and reset cleanly`() = runTest {
        val file = File(tempFolder.root, "palette_and_grid_persist.preferences_pb")
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val storeScope1 = CoroutineScope(Job() + testDispatcher)
        val prefs1 = ThemePreferences(
            TestPreferenceDataStore.create(scope = storeScope1, produceFile = { file })
        )

        assertEquals(AppColorPalette.DAYFLOW_PAPER, prefs1.personalizationFlow.first().colorPalette)
        assertFalse(prefs1.notesGridLayoutFlow.first())

        prefs1.setColorPalette(AppColorPalette.MATCHA_FOREST)
        prefs1.setNotesGridLayout(true)
        storeScope1.cancel()

        val storeScope2 = CoroutineScope(Job() + testDispatcher)
        val prefs2 = ThemePreferences(
            TestPreferenceDataStore.create(scope = storeScope2, produceFile = { file })
        )
        assertEquals(AppColorPalette.MATCHA_FOREST, prefs2.personalizationFlow.first().colorPalette)
        assertTrue(prefs2.notesGridLayoutFlow.first())

        prefs2.resetNavBarDefaults()
        assertEquals(AppColorPalette.MATCHA_FOREST, prefs2.personalizationFlow.first().colorPalette)

        prefs2.resetPersonalizationDefaults()
        assertEquals(AppColorPalette.DAYFLOW_PAPER, prefs2.personalizationFlow.first().colorPalette)
        assertTrue(prefs2.notesGridLayoutFlow.first())

        assertEquals(AppColorPalette.AMBER_DUSK, AppColorPalette.fromString(" amber_dusk "))
        assertEquals(AppColorPalette.DAYFLOW_PAPER, AppColorPalette.fromString("unknown"))
        storeScope2.cancel()
    }
}
