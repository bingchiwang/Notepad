package com.example.notepad.data.local.entity

/**
 * 待辦事項列表排序方式
 */
enum class ToDoSortOrder(val label: String) {
    PRIORITY("優先級"),
    DUE_DATE("到期日"),
    CREATED_AT("建立時間");

    companion object {
        fun fromName(name: String?): ToDoSortOrder {
            if (name.isNullOrBlank()) return PRIORITY
            return entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) } ?: PRIORITY
        }
    }
}

/**
 * 待辦事項頁內關鍵字搜尋、標籤萃取／篩選與排序純業務邏輯（供 `TaskScreen` 與單元測試共用）
 */
object ToDoFilterAndSortLogic {

    private val WHITESPACE_REGEX = Regex("\\s+")

    /**
     * 萃取所有待辦之非空白標籤（去除前後空白與重複，依使用次數降冪、名稱升冪排序）
     */
    fun extractAvailableTags(toDos: List<ToDo>): List<String> {
        val counts = LinkedHashMap<String, Int>()
        toDos.forEach { toDo ->
            val normalized = toDo.tag.trim()
            if (normalized.isNotEmpty()) {
                counts[normalized] = (counts[normalized] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
    }

    /**
     * 依空白分隔多關鍵字（比對標題、描述、標籤與子任務標題）、優先級、標籤篩選後套用指定排序
     */
    fun filterAndSort(
        toDos: List<ToDo>,
        searchQuery: String = "",
        priorityFilter: Priority? = null,
        tagFilter: String? = null,
        sortOrder: ToDoSortOrder = ToDoSortOrder.PRIORITY
    ): List<ToDo> {
        val keywords = searchQuery.trim()
            .takeIf { it.isNotEmpty() }
            ?.split(WHITESPACE_REGEX)
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        val normalizedTagFilter = tagFilter?.trim()?.takeIf { it.isNotEmpty() }

        return toDos
            .asSequence()
            .filter { toDo -> priorityFilter == null || toDo.priority == priorityFilter }
            .filter { toDo -> normalizedTagFilter == null || toDo.tag.trim() == normalizedTagFilter }
            .filter { toDo -> matchesAllKeywords(toDo, keywords) }
            .sortedWith(comparatorFor(sortOrder))
            .toList()
    }

    private fun matchesAllKeywords(toDo: ToDo, keywords: List<String>): Boolean {
        if (keywords.isEmpty()) return true
        return keywords.all { keyword ->
            toDo.title.contains(keyword, ignoreCase = true) ||
                toDo.description.contains(keyword, ignoreCase = true) ||
                toDo.tag.contains(keyword, ignoreCase = true) ||
                toDo.subtasks.any { it.title.contains(keyword, ignoreCase = true) }
        }
    }

    private fun comparatorFor(sortOrder: ToDoSortOrder): Comparator<ToDo> {
        return when (sortOrder) {
            ToDoSortOrder.PRIORITY -> compareBy<ToDo> { it.isCompleted }
                .thenByDescending { it.priority.level }
                .thenBy { it.dueDate ?: Long.MAX_VALUE }
                .thenByDescending { it.createdAt }
                .thenByDescending { it.id }

            ToDoSortOrder.DUE_DATE -> compareBy<ToDo> { it.isCompleted }
                .thenBy { it.dueDate ?: Long.MAX_VALUE }
                .thenByDescending { it.priority.level }
                .thenByDescending { it.createdAt }
                .thenByDescending { it.id }

            ToDoSortOrder.CREATED_AT -> compareBy<ToDo> { it.isCompleted }
                .thenByDescending { it.createdAt }
                .thenByDescending { it.priority.level }
                .thenBy { it.dueDate ?: Long.MAX_VALUE }
                .thenByDescending { it.id }
        }
    }
}
