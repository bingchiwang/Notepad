package com.example.notepad.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.notepad.data.local.entity.Reminder
import kotlinx.coroutines.flow.Flow

/**
 * 提醒事項資料存取介面（規範 4.4：支援關聯待辦查詢、觸發標記與雲端同步狀態追蹤）
 */
@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY isFired ASC, triggerAt ASC")
    fun getAllReminders(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE triggerAt >= :startMillis AND triggerAt <= :endMillis ORDER BY triggerAt ASC")
    fun getRemindersByDate(startMillis: Long, endMillis: Long): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    fun getReminderById(id: Int): Flow<Reminder?>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getReminderByIdOnce(id: Int): Reminder?

    /**
     * 取得特定任務尚未觸發的關聯提醒，用於任務完成時取消對應通知排程（規範 4.4）
     */
    @Query("SELECT * FROM reminders WHERE linkedToDoId = :toDoId AND isFired = 0")
    suspend fun getPendingRemindersByToDoId(toDoId: Int): List<Reminder>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminder(reminder: Reminder): Long

    @Update
    suspend fun updateReminder(reminder: Reminder)

    @Delete
    suspend fun deleteReminder(reminder: Reminder)

    @Query("UPDATE reminders SET isFired = 1, updatedAt = :updatedAt, syncStatus = 1 WHERE id = :id")
    suspend fun markAsFired(id: Int, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM reminders")
    suspend fun getAllRemindersOnce(): List<Reminder>

    /**
     * 撈取所有尚未觸發且觸發時間晚於目前時間的未來提醒（用於開機或 App 更新後重新排程，遵循規範 3.4）
     */
    @Query("SELECT * FROM reminders WHERE isFired = 0 AND triggerAt > :currentTimeMillis ORDER BY triggerAt ASC")
    suspend fun getUpcomingUnfiredRemindersOnce(currentTimeMillis: Long = System.currentTimeMillis()): List<Reminder>

    @Query("SELECT * FROM reminders WHERE syncId = :syncId LIMIT 1")
    suspend fun getReminderBySyncIdOnce(syncId: String): Reminder?

    @Query("SELECT COUNT(*) FROM reminders WHERE syncStatus = 1")
    fun observePendingCount(): Flow<Int>

    @Query("UPDATE reminders SET syncStatus = 0 WHERE syncId = :syncId")
    suspend fun markAsSynced(syncId: String)

    @Query("DELETE FROM reminders WHERE syncId = :syncId")
    suspend fun deleteBySyncId(syncId: String)
}
