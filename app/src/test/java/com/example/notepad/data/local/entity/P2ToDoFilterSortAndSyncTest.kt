package com.example.notepad.data.local.entity

import com.example.notepad.data.preferences.AppColorPalette
import com.example.notepad.data.preferences.NotificationSettings
import com.example.notepad.data.preferences.PersonalizationSettings
import com.example.notepad.data.sync.SyncDocumentMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 待辦搜尋／標籤篩選／排序邏輯與 Material You 動態色彩雲端同步往返單元測試
 */
class P2ToDoFilterSortAndSyncTest {

    @Test
    fun `extractAvailableTags deduplicates trims and orders by frequency then name`() {
        val toDos = listOf(
            ToDo(id = 1, title = "A", tag = " 工作 "),
            ToDo(id = 2, title = "B", tag = "學習"),
            ToDo(id = 3, title = "C", tag = "工作"),
            ToDo(id = 4, title = "D", tag = "日常"),
            ToDo(id = 5, title = "E", tag = "   ")
        )
        assertEquals(listOf("工作", "學習", "日常"), ToDoFilterAndSortLogic.extractAvailableTags(toDos))
    }

    @Test
    fun `filterAndSort supports multi-keyword search across fields tag filter priority and all sort orders`() {
        val t1 = ToDo(
            id = 1,
            title = "準備 Android 簡報",
            description = "整理效能圖表",
            tag = "工作",
            priority = Priority.MEDIUM,
            dueDate = 300L,
            createdAt = 100L,
            subtasks = listOf(Subtask(title = "匯出 PDF"))
        )
        val t2 = ToDo(
            id = 2,
            title = "買牛奶",
            tag = " 日常 ",
            priority = Priority.HIGH,
            dueDate = null,
            createdAt = 200L
        )
        val t3 = ToDo(
            id = 3,
            title = "繳電費",
            tag = "日常",
            priority = Priority.LOW,
            dueDate = 100L,
            createdAt = 300L
        )
        val t4 = ToDo(
            id = 4,
            title = "已完成高優先",
            tag = "工作",
            priority = Priority.HIGH,
            dueDate = 50L,
            createdAt = 400L,
            isCompleted = true
        )
        val all = listOf(t1, t2, t3, t4)

        // 多關鍵字跨欄位比對（標題 + 子任務，忽略大小寫）
        assertEquals(
            listOf(t1),
            ToDoFilterAndSortLogic.filterAndSort(all, searchQuery = "android   pdf")
        )
        // 標籤 + 優先級篩選（忽略前後空白）
        assertEquals(
            listOf(t2),
            ToDoFilterAndSortLogic.filterAndSort(all, priorityFilter = Priority.HIGH, tagFilter = "日常")
        )
        // 三種排序：已完成恆排在未完成之後，未設到期日排於最後
        assertEquals(
            listOf(2, 1, 3, 4),
            ToDoFilterAndSortLogic.filterAndSort(all, sortOrder = ToDoSortOrder.PRIORITY).map { it.id }
        )
        assertEquals(
            listOf(3, 1, 2, 4),
            ToDoFilterAndSortLogic.filterAndSort(all, sortOrder = ToDoSortOrder.DUE_DATE).map { it.id }
        )
        assertEquals(
            listOf(3, 2, 1, 4),
            ToDoFilterAndSortLogic.filterAndSort(all, sortOrder = ToDoSortOrder.CREATED_AT).map { it.id }
        )
        assertEquals(ToDoSortOrder.PRIORITY, ToDoSortOrder.fromName("unknown"))
        assertEquals(ToDoSortOrder.DUE_DATE, ToDoSortOrder.fromName(" due_date "))
    }

    @Test
    fun `SyncDocumentMapper round-trips dynamicColorEnabled and colorPalette with legacy fallbacks`() {
        val payload = SyncDocumentMapper.buildSettingsPayload(
            personalization = PersonalizationSettings(
                dynamicColorEnabled = true,
                colorPalette = AppColorPalette.AMBER_DUSK
            ),
            notificationSettings = NotificationSettings(),
            widgetGlobalOpacityPercent = 100
        )
        assertEquals(true, payload["dynamicColorEnabled"])
        assertEquals("AMBER_DUSK", payload["colorPalette"])

        val parsed = SyncDocumentMapper.parseSettingsPayload(
            payload = payload,
            fallbackPersonalization = PersonalizationSettings(
                dynamicColorEnabled = false,
                colorPalette = AppColorPalette.DAYFLOW_PAPER
            ),
            fallbackNotifications = NotificationSettings()
        )
        assertTrue(parsed.personalization.dynamicColorEnabled)
        assertEquals(AppColorPalette.AMBER_DUSK, parsed.personalization.colorPalette)

        val legacyParsed = SyncDocumentMapper.parseSettingsPayload(
            payload = mapOf("themeMode" to "DARK"),
            fallbackPersonalization = PersonalizationSettings(
                dynamicColorEnabled = true,
                colorPalette = AppColorPalette.MATCHA_FOREST
            ),
            fallbackNotifications = NotificationSettings()
        )
        assertTrue(legacyParsed.personalization.dynamicColorEnabled)
        assertEquals(AppColorPalette.MATCHA_FOREST, legacyParsed.personalization.colorPalette)

        val legacyDefault = SyncDocumentMapper.parseSettingsPayload(
            payload = mapOf("themeMode" to "LIGHT"),
            fallbackPersonalization = PersonalizationSettings(dynamicColorEnabled = false),
            fallbackNotifications = NotificationSettings()
        )
        assertFalse(legacyDefault.personalization.dynamicColorEnabled)
        assertEquals(AppColorPalette.DAYFLOW_PAPER, legacyDefault.personalization.colorPalette)
    }
}
