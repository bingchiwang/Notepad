package com.example.notepad.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 驗證所有桌面小工具佈局與預覽 XML 嚴格遵守 Android `@RemoteView` 白名單規範，
 * 防止誤用 `<TableLayout>`、`<TableRow>`、`<View>` 等非 `@RemoteView` 元件造成系統小工具選單顯示「無法新增小工具」。
 */
class WidgetLayoutRemoteViewsContractTest {

    private val allowedRemoteViewTags: Set<String> = setOf(
        // RemoteViews 支援之容器與版面標籤
        "FrameLayout",
        "LinearLayout",
        "RelativeLayout",
        "GridLayout",
        "AdapterViewFlipper",
        "ListView",
        "GridView",
        "StackView",
        "ViewFlipper",
        "RadioGroup",
        "include",
        "merge",
        // RemoteViews 支援之基礎控制項
        "AnalogClock",
        "Button",
        "CheckBox",
        "Chronometer",
        "ImageButton",
        "ImageView",
        "ProgressBar",
        "RadioButton",
        "Switch",
        "TextClock",
        "TextView",
        "ViewStub"
    )

    private fun locateResDir(): File {
        val candidates = listOf(
            File("src/main/res"),
            File("app/src/main/res")
        )
        return candidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("找不到 app/src/main/res 目錄")
    }

    private fun collectElementTags(root: Element): List<String> {
        val tags = mutableListOf(root.tagName)
        val children = root.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            tags.addAll(collectElementTags(child))
        }
        return tags
    }

    @Test
    fun `所有小工具與預覽佈局僅使用RemoteViews白名單元件且預覽節點數未超限`() {
        val resDir = locateResDir()
        val layoutDirs = resDir.listFiles { file ->
            file.isDirectory && (file.name == "layout" || file.name.startsWith("layout-"))
        }.orEmpty()
        assertTrue("應至少存在 res/layout 目錄", layoutDirs.isNotEmpty())

        val widgetLayouts = layoutDirs
            .flatMap { dir ->
                dir.listFiles { f -> f.isFile && f.name.startsWith("widget_") && f.name.endsWith(".xml") }
                    .orEmpty()
                    .toList()
            }
            .sortedBy { it.name }

        assertTrue("應找到至少 10 個小工具佈局檔", widgetLayouts.size >= 10)

        val builder = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder()

        val violations = mutableListOf<String>()
        widgetLayouts.forEach { xmlFile ->
            val doc = builder.parse(xmlFile)
            val tags = collectElementTags(doc.documentElement)
            val disallowed = tags.filterNot { it in allowedRemoteViewTags }.distinct()
            if (disallowed.isNotEmpty()) {
                violations.add("${xmlFile.parentFile?.name}/${xmlFile.name}: 不支援的 RemoteViews 元件 $disallowed")
            }
            if (xmlFile.name.startsWith("widget_preview_layout_")) {
                assertTrue(
                    "${xmlFile.name} 節點數為 ${tags.size}，不得超過 80 以避免 TooManyViews 警告與預覽膨脹失敗",
                    tags.size <= 80
                )
            }
        }

        assertTrue(
            "發現違反 RemoteViews 白名單之小工具佈局：\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun `所有小工具Provider宣告之initialLayout與previewLayout均指向合法佈局`() {
        val resDir = locateResDir()
        val xmlDir = File(resDir, "xml")
        val layoutDir = File(resDir, "layout")
        val providerXmls = xmlDir.listFiles { f ->
            f.isFile && f.name.endsWith("_widget_info.xml")
        }.orEmpty().sortedBy { it.name }

        assertTrue("應找到所有桌面小工具 provider 設定檔（至少 5 個）", providerXmls.size >= 5)

        val androidNs = "http://schemas.android.com/apk/res/android"
        val builder = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder()

        providerXmls.forEach { providerFile ->
            val doc = builder.parse(providerFile)
            val root = doc.documentElement
            val initialLayout = root.getAttributeNS(androidNs, "initialLayout")
            val previewLayout = root.getAttributeNS(androidNs, "previewLayout")

            assertFalse("${providerFile.name} 缺少 android:initialLayout", initialLayout.isBlank())
            assertFalse("${providerFile.name} 缺少 android:previewLayout", previewLayout.isBlank())

            listOf("initialLayout" to initialLayout, "previewLayout" to previewLayout).forEach { (attr, ref) ->
                assertTrue("${providerFile.name} 的 $attr 應為 @layout/...（實際：$ref）", ref.startsWith("@layout/"))
                val targetName = ref.removePrefix("@layout/") + ".xml"
                val targetFile = File(layoutDir, targetName)
                assertTrue("${providerFile.name} 的 $attr 指向不存在的檔案：$targetName", targetFile.exists())

                val layoutDoc = builder.parse(targetFile)
                val tags = collectElementTags(layoutDoc.documentElement)
                val disallowed = tags.filterNot { it in allowedRemoteViewTags }.distinct()
                assertTrue(
                    "${providerFile.name} 的 $attr ($targetName) 含有不支援的元件：$disallowed",
                    disallowed.isEmpty()
                )
            }
        }
    }

    @Test
    fun `課表桌面小工具與預覽維持無外框靜態完整格網與縱橫分隔線契約`() {
        val resDir = locateResDir()
        val layoutDir = File(resDir, "layout")
        val drawableDir = File(resDir, "drawable")

        val mainLayout = File(layoutDir, "widget_timetable.xml").readText()
        val rowLayout = File(layoutDir, "widget_timetable_week_row.xml").readText()
        val previewLayout = File(layoutDir, "widget_preview_layout_timetable.xml").readText()

        // 15 組靜態均分列槽（無需 ListView 捲動整週課表）
        for (i in 0 until 15) {
            assertTrue("widget_timetable.xml 應宣告靜態列槽 widget_tt_row_$i", "widget_tt_row_$i" in mainLayout)
        }

        // 僅以 1dp 縱橫線條分隔欄與列，不加外框
        listOf(
            "widget_timetable.xml" to mainLayout,
            "widget_timetable_week_row.xml" to rowLayout,
            "widget_preview_layout_timetable.xml" to previewLayout
        ).forEach { (name, xml) ->
            assertTrue("$name 應使用縱向分隔線 widget_timetable_grid_vdivider", "@drawable/widget_timetable_grid_vdivider" in xml)
            assertTrue("$name 應開啟 showDividers=\"middle\"", "android:showDividers=\"middle\"" in xml)
            assertTrue("$name 應關閉字體額外上下留白以維持緊湊清晰", "android:includeFontPadding=\"false\"" in xml)
            assertFalse("$name 不應套用表格外框", "widget_timetable_grid_frame_bg" in xml)
        }

        listOf(
            "widget_timetable.xml" to mainLayout,
            "widget_preview_layout_timetable.xml" to previewLayout
        ).forEach { (name, xml) ->
            assertTrue("$name 應使用橫向分隔線 widget_timetable_grid_hdivider", "@drawable/widget_timetable_grid_hdivider" in xml)
            assertTrue("$name 表頭第 1 欄應顯示「節數」", "android:text=\"節數\"" in xml)
            assertTrue("$name 表頭 5 天模式應顯示「週一」", "android:text=\"週一\"" in xml)
        }

        val courseCellDrawable = File(drawableDir, "widget_timetable_cell_bg.xml").readText()
        val todayEmptyDrawable = File(drawableDir, "widget_timetable_today_empty_bg.xml").readText()
        assertTrue("課程框線應內嵌留白不緊貼分隔線", "<inset" in courseCellDrawable)
        assertTrue("課程框線應維持 1.5dp 細邊框", "android:width=\"1.5dp\"" in courseCellDrawable)
        assertTrue("今日欄位淡底應填滿整格無圓角留白", "android:radius=\"0dp\"" in todayEmptyDrawable)
        assertFalse("已移除之外框 drawable 不應殘留", File(drawableDir, "widget_timetable_grid_frame_bg.xml").exists())
    }
}
