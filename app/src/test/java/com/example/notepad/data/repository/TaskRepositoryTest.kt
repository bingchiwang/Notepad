package com.example.notepad.data.repository

import com.example.notepad.data.local.dao.PomodoroDao
import com.example.notepad.data.local.dao.ReminderDao
import com.example.notepad.data.local.dao.TimeBlockDao
import com.example.notepad.data.local.dao.ToDoDao
import com.example.notepad.data.local.entity.PomodoroRecord
import com.example.notepad.data.local.entity.Priority
import com.example.notepad.data.local.entity.RecurrenceType
import com.example.notepad.data.local.entity.Reminder
import com.example.notepad.data.local.entity.Subtask
import com.example.notepad.data.local.entity.SyncStatus
import com.example.notepad.data.local.entity.TimeBlock
import com.example.notepad.data.local.entity.ToDo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * TaskRepository 單元測試（驗證規範 4.2 待辦優先級、非空白檢核、狀態分離與提醒連動）
 */
class TaskRepositoryTest {

    private lateinit var repository: TaskRepository

    @Before
    fun setup() {
        repository = TaskRepository(
            toDoDao = FakeToDoDao(),
            reminderDao = FakeReminderDao(),
            timeBlockDao = FakeTimeBlockDao(),
            pomodoroDao = FakePomodoroDao()
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `reject blank task title on insertToDo`() = runTest {
        repository.insertToDo(ToDo(title = "   "))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `reject blank task title on updateToDo`() = runTest {
        repository.insertToDo(ToDo(title = "有效名稱"))
        val saved = repository.allToDos.first().first()
        repository.updateToDo(saved.copy(title = ""))
    }

    @Test
    fun `tasks sort by priority and completed tasks do not appear in activeToDos`() = runTest {
        repository.insertToDo(ToDo(title = "低優先", priority = Priority.LOW))
        repository.insertToDo(ToDo(title = "高優先", priority = Priority.HIGH))
        repository.insertToDo(ToDo(title = "中優先", priority = Priority.MEDIUM))

        val activeBefore = repository.activeToDos.first()
        assertEquals(listOf("高優先", "中優先", "低優先"), activeBefore.map { it.title })

        val highTask = activeBefore.first()
        repository.updateToDo(highTask.copy(isCompleted = true))

        val activeAfter = repository.activeToDos.first()
        val completedAfter = repository.completedToDos.first()
        assertEquals(listOf("中優先", "低優先"), activeAfter.map { it.title })
        assertEquals(listOf("高優先"), completedAfter.map { it.title })
    }

    @Test
    fun `getPendingRemindersByToDoId returns only unfired reminders for task`() = runTest {
        repository.insertReminder(
            Reminder(title = "待觸發提醒", triggerAt = 10_000L, linkedToDoId = 42, isFired = false)
        )
        repository.insertReminder(
            Reminder(title = "已觸發提醒", triggerAt = 5_000L, linkedToDoId = 42, isFired = true)
        )
        repository.insertReminder(
            Reminder(title = "其他任務提醒", triggerAt = 10_000L, linkedToDoId = 99, isFired = false)
        )

        val pending = repository.getPendingRemindersByToDoId(42)
        assertEquals(1, pending.size)
        assertEquals("待觸發提醒", pending.first().title)
        assertTrue(pending.none { it.isFired })
    }

    @Test
    fun `completing recurring task inserts next period occurrence once and preserves history`() = runTest {
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 23, 0, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val firstDue = cal.timeInMillis
        cal.add(java.util.Calendar.DAY_OF_YEAR, 7)
        val expectedSecondDue = cal.timeInMillis

        repository.insertToDo(
            ToDo(
                title = "每週一例會",
                dueDate = firstDue,
                priority = Priority.HIGH,
                recurrenceType = RecurrenceType.WEEKLY,
                recurrenceDayOfWeek = java.util.Calendar.MONDAY
            )
        )
        val initialSaved = repository.activeToDos.first().single()

        val generated = repository.completeToDoWithRecurrence(
            toDo = initialSaved,
            isCompleted = true,
            completedAtMillis = firstDue + 3_600_000L
        )
        assertEquals(expectedSecondDue, generated?.dueDate)

        val activeAfterFirst = repository.activeToDos.first()
        val completedAfterFirst = repository.completedToDos.first()
        assertEquals(1, activeAfterFirst.size)
        assertEquals("每週一例會", activeAfterFirst.single().title)
        assertEquals(expectedSecondDue, activeAfterFirst.single().dueDate)
        assertEquals(1, completedAfterFirst.size)
        assertTrue(completedAfterFirst.single().nextOccurrenceGenerated)

        // 若將已產生下期的歷史任務取消完成再重勾完成，不得重複產生第二份下期任務
        val markedCompleted = completedAfterFirst.single()
        repository.completeToDoWithRecurrence(toDo = markedCompleted, isCompleted = false)
        val unchecked = repository.activeToDos.first().first { it.id == markedCompleted.id }
        val duplicateCheck = repository.completeToDoWithRecurrence(toDo = unchecked, isCompleted = true)
        assertEquals(null, duplicateCheck)
        assertEquals(1, repository.activeToDos.first().size)
    }

    @Test
    fun `toggling all subtasks completed keeps parent task manual and recurring rollover resets subtasks`() = runTest {
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 1, 0, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val firstDue = cal.timeInMillis

        repository.insertToDo(
            ToDo(
                title = "每月報帳",
                dueDate = firstDue,
                recurrenceType = RecurrenceType.MONTHLY,
                recurrenceDayOfMonth = 1,
                subtasks = listOf(
                    Subtask(id = "sub-1", title = "整理發票", isCompleted = false),
                    Subtask(id = "sub-2", title = "送簽核", isCompleted = false)
                )
            )
        )

        var task = repository.activeToDos.first().single()
        repository.toggleSubtask(task, "sub-1")
        task = repository.activeToDos.first().single()
        repository.toggleSubtask(task, "sub-2")
        task = repository.activeToDos.first().single()

        // 全部子任務勾選完成後，主待辦仍維持未完成（保留手動結案）
        assertEquals(false, task.isCompleted)
        assertTrue(task.subtasks.all { it.isCompleted })

        // 手動勾選完成主待辦後，自動產生的下期任務應沿用步驟並全數重置為未完成
        val nextTask = repository.completeToDoWithRecurrence(task, isCompleted = true, completedAtMillis = firstDue + 1000L)
        assertTrue(nextTask != null)
        assertEquals(listOf("整理發票", "送簽核"), nextTask!!.subtasks.map { it.title })
        assertTrue(nextTask.subtasks.none { it.isCompleted })
    }
}

private class FakeToDoDao : ToDoDao {
    private val flow = MutableStateFlow<List<ToDo>>(emptyList())
    private var nextId = 1

    private fun sortToDos(list: List<ToDo>): List<ToDo> = list.sortedWith(
        compareBy<ToDo> { it.isCompleted }
            .thenByDescending { it.priority.level }
            .thenBy { it.dueDate ?: Long.MAX_VALUE }
            .thenByDescending { it.createdAt }
    )

    override fun getAllToDos(): Flow<List<ToDo>> = flow.map(::sortToDos)

    override fun getActiveToDos(): Flow<List<ToDo>> = flow.map { list ->
        sortToDos(list.filter { !it.isCompleted })
    }

    override fun getCompletedToDos(): Flow<List<ToDo>> = flow.map { list ->
        list.filter { it.isCompleted }.sortedByDescending { it.createdAt }
    }

    override fun getToDosByPriority(priority: Priority): Flow<List<ToDo>> = flow.map { list ->
        sortToDos(list.filter { it.priority == priority })
    }

    override fun getToDosByDate(date: Long): Flow<List<ToDo>> = flow.map { list ->
        sortToDos(list.filter { it.dueDate == date })
    }

    override fun getToDosByDateRange(startDate: Long, endDate: Long): Flow<List<ToDo>> = flow.map { list ->
        sortToDos(list.filter { it.dueDate != null && it.dueDate in startDate..endDate })
    }

    override fun getToDoById(id: Int): Flow<ToDo?> = flow.map { it.find { item -> item.id == id } }

    override suspend fun insertToDo(toDo: ToDo) {
        val id = if (toDo.id == 0) nextId++ else toDo.id
        flow.value = flow.value.filterNot { it.id == id } + toDo.copy(id = id)
    }

    override suspend fun updateToDo(toDo: ToDo) {
        flow.value = flow.value.map { if (it.id == toDo.id) toDo else it }
    }

    override suspend fun deleteToDo(toDo: ToDo) {
        flow.value = flow.value.filterNot { it.id == toDo.id }
    }

    override suspend fun getAllToDosOnce(): List<ToDo> = flow.value

    override suspend fun getToDoBySyncIdOnce(syncId: String): ToDo? =
        flow.value.find { it.syncId == syncId }

    override fun observePendingCount(): Flow<Int> =
        flow.map { list -> list.count { it.syncStatus == SyncStatus.PENDING_UPLOAD } }

    override suspend fun markAsSynced(syncId: String) {
        flow.value = flow.value.map {
            if (it.syncId == syncId) it.copy(syncStatus = SyncStatus.SYNCED) else it
        }
    }

    override suspend fun deleteBySyncId(syncId: String) {
        flow.value = flow.value.filterNot { it.syncId == syncId }
    }
}

private class FakeReminderDao : ReminderDao {
    private val flow = MutableStateFlow<List<Reminder>>(emptyList())
    private var nextId = 1

    override fun getAllReminders(): Flow<List<Reminder>> = flow

    override fun getRemindersByDate(startMillis: Long, endMillis: Long): Flow<List<Reminder>> =
        flow.map { it.filter { r -> r.triggerAt in startMillis..endMillis } }

    override fun getReminderById(id: Int): Flow<Reminder?> =
        flow.map { it.find { r -> r.id == id } }

    override suspend fun getReminderByIdOnce(id: Int): Reminder? =
        flow.value.find { it.id == id }

    override suspend fun getPendingRemindersByToDoId(toDoId: Int): List<Reminder> =
        flow.value.filter { it.linkedToDoId == toDoId && !it.isFired }

    override suspend fun insertReminder(reminder: Reminder): Long {
        val id = if (reminder.id == 0) nextId++ else reminder.id
        flow.value = flow.value.filterNot { it.id == id } + reminder.copy(id = id)
        return id.toLong()
    }

    override suspend fun updateReminder(reminder: Reminder) {
        flow.value = flow.value.map { if (it.id == reminder.id) reminder else it }
    }

    override suspend fun deleteReminder(reminder: Reminder) {
        flow.value = flow.value.filterNot { it.id == reminder.id }
    }

    override suspend fun markAsFired(id: Int, updatedAt: Long) {
        flow.value = flow.value.map {
            if (it.id == id) {
                it.copy(isFired = true, updatedAt = updatedAt, syncStatus = SyncStatus.PENDING_UPLOAD)
            } else {
                it
            }
        }
    }

    override suspend fun getAllRemindersOnce(): List<Reminder> = flow.value

    override suspend fun getUpcomingUnfiredRemindersOnce(currentTimeMillis: Long): List<Reminder> =
        flow.value
            .filter { !it.isFired && it.triggerAt > currentTimeMillis }
            .sortedBy { it.triggerAt }

    override suspend fun getReminderBySyncIdOnce(syncId: String): Reminder? =
        flow.value.find { it.syncId == syncId }

    override fun observePendingCount(): Flow<Int> =
        flow.map { list -> list.count { it.syncStatus == SyncStatus.PENDING_UPLOAD } }

    override suspend fun markAsSynced(syncId: String) {
        flow.value = flow.value.map {
            if (it.syncId == syncId) it.copy(syncStatus = SyncStatus.SYNCED) else it
        }
    }

    override suspend fun deleteBySyncId(syncId: String) {
        flow.value = flow.value.filterNot { it.syncId == syncId }
    }
}

private class FakeTimeBlockDao : TimeBlockDao {
    private val flow = MutableStateFlow<List<TimeBlock>>(emptyList())
    override fun getAllTimeBlocks(): Flow<List<TimeBlock>> = flow
    override fun getTimeBlocksByDate(date: Long): Flow<List<TimeBlock>> = flow
    override suspend fun insertTimeBlock(timeBlock: TimeBlock) {}
    override suspend fun updateTimeBlock(timeBlock: TimeBlock) {}
    override suspend fun deleteTimeBlock(timeBlock: TimeBlock) {}
    override suspend fun getAllTimeBlocksOnce(): List<TimeBlock> = flow.value
    override suspend fun getTimeBlockBySyncIdOnce(syncId: String): TimeBlock? =
        flow.value.find { it.syncId == syncId }
    override fun observePendingCount(): Flow<Int> =
        flow.map { list -> list.count { it.syncStatus == SyncStatus.PENDING_UPLOAD } }
    override suspend fun markAsSynced(syncId: String) {
        flow.value = flow.value.map {
            if (it.syncId == syncId) it.copy(syncStatus = SyncStatus.SYNCED) else it
        }
    }
    override suspend fun deleteBySyncId(syncId: String) {
        flow.value = flow.value.filterNot { it.syncId == syncId }
    }
}

private class FakePomodoroDao : PomodoroDao {
    private val flow = MutableStateFlow<List<PomodoroRecord>>(emptyList())
    override fun getTodayCount(date: Long): Flow<Int> = MutableStateFlow(0)
    override fun getRecordsByDate(date: Long): Flow<List<PomodoroRecord>> = flow
    override suspend fun insertRecord(record: PomodoroRecord) {}
    override suspend fun getAllRecordsOnce(): List<PomodoroRecord> = flow.value
    override fun observePendingCount(): Flow<Int> =
        flow.map { list -> list.count { it.syncStatus == SyncStatus.PENDING_UPLOAD } }
    override suspend fun markAsSynced(syncId: String) {
        flow.value = flow.value.map {
            if (it.syncId == syncId) it.copy(syncStatus = SyncStatus.SYNCED) else it
        }
    }
    override suspend fun deleteBySyncId(syncId: String) {
        flow.value = flow.value.filterNot { it.syncId == syncId }
    }
}
