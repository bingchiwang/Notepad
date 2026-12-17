package com.example.notepad.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 驗證 `data_extraction_rules.xml` 與 `backup_rules.xml` 維持嚴格白名單備份契約，
 * 避免日後誤將雲端同步憑證、進行中番茄鐘或舊裝置 `appWidgetId` 偏好納入系統自動備份。
 */
class BackupRulesContractTest {

    private val expectedAllowlist: Set<Pair<String, String>> = setOf(
        "database" to ".",
        "file" to "note_images",
        "file" to "datastore/theme_preferences.preferences_pb",
        "file" to "datastore/notification_preferences.preferences_pb",
        "file" to "datastore/note_draft_preferences.preferences_pb",
        "file" to "datastore/timetable_preferences.preferences_pb",
        "sharedpref" to "dayflow_timetable_reminder_prefs.xml"
    )

    private val forbiddenPaths: Set<String> = setOf(
        "datastore/cloud_sync_preferences.preferences_pb",
        "cloud_sync_preferences.preferences_pb",
        "dayflow_pomodoro_prefs.xml",
        "calendar_widget_prefs.xml",
        "quick_note_widget_prefs.xml",
        "timetable_widget_prefs.xml",
        "dayflow_widget_appearance_prefs.xml"
    )

    private fun locateXml(fileName: String): File {
        val candidates = listOf(
            File("src/main/res/xml/$fileName"),
            File("app/src/main/res/xml/$fileName")
        )
        return candidates.firstOrNull { it.exists() && it.isFile }
            ?: error("找不到備份規則 XML：$fileName")
    }

    private fun parseIncludes(parent: Element): Set<Pair<String, String>> {
        val result = linkedSetOf<Pair<String, String>>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            if (node.tagName == "include") {
                result.add(node.getAttribute("domain") to node.getAttribute("path"))
            }
        }
        return result
    }

    private fun countTag(parent: Element, tagName: String): Int {
        var count = 0
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            if (node.tagName == tagName) count += 1
        }
        return count
    }

    @Test
    fun `data_extraction_rules and backup_rules enforce identical strict allowlist`() {
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()

        val extractionDoc = builder.parse(locateXml("data_extraction_rules.xml"))
        val cloudNodes = extractionDoc.getElementsByTagName("cloud-backup")
        val transferNodes = extractionDoc.getElementsByTagName("device-transfer")
        assertEquals(1, cloudNodes.length)
        assertEquals(1, transferNodes.length)

        val cloudBackup = cloudNodes.item(0) as Element
        val deviceTransfer = transferNodes.item(0) as Element
        assertEquals("true", cloudBackup.getAttribute("disableIfNoEncryptionCapabilities"))

        val legacyDoc = builder.parse(locateXml("backup_rules.xml"))
        val fullBackup = legacyDoc.documentElement
        assertEquals("full-backup-content", fullBackup.tagName)

        listOf(cloudBackup, deviceTransfer, fullBackup).forEach { section ->
            val includes = parseIncludes(section)
            assertEquals("區段 <${section.tagName}> 白名單不一致", expectedAllowlist, includes)
            assertEquals("嚴格白名單模式不應混用 <exclude>", 0, countTag(section, "exclude"))
        }
    }

    @Test
    fun `backup rules exclude wildcards on file or sharedpref and omit sensitive or device-bound files`() {
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val extractionDoc = builder.parse(locateXml("data_extraction_rules.xml"))
        val legacyDoc = builder.parse(locateXml("backup_rules.xml"))

        val sections = listOf(
            extractionDoc.getElementsByTagName("cloud-backup").item(0) as Element,
            extractionDoc.getElementsByTagName("device-transfer").item(0) as Element,
            legacyDoc.documentElement
        )

        sections.forEach { section ->
            val includes = parseIncludes(section)
            assertFalse("不得整包包含 file/.", ("file" to ".") in includes)
            assertFalse("不得整包包含 sharedpref/.", ("sharedpref" to ".") in includes)
            assertFalse("不得整包包含 root/.", ("root" to ".") in includes)
            val includedPaths = includes.map { it.second }.toSet()
            forbiddenPaths.forEach { forbidden ->
                assertFalse("不應包含敏感或裝置專屬檔案：$forbidden", forbidden in includedPaths)
                assertTrue(
                    "不應以子路徑含括 $forbidden",
                    includedPaths.none { it == forbidden || forbidden.startsWith("$it/") }
                )
            }
        }
    }
}
