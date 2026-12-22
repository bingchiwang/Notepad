package com.example.notepad.search

import com.example.notepad.data.local.entity.Note
import com.example.notepad.data.local.entity.Reminder
import com.example.notepad.data.local.entity.TimeBlock
import com.example.notepad.data.local.entity.TimetableState
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.data.repository.NoteEditorLogic

/**
 * 跨模組全域搜尋範圍篩選
 */
enum class GlobalSearchScope(val label: String) {
    ALL("全部"),
    NOTE("記事"),
    TODO("待辦"),
    REMINDER("提醒"),
    TIMETABLE("課表"),
    SCHEDULE("行程")
}

/**
 * 跨模組全域搜尋結果項目
 */
data class GlobalSearchResult(
    val scope: GlobalSearchScope,
    val stableKey: String,
    val title: String,
    val snippet: String,
    val badge: String,
    val score: Int,
    val sortTimeMillis: Long,
    val noteId: Int? = null,
    val todoId: Int? = null
)

/**
 * 跨模組全域搜尋純邏輯（涵蓋記事、待辦與子任務、提醒、多學期課表與時間規劃，無 Android 依賴）
 */
object GlobalSearchLogic {

    const val MAX_RESULTS = 60

    private val DAY_LABELS = mapOf(
        1 to "週一",
        2 to "週二",
        3 to "週三",
        4 to "週四",
        5 to "週五"
    )

    fun search(
        query: String,
        scope: GlobalSearchScope = GlobalSearchScope.ALL,
        notes: List<Note> = emptyList(),
        todos: List<ToDo> = emptyList(),
        reminders: List<Reminder> = emptyList(),
        timetableState: TimetableState? = null,
        timeBlocks: List<TimeBlock> = emptyList(),
        maxResults: Int = MAX_RESULTS
    ): List<GlobalSearchResult> {
        val tokens = query.trim()
            .lowercase()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .distinct()
        if (tokens.isEmpty()) return emptyList()

        val results = mutableListOf<GlobalSearchResult>()

        fun scoreMatch(title: String, secondaryFields: List<String>): Int? {
            val lowerTitle = title.lowercase()
            val lowerSecondary = secondaryFields.map { it.lowercase() }
            val allFields = listOf(lowerTitle) + lowerSecondary
            if (tokens.any { token -> allFields.none { it.contains(token) } }) return null
            var score = 10
            if (lowerTitle == tokens.joinToString(" ")) score += 50
            tokens.forEach { token ->
                if (lowerTitle.contains(token)) score += 20 else score += 5
            }
            return score
        }

        if (scope == GlobalSearchScope.ALL || scope == GlobalSearchScope.NOTE) {
            notes.asSequence()
                .filter { !it.isTrashed }
                .forEach { note ->
                    val displayTitle = note.title.trim().ifEmpty { "無標題記事" }
                    val plainContent = NoteEditorLogic.toPlainPreviewText(note.content)
                    val score = scoreMatch(note.title, listOf(note.content, plainContent)) ?: return@forEach
                    val snippet = buildSnippet(plainContent, tokens)
                    results += GlobalSearchResult(
                        scope = GlobalSearchScope.NOTE,
                        stableKey = "note_${note.id}",
                        title = displayTitle,
                        snippet = snippet.ifEmpty { "（無內文）" },
                        badge = if (note.isPinned) "釘選記事" else "記事",
                        score = score + if (note.isPinned) 2 else 0,
                        sortTimeMillis = note.updatedAt,
                        noteId = note.id
                    )
                }
        }

        if (scope == GlobalSearchScope.ALL || scope == GlobalSearchScope.TODO) {
            todos.forEach { todo ->
                val subtaskTitles = todo.subtasks.map { it.title }
                val score = scoreMatch(todo.title, listOf(todo.description, todo.tag) + subtaskTitles) ?: return@forEach
                val matchedSubtask = subtaskTitles.firstOrNull { st ->
                    val lower = st.lowercase()
                    tokens.any { lower.contains(it) }
                }
                val snippet = when {
                    matchedSubtask != null -> "子步驟：$matchedSubtask"
                    todo.description.isNotBlank() -> buildSnippet(todo.description, tokens)
                    else -> "標籤：${todo.tag}"
                }
                results += GlobalSearchResult(
                    scope = GlobalSearchScope.TODO,
                    stableKey = "todo_${todo.id}",
                    title = todo.title,
                    snippet = snippet,
                    badge = if (todo.isCompleted) "已完成待辦" else "待辦 · ${todo.priority.label}",
                    score = score,
                    sortTimeMillis = todo.dueDate ?: todo.updatedAt,
                    todoId = todo.id
                )
            }
        }

        if (scope == GlobalSearchScope.ALL || scope == GlobalSearchScope.REMINDER) {
            reminders.forEach { reminder ->
                val displayTitle = reminder.title.trim().ifEmpty { "未命名提醒" }
                val score = scoreMatch(reminder.title, listOf(reminder.message, reminder.tag)) ?: return@forEach
                val snippet = buildSnippet(reminder.message, tokens).ifEmpty { "標籤：${reminder.tag}" }
                results += GlobalSearchResult(
                    scope = GlobalSearchScope.REMINDER,
                    stableKey = "rem_${reminder.id}",
                    title = displayTitle,
                    snippet = snippet,
                    badge = if (reminder.isFired) "已觸發提醒" else "提醒",
                    score = score,
                    sortTimeMillis = reminder.triggerAt
                )
            }
        }

        if ((scope == GlobalSearchScope.ALL || scope == GlobalSearchScope.TIMETABLE) && timetableState != null) {
            val multiSemester = timetableState.semesters.size > 1
            timetableState.semesters.forEach { semester ->
                val seenCourseKeys = hashSetOf<String>()
                semester.courses.values
                    .sortedWith(compareBy({ it.dayOfWeek }, { it.periodIndex }))
                    .forEach { course ->
                        val dedupeKey = if (course.groupId.isNotBlank()) {
                            "${semester.id}_${course.groupId}"
                        } else {
                            "${semester.id}_${course.dayOfWeek}_${course.courseName}"
                        }
                        if (!seenCourseKeys.add(dedupeKey)) return@forEach
                        val score = scoreMatch(course.courseName, listOf(course.location, course.note, semester.name))
                            ?: return@forEach
                        val dayText = DAY_LABELS[course.dayOfWeek] ?: ""
                        val periodLabel = semester.periods.getOrNull(course.periodIndex)?.periodLabel.orEmpty()
                        val detailParts = buildList {
                            if (dayText.isNotEmpty()) add("$dayText 第$periodLabel 節".trim())
                            if (course.location.isNotBlank()) add(course.location)
                            if (course.note.isNotBlank()) add(course.note)
                        }
                        results += GlobalSearchResult(
                            scope = GlobalSearchScope.TIMETABLE,
                            stableKey = "tt_$dedupeKey",
                            title = course.courseName,
                            snippet = detailParts.joinToString(" · ").ifEmpty { semester.name },
                            badge = if (multiSemester) "課表 · ${semester.name}" else "課表",
                            score = score + if (semester.id == timetableState.activeSemesterId) 3 else 0,
                            sortTimeMillis = timetableState.updatedAt
                        )
                    }
            }
        }

        if (scope == GlobalSearchScope.ALL || scope == GlobalSearchScope.SCHEDULE) {
            timeBlocks.forEach { block ->
                val score = scoreMatch(block.title, listOf(block.description, block.tag, block.startTime, block.endTime))
                    ?: return@forEach
                val extra = buildSnippet(block.description, tokens)
                val snippet = buildString {
                    append("${block.startTime}–${block.endTime}")
                    if (extra.isNotEmpty()) append(" · $extra")
                }
                results += GlobalSearchResult(
                    scope = GlobalSearchScope.SCHEDULE,
                    stableKey = "tb_${block.id}",
                    title = block.title,
                    snippet = snippet,
                    badge = if (block.isCompleted) "已完成行程" else "行程",
                    score = score,
                    sortTimeMillis = block.date
                )
            }
        }

        return results
            .sortedWith(compareByDescending<GlobalSearchResult> { it.score }.thenByDescending { it.sortTimeMillis })
            .take(maxResults.coerceAtLeast(1))
    }

    private fun buildSnippet(raw: String, tokens: List<String>, maxLength: Int = 72): String {
        val singleLine = raw.replace(Regex("\\s+"), " ").trim()
        if (singleLine.isEmpty()) return ""
        val lower = singleLine.lowercase()
        val firstHit = tokens.mapNotNull { t -> lower.indexOf(t).takeIf { it >= 0 } }.minOrNull() ?: 0
        val start = (firstHit - 18).coerceAtLeast(0)
        val end = (start + maxLength).coerceAtMost(singleLine.length)
        val core = singleLine.substring(start, end)
        return buildString {
            if (start > 0) append("…")
            append(core)
            if (end < singleLine.length) append("…")
        }
    }
}
