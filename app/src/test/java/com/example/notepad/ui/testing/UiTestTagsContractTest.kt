package com.example.notepad.ui.testing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * UI 測試標記、無障礙語意與大檔拆分架構維護契約測試（純 JVM 執行）
 *
 * 確保：
 * 1. [UiTestTags] 全部常數皆唯一、非空、完整收錄於 [UiTestTags.ALL_TAGS]，且實際掛載於主程式 UI。
 * 2. 核心模組拆分檔案（課表 3 檔、記事 2 檔、雲端同步 2 檔）維持健康行數上限不回漲。
 * 3. `androidTest` Compose UI 測試檔案完整存在且涵蓋核心互動流程。
 */
class UiTestTagsContractTest {

    private fun locateAppSrcDir(): File {
        val candidates = listOf(
            File("src"),
            File("app/src")
        )
        return candidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("找不到 app/src 目錄")
    }

    @Test
    fun `UiTestTags全部常數唯一非空且均已實際掛載於主程式UI`() {
        val srcDir = locateAppSrcDir()
        val tagsFile = File(srcDir, "main/java/com/example/notepad/ui/testing/UiTestTags.kt")
        assertTrue("找不到 UiTestTags.kt", tagsFile.exists())

        val constRegex = Regex("""const\s+val\s+([A-Z0-9_]+)\s*=\s*"([^"]+)"""")
        val declaredConsts = constRegex.findAll(tagsFile.readText())
            .map { it.groupValues[1] to it.groupValues[2] }
            .toList()

        assertTrue("UiTestTags 應至少宣告 25 個核心測試標記", declaredConsts.size >= 25)
        assertEquals(
            "ALL_TAGS 數量應與宣告之 const val 完全一致",
            declaredConsts.size,
            UiTestTags.ALL_TAGS.size
        )
        assertEquals(
            "UiTestTags 值不得重複",
            UiTestTags.ALL_TAGS.size,
            UiTestTags.ALL_TAGS.toSet().size
        )
        assertTrue(
            "UiTestTags 值不得為空白",
            UiTestTags.ALL_TAGS.all { it.isNotBlank() }
        )

        val uiRoot = File(srcDir, "main/java/com/example/notepad/ui")
        val uiSourceText = uiRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "UiTestTags.kt" }
            .joinToString("\n") { it.readText() }

        val unusedConstNames = declaredConsts
            .map { it.first }
            .filterNot { constName -> "UiTestTags.$constName" in uiSourceText }

        assertTrue(
            "發現尚未掛載於 UI 的死標籤：$unusedConstNames",
            unusedConstNames.isEmpty()
        )
        assertTrue(
            "主程式 UI 應已補齊無障礙 semantics 宣告",
            ".semantics" in uiSourceText
        )
    }

    @Test
    fun `核心模組拆分結構與單檔行數健康度契約`() {
        val srcDir = locateAppSrcDir()
        val mainJava = File(srcDir, "main/java/com/example/notepad")

        val expectedSplitFiles = mapOf(
            "data/local/entity/TimetableModels.kt" to 200,
            "data/local/entity/TimetableLogic.kt" to 850,
            "data/local/entity/TimetableCodec.kt" to 600,
            "data/sync/CloudSyncManager.kt" to 550,
            "data/sync/CloudSyncEntityMerger.kt" to 850,
            "ui/screens/NotesScreen.kt" to 1100,
            "ui/screens/NotesScreenComponents.kt" to 950
        )

        expectedSplitFiles.forEach { (relPath, maxLines) ->
            val file = File(mainJava, relPath)
            assertTrue("拆分檔案不存在：$relPath", file.exists())
            val lineCount = file.readLines().size
            assertTrue(
                "$relPath 行數為 $lineCount，已超過架構維護上限 $maxLines 行",
                lineCount <= maxLines
            )
        }

        val oversizedFiles = mainJava.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .map { it.relativeTo(mainJava).path.replace("\\", "/") to it.readLines().size }
            .filter { (_, lines) -> lines > 1400 }
            .toList()

        assertTrue(
            "全專案主程式碼不應再有超過 1,400 行之巨型單檔：$oversizedFiles",
            oversizedFiles.isEmpty()
        )
    }

    @Test
    fun `ComposeUI測試檔完整存在且涵蓋核心互動流程`() {
        val srcDir = locateAppSrcDir()
        val androidUiTests = listOf(
            File(srcDir, "androidTest/java/com/example/notepad/ui/CoreDialogsComposeUiTest.kt"),
            File(srcDir, "androidTest/java/com/example/notepad/ui/TimetableAndNotesComposeUiTest.kt")
        )

        androidUiTests.forEach { testFile ->
            assertTrue("找不到 Compose UI 測試檔：${testFile.name}", testFile.exists())
            val content = testFile.readText()
            assertTrue("${testFile.name} 應使用 createComposeRule()", "createComposeRule()" in content)
            assertTrue("${testFile.name} 應引用 UiTestTags", "UiTestTags." in content)
        }
    }
}
