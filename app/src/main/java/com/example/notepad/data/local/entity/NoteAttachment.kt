package com.example.notepad.data.local.entity

import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import okio.Buffer
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 記事圖片附件與語音快記文字插入核心純邏輯（支援完整單元測試且 R8 安全）
 */
object NoteAttachmentLogic {

    /** 單篇記事最多可附加圖片張數 */
    const val MAX_ATTACHMENTS_PER_NOTE = 9

    /** 本機壓縮圖片最長邊上限（像素） */
    const val MAX_IMAGE_LONG_EDGE_PX = 1600

    /** JPEG 壓縮品質（0..100） */
    const val JPEG_QUALITY = 84

    /**
     * 計算等比例縮放後的目標尺寸：
     * - 寬高皆小於等於 [maxLongEdge] 時維持原尺寸（不放大失真）
     * - 任一邊超過 [maxLongEdge] 時依長邊等比縮小並保證至少 1px
     */
    fun computeScaledDimensions(
        width: Int,
        height: Int,
        maxLongEdge: Int = MAX_IMAGE_LONG_EDGE_PX
    ): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 1 to 1
        val limit = maxLongEdge.coerceAtLeast(1)
        val currentLongEdge = max(width, height)
        if (currentLongEdge <= limit) return width to height

        val scale = limit.toDouble() / currentLongEdge.toDouble()
        val targetWidth = (width * scale).roundToInt().coerceAtLeast(1)
        val targetHeight = (height * scale).roundToInt().coerceAtLeast(1)
        return targetWidth to targetHeight
    }

    /**
     * 正規化圖片路徑清單：去除空白項目、依原本順序去重，並套用單篇數量上限
     */
    fun normalizeAttachmentPaths(
        paths: List<String>,
        maxCount: Int = MAX_ATTACHMENTS_PER_NOTE
    ): List<String> {
        return paths.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(maxCount.coerceAtLeast(0))
            .toList()
    }

    /**
     * 比對舊清單與新清單，找出已被移除、可安全清理之本機圖片路徑
     */
    fun findOrphanedPaths(previousPaths: List<String>, currentPaths: List<String>): List<String> {
        val currentSet = currentPaths.toSet()
        return previousPaths.filter { it.isNotBlank() && it !in currentSet }
    }

    /**
     * 將圖片路徑清單以 Moshi 顯式 [JsonWriter] 序列化為 JSON 字串（R8 安全）
     */
    fun encodePathsToJson(paths: List<String>): String {
        val clean = normalizeAttachmentPaths(paths)
        if (clean.isEmpty()) return "[]"
        val buffer = Buffer()
        JsonWriter.of(buffer).use { writer ->
            writer.beginArray()
            clean.forEach { path -> writer.value(path) }
            writer.endArray()
        }
        return buffer.readUtf8()
    }

    /**
     * 從 JSON 字串反序列化為圖片路徑清單；格式異常或空白時安全回傳空清單
     */
    fun decodePathsFromJson(rawJson: String?): List<String> {
        if (rawJson.isNullOrBlank() || rawJson == "[]") return emptyList()
        return try {
            val result = mutableListOf<String>()
            val buffer = Buffer().writeUtf8(rawJson)
            JsonReader.of(buffer).use { reader ->
                if (reader.peek() != JsonReader.Token.BEGIN_ARRAY) return emptyList()
                reader.beginArray()
                while (reader.hasNext()) {
                    if (reader.peek() == JsonReader.Token.STRING) {
                        val value = reader.nextString().trim()
                        if (value.isNotEmpty()) result.add(value)
                    } else {
                        reader.skipValue()
                    }
                }
                reader.endArray()
            }
            normalizeAttachmentPaths(result)
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * 將語音辨識文字插入至記事內文指定游標位置（或取代選取範圍），並回傳 `(更新後全文, 新游標位置)`。
     * - 空白辨識結果維持原文不變
     * - 若前文以英數字結尾且辨識文字以英數字開頭，自動補上單一空白避免黏字
     */
    fun insertVoiceTranscript(
        content: String,
        selectionStart: Int,
        selectionEnd: Int,
        transcript: String
    ): Pair<String, Int> {
        val cleanTranscript = transcript.trim()
        val safeStart = minOf(selectionStart, selectionEnd).coerceIn(0, content.length)
        val safeEnd = maxOf(selectionStart, selectionEnd).coerceIn(0, content.length)
        if (cleanTranscript.isEmpty()) return content to safeEnd

        val before = content.substring(0, safeStart)
        val after = content.substring(safeEnd)
        val needsLeadingSpace = before.isNotEmpty() &&
            before.last().isAsciiWordChar() &&
            cleanTranscript.first().isAsciiWordChar()
        val needsTrailingSpace = after.isNotEmpty() &&
            cleanTranscript.last().isAsciiWordChar() &&
            after.first().isAsciiWordChar()

        val inserted = buildString {
            if (needsLeadingSpace) append(' ')
            append(cleanTranscript)
            if (needsTrailingSpace) append(' ')
        }
        val updated = before + inserted + after
        val newCursor = before.length + (if (needsLeadingSpace) 1 else 0) + cleanTranscript.length
        return updated to newCursor
    }

    private fun Char.isAsciiWordChar(): Boolean {
        return this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'
    }
}
