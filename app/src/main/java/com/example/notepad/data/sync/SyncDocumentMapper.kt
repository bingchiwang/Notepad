package com.example.notepad.data.sync

import com.example.notepad.data.local.NoteAttachmentFileStore
import com.example.notepad.data.local.entity.Category
import com.example.notepad.data.local.entity.Note
import com.example.notepad.data.local.entity.NoteAttachmentLogic
import com.example.notepad.data.local.entity.PomodoroRecord
import com.example.notepad.data.local.entity.Priority
import com.example.notepad.data.local.entity.RecurrenceType
import com.example.notepad.data.local.entity.Reminder
import com.example.notepad.data.local.entity.ReminderRecurrenceType
import com.example.notepad.data.local.entity.SubtaskCodec
import com.example.notepad.data.local.entity.SyncEntityType
import com.example.notepad.data.local.entity.SyncStatus
import com.example.notepad.data.local.entity.TimeBlock
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.data.preferences.AppColorPalette
import com.example.notepad.data.preferences.AppFontScale
import com.example.notepad.data.preferences.CalendarStyle
import com.example.notepad.data.preferences.MainNavTabLogic
import com.example.notepad.data.preferences.NotificationSettings
import com.example.notepad.data.preferences.PersonalizationSettings
import com.example.notepad.data.preferences.QuietHoursBehavior
import com.example.notepad.data.preferences.ThemeMode
import com.example.notepad.widget.WidgetOpacityLogic

/**
 * 解析後之全局設定快照（涵蓋外觀、通知與選填之小工具全域霧面透明度）
 */
internal data class ParsedSettingsSnapshot(
    val personalization: PersonalizationSettings,
    val notificationSettings: NotificationSettings,
    val widgetGlobalOpacityPercent: Int?
)

/**
 * Room 實體／個人化設定與 [CloudSyncDocument] 之間的共用轉換器（DRY，供雲端同步與本機 ZIP 備份共用）
 *
 * - 記事圖片附件僅序列化安全的單層檔名（`imageFileNames`），避免不同裝置絕對路徑不相容
 * - 舊版快照缺少 `imageFileNames` 或 `widgetGlobalOpacityPercent` 時安全保留呼叫端既有本機值
 */
internal object SyncDocumentMapper {

    const val KEY_IMAGE_FILE_NAMES = "imageFileNames"
    const val KEY_WIDGET_GLOBAL_OPACITY = "widgetGlobalOpacityPercent"

    fun buildSettingsPayload(
        personalization: PersonalizationSettings,
        notificationSettings: NotificationSettings,
        widgetGlobalOpacityPercent: Int
    ): Map<String, Any?> = mapOf(
        "themeMode" to personalization.themeMode.name,
        "buttonColorLong" to personalization.buttonColorLong,
        "calendarStyle" to personalization.calendarStyle.name,
        "calendarAccentColorLong" to personalization.calendarAccentColorLong,
        "fontScale" to personalization.fontScale.name,
        "showTimetableTab" to personalization.showTimetableTab,
        "navTabOrder" to MainNavTabLogic.encodeOrder(personalization.navTabOrder),
        "dynamicColorEnabled" to personalization.dynamicColorEnabled,
        "colorPalette" to personalization.colorPalette.name,
        "notificationsEnabled" to notificationSettings.notificationsEnabled,
        "dailyDigestEnabled" to notificationSettings.dailyDigestEnabled,
        "dailyDigestHour" to notificationSettings.dailyDigestHour,
        "dailyDigestMinute" to notificationSettings.dailyDigestMinute,
        "quietHoursEnabled" to notificationSettings.quietHoursEnabled,
        "quietHoursStartHour" to notificationSettings.quietHoursStartHour,
        "quietHoursStartMinute" to notificationSettings.quietHoursStartMinute,
        "quietHoursEndHour" to notificationSettings.quietHoursEndHour,
        "quietHoursEndMinute" to notificationSettings.quietHoursEndMinute,
        "quietHoursBehavior" to notificationSettings.quietHoursBehavior.name,
        KEY_WIDGET_GLOBAL_OPACITY to WidgetOpacityLogic.normalizePercent(widgetGlobalOpacityPercent)
    )

    fun parseSettingsPayload(
        payload: Map<String, Any?>,
        fallbackPersonalization: PersonalizationSettings,
        fallbackNotifications: NotificationSettings
    ): ParsedSettingsSnapshot {
        val personalization = PersonalizationSettings(
            themeMode = ThemeMode.fromString(payload["themeMode"] as? String),
            buttonColorLong = (payload["buttonColorLong"] as? Number)?.toLong(),
            calendarStyle = CalendarStyle.fromString(payload["calendarStyle"] as? String),
            calendarAccentColorLong = (payload["calendarAccentColorLong"] as? Number)?.toLong(),
            fontScale = AppFontScale.fromString(payload["fontScale"] as? String),
            showTimetableTab = (payload["showTimetableTab"] as? Boolean)
                ?: fallbackPersonalization.showTimetableTab,
            navTabOrder = (payload["navTabOrder"] as? String)
                ?.let { MainNavTabLogic.decodeOrder(it) }
                ?: fallbackPersonalization.navTabOrder,
            dynamicColorEnabled = (payload["dynamicColorEnabled"] as? Boolean)
                ?: fallbackPersonalization.dynamicColorEnabled,
            colorPalette = (payload["colorPalette"] as? String)
                ?.let { AppColorPalette.fromString(it) }
                ?: fallbackPersonalization.colorPalette
        )
        val notificationSettings = NotificationSettings(
            notificationsEnabled = (payload["notificationsEnabled"] as? Boolean)
                ?: fallbackNotifications.notificationsEnabled,
            dailyDigestEnabled = (payload["dailyDigestEnabled"] as? Boolean)
                ?: fallbackNotifications.dailyDigestEnabled,
            dailyDigestHour = (payload["dailyDigestHour"] as? Number)?.toInt()
                ?: fallbackNotifications.dailyDigestHour,
            dailyDigestMinute = (payload["dailyDigestMinute"] as? Number)?.toInt()
                ?: fallbackNotifications.dailyDigestMinute,
            quietHoursEnabled = (payload["quietHoursEnabled"] as? Boolean)
                ?: fallbackNotifications.quietHoursEnabled,
            quietHoursStartHour = (payload["quietHoursStartHour"] as? Number)?.toInt()
                ?: fallbackNotifications.quietHoursStartHour,
            quietHoursStartMinute = (payload["quietHoursStartMinute"] as? Number)?.toInt()
                ?: fallbackNotifications.quietHoursStartMinute,
            quietHoursEndHour = (payload["quietHoursEndHour"] as? Number)?.toInt()
                ?: fallbackNotifications.quietHoursEndHour,
            quietHoursEndMinute = (payload["quietHoursEndMinute"] as? Number)?.toInt()
                ?: fallbackNotifications.quietHoursEndMinute,
            quietHoursBehavior = (payload["quietHoursBehavior"] as? String)
                ?.let { QuietHoursBehavior.fromString(it) }
                ?: fallbackNotifications.quietHoursBehavior
        )
        val widgetOpacity = (payload[KEY_WIDGET_GLOBAL_OPACITY] as? Number)
            ?.toInt()
            ?.let { WidgetOpacityLogic.normalizePercent(it) }
        return ParsedSettingsSnapshot(
            personalization = personalization,
            notificationSettings = notificationSettings,
            widgetGlobalOpacityPercent = widgetOpacity
        )
    }

    /**
     * 從記事本機 `imagePaths` 擷取安全、去重且符合上限之單層檔名清單
     */
    fun extractLocalImageFileNames(imagePaths: List<String>): List<String> {
        return imagePaths.asSequence()
            .mapNotNull { NoteAttachmentFileStore.extractSafeFileName(it) }
            .distinct()
            .take(NoteAttachmentLogic.MAX_ATTACHMENTS_PER_NOTE)
            .toList()
    }

    /**
     * 從遠端／備份 `NOTE` 文件 payload 讀取 `imageFileNames`；
     * 若缺少該鍵（舊版 `v1.28.1` 以前快照）則回傳 null，代表不覆蓋本機既有的圖片清單。
     */
    fun extractPayloadImageFileNames(payload: Map<String, Any?>): List<String>? {
        if (!payload.containsKey(KEY_IMAGE_FILE_NAMES)) return null
        val rawList = payload[KEY_IMAGE_FILE_NAMES] as? List<*> ?: return emptyList()
        return rawList.asSequence()
            .mapNotNull { (it as? String)?.trim() }
            .filter { NoteAttachmentFileStore.isSafeFileName(it) }
            .distinct()
            .take(NoteAttachmentLogic.MAX_ATTACHMENTS_PER_NOTE)
            .toList()
    }

    fun toDocument(category: Category): CloudSyncDocument = CloudSyncDocument(
        entityType = SyncEntityType.CATEGORY,
        syncId = category.syncId,
        updatedAt = category.updatedAt,
        isDeleted = false,
        payload = mapOf(
            "name" to category.name,
            "color" to category.color,
            "createdAt" to category.createdAt
        )
    )

    fun toCategory(
        document: CloudSyncDocument,
        existingId: Int,
        syncStatus: SyncStatus = SyncStatus.SYNCED,
        overrideUpdatedAt: Long? = null
    ): Category? {
        val catName = (document.payload["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val effectiveUpdatedAt = overrideUpdatedAt ?: document.updatedAt
        return Category(
            id = existingId,
            name = catName,
            color = (document.payload["color"] as? Number)?.toLong() ?: 0xFF2196F3L,
            createdAt = (document.payload["createdAt"] as? Number)?.toLong() ?: document.updatedAt,
            syncId = document.syncId,
            updatedAt = effectiveUpdatedAt,
            syncStatus = syncStatus
        )
    }

    fun toDocument(
        note: Note,
        categorySyncId: String?,
        overrideImageFileNames: List<String>? = null
    ): CloudSyncDocument {
        val imageFileNames = (overrideImageFileNames ?: extractLocalImageFileNames(note.imagePaths))
            .filter { NoteAttachmentFileStore.isSafeFileName(it) }
            .distinct()
            .take(NoteAttachmentLogic.MAX_ATTACHMENTS_PER_NOTE)
        return CloudSyncDocument(
            entityType = SyncEntityType.NOTE,
            syncId = note.syncId,
            updatedAt = note.updatedAt,
            isDeleted = false,
            payload = mapOf(
                "title" to note.title,
                "content" to note.content,
                "isPinned" to note.isPinned,
                "categorySyncId" to categorySyncId,
                "color" to note.color,
                "createdAt" to note.createdAt,
                "deletedAt" to note.deletedAt,
                KEY_IMAGE_FILE_NAMES to imageFileNames
            )
        )
    }

    fun toNote(
        document: CloudSyncDocument,
        existingId: Int,
        catSyncIdToId: Map<String, Int>,
        resolvedImagePaths: List<String> = emptyList(),
        syncStatus: SyncStatus = SyncStatus.SYNCED,
        overrideUpdatedAt: Long? = null
    ): Note {
        val catSyncId = document.payload["categorySyncId"] as? String
        val effectiveUpdatedAt = overrideUpdatedAt ?: document.updatedAt
        return Note(
            id = existingId,
            title = (document.payload["title"] as? String) ?: "",
            content = (document.payload["content"] as? String) ?: "",
            isPinned = (document.payload["isPinned"] as? Boolean) ?: false,
            categoryId = catSyncId?.let { catSyncIdToId[it] },
            color = (document.payload["color"] as? Number)?.toLong() ?: 0xFF2196F3L,
            createdAt = (document.payload["createdAt"] as? Number)?.toLong() ?: document.updatedAt,
            updatedAt = effectiveUpdatedAt,
            deletedAt = (document.payload["deletedAt"] as? Number)?.toLong(),
            imagePaths = NoteAttachmentLogic.normalizeAttachmentPaths(resolvedImagePaths),
            syncId = document.syncId,
            syncStatus = syncStatus
        )
    }

    fun toDocument(todo: ToDo): CloudSyncDocument = CloudSyncDocument(
        entityType = SyncEntityType.TODO,
        syncId = todo.syncId,
        updatedAt = todo.updatedAt,
        isDeleted = false,
        payload = mapOf(
            "title" to todo.title,
            "description" to todo.description,
            "isCompleted" to todo.isCompleted,
            "dueDate" to todo.dueDate,
            "tag" to todo.tag,
            "color" to todo.color,
            "createdAt" to todo.createdAt,
            "priorityLevel" to todo.priority.level,
            "recurrenceType" to todo.recurrenceType.code,
            "recurrenceDayOfWeek" to todo.recurrenceDayOfWeek,
            "recurrenceDayOfMonth" to todo.recurrenceDayOfMonth,
            "nextOccurrenceGenerated" to todo.nextOccurrenceGenerated,
            "subtasks" to SubtaskCodec.toPayloadList(todo.subtasks)
        )
    )

    fun toToDo(
        document: CloudSyncDocument,
        existingId: Int,
        syncStatus: SyncStatus = SyncStatus.SYNCED,
        overrideUpdatedAt: Long? = null
    ): ToDo? {
        val todoTitle = (document.payload["title"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val priorityLevel = (document.payload["priorityLevel"] as? Number)?.toInt() ?: Priority.MEDIUM.level
        val recurrenceCode = (document.payload["recurrenceType"] as? Number)?.toInt() ?: RecurrenceType.NONE.code
        val effectiveUpdatedAt = overrideUpdatedAt ?: document.updatedAt
        return ToDo(
            id = existingId,
            title = todoTitle,
            description = (document.payload["description"] as? String) ?: "",
            isCompleted = (document.payload["isCompleted"] as? Boolean) ?: false,
            dueDate = (document.payload["dueDate"] as? Number)?.toLong(),
            tag = (document.payload["tag"] as? String) ?: "日常",
            color = (document.payload["color"] as? Number)?.toLong() ?: 0xFF2196F3L,
            createdAt = (document.payload["createdAt"] as? Number)?.toLong() ?: document.updatedAt,
            priority = Priority.fromLevel(priorityLevel),
            recurrenceType = RecurrenceType.fromCode(recurrenceCode),
            recurrenceDayOfWeek = (document.payload["recurrenceDayOfWeek"] as? Number)?.toInt(),
            recurrenceDayOfMonth = (document.payload["recurrenceDayOfMonth"] as? Number)?.toInt(),
            nextOccurrenceGenerated = (document.payload["nextOccurrenceGenerated"] as? Boolean) ?: false,
            subtasks = SubtaskCodec.fromPayload(document.payload["subtasks"]),
            syncId = document.syncId,
            updatedAt = effectiveUpdatedAt,
            syncStatus = syncStatus
        )
    }

    fun toDocument(reminder: Reminder, linkedToDoSyncId: String?): CloudSyncDocument = CloudSyncDocument(
        entityType = SyncEntityType.REMINDER,
        syncId = reminder.syncId,
        updatedAt = reminder.updatedAt,
        isDeleted = false,
        payload = mapOf(
            "title" to reminder.title,
            "message" to reminder.message,
            "triggerAt" to reminder.triggerAt,
            "tag" to reminder.tag,
            "color" to reminder.color,
            "isFired" to reminder.isFired,
            "createdAt" to reminder.createdAt,
            "linkedToDoSyncId" to linkedToDoSyncId,
            "recurrenceType" to reminder.recurrenceType.code,
            "lunarMonth" to reminder.lunarMonth,
            "lunarDay" to reminder.lunarDay,
            "lunarIsLeapMonth" to reminder.lunarIsLeapMonth
        )
    )

    fun toReminder(
        document: CloudSyncDocument,
        existingId: Int,
        todoSyncIdToId: Map<String, Int>,
        syncStatus: SyncStatus = SyncStatus.SYNCED,
        overrideUpdatedAt: Long? = null
    ): Reminder? {
        val triggerAt = (document.payload["triggerAt"] as? Number)?.toLong() ?: return null
        val linkedSyncId = document.payload["linkedToDoSyncId"] as? String
        val recurrenceCode = (document.payload["recurrenceType"] as? Number)?.toInt()
            ?: ReminderRecurrenceType.NONE.code
        val effectiveUpdatedAt = overrideUpdatedAt ?: document.updatedAt
        return Reminder(
            id = existingId,
            title = (document.payload["title"] as? String) ?: "",
            message = (document.payload["message"] as? String) ?: "",
            triggerAt = triggerAt,
            tag = (document.payload["tag"] as? String) ?: "提醒",
            color = (document.payload["color"] as? Number)?.toLong() ?: 0xFFFF9800L,
            isFired = (document.payload["isFired"] as? Boolean) ?: false,
            createdAt = (document.payload["createdAt"] as? Number)?.toLong() ?: document.updatedAt,
            linkedToDoId = linkedSyncId?.let { todoSyncIdToId[it] },
            recurrenceType = ReminderRecurrenceType.fromCode(recurrenceCode),
            lunarMonth = (document.payload["lunarMonth"] as? Number)?.toInt(),
            lunarDay = (document.payload["lunarDay"] as? Number)?.toInt(),
            lunarIsLeapMonth = (document.payload["lunarIsLeapMonth"] as? Boolean) ?: false,
            syncId = document.syncId,
            updatedAt = effectiveUpdatedAt,
            syncStatus = syncStatus
        )
    }

    fun toDocument(timeBlock: TimeBlock): CloudSyncDocument = CloudSyncDocument(
        entityType = SyncEntityType.TIME_BLOCK,
        syncId = timeBlock.syncId,
        updatedAt = timeBlock.updatedAt,
        isDeleted = false,
        payload = mapOf(
            "date" to timeBlock.date,
            "startTime" to timeBlock.startTime,
            "endTime" to timeBlock.endTime,
            "title" to timeBlock.title,
            "description" to timeBlock.description,
            "isCompleted" to timeBlock.isCompleted,
            "tag" to timeBlock.tag,
            "color" to timeBlock.color
        )
    )

    fun toTimeBlock(
        document: CloudSyncDocument,
        existingId: Int,
        syncStatus: SyncStatus = SyncStatus.SYNCED,
        overrideUpdatedAt: Long? = null
    ): TimeBlock? {
        val blockDate = (document.payload["date"] as? Number)?.toLong() ?: return null
        val blockTitle = (document.payload["title"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val effectiveUpdatedAt = overrideUpdatedAt ?: document.updatedAt
        return TimeBlock(
            id = existingId,
            date = blockDate,
            startTime = (document.payload["startTime"] as? String) ?: "09:00",
            endTime = (document.payload["endTime"] as? String) ?: "10:00",
            title = blockTitle,
            description = (document.payload["description"] as? String) ?: "",
            isCompleted = (document.payload["isCompleted"] as? Boolean) ?: false,
            tag = (document.payload["tag"] as? String) ?: "工作",
            color = (document.payload["color"] as? Number)?.toLong() ?: 0xFF4CAF50L,
            syncId = document.syncId,
            updatedAt = effectiveUpdatedAt,
            syncStatus = syncStatus
        )
    }

    fun toDocument(record: PomodoroRecord): CloudSyncDocument = CloudSyncDocument(
        entityType = SyncEntityType.POMODORO,
        syncId = record.syncId,
        updatedAt = record.updatedAt,
        isDeleted = false,
        payload = mapOf(
            "timestamp" to record.timestamp,
            "durationMinutes" to record.durationMinutes,
            "taskTitle" to record.taskTitle,
            "date" to record.date
        )
    )

    fun toPomodoroRecord(
        document: CloudSyncDocument,
        existingId: Int,
        syncStatus: SyncStatus = SyncStatus.SYNCED,
        overrideUpdatedAt: Long? = null
    ): PomodoroRecord? {
        val recordDate = (document.payload["date"] as? Number)?.toLong() ?: return null
        val effectiveUpdatedAt = overrideUpdatedAt ?: document.updatedAt
        return PomodoroRecord(
            id = existingId,
            timestamp = (document.payload["timestamp"] as? Number)?.toLong() ?: document.updatedAt,
            durationMinutes = (document.payload["durationMinutes"] as? Number)?.toInt() ?: 25,
            taskTitle = (document.payload["taskTitle"] as? String) ?: "專注時段",
            date = recordDate,
            syncId = document.syncId,
            updatedAt = effectiveUpdatedAt,
            syncStatus = syncStatus
        )
    }
}
