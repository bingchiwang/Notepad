package com.example.notepad.data.local

import androidx.room.TypeConverter
import com.example.notepad.data.local.entity.NoteAttachmentLogic
import com.example.notepad.data.local.entity.Priority
import com.example.notepad.data.local.entity.RecurrenceType
import com.example.notepad.data.local.entity.ReminderRecurrenceType
import com.example.notepad.data.local.entity.Subtask
import com.example.notepad.data.local.entity.SubtaskCodec
import com.example.notepad.data.local.entity.SyncEntityType
import com.example.notepad.data.local.entity.SyncStatus

/**
 * Room 資料庫型別轉換器，負責列舉與基本型別之間的雙向轉換
 */
class DatabaseConverters {

    /**
     * 將待辦優先級轉為資料庫整數欄位（高=3, 中=2, 低=1），支援 SQL 排序
     */
    @TypeConverter
    fun fromPriority(priority: Priority): Int {
        return priority.level
    }

    /**
     * 將資料庫整數值還原為待辦優先級列舉
     */
    @TypeConverter
    fun toPriority(level: Int): Priority {
        return Priority.fromLevel(level)
    }

    @TypeConverter
    fun fromSyncStatus(status: SyncStatus): Int {
        return status.code
    }

    @TypeConverter
    fun toSyncStatus(code: Int): SyncStatus {
        return SyncStatus.fromCode(code)
    }

    @TypeConverter
    fun fromSyncEntityType(type: SyncEntityType): String {
        return type.value
    }

    @TypeConverter
    fun toSyncEntityType(value: String): SyncEntityType {
        return SyncEntityType.fromValue(value) ?: SyncEntityType.NOTE
    }

    /**
     * 將待辦重複週期列舉轉為資料庫整數欄位
     */
    @TypeConverter
    fun fromRecurrenceType(type: RecurrenceType): Int {
        return type.code
    }

    /**
     * 將資料庫整數值還原為待辦重複週期列舉
     */
    @TypeConverter
    fun toRecurrenceType(code: Int): RecurrenceType {
        return RecurrenceType.fromCode(code)
    }

    /**
     * 將獨立提醒重複週期列舉轉為資料庫整數欄位
     */
    @TypeConverter
    fun fromReminderRecurrenceType(type: ReminderRecurrenceType): Int {
        return type.code
    }

    /**
     * 將資料庫整數值還原為獨立提醒重複週期列舉
     */
    @TypeConverter
    fun toReminderRecurrenceType(code: Int): ReminderRecurrenceType {
        return ReminderRecurrenceType.fromCode(code)
    }

    /**
     * 將待辦子任務清單序列化為 JSON 字串儲存於 Room
     */
    @TypeConverter
    fun fromSubtasks(subtasks: List<Subtask>): String {
        return SubtaskCodec.encodeToJson(subtasks)
    }

    /**
     * 將資料庫 JSON 字串反序列化還原為待辦子任務清單
     */
    @TypeConverter
    fun toSubtasks(raw: String?): List<Subtask> {
        return SubtaskCodec.decodeFromJson(raw)
    }

    /**
     * 將記事圖片附件路徑清單序列化為 JSON 字串儲存於 Room
     */
    @TypeConverter
    fun fromStringList(paths: List<String>): String {
        return NoteAttachmentLogic.encodePathsToJson(paths)
    }

    /**
     * 將資料庫 JSON 字串反序列化還原為記事圖片附件路徑清單
     */
    @TypeConverter
    fun toStringList(raw: String?): List<String> {
        return NoteAttachmentLogic.decodePathsFromJson(raw)
    }
}
