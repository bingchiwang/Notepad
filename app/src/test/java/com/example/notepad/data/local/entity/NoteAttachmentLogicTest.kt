package com.example.notepad.data.local.entity

import com.example.notepad.data.local.DatabaseConverters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 記事圖片附件縮放／編解碼／孤兒檔清理與語音辨識文字插入單元測試
 */
class NoteAttachmentLogicTest {

    @Test
    fun `computeScaledDimensions preserves aspect ratio and avoids upscaling`() {
        // 小圖不放大
        assertEquals(800 to 600, NoteAttachmentLogic.computeScaledDimensions(800, 600, 1600))
        // 橫向大圖等比縮放
        assertEquals(1600 to 1200, NoteAttachmentLogic.computeScaledDimensions(4000, 3000, 1600))
        // 直向大圖等比縮放
        assertEquals(900 to 1600, NoteAttachmentLogic.computeScaledDimensions(1800, 3200, 1600))
        // 異常尺寸防護
        assertEquals(1 to 1, NoteAttachmentLogic.computeScaledDimensions(0, -10, 1600))
    }

    @Test
    fun `normalizeAttachmentPaths trims deduplicates and enforces max limit`() {
        val raw = listOf("  /a/1.jpg ", "", "   ", "/a/2.jpg", "/a/1.jpg", "/a/3.jpg", "/a/4.jpg")
        val normalized = NoteAttachmentLogic.normalizeAttachmentPaths(raw, maxCount = 3)
        assertEquals(listOf("/a/1.jpg", "/a/2.jpg", "/a/3.jpg"), normalized)
    }

    @Test
    fun `findOrphanedPaths detects only removed local image paths`() {
        val previous = listOf("/img/1.jpg", "/img/2.jpg", "/img/3.jpg")
        val current = listOf("/img/2.jpg", "/img/4.jpg")
        assertEquals(listOf("/img/1.jpg", "/img/3.jpg"), NoteAttachmentLogic.findOrphanedPaths(previous, current))
    }

    @Test
    fun `DatabaseConverters round-trip imagePaths JSON safely and handle malformed input`() {
        val converters = DatabaseConverters()
        val paths = listOf("/data/user/0/app/files/note_images/a.jpg", "/data/user/0/app/files/note_images/b \"1\".jpg")
        val encoded = converters.fromStringList(paths)
        assertEquals(paths, converters.toStringList(encoded))

        assertTrue(converters.toStringList(null).isEmpty())
        assertTrue(converters.toStringList("").isEmpty())
        assertTrue(converters.toStringList("not-json").isEmpty())
    }

    @Test
    fun `insertVoiceTranscript inserts at cursor replaces selection and spaces ASCII words`() {
        // 繁體中文直接於游標處插入
        val (zhText, zhCursor) = NoteAttachmentLogic.insertVoiceTranscript(
            content = "明天要買牛奶",
            selectionStart = 4,
            selectionEnd = 4,
            transcript = "麵包和"
        )
        assertEquals("明天要買麵包和牛奶", zhText)
        assertEquals(7, zhCursor)

        // 取代選取區間
        val (replaced, replacedCursor) = NoteAttachmentLogic.insertVoiceTranscript(
            content = "待辦：舊內容完成",
            selectionStart = 3,
            selectionEnd = 6,
            transcript = "開會簡報"
        )
        assertEquals("待辦：開會簡報完成", replaced)
        assertEquals(7, replacedCursor)

        // 英文單字間自動補單一空白避免黏字
        val (enText, enCursor) = NoteAttachmentLogic.insertVoiceTranscript(
            content = "HelloWorld",
            selectionStart = 5,
            selectionEnd = 5,
            transcript = "Compose"
        )
        assertEquals("Hello Compose World", enText)
        assertEquals(13, enCursor)

        // 空白語音結果不更動原文
        val (unchanged, cursor) = NoteAttachmentLogic.insertVoiceTranscript("測試", 2, 2, "   ")
        assertEquals("測試", unchanged)
        assertEquals(2, cursor)
    }
}
