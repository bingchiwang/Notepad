# 版本紀錄 (Changelog)

本文件依據專案實際異動與建置驗證紀錄維護。所有功能變更均遵循 [`AGENTS.md`](AGENTS.md) 之程式碼管理規範、操作規範與變更管理流程。

---

## [1.40.1] - 2026-12-22
### 修復與優化 (Fixed & Improved)
- **記事粗體／斜體智慧切換、巢狀語法解析、編輯即時樣式與全站卡片格式化渲染（`NoteMarkdownParser` / `NoteEditorLogic` / `NoteMarkdownPreview` / `NoteEditorScreen` / `NotesScreenComponents`）**：
  - **CommonMark 游程堆疊行內解析器**：新增純 Kotlin [NoteMarkdownParser.kt](app/src/main/java/com/example/notepad/data/repository/NoteMarkdownParser.kt)，以分隔符游程堆疊與 3 的倍數規則完整解析 `*斜體*`、`**粗體**`、`***粗斜體***`、巢狀組合（`**555*AAA*SSS**`、`*555**AAA**SSS*`）、緊鄰組合（`**555***AAA*`、`*AAA***555**`）、中文標點包夾與行內程式碼保護，同時支援 `## - [ ]`「標題＋核取清單」複合行解析與純文字清理。
  - **粗體／斜體防碰撞智慧切換與工具列狀態高亮**：重構 [NoteEditorLogic.kt](app/src/main/java/com/example/notepad/data/repository/NoteEditorLogic.kt)（新增 `toggleBold`、`toggleItalic`、`detectActiveFormats` 並升級 `wrapSelection`），點選粗體／斜體可正常開關反套用、自由疊加為 `***...***` 與獨立解除、於巢狀區段內乾淨拆分／合併、防游標相鄰產生 `****` 或 `*a**b*` 碰撞、支援跨行逐行套用，並在 [NoteEditorScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NoteEditorScreen.kt) 工具列即時高亮啟用中之標題／粗體／斜體按鈕；同步更新 [NoteChecklistLogic.kt](app/src/main/java/com/example/notepad/data/repository/NoteChecklistLogic.kt) 相容 `## - [ ]` 並於轉待辦標題時剝除行內星號。
  - **編輯即時視覺回饋與全站卡片格式化呈現**：於 [NoteMarkdownPreview.kt](app/src/main/java/com/example/notepad/ui/components/NoteMarkdownPreview.kt) 實作無損 1:1 `MarkdownVisualTransformation`（`OffsetMapping.Identity`）掛載於 [NoteEditorScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NoteEditorScreen.kt) 編輯輸入框，輸入當下即時顯示粗體、斜體、粗斜體、程式碼與淡化語法符號；同步於 [NotesScreenComponents.kt](app/src/main/java/com/example/notepad/ui/screens/NotesScreenComponents.kt)（列表卡片、雙欄網格、回收桶卡片）、[CalendarScreen.kt](app/src/main/java/com/example/notepad/ui/screens/CalendarScreen.kt)（當日記事）、[NotesScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NotesScreen.kt)（草稿橫幅）、[GlobalSearchLogic.kt](app/src/main/java/com/example/notepad/search/GlobalSearchLogic.kt) 與 [QuickNoteWidgetLogic.kt](app/src/main/java/com/example/notepad/widget/QuickNoteWidgetLogic.kt) 移除原始 `**`／`*`／`##` 雜訊並正確呈現粗斜體樣式。
  - [app/build.gradle.kts](app/build.gradle.kts) 升版至 `versionName = "1.40.1"`（`versionCode = 14001`）；於 [NoteEditorLogicTest.kt](app/src/test/java/com/example/notepad/data/repository/NoteEditorLogicTest.kt) 擴充 3 組粗體／斜體開關、巢狀拆分合併、游標移出與複合語法解析測試（共 `6` 項）；全專案達 `39` 套件、`197` 項單元測試全數通過，`0` Kotlin 編譯警告，`0` Lint 錯誤（`.kt` 檔 `0` 筆、`UnusedResources = 0`）、`compileDebugAndroidTestKotlin` 通過。

---

## [1.40.0] - 2026-12-21
### 重新設計 (Redesigned)
- **課表桌面小工具全面重新製作：無外框靜態完整格網＋自適應字級（`TimetableWidgetProvider` / `TimetableWidgetLogic` / `widget_timetable*`）**：
  - **靜態完整格網取代整週 `ListView`**：重寫 [widget_timetable.xml](app/src/main/res/layout/widget_timetable.xml)（內建 `widget_tt_row_0`～`widget_tt_row_14` 共 15 組均分高度靜態列槽，共 `40` 節點）、[widget_timetable_week_row.xml](app/src/main/res/layout/widget_timetable_week_row.xml)（精簡至僅 `10` 個 View）與 [TimetableWidgetProvider.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetProvider.kt)（`bindStaticWeekGrid`／`bindTodayList` 分離），整週課表一屏完整顯示全部節次並隨小工具尺寸自動縮放，無 `ListView` 捲動與載入延遲，並完整保留「整週 ↔ 今日清單」雙模式切換。
  - **無外框純縱橫分隔線與內嵌細邊框課程格**：移除表格外框資源（刪除 `widget_timetable_grid_frame_bg.xml`、`widget_timetable_header_fill.xml`、`widget_timetable_cell_surface_bg.xml` 與未用底色色票），僅以清晰 `1dp` 縱橫分隔線（`showDividers="middle"`）區隔表頭（`節數`｜`時間`｜`週一`～`週五`／週末 `一`～`日`）與各欄列；更新 [widget_timetable_cell_bg.xml](app/src/main/res/drawable/widget_timetable_cell_bg.xml) 為 `1dp` 內嵌 `1.5dp` 課程主題色細圓角框線並同步更新 [widget_preview_layout_timetable.xml](app/src/main/res/layout/widget_preview_layout_timetable.xml)（`47` 節點）。
  - **自適應字級密度與緊湊清晰排版**：於 [TimetableWidgetLogic.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetLogic.kt) 新增 `TimetableWidgetGridDensity` 與 `resolveGridDensity(periodCount, dayCount)`，依實際節數（`<= 8`、`9..12`、`13..15`）與天數（5／7 天）動態縮放課名／節數／時間字級與副標顯示策略，搭配全面開啟 `includeFontPadding="false"` 確保密集節次下文字依然清晰不裁切。
  - [app/build.gradle.kts](app/build.gradle.kts) 升版至 `versionName = "1.40.0"`（`versionCode = 14000`）；更新 [WidgetLayoutRemoteViewsContractTest.kt](app/src/test/java/com/example/notepad/widget/WidgetLayoutRemoteViewsContractTest.kt) 並於 [TimetableWidgetLogicTest.kt](app/src/test/java/com/example/notepad/widget/TimetableWidgetLogicTest.kt) 補上 `resolveGridDensity` 測試（共 `5` 項）；全專案達 `39` 套件、`194` 項單元測試全數通過，`0` Gradle 與 Kotlin 編譯警告，`0` Lint 錯誤（`.kt` 檔 `0` 筆、`UnusedResources = 0`、`TooManyViews = 0`）、`compileDebugAndroidTestKotlin` 通過。

---

## [1.39.2] - 2026-12-20
### 優化 (Improved)
- **課表桌面小工具與選單預覽全面對齊 APP 內課表視覺樣式（`TimetableWidgetProvider` / `TimetableWidgetLogic` / `widget_timetable*`）**：
  - 外框與格線：[widget_timetable_grid_frame_bg.xml](app/src/main/res/drawable/widget_timetable_grid_frame_bg.xml) 升級為 `12dp` 圓角＋`1dp` 細外框（搭配 `clipToOutline="true"` 與 [widget_timetable_header_fill.xml](app/src/main/res/drawable/widget_timetable_header_fill.xml) 頂部 `11dp` 圓角表頭），保留完整 `1dp` 縱橫方格格線。
  - 表頭與欄位層次：[widget_timetable.xml](app/src/main/res/layout/widget_timetable.xml)、[widget_timetable_week_row.xml](app/src/main/res/layout/widget_timetable_week_row.xml)、[widget_preview_layout_timetable.xml](app/src/main/res/layout/widget_preview_layout_timetable.xml) 與 [TimetableWidgetLogic.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetLogic.kt)（`headerDayLabels`）對齊 APP 顯示「`節數`｜`時間`｜`週一`～`週五`」（開啟週末時同步切為單字「`一`～`日`」）；「`節數`」與「`時間`」欄補上柔和半透明淡底（`widget_timetable_period_bg`、`widget_timetable_time_bg`），今日欄套用柔和淡主色底（`widget_timetable_today_col_bg`，相容霧面透明度）。
  - 內嵌圓角課程邊框卡與雙層字體：新增 [widget_timetable_cell_surface_bg.xml](app/src/main/res/drawable/widget_timetable_cell_surface_bg.xml) 並更新 [widget_timetable_cell_bg.xml](app/src/main/res/drawable/widget_timetable_cell_bg.xml)（`6dp` 圓角＋`2dp` 課程主題色框線）與 [TimetableWidgetProvider.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetProvider.kt)，於方格內以 `2dp` 留白繪製圓角表面卡片（同步隨霧面透明度調節）與 `2dp` 彩色邊框，並透過 `SpannableStringBuilder` 以粗體主色課名搭配較小次要色副標（教室優先、無教室時回退備註）對齊 APP 內 `TimetableCourseCell`。
  - [app/build.gradle.kts](app/build.gradle.kts) 升版至 `versionName = "1.39.2"`（`versionCode = 13902`）；更新 [WidgetLayoutRemoteViewsContractTest.kt](app/src/test/java/com/example/notepad/widget/WidgetLayoutRemoteViewsContractTest.kt) 與擴充 [TimetableWidgetLogicTest.kt](app/src/test/java/com/example/notepad/widget/TimetableWidgetLogicTest.kt)（`+1` 項，共 `4` 項）；全專案 `39` 套件、`193` 項單元測試全數通過，`0` Gradle 與 Kotlin 編譯警告，`0` Lint 錯誤（`.kt` 檔 `0` 筆、`UnusedResources = 0`、`TooManyViews = 0`）、`compileDebugAndroidTestKotlin` 通過。

---

## [1.39.1] - 2026-12-20
### 優化 (Improved)
- **課表桌面小工具整週模式與選單預覽升級為完整方格課表（`TimetableWidgetProvider` / `widget_timetable*`）**：
  - 新增 `1dp` 縱橫格線與外框資源（[widget_timetable_grid_vdivider.xml](app/src/main/res/drawable/widget_timetable_grid_vdivider.xml)、[widget_timetable_grid_hdivider.xml](app/src/main/res/drawable/widget_timetable_grid_hdivider.xml)、[widget_timetable_grid_frame_bg.xml](app/src/main/res/drawable/widget_timetable_grid_frame_bg.xml)、[widget_timetable_header_fill.xml](app/src/main/res/drawable/widget_timetable_header_fill.xml)、[widget_timetable_today_header_bg.xml](app/src/main/res/drawable/widget_timetable_today_header_bg.xml)）與淺／深色格線配色（[values/colors.xml](app/src/main/res/values/colors.xml) / [values-night/colors.xml](app/src/main/res/values-night/colors.xml)）。
  - 更新 [widget_timetable.xml](app/src/main/res/layout/widget_timetable.xml)、[widget_timetable_week_row.xml](app/src/main/res/layout/widget_timetable_week_row.xml)、[widget_preview_layout_timetable.xml](app/src/main/res/layout/widget_preview_layout_timetable.xml) 與 [TimetableWidgetProvider.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetProvider.kt)：整週模式以 `<RelativeLayout>` 外框容器搭配 `LinearLayout` `showDividers="middle"` 縱向格線與 `ListView` 橫向格線，讓節數、時間、有課與空白格全面呈現對齊方格（自動配合時間欄折疊與週末欄位隱藏，並相容霧面透明度；切換至今日清單模式時自動移除外框）；課程外框（[widget_timetable_cell_bg.xml](app/src/main/res/drawable/widget_timetable_cell_bg.xml)）與今日底色（[widget_timetable_today_empty_bg.xml](app/src/main/res/drawable/widget_timetable_today_empty_bg.xml)）同步改為 `0dp` 直角方格樣式。
  - [app/build.gradle.kts](app/build.gradle.kts) 升版至 `versionName = "1.39.1"`（`versionCode = 13901`）；於 [WidgetLayoutRemoteViewsContractTest.kt](app/src/test/java/com/example/notepad/widget/WidgetLayoutRemoteViewsContractTest.kt) 新增課表方格格線與直角樣式契約測試（全專案 `39` 套件、`192` 項單元測試全數通過，`0` 編譯警告、`0` Lint 錯誤、`.kt` 檔 `0` 筆警告、`compileDebugAndroidTestKotlin` 通過）。

---

## [1.39.0] - 2026-12-20
### 架構維護與測試升級 (Refactored / Tested)
- **核心巨型單檔單一職責拆分（零新增依賴、100% 維持既有套件與公開 API 向下相容）**：
  - 將 [TimetableModels.kt](app/src/main/java/com/example/notepad/data/local/entity/TimetableModels.kt)（原 `1,414` 行）依職責拆為三份同套件檔案：`TimetableModels.kt`（`120` 行資料模型）、[TimetableLogic.kt](app/src/main/java/com/example/notepad/data/local/entity/TimetableLogic.kt)（`777` 行純業務邏輯）與 [TimetableCodec.kt](app/src/main/java/com/example/notepad/data/local/entity/TimetableCodec.kt)（`524` 行 R8 安全 JSON／雲端編解碼）。
  - 將 [CloudSyncManager.kt](app/src/main/java/com/example/notepad/data/sync/CloudSyncManager.kt)（原 `1,155` 行）中 8 類實體 LWW 合併引擎抽出為同套件 `internal` [CloudSyncEntityMerger.kt](app/src/main/java/com/example/notepad/data/sync/CloudSyncEntityMerger.kt)（`757` 行），主協調器精簡至 `455` 行。
  - 將 [NotesScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NotesScreen.kt)（原 `1,766` 行）中 `TrashedNoteCard`、`NoteCard`、`NoteGridCard` 與 `CategoryManagerDialog` 抽出至同套件 [NotesScreenComponents.kt](app/src/main/java/com/example/notepad/ui/screens/NotesScreenComponents.kt)（`841` 行），`NotesScreen.kt` 精簡至 `975` 行；全專案主程式碼已無超過 `1,400` 行之巨型單檔。
- **核心流程集中化 `UiTestTags` 與 TalkBack 無障礙語意補齊**：
  - 新增 [UiTestTags.kt](app/src/main/java/com/example/notepad/ui/testing/UiTestTags.kt) 集中宣告 `31` 組測試標記，並於 [NotesScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NotesScreen.kt)、[NoteEditorScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NoteEditorScreen.kt)、[ItemDialogs.kt](app/src/main/java/com/example/notepad/ui/components/ItemDialogs.kt)、[ItemDatePickerComponents.kt](app/src/main/java/com/example/notepad/ui/components/ItemDatePickerComponents.kt)、[TimetableScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableScreen.kt)、[TimetableGridComponents.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableGridComponents.kt) 與 [CloudSyncDialog.kt](app/src/main/java/com/example/notepad/ui/components/CloudSyncDialog.kt) 掛載 `35` 處 `testTag` 與 `12` 處無障礙 `semantics`（含 `stateDescription`、`heading()` 與 `mergeDescendants`）。
- **新增 Compose UI 測試（`androidTest`）與純 JVM 契約測試**：
  - 新增 [CoreDialogsComposeUiTest.kt](app/src/androidTest/java/com/example/notepad/ui/CoreDialogsComposeUiTest.kt)（驗證新增待辦非空檢核、截止日期選擇器「確定」確認流程、本機備份還原對話框合併／覆蓋模式切換與警示）與 [TimetableAndNotesComposeUiTest.kt](app/src/androidTest/java/com/example/notepad/ui/TimetableAndNotesComposeUiTest.kt)（驗證課表時間欄折疊／展開與編輯插列、記事編輯器儲存寫入 Room、記事頁即時搜尋與雙欄網格切換），採用現代 `v2.createComposeRule` 達零編譯警告。
  - 新增純 JVM [UiTestTagsContractTest.kt](app/src/test/java/com/example/notepad/ui/testing/UiTestTagsContractTest.kt)（`3` 項契約測試），強制鎖定全部 `UiTestTags` 唯一非空且實際掛載於 UI、核心拆分檔案與單檔 `<= 1,400` 行上限，以及 Compose UI 測試檔存在性。
- **建置衛生與版本驗證**：修復 [app/build.gradle.kts](app/build.gradle.kts) `androidTest.assets.srcDir` 過時警告（改採 `directories.add(...)`）並升版至 `versionName = "1.39.0"`（`versionCode = 13900`）；全專案達 **39 個測試套件、191 項單元測試**（`0` 失敗、`0` Gradle 與 Kotlin 編譯警告、`0` Lint 錯誤、`.kt` 檔 `0` 筆警告、`compileDebugAndroidTestKotlin` 通過）。

---

## [1.38.0] - 2026-12-20
### 修復與優化 (Fixed / Improved)
- **修復月曆與課表桌面小工具預覽載入失敗（「無法新增小工具。」）**：
  - 重寫 [widget_preview_layout_calendar.xml](app/src/main/res/layout/widget_preview_layout_calendar.xml)（總節點由 `141` 精簡至 `71`，消除 Lint `TooManyViews` 警告）與 [widget_preview_layout_timetable.xml](app/src/main/res/layout/widget_preview_layout_timetable.xml)（`38` 節點），將 Android `RemoteViews` 不支援之 `<TableLayout>`／`<TableRow>` 全面改為純 `<LinearLayout>` 結構，並於月曆預覽同步呈現記事／待辦／提醒三類雙行事件標籤。
  - 新增 [WidgetLayoutRemoteViewsContractTest.kt](app/src/test/java/com/example/notepad/widget/WidgetLayoutRemoteViewsContractTest.kt)（`2` 項契約測試），強制驗證全專案 `20` 份 `widget_*.xml` 與 `5` 份 `*_widget_info.xml` 均僅使用 `@RemoteView` 白名單元件且預覽節點數 `<= 80`。
- **月曆桌面小工具納入提醒事項並擴增標題顯示**：
  - 擴充 [CalendarWidgetLogic.kt](app/src/main/java/com/example/notepad/widget/CalendarWidgetLogic.kt)（新增 `CalendarEventType.REMINDER`、`resolveMonthGrid` 向下相容選用參數 `reminders = emptyList()`，單日排序為未完成待辦 → 待觸發提醒 → 記事 → 已完成待辦 → 已觸發提醒，已觸發提醒自動加上 `✓ ` 前綴並與待辦／記事共同計入 `＋N 項` 溢位）、[CalendarWidgetProvider.kt](app/src/main/java/com/example/notepad/widget/CalendarWidgetProvider.kt)（讀取 `reminderDao().getAllRemindersOnce()`、新增玫紅待觸發與柔和灰玫已觸發膠囊色票／圓角背景、點擊提醒開啟該日清單）、[ReminderReceiver.kt](app/src/main/java/com/example/notepad/reminder/ReminderReceiver.kt) 與 [ReminderActionReceiver.kt](app/src/main/java/com/example/notepad/reminder/ReminderActionReceiver.kt)（提醒觸發、勿擾順延與通知列延後時即時同步刷新 `CalendarWidgetUpdater`）。
  - 調整 [widget_calendar.xml](app/src/main/res/layout/widget_calendar.xml) 與 [widget_calendar_day_cell.xml](app/src/main/res/layout/widget_calendar_day_cell.xml) 縮減水平內距、事件標籤改採雙行 `8sp` 緊湊行距（`maxLines="2"`），並移除 `9dp` 前綴圖示與 3 個已未用之 `ic_widget_cal_event_*.xml` 釋放寬度，顯著提升單格可顯示標題字數。
- **APP 內月曆全事件長條狀標記（`CalendarScreen` / `CalendarWidgetLogic`）**：
  - 於 [CalendarWidgetLogic.kt](app/src/main/java/com/example/notepad/widget/CalendarWidgetLogic.kt) 新增純函式 `resolveDayBarMarkers` 與 `CalendarDayBarMarker`，統一彙整每日未完成待辦、待觸發提醒、未移入回收桶之記事與弱化顯示之已完成待辦／已觸發提醒。
  - 更新 [CalendarScreen.kt](app/src/main/java/com/example/notepad/ui/screens/CalendarScreen.kt)：將原僅顯示待辦與提醒之 `4.dp` 圓點全面改為涵蓋記事／待辦／提醒三類事件之日期下方最多 `3` 條圓角長條色帶（`height = 3.dp`，當長條與底色 WCAG 對比度 `< 1.8` 時自動補上高對比細邊框），並將當日待辦／提醒篩選統一正規化至本地午夜。
- **版本與測試驗證**：[app/build.gradle.kts](app/build.gradle.kts) 升版至 `versionName = "1.38.0"`（`versionCode = 13800`）；新增 [WidgetLayoutRemoteViewsContractTest.kt](app/src/test/java/com/example/notepad/widget/WidgetLayoutRemoteViewsContractTest.kt)（`2` 項）並擴充 [CalendarWidgetLogicTest.kt](app/src/test/java/com/example/notepad/widget/CalendarWidgetLogicTest.kt)（`+2` 項，共 `11` 項）。全專案達 **38 個測試套件、188 項單元測試**（`0` 失敗、`0` Kotlin 編譯警告、`0` Lint 錯誤、`TooManyViews = 0`、`UnusedResources = 0`、`.kt` 檔 `0` 筆警告、`compileDebugAndroidTestKotlin` 通過）。

---

## [1.37.1] - 2026-12-20
### 新增與優化 (Added / Improved)
- **待辦截止日期選擇彈窗改採「確定」鍵確認套用（`ToDoDatePickerDialog`）**：
  - 修改 [ItemDatePickerComponents.kt](app/src/main/java/com/example/notepad/ui/components/ItemDatePickerComponents.kt)：點選月曆日期格、按下「選今天」或「清除日期」時先更新暫存選取狀態（`rememberSaveable` 旋轉保留）並即時於頂部預覽，不再於點選當下直接關閉彈窗；須按下底部「確定」按鈕才套用並關閉，按「取消」或點外部則保留原設定不變（無既有日期且尚未挑選日期時停用「確定」鈕）。同步套用 `AppRadii.dialog`（`24.dp`）圓角與 `surfaceContainerHigh` 底色。
  - [app/build.gradle.kts](app/build.gradle.kts) 升版至 `versionName = "1.37.1"`（`versionCode = 13701`）；全專案 `37` 個測試套件、`184` 項單元測試全數通過，`0` Kotlin 編譯警告，`0` Lint 錯誤（`.kt` 檔 `0` 筆警告），`compileDebugAndroidTestKotlin` 通過。

---

## [1.37.0] - 2026-12-20
### 新增與優化 (Added / Improved)
- **DayFlow 暖紙設計系統與 5 套整套主題配色（`Color.kt` / `Shapes.kt` / `Type.kt` / `Theme.kt` / `ThemePreferences` / `SyncDocumentMapper`）**：
  - 於 [Color.kt](app/src/main/java/com/example/notepad/ui/theme/Color.kt) 與 [ThemePreferences.kt](app/src/main/java/com/example/notepad/data/preferences/ThemePreferences.kt) 新增 `AppColorPalette` 5 套深／淺色完整 M3 多層表面色（`surfaceContainerLowest`～`surfaceContainerHighest`）主題配色，預設改為呼應暖金彎月圖示之 **DayFlow 暖紙（`DAYFLOW_PAPER`）**，另內建 **晨曦靛藍**、**森境抹茶**、**暮色琥珀**、**極簡石墨**；保留既有色彩常數向下相容，並於 [SyncDocumentMapper.kt](app/src/main/java/com/example/notepad/data/sync/SyncDocumentMapper.kt) 納入雲端同步與本機備份往返（舊快照安全回退預設）。
  - 新增 [Shapes.kt](app/src/main/java/com/example/notepad/ui/theme/Shapes.kt)（`AppRadii`／`AppShapes`）並於 [Theme.kt](app/src/main/java/com/example/notepad/ui/theme/Theme.kt) 注入 `MaterialTheme(shapes = AppShapes)`，同步精修 [Type.kt](app/src/main/java/com/example/notepad/ui/theme/Type.kt)（補齊 `displaySmall`、`headlineMedium` 與繁中字距行高）。
- **頂部標題列、底部導覽與共用微動效升級（`AppNavigation` / `NotepadComponents`）**：
  - 升級 [AppNavigation.kt](app/src/main/java/com/example/notepad/ui/app/AppNavigation.kt)：頂部列改採暖紙層次底色、DayFlow 右上暖金圓點品牌徽章、分頁切換 `AnimatedContent` 轉場、今日國曆與農曆副標題及膠囊化右側操作群；`NavigationSuiteScaffold` 導入 `NavigationSuiteDefaults.colors`／`itemColors` 統一底部導覽選中膠囊與表面色階。
  - 升級 [NotepadComponents.kt](app/src/main/java/com/example/notepad/ui/components/NotepadComponents.kt)：`AppSegmentedTabBar` 加入平滑顏色動畫與高對比膠囊；`DeadlineAlertCard` 與 `ReminderCard` 補上左側色彩細條、統一 `18.dp` 圓角／多層表面色、子任務動態進度條（`animateFloatAsState`）與狀態徽章膠囊；`AppEmptyStateCard` 升級雙層暖金光暈徽章；`ConfirmDeleteDialog` 升級 M3 圓形警示圖示與 `24.dp` 現代對話框。
- **記事雙欄網格與核心頁卡片排版精修（`NotesScreen` / `TaskScreen` / `ScheduleScreen` / `CalendarScreen`）**：
  - 於 [NotesScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NotesScreen.kt) 搜尋列旁新增「清單 ↔ 雙欄網格」切換鈕（經 `ThemePreferences.notesGridLayoutFlow` 本機持久化，不觸發雲端同步），以 `AnimatedContent` 切換 `LazyColumn` 與 2 欄 `LazyVerticalStaggeredGrid`（新增 `NoteGridCard` 頂部色條、封面縮圖、多行摘要與長按批次多選支援），全列表項目補齊 `Modifier.animateItem()`。
  - 升級 [ScheduleScreen.kt](app/src/main/java/com/example/notepad/ui/screens/ScheduleScreen.kt)（DayFlow 暖紙漸層摘要卡、`animateFloatAsState` 動態進度條、圓角時段膠囊 `TimeBlockCard`、`FilledTonalButton` 快捷排程與 `animateItem()`）、[TaskScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TaskScreen.kt)（待辦與提醒列表 `animateItem()` 與浮紙搜尋列）與 [CalendarScreen.kt](app/src/main/java/com/example/notepad/ui/screens/CalendarScreen.kt)（選日詳情 `AnimatedContent` 轉場、日記事／待辦／提醒卡片層次與 `animateItem()`）。
- **設定中心與常用彈窗升級為現代 M3 `ModalBottomSheet`（`AppSettingsDialog` / `AppSettingsComponents` / `CloudSyncDialog` / `GlobalSearchDialog`）**：
  - [AppSettingsDialog.kt](app/src/main/java/com/example/notepad/ui/components/AppSettingsDialog.kt) 與 [CloudSyncDialog.kt](app/src/main/java/com/example/notepad/ui/components/CloudSyncDialog.kt) 升級為 `28.dp` 頂部圓角 M3 `ModalBottomSheet`（含拖曳手把與系統導覽列安全內距）；於 [AppSettingsComponents.kt](app/src/main/java/com/example/notepad/ui/components/AppSettingsComponents.kt) 新增 5 款整套主題配色迷你紙卡預覽選取列（`ColorPalettePreviewRow`），並為摺疊分類加入平滑邊框／底色動畫與箭頭旋轉；同步升級 [GlobalSearchDialog.kt](app/src/main/java/com/example/notepad/ui/components/GlobalSearchDialog.kt) 與 `BackupRestoreConfirmDialog` 圓角與表面層次。
- **版本與測試驗證**：[app/build.gradle.kts](app/build.gradle.kts) 升版 `versionName = "1.37.0"`（`versionCode = 13700`）；擴充 [ColorContrastUtilsTest.kt](app/src/test/java/com/example/notepad/ui/theme/ColorContrastUtilsTest.kt)（驗證全 5 套深／淺共 10 組主題 100 對 WCAG AA 對比度 `>= 4.5`）、[ThemePreferencesTest.kt](app/src/test/java/com/example/notepad/data/preferences/ThemePreferencesTest.kt)（`colorPalette` 與本機 `notesGridLayoutFlow` 持久化與重設隔離）與 [P2ToDoFilterSortAndSyncTest.kt](app/src/test/java/com/example/notepad/data/local/entity/P2ToDoFilterSortAndSyncTest.kt)（`colorPalette` 同步往返與舊快照回退）。全專案達 **37 個測試套件、184 項測試**（`0` 失敗、`0` Kotlin 編譯警告、`0` Lint 錯誤、`.kt` 檔 `0` 筆 Lint 警告、`compileDebugAndroidTestKotlin` 通過）。

---

## [1.36.0] - 2026-12-17
### 新增與優化 (Added / Improved)
- **依賴瘦身、Java 17 升級與品質強化（`libs.versions.toml` / `app/build.gradle.kts` / `QuickNoteWidgetProvider` / `res/`）**：
  - 於 [gradle/libs.versions.toml](gradle/libs.versions.toml) 與 [app/build.gradle.kts](app/build.gradle.kts) 升版至 `versionName = "1.36.0"`（`versionCode = 13600`）；全專案 Moshi 皆採顯式 `JsonReader`／`JsonWriter` 且無 `ViewModel` 使用，將 `moshi-kotlin` 降為純 `moshi`（`1.15.2`，移除反射相依），移除未用 `lifecycle-viewmodel-compose` 與 `lifecycle-viewmodel-navigation3`（一併消除動態版本 `2.11.+`），並將 `compileOptions` 升級為 `JavaVersion.VERSION_17`（對齊 CI JDK 17；跨版 AGP／Kotlin／Compose BOM 升級暫留後續獨立評估）。
  - 於 `minSdk = 31` 下移除 `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}` 中 10 張與 `mipmap-anydpi` Adaptive Icon XML 重複之舊版 `ic_launcher*.png`（共 `74,943` bytes），並將 5 張 `widget_preview_*.xml` 向量寬高依原比例縮放至 `200dp` 以內（`viewportWidth`／`viewportHeight` 不變），消除全部 `IconXmlAndPng`（`2 → 0`）與 `VectorRaster`（`5 → 0`）Lint 警告。
  - 消除 `app/src/main` 全數 12 處非空斷言 `!!`（[AppSettingsDialog.kt](app/src/main/java/com/example/notepad/ui/components/AppSettingsDialog.kt) 2 處、[ItemDatePickerComponents.kt](app/src/main/java/com/example/notepad/ui/components/ItemDatePickerComponents.kt) 1 處、[NoteMarkdownPreview.kt](app/src/main/java/com/example/notepad/ui/components/NoteMarkdownPreview.kt) 7 處並消除重複 `matches`／`matchEntire` 運算、[NotesScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NotesScreen.kt) 1 處、[CalendarWidgetLogic.kt](app/src/main/java/com/example/notepad/widget/CalendarWidgetLogic.kt) 1 處）。
  - 將快速記事桌面小工具（[QuickNoteWidgetProvider.kt](app/src/main/java/com/example/notepad/widget/QuickNoteWidgetProvider.kt)）遷移至 Android 12+ `RemoteViews.RemoteCollectionItems` 並改採 `FLAG_IMMUTABLE` 直接 `PendingIntent` 開啟編輯；刪除 `QuickNoteWidgetService.kt`、移除 [AndroidManifest.xml](app/src/main/AndroidManifest.xml) `<service>` 宣告與 [app/proguard-rules.pro](app/proguard-rules.pro) 過時 `RemoteViewsService` 保留規則，統一五大桌面小工具架構並消除 `app/src/main` 最後 1 處 `runBlocking` 與雙重資料庫查詢。
- **Material You 動態色彩開關（`ThemePreferences` / `Theme.kt` / `AppSettingsDialog` / `SyncDocumentMapper`）**：
  - 於 [ThemePreferences.kt](app/src/main/java/com/example/notepad/data/preferences/ThemePreferences.kt) 為 `PersonalizationSettings` 新增 `dynamicColorEnabled: Boolean = false`（DataStore 持久化、`resetNavBarDefaults` 不誤重設、`resetPersonalizationDefaults` 還原 `false`），並於 [SyncDocumentMapper.kt](app/src/main/java/com/example/notepad/data/sync/SyncDocumentMapper.kt) 納入雲端同步與本機備份往返（向下相容缺欄舊快照）。
  - 更新 [Theme.kt](app/src/main/java/com/example/notepad/ui/theme/Theme.kt) `NotepadTheme` 預設值為 `personalization.dynamicColorEnabled`（同步套用至 `MainActivity` 與 3 個小工具設定頁），並於 [AppSettingsDialog.kt](app/src/main/java/com/example/notepad/ui/components/AppSettingsDialog.kt)「主題與按鍵外觀」與 [AppNavigation.kt](app/src/main/java/com/example/notepad/ui/app/AppNavigation.kt) 串接開關與摘要／自訂按鍵色覆蓋提示。
- **待辦頁搜尋、標籤篩選與排序強化（`ToDoFilterAndSortLogic` / `TaskScreen`）**：
  - 新增純 JVM [ToDoFilterAndSortLogic.kt](app/src/main/java/com/example/notepad/data/local/entity/ToDoFilterAndSortLogic.kt)：提供 `extractAvailableTags`（去空白去重、依使用次數降冪與名稱升冪排序）及 `filterAndSort`（空白分隔多關鍵字跨標題／描述／標籤／子任務標題比對、優先級與標籤篩選、優先級／到期日／建立時間三種排序，已完成與未設到期日置後）。
  - 於 [TaskScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TaskScreen.kt) 補上與記事頁一致之膠囊搜尋列、排序切換下拉選單、標籤篩選晶片列（皆以 `rememberSaveable` 保留，標籤消失自動清除）與無結果一鍵「清除篩選條件」。
- **測試與品質驗證**：擴充 [ThemePreferencesTest.kt](app/src/test/java/com/example/notepad/data/preferences/ThemePreferencesTest.kt)（`+1` 項）並新增 [P2ToDoFilterSortAndSyncTest.kt](app/src/test/java/com/example/notepad/data/local/entity/P2ToDoFilterSortAndSyncTest.kt)（`3` 項）。全專案達 **37 個測試套件、182 項測試**（`0` 失敗、`0` 錯誤、`0` 略過）；`0` Kotlin 編譯警告；`0` Lint 錯誤、Lint 警告自 `331` 降至 `323`（`.kt` 檔 `0` 筆）；`compileDebugAndroidTestKotlin` 通過；維持 Room `v9` 不變動 Schema。

---

## [1.35.0] - 2026-12-17
### 新增與優化 (Added / Improved)
- **課表週末選開、小工具同步折疊與 `.ics` 匯出自訂（`TimetableModels` / `TimetablePreferences` / `TimetableScreen` / `TimetableWidget*` / `IcsCalendarExporter`）**：
  - 於 [TimetableModels.kt](app/src/main/java/com/example/notepad/data/local/entity/TimetableModels.kt) 為 `TimetableSemester` 新增 `includeWeekend: Boolean = false`（各學期獨立並納入 JSON／雲端 Payload 同步；新增 `dayCount`、`visibleCourses`、`MAX_DAY_COUNT = 7` 與 `ALL_DAY_*_LABELS`，保留既有 `DAY_COUNT = 5` 與 `WEEKDAY_*_LABELS` 向下相容）。關閉週末開關時**保留**既有的週末課程資料不誤刪（重新開啟即還原），未開啟時新增／更新仍維持拒絕 `dayOfWeek = 6..7`；同步擴充 [TimetableReminderLogic.kt](app/src/main/java/com/example/notepad/reminder/TimetableReminderLogic.kt)（`SATURDAY`/`SUNDAY`）與 [IcsCalendarExporter.kt](app/src/main/java/com/example/notepad/data/sync/IcsCalendarExporter.kt)（`SA`/`SU`，依 `semester.dayCount` 過濾）。
  - 於 [TimetableScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableScreen.kt)、[TimetableGridComponents.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableGridComponents.kt) 與 [TimetableDialogs.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableDialogs.kt) 加入學期選單「顯示週六／週日」開關（7 天時自動切換精簡單字星期標頭與 7 日選課列）及 `ExportTimetableIcsDialog`（匯出 `.ics` 前自訂開學起始日〔含今天／下週一快捷〕與重複週數 `1..52` 週〔預設 `18` 週〕並即時預覽起訖日期）。
  - 升級桌面課表小工具（[TimetableWidgetLogic.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetLogic.kt)、[TimetableWidgetPreferences.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetPreferences.kt)、[TimetableWidgetProvider.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetProvider.kt)、[widget_timetable.xml](app/src/main/res/layout/widget_timetable.xml)、[widget_timetable_week_row.xml](app/src/main/res/layout/widget_timetable_week_row.xml)）：整週模式同步 App 內時間欄折疊狀態（App 切換時僅刷新小工具，不觸發雲端同步），並依 `includeWeekend` 動態顯示／隱藏週六與週日欄；今日模式支援 7 天循環切換。
- **每日時間規劃複製、範本與時段重疊警示（`SchedulePlanningLogic` / `ScheduleScreen` / `ReminderAndScheduleDialogs`）**：
  - 新增純 JVM [SchedulePlanningLogic.kt](app/src/main/java/com/example/notepad/data/local/entity/SchedulePlanningLogic.kt)：`parseMinutes`、`isValidTimeRange`、半開區間 `[start, end)` 重疊偵測（相鄰 `09:00-10:00` 與 `10:00-11:00` 不誤判）、`buildCopiedBlocksForDate` 與 3 套內建範本（標準工作日、專注讀書日、輕鬆週末日）。
  - 於 [ScheduleScreen.kt](app/src/main/java/com/example/notepad/ui/screens/ScheduleScreen.kt) 新增「複製前一天」與「套用範本」快捷列（附加至當日不覆蓋既有行程）及重疊行程「時段重疊」徽章；於 [ReminderAndScheduleDialogs.kt](app/src/main/java/com/example/notepad/ui/components/ReminderAndScheduleDialogs.kt) 新增起訖時間驗證與非阻擋重疊警示橫幅。
- **提醒獨立重複規則與 Room `v8 → v9` 無損遷移（`ReminderRecurrence` / `AppDatabase` / `ReminderReceiver` / `SyncDocumentMapper`）**：
  - 新增純 JVM [ReminderRecurrence.kt](app/src/main/java/com/example/notepad/data/local/entity/ReminderRecurrence.kt)（`NONE` / `DAILY` / `WEEKLY` / `MONTHLY`〔月底夾限〕/ `YEARLY`〔2/29 夾限〕/ `LUNAR_YEARLY`〔重用離線 `LunarCalendarFacade`，閏月缺省回退平月、三十遇小月回退廿九〕）。
  - 擴充 [Reminder.kt](app/src/main/java/com/example/notepad/data/local/entity/Reminder.kt)、[DatabaseConverters.kt](app/src/main/java/com/example/notepad/data/local/DatabaseConverters.kt)、[AppDatabase.kt](app/src/main/java/com/example/notepad/data/local/AppDatabase.kt)（`version = 9`、`MIGRATION_8_9`、`ALL_MIGRATIONS` 與納入版控的 [9.json](app/schemas/com.example.notepad.data.local.AppDatabase/9.json)）及 [SyncDocumentMapper.kt](app/src/main/java/com/example/notepad/data/sync/SyncDocumentMapper.kt)（向下相容缺欄舊快照）。
  - 更新 [ReminderReceiver.kt](app/src/main/java/com/example/notepad/reminder/ReminderReceiver.kt) 於重複提醒觸發後自動推進至下一次時刻並重新排程；於 [ReminderAndScheduleDialogs.kt](app/src/main/java/com/example/notepad/ui/components/ReminderAndScheduleDialogs.kt) 加入重複週期選擇器與農曆月日即時預覽；於 [NotepadComponents.kt](app/src/main/java/com/example/notepad/ui/components/NotepadComponents.kt) `ReminderCard`、[TaskScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TaskScreen.kt) 與 [CalendarScreen.kt](app/src/main/java/com/example/notepad/ui/screens/CalendarScreen.kt) 顯示重複徽章。
- **操作體驗與狀態保留（`Snackbar` 復原／滑動手勢／記事批次多選／`rememberSaveable`）**：
  - 於 [NotepadComponents.kt](app/src/main/java/com/example/notepad/ui/components/NotepadComponents.kt) 新增共用 `SwipeActionContainer`（基於 M3 `SwipeToDismissBox`，觸發後自動回彈確保刪除仍走 `ConfirmDeleteDialog`）。
  - [NotesScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NotesScreen.kt) 新增單筆／批次移至回收桶之 `Snackbar`「復原」、非回收桶卡片左右滑動（右滑釘選／左滑移至回收桶確認）、長按 `combinedClickable` 批次多選（`BackHandler` 離開、全選／取消全選、批次釘選／移分類／移至回收桶）；[TaskScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TaskScreen.kt) 新增待辦左右滑動（右滑完成／左滑刪除確認）與 `Snackbar`「復原」（若剛衍生下期重複任務則一併刪除）；[ScheduleScreen.kt](app/src/main/java/com/example/notepad/ui/screens/ScheduleScreen.kt) 新增行程勾選 `Snackbar`「復原」。
  - 將 `NotesScreen`、`TaskScreen`、`ScheduleScreen`、`CalendarScreen`、`TimetableScreen` 與 [AppSettingsDialog.kt](app/src/main/java/com/example/notepad/ui/components/AppSettingsDialog.kt) 之關鍵篩選／模式／日期／展開分類狀態改為 `rememberSaveable`。
- **版本與測試驗證**：[app/build.gradle.kts](app/build.gradle.kts) 升版 `versionName = "1.35.0"`（`versionCode = 13500`）；升級 [AppDatabaseSchemaAndMigrationTest.kt](app/src/test/java/com/example/notepad/data/local/AppDatabaseSchemaAndMigrationTest.kt) 與 [AppDatabaseMigrationTest.kt](app/src/androidTest/java/com/example/notepad/data/local/AppDatabaseMigrationTest.kt) 驗證 `v3 → v9`；新增 [P1TimetableScheduleAndReminderTest.kt](app/src/test/java/com/example/notepad/data/local/entity/P1TimetableScheduleAndReminderTest.kt)（4 項）。全專案達 **36 個測試套件、178 項測試**（0 失敗、0 Kotlin 編譯警告、0 Lint 錯誤、Kotlin 檔 0 筆 Lint 警告、`compileDebugAndroidTestKotlin` 通過）。

---

## [1.34.0] - 2026-12-17
### 新增與優化 (Added / Improved)
- **發佈工程、正式簽章設定與 Lint／CI 守門（`app/build.gradle.kts` / `.gitignore` / `.github/workflows/android.yml`）**：
  - 於 [app/build.gradle.kts](app/build.gradle.kts) 同步應用版本為 `versionName = "1.34.0"`、`versionCode = 13400`（採 `major * 10000 + minor * 100 + patch` 單調遞增，保留 `applicationId = "com.example.notepad"`）。
  - 新增與 Gradle Configuration Cache 相容（`providers.environmentVariable`／`providers.fileContents`）之 `signingConfigs.release`，支援透過環境變數或 `local.properties` 讀取 `RELEASE_STORE_FILE`、`RELEASE_STORE_PASSWORD`、`RELEASE_KEY_ALIAS`、`RELEASE_KEY_PASSWORD`；未填齊四鍵時維持產出未簽署 Release APK（部分填寫時印出警告，不阻擋 CI 或 Debug 建置），並於 [.gitignore](.gitignore) 新增 `/keystore.properties`、`*.jks`、`*.keystore`、`*.p12` 防止誤提交金鑰。
  - 開啟 `lint { abortOnError = true; checkReleaseBuilds = true }`，讓 Lint 錯誤與 `lintVitalRelease` 正式守門建置。
  - 升級 [.github/workflows/android.yml](.github/workflows/android.yml)：移除重複的第二次 `./gradlew test`，改為單跑 `./gradlew build compileDebugAndroidTestKotlin --stacktrace`（保留 R8 Release 建置並納管 `androidTest` 編譯驗證），補上 `permissions: contents: read`、`concurrency`（取消同分支舊執行）與 `if: always()` 上傳 Lint HTML／SARIF 報告（保留 7 天）。
- **Android 12+ 嚴格白名單系統備份與移轉規則（`data_extraction_rules.xml` / `backup_rules.xml`）**：
  - 將 [data_extraction_rules.xml](app/src/main/res/xml/data_extraction_rules.xml)（`cloud-backup` 與 `device-transfer`，且 `cloud-backup` 啟用 `disableIfNoEncryptionCapabilities="true"`）與 [backup_rules.xml](app/src/main/res/xml/backup_rules.xml) 自空白範本升級為一致的**嚴格白名單（fail-closed）**：僅納入 `database/.`、`file/note_images`、`datastore/{theme,notification,note_draft,timetable}_preferences.preferences_pb` 與 `sharedpref/dayflow_timetable_reminder_prefs.xml`。
  - 刻意排除 `datastore/cloud_sync_preferences.preferences_pb`（含 Google 帳號／授權權杖／API Key 與同步狀態）、`dayflow_pomodoro_prefs.xml`（避免換機誤觸過期番茄鐘補結算；歷史紀錄已存於 Room，自訂時長同檔故換機回預設值）、4 個綁定舊裝置 `appWidgetId` 的小工具 `SharedPreferences`（`calendar` / `quick_note` / `timetable` / `dayflow_widget_appearance`）及第三方 SDK 內部設定。
- **測試覆蓋擴充**：新增 [BackupRulesContractTest.kt](app/src/test/java/com/example/notepad/data/BackupRulesContractTest.kt)（2 項），鎖定三組備份區段白名單一致性、`disableIfNoEncryptionCapabilities="true"`、禁止 `file/.`／`sharedpref/.`／`root/.` 萬用納入與排除敏感／裝置專屬檔案；全專案 JVM 單元測試達 **35 個測試套件、174 項測試**（0 失敗、0 錯誤、0 跳過、`compileDebugAndroidTestKotlin` 通過、0 筆 Lint 錯誤、維持 325 筆警告且本次異動檔案 0 筆警告）。

---

## [1.33.0] - 2026-12-17
### 新增與優化 (Added / Improved)
- **課表時間欄折疊與展開（`TimetablePreferences` / `TimetableGridComponents` / `TimetableScreen`）**：
  - 於 [TimetablePreferences.kt](app/src/main/java/com/example/notepad/data/preferences/TimetablePreferences.kt) 新增獨立本機鍵 `timetable_time_column_collapsed`（`isTimeColumnCollapsedFlow`、`setTimeColumnCollapsed`，預設展開 `false`），跨分頁與重開 App 自動記住狀態且**不**觸發雲端 `syncPending` 同步。
  - 於 [TimetableScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableScreen.kt) 與 [TimetableGridComponents.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableGridComponents.kt) 支援在檢視與編輯模式下皆可折疊／展開第 2 欄「時間」（透過頂部工具列時鐘按鈕，或直接點擊「時間 ‹」表頭折疊、點擊「節數 ›」表頭展開）；採單一共用 `animateDpAsState`（`50.dp ↔ 0.dp`）搭配 `requiredWidth`＋`clipToBounds`＋透明漸變確保表頭與各列像素對齊且不換行抖動，折疊後將完整 `50.dp` 寬度釋放給週一至週五課程格（編輯模式下仍可點擊「節數」欄修改時間），並同步為頂部學期選單加上 `weight(1f, fill = false)` 避免窄螢幕長學期名稱擠壓按鈕。
- **課表列間與最上方插入新列（`TimetableLogic` / `TimetablePreferences` / `TimetableGridComponents` / `TimetableScreen`）**：
  - 於 [TimetableModels.kt](app/src/main/java/com/example/notepad/data/local/entity/TimetableModels.kt) 新增 `TimetableLogic.insertPeriod`（`addPeriod` 改為委派之），與 `removePeriod` 對稱：支援在 `0..periods.size` 任意位置插入（維持 `1..15` 列上限與越界保護）、保留既有各列自訂節數名稱與時間、自動將插入點（含）以下之既有課程下移一格並保留多節 `groupId` 關聯（不影響其他學期）；尾端新增維持帶入預設序號與 `defaultTimeForIndex`，列間／最上方插入優先建議未重複序號（若重複則標為「新增」）且時間留空待填避免誤觸課前提醒。
  - 於 [TimetablePreferences.kt](app/src/main/java/com/example/notepad/data/preferences/TimetablePreferences.kt) 新增 `insertPeriod`，並於 [TimetableGridComponents.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableGridComponents.kt) 新增 `TimetableInsertRowDivider`；在 [TimetableScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableScreen.kt) 編輯模式且未達 15 列上限時，於最上方與各列之間顯示「＋插入」分隔條（一鍵插入並即時 `showFeedback`、觸發 `onTimetableChanged()` 同步小工具／雲端／課前提醒；列間插入維持目前捲動位置不跳動，檢視模式維持原分隔線防誤觸）。
- **測試覆蓋擴充**：於 [TimetableLogicAndCodecTest.kt](app/src/test/java/com/example/notepad/data/local/entity/TimetableLogicAndCodecTest.kt) 新增 2 項測試（該套件 `10 → 12` 項），驗證 `insertPeriod` 最上方／中間／尾端插入、空缺序號回補、課程與 `groupId` 下移、多學期隔離、`15` 列上限與越界保護，以及時間欄折疊偏好持久化不觸發 `syncPending`；全專案 JVM 單元測試達 **34 個測試套件、172 項測試**（0 失敗、0 錯誤、0 跳過、0 編譯警告、0 Lint 錯誤、維持 `325` 筆警告且本次異動檔案 0 筆警告）。

---

## [1.32.0] - 2026-12-17
### 新增與優化 (Added / Improved)
- **應用程式級輕量手動 DI 容器（`DayFlowApplication` / `AppContainer`）**：
  - 新增 [DayFlowApplication.kt](app/src/main/java/com/example/notepad/DayFlowApplication.kt)（182 行），將 `applicationScope`、`AppDatabase`、`TaskRepository`、`NoteRepository`、各 DataStore Preferences、`AndroidNetworkMonitor`、`GoogleDriveAuthHelper`、`CloudSyncManager`、`LocalBackupManager`、`LunarCalendarFacade` 與 `runStartupMaintenance()` 集中至行程級 `AppContainer` 並於 [AndroidManifest.xml](app/src/main/AndroidManifest.xml) 註冊 `android:name=".DayFlowApplication"`，避免螢幕旋轉或設定變更重建 Activity 時重複建構實例與註冊 `NetworkCallback`（維持 Room v8、零新增第三方依賴）。
  - 瘦身 [MainActivity.kt](app/src/main/java/com/example/notepad/MainActivity.kt)（`288 → 146` 行），僅保留 Edge-to-Edge、`handleIncomingIntent`（`ACTION_SEND` 與 `WidgetDeepLink`）及 `AppNavigation` 掛載。
- **三大超大單檔同套件模組化拆分與零編譯警告**：
  - 全數保留既有 `public` 函式名稱與簽章（呼叫端零破壞）：
    - [ItemDialogs.kt](app/src/main/java/com/example/notepad/ui/components/ItemDialogs.kt)（`2,586 → 664` 行），拆出 [ItemDatePickerComponents.kt](app/src/main/java/com/example/notepad/ui/components/ItemDatePickerComponents.kt)（977 行）與 [ReminderAndScheduleDialogs.kt](app/src/main/java/com/example/notepad/ui/components/ReminderAndScheduleDialogs.kt)（983 行）。
    - [TimetableScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableScreen.kt)（`2,240 → 1,079` 行，含新增 `.ics` 匯出串接），拆出 [TimetableGridComponents.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableGridComponents.kt)（274 行）與 [TimetableDialogs.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableDialogs.kt)（1,001 行）；並將棄用之 `Icons.Default.Notes` 改為 `Icons.AutoMirrored.Filled.Notes`，達成 Debug／Release／Test **0 筆 Kotlin 編譯警告**。
    - [AppSettingsDialog.kt](app/src/main/java/com/example/notepad/ui/components/AppSettingsDialog.kt)（`2,026 → 1,225` 行），拆出 [AppSettingsComponents.kt](app/src/main/java/com/example/notepad/ui/components/AppSettingsComponents.kt)（899 行，含 `SettingsNotificationSection`、`SettingsCloudSyncSection`、`SettingsCategorySection`、`PresetSwatchRow`），並消除重複的 `TIRAMISU` 版本判斷。
- **Android 14+ 預測性返回與系統現代化 Lint 清理（`395 → 325` 筆警告，`-70`）**：
  - 於 [AndroidManifest.xml](app/src/main/AndroidManifest.xml) 啟用 `android:enableOnBackInvokedCallback="true"`（搭配 `tools:targetApi="33"` 維持 `minSdk = 31` 與 `UnusedAttribute = 0`）並移除 `MainActivity` 重複 `android:label`（`RedundantLabel: 1 → 0`）。
  - 全面遷移 10 個 Kotlin 檔案共 55 筆 `UseKtx`（`55 → 0`）：`CalendarWidgetPreferences`、`QuickNoteWidgetPreferences`、`TimetableWidgetPreferences`、`WidgetAppearance` 改用 `androidx.core.content.edit`；`AppSettingsComponents` 與五大 `*WidgetProvider` 改用 `androidx.core.net.toUri`（保留 `QuickNoteWidgetProvider` `Intent.toUri` 解析）。
  - 優化小工具 XML 版面：`widget_preview_layout_calendar.xml` 與 `widget_preview_layout_timetable.xml` 改以 `TableLayout`／`TableRow` 搭配 `stretchColumns`/`shrinkColumns` 與 `android:baselineAligned="false"` 消除 `DisableBaselineAlignment`（`5 → 0`）與 `NestedWeights`（`8 → 0`）；`widget_timetable_day_item.xml` 保留外層 `paddingVertical` 以維持霧面卡片獨立著色與 `ListView` 間距並加註 `tools:ignore="UselessParent"`（`1 → 0`）。
  - 註：`HardcodedText`（197）與 `SmallSp`（97）因單一繁中介面與高密度農曆小工具格字級考量刻意維持不變。
- **RFC 5545 `.ics` 課表匯出（`IcsCalendarExporter`）**：
  - 新增純 JVM [IcsCalendarExporter.kt](app/src/main/java/com/example/notepad/data/sync/IcsCalendarExporter.kt)（303 行），重用 `TimetableReminderLogic.parseStartHourMinute`（無結束時間時預設 `+50` 分鐘）、自動合併同日連續相鄰同門課程為單一 `VEVENT`、對齊基準日後首個對應星期、輸出 `TZID` 與 `RRULE:FREQ=WEEKLY;BYDAY=...;COUNT=18`（夾限 `1..52`），並遵循 RFC 5545 CRLF（`\r\n`）、跳脫字元與 75-octet UTF-8 安全折行。
  - 於 [TimetableScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableScreen.kt) 學期下拉選單新增「匯出課表 (.ics)」，透過 SAF `ActivityResultContracts.CreateDocument("text/calendar")` 於 `Dispatchers.IO` 寫出 UTF-8 檔案（零額外權限，無課或無可解析時間時即時提示攔截）。
- **測試覆蓋擴充**：新增 [IcsCalendarExporterTest.kt](app/src/test/java/com/example/notepad/data/sync/IcsCalendarExporterTest.kt)（3 項），全專案 JVM 單元測試達 **34 個測試套件、170 項測試**（0 失敗、0 錯誤、0 跳過、0 編譯警告、0 Lint 錯誤、`NewApi = 0`、`ObsoleteSdkInt = 0`、`UnusedResources = 0`）。

---

## [1.31.0] - 2026-12-17
### 新增與優化 (Added / Improved)
- **記事編輯器升級（`NoteEditorLogic` / `NoteMarkdownPreviewCard` / `NoteEditorScreen`）**：
  - 新增 [NoteEditorLogic.kt](app/src/main/java/com/example/notepad/data/repository/NoteEditorLogic.kt)（500ms 連續單字輸入合併與上限 50 層之 `NoteUndoRedoHistory`、即時字數／行數／核取進度／預估閱讀時間統計、Markdown 選區包裹與行首前綴切換、純文字／Markdown 分享輸出）與 [NoteMarkdownPreview.kt](app/src/main/java/com/example/notepad/ui/components/NoteMarkdownPreview.kt)（零外部套件支援 H1–H3 標題、可點擊核取清單、項目符號、引用區塊與行內粗體／斜體／程式碼）。
  - 升級 [NoteEditorScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NoteEditorScreen.kt)：頂部列新增「分享記事」選單（純文字／Markdown，`ACTION_SEND`），工具列補齊復原／重做、編輯與閱讀預覽切換、標題／粗體／斜體快捷鍵，內文下方顯示即時字數與閱讀時間列；擴充 `initialTitle`、`initialImagePaths` 與 `autoLaunchVoice` 參數供外部接收與語音快記捷徑直達。
- **跨模組全域搜尋、系統分享接收與 App Shortcuts（`GlobalSearchLogic` / `GlobalSearchDialog` / `shortcuts.xml`）**：
  - 新增 [GlobalSearchLogic.kt](app/src/main/java/com/example/notepad/search/GlobalSearchLogic.kt) 與 [GlobalSearchDialog.kt](app/src/main/java/com/example/notepad/ui/components/GlobalSearchDialog.kt)，並於 [AppNavigation.kt](app/src/main/java/com/example/notepad/ui/app/AppNavigation.kt) 全局頂部列新增搜尋按鈕：支援空白分隔多關鍵字 AND 比對、範圍篩選（全部／記事／待辦／提醒／課表／行程）、自動排除回收桶記事、比對待辦子任務、依 `groupId` 去重多節課程，點擊直達對應畫面（僅開啟對話框時訂閱串流）。
  - 於 [AndroidManifest.xml](app/src/main/AndroidManifest.xml) 與 [MainActivity.kt](app/src/main/java/com/example/notepad/MainActivity.kt) 註冊並處理 `ACTION_SEND`（`text/plain` 與 `image/*`，經 `NoteImageStorage.importFromUri` 壓縮匯入後開啟記事編輯器，消費後清除 `intent.action` 防止旋轉重複匯入）。
  - 新增靜態 [shortcuts.xml](app/src/main/res/xml/shortcuts.xml) 與 [strings.xml](app/src/main/res/values/strings.xml) 標籤，並擴充 [QuickNoteWidgetContract.kt](app/src/main/java/com/example/notepad/widget/QuickNoteWidgetContract.kt)（`EXTRA_WIDGET_AUTO_VOICE`）與 [NavigationKeys.kt](app/src/main/java/com/example/notepad/ui/app/NavigationKeys.kt)（`NoteEditorRoute`），支援長按桌布圖示快速「新增記事」、「語音快記」與「新增待辦」。
- **課表課前自動提醒與近 7 日專注／待辦統計（`TimetableReminderLogic` / `TimetableReminderScheduler` / `TimetableReminderReceiver` / `WeeklyStatsLogic`）**：
  - 新增 [TimetableReminderLogic.kt](app/src/main/java/com/example/notepad/reminder/TimetableReminderLogic.kt)、[TimetableReminderScheduler.kt](app/src/main/java/com/example/notepad/reminder/TimetableReminderScheduler.kt) 與 [TimetableReminderReceiver.kt](app/src/main/java/com/example/notepad/reminder/TimetableReminderReceiver.kt)：採單一滾動 `AlarmManager.RTC_WAKEUP`，支援 `5 / 10 / 15 / 30` 分鐘前提醒（預設關閉）並自動合併同日連續多節同課（僅於首節前提醒一次）；沿用全域通知總開關（[ReminderScheduler.kt](app/src/main/java/com/example/notepad/reminder/ReminderScheduler.kt) 關閉時即時取消）與勿擾時段（勿擾期間改由靜音頻道送達），並於 [TimetableScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableScreen.kt)、[BootCompletedReceiver.kt](app/src/main/java/com/example/notepad/reminder/BootCompletedReceiver.kt)、[MainActivity.kt](app/src/main/java/com/example/notepad/MainActivity.kt) 與備份還原後自動重排（新增 `CLASS_REMINDER_NOTIFICATION_ID` 於 [NotificationChannelManager.kt](app/src/main/java/com/example/notepad/reminder/NotificationChannelManager.kt)）。
  - 新增 [WeeklyStatsLogic.kt](app/src/main/java/com/example/notepad/pomodoro/WeeklyStatsLogic.kt) 與 [TaskRepository.kt](app/src/main/java/com/example/notepad/data/repository/TaskRepository.kt) `getAllPomodoroRecordsOnce()`，於 [PomodoroScreen.kt](app/src/main/java/com/example/notepad/ui/screens/PomodoroScreen.kt) 顯示「近 7 日專注與完成」迷你長條圖、活躍天數與近 7 日完成／待完成待辦統計。
- **測試覆蓋擴充**：新增 [NoteEditorLogicTest.kt](app/src/test/java/com/example/notepad/data/repository/NoteEditorLogicTest.kt)（3 項）、[GlobalSearchLogicTest.kt](app/src/test/java/com/example/notepad/search/GlobalSearchLogicTest.kt)（2 項）與 [TimetableReminderAndStatsLogicTest.kt](app/src/test/java/com/example/notepad/reminder/TimetableReminderAndStatsLogicTest.kt)（2 項），全專案 JVM 單元測試達 **33 個測試套件、167 項測試**（0 失敗、0 錯誤、0 Lint 錯誤，新增檔案 0 筆 Lint 警告）。

---

## [1.30.0] - 2026-12-17
### 新增與優化 (Added / Improved)
- **番茄鐘背景持久計時、結束通知與自訂設定（`PomodoroTimerLogic` / `PomodoroStore` / `PomodoroController` / `PomodoroTimerService` / `PomodoroAlarmReceiver` / `PomodoroScreen`）**：
  - 新增純邏輯狀態機 [PomodoroTimerLogic.kt](app/src/main/java/com/example/notepad/pomodoro/PomodoroTimerLogic.kt)（以牆上時間 `endAtWallMillis` 取代記憶體 `remember` 每秒遞減，防止切頁、旋轉、進背景與 Doze 漂移重置；夾限系統時間回撥暴增、無條件進位秒數顯示、跨午夜歸日與 `sessionId`／`lastCompletedSessionId` 冪等防重）。
  - 新增同步持久化倉儲 [PomodoroStore.kt](app/src/main/java/com/example/notepad/pomodoro/PomodoroStore.kt)（`SharedPreferences` + 互斥鎖 + `StateFlow`）與集中協調器 [PomodoroController.kt](app/src/main/java/com/example/notepad/pomodoro/PomodoroController.kt)，整合 `AlarmManager.RTC_WAKEUP` 喚醒與 [PomodoroTimerService.kt](app/src/main/java/com/example/notepad/pomodoro/PomodoroTimerService.kt)（`foregroundServiceType="specialUse"`，於 [AndroidManifest.xml](app/src/main/AndroidManifest.xml) 宣告 `FOREGROUND_SERVICE`／`FOREGROUND_SERVICE_SPECIAL_USE` 與 subtype 屬性，並於 [proguard-rules.pro](app/proguard-rules.pro) 保留 `Service`）；通知列與鎖定畫面採系統原生倒數 Chronometer（零每秒喚醒），支援通知列「暫停／繼續／停止／重設」快捷動作（由 [PomodoroAlarmReceiver.kt](app/src/main/java/com/example/notepad/pomodoro/PomodoroAlarmReceiver.kt) 處理）。
  - 於 [NotificationChannelManager.kt](app/src/main/java/com/example/notepad/reminder/NotificationChannelManager.kt) 新增 4 組番茄鐘專用頻道（常駐倒數、完成音效＋震動、完成僅音效、完成無音效），搭配 `VibratorManager` 支援獨立音效與震動開關；於 [QuickNoteWidgetContract.kt](app/src/main/java/com/example/notepad/widget/QuickNoteWidgetContract.kt) 與 [AppNavigation.kt](app/src/main/java/com/example/notepad/ui/app/AppNavigation.kt) 新增 `OpenPomodoroTab` 深層連結點擊通知直達番茄鐘分頁；於 [MainActivity.kt](app/src/main/java/com/example/notepad/MainActivity.kt) 與 [BootCompletedReceiver.kt](app/src/main/java/com/example/notepad/reminder/BootCompletedReceiver.kt) 補齊啟動補結算與重開機鬧鐘恢復（不於 `BOOT_COMPLETED` 強啟前景服務）。
  - 升級 [PomodoroScreen.kt](app/src/main/java/com/example/notepad/ui/screens/PomodoroScreen.kt)：新增「自訂時長與提醒」對話框（專注 `1..120` 分、短休 `1..60` 分、長休 `1..60` 分、快捷預設與音效／震動開關；進行中修改不干擾當次倒數）、`ON_RESUME` 自動補結算、通知權限缺失提示橫幅，並修正今日總專注時長改為實際加總 `todayRecords.sumOf { it.durationMinutes }`（修正原寫死 `* 25`）。
- **Room 資料庫安全升級（Schema 匯出、移除破壞性重置與 `v3 → v8` 遷移測試）**：
  - 於 [AppDatabase.kt](app/src/main/java/com/example/notepad/data/local/AppDatabase.kt) 啟用 `exportSchema = true`、集中宣告 `ALL_MIGRATIONS`（`MIGRATION_3_4`～`MIGRATION_7_8`），並移除 `fallbackToDestructiveMigration(dropAllTables = true)` 避免未來升版遺漏或遷移異常時靜默清空使用者資料。
  - 於 [app/build.gradle.kts](app/build.gradle.kts) 與 [gradle/libs.versions.toml](gradle/libs.versions.toml) 設定 KSP `room.schemaLocation` 與 `androidTest` assets 路徑，匯出並納入版控 [8.json](app/schemas/com.example.notepad.data.local.AppDatabase/8.json)；加入僅限測試用之 `sqlite-jdbc`（不進入 APK）與 `room-testing` 依賴。
- **測試覆蓋擴充**：新增 [PomodoroTimerLogicTest.kt](app/src/test/java/com/example/notepad/pomodoro/PomodoroTimerLogicTest.kt)（4 項）、[AppDatabaseSchemaAndMigrationTest.kt](app/src/test/java/com/example/notepad/data/local/AppDatabaseSchemaAndMigrationTest.kt)（3 項，以真實 SQLite 實跑 `v3→v8` 遷移並逐表比對 `8.json` 欄位、索引與外鍵）與裝置端 [AppDatabaseMigrationTest.kt](app/src/androidTest/java/com/example/notepad/data/local/AppDatabaseMigrationTest.kt)（通過 `compileDebugAndroidTestKotlin`）；全專案 JVM 單元測試達 **30 個測試套件、160 項測試**（0 失敗、0 錯誤、0 Lint 錯誤，新增程式碼無額外警告）。

---

## [1.29.0] - 2026-12-17
### 新增與優化 (Added / Improved)
- **本機離線 ZIP 備份還原、記事圖片附件增量同步與小工具全域透明度同步（`LocalBackupManager` / `NoteAttachmentFileStore` / `SyncDocumentMapper` / `CloudSyncManager` / `GoogleDriveRemoteDataSource`）**：
  - **純 JVM 附件檔儲存與共用轉換器**：
    - 新增 [NoteAttachmentFileStore.kt](app/src/main/java/com/example/notepad/data/local/NoteAttachmentFileStore.kt)（並開放 [NoteImageStorage.kt](app/src/main/java/com/example/notepad/data/local/NoteImageStorage.kt) `resolveImageDir`）：強制單層安全檔名檢核（阻擋 `..`、`/`、`\` 與路徑穿越）、單檔 `20 MB` 上限、暫存檔＋原子更名寫入與安全刪除。
    - 抽離 [SyncDocumentMapper.kt](app/src/main/java/com/example/notepad/data/sync/SyncDocumentMapper.kt) 供雲端同步與本機備份共用全部實體與設定序列化邏輯（消除重複並精簡 `CloudSyncManager`）。
  - **Google Drive 記事圖片附件增量同步與孤兒圖檔清理**：
    - 擴充 [CloudRemoteDataSource.kt](app/src/main/java/com/example/notepad/data/sync/CloudRemoteDataSource.kt)（預設相容之二進位介面）、[SyncPreferences.kt](app/src/main/java/com/example/notepad/data/preferences/SyncPreferences.kt)（`resolveGoogleDriveAttachmentPrefix()`，以 `dayflow_att_` 搭配 `spaceKey` 區隔）與 [GoogleDriveRemoteDataSource.kt](app/src/main/java/com/example/notepad/data/sync/GoogleDriveRemoteDataSource.kt)：實作分頁列舉（`nextPageToken`）、以位元組安全 `okio.Buffer` 進行 `multipart/related` 上傳（避免 JPEG 經 UTF-8 轉碼損毀）、下載、刪除與「帳號＋檔名」隔離之 `fileId` 快取（404 自動驅逐）。
    - 升級 [CloudSyncManager.kt](app/src/main/java/com/example/notepad/data/sync/CloudSyncManager.kt)（維持 Room v8 無需 Migration）：`NOTE` 文件改以 `imageFileNames`（安全單層檔名）同步，上傳快照前先補傳缺失圖檔、寫入資料庫前先下載缺失圖檔（避免破圖）；向下相容不含 `imageFileNames` 之舊版快照並於 `NO_OP` 自動補傳既有機上圖片；僅清理本機與本次同步明確移除且無其他存活記事引用的孤兒圖檔（避免誤刪共用圖檔或他機剛上傳中之圖片）。
  - **小工具全域霧面透明度跨裝置同步**：
    - 於 `SETTINGS_global` 納入 `widgetGlobalOpacityPercent`（單一小工具 `appWidgetId` 個別覆寫維持本機保存，舊版快照缺欄時保留既有本機值）；於 [AppNavigation.kt](app/src/main/java/com/example/notepad/ui/app/AppNavigation.kt)（全域調整與 `settingsUpdatedAt` 回填）、[WidgetAppearanceConfigureActivity.kt](app/src/main/java/com/example/notepad/widget/WidgetAppearanceConfigureActivity.kt)（套用至全部小工具時標記待同步）與 [MainActivity.kt](app/src/main/java/com/example/notepad/MainActivity.kt) 完成串接。
  - **本機離線 ZIP 全機備份與還原（零新增第三方套件）**：
    - 新增 [LocalBackupManager.kt](app/src/main/java/com/example/notepad/data/sync/LocalBackupManager.kt)（透過 `CloudSyncManager.withSyncLock` 互斥鎖與 Room `withTransaction` 保護）：透過 Android SAF 匯出 `DayFlow_Backup_YYYYMMDD_HHmm.zip`（含 R8 安全 Moshi `manifest.json`、沿用 `GoogleDriveSyncPayloadSerializer` 之 `snapshot.json` 與 `images/*`），略過本機遺失圖檔並於提示回報。
    - 還原前先以串流邊界檢核防 ZIP-Slip、項目數（`600`）與解壓總量（`200 MB`）上限，並於 [CloudSyncDialog.kt](app/src/main/java/com/example/notepad/ui/components/CloudSyncDialog.kt) 新增 `BackupRestoreConfirmDialog` 顯示實際解析筆數，提供「**合併還原（推薦，LWW）**」與「**完整覆蓋還原（清空重寫、寫入 `SyncTombstone` 防雲端誤復原、二次確認警告）**」；還原後自動重排鬧鐘與每日摘要、清理未引用舊圖檔（含合併略過之較舊備份圖檔）並刷新五大桌面小工具。
    - 於 [AppSettingsDialog.kt](app/src/main/java/com/example/notepad/ui/components/AppSettingsDialog.kt) 將第六分類升級為「`雲端同步與本機備份`」，新增「匯出備份」與「匯入還原」按鈕卡片。
- **測試覆蓋擴充**：新增 [LocalBackupManagerTest.kt](app/src/test/java/com/example/notepad/data/sync/LocalBackupManagerTest.kt)（4 項）並擴充 [CloudSyncManagerTest.kt](app/src/test/java/com/example/notepad/data/sync/CloudSyncManagerTest.kt)（6 → 8 項）與 [GoogleDriveRemoteDataSourceTest.kt](app/src/test/java/com/example/notepad/data/sync/GoogleDriveRemoteDataSourceTest.kt)（2 → 3 項），全專案單元測試達 **28 個測試套件、153 項測試**（0 失敗、0 錯誤、0 Lint 錯誤，新增檔案無額外 Lint 警告）。

---

## [1.28.1] - 2026-12-17
### 介面優化 (UI/UX Polish)
- **五大桌面小工具背景升級為三層霧面磨砂玻璃質感（`widget_frosted_background` / `WidgetAppearance` / `WidgetOpacityControl`）**：
  - 建立共用的 [widget_frosted_background.xml](app/src/main/res/layout/widget_frosted_background.xml) 與 8 項淺／深色自適應繪圖資源，由五大桌面小工具根版面（`widget_quick_note.xml`、`widget_todo.xml`、`widget_today_schedule.xml`、`widget_calendar.xml`、`widget_timetable.xml`）以 `<include>` 統一引入，將 `1%..99%` 半透明背景由單一平面色塊升級為三層霧面磨砂結構（`0%` 維持完全透明、`100%` 維持實色 `widget_bg` 完全不透明）：
    1. **柔霧漸層底板**：[widget_bg_frosted_base.xml](app/src/main/res/drawable/widget_bg_frosted_base.xml)（淺色）與 [drawable-night/widget_bg_frosted_base.xml](app/src/main/res/drawable-night/widget_bg_frosted_base.xml)（深色），結合對角漸層與左上微光暈，由 `setImageAlpha` 控制。
    2. **1:1 無縫平鋪細緻霧紋**：[widget_frost_noise.png](app/src/main/res/drawable-nodpi/widget_frost_noise.png)（`128×128` 無縫霧面磨砂顆粒紋理）搭配 [widget_frost_noise_tile.xml](app/src/main/res/drawable/widget_frost_noise_tile.xml)（深色版本 `alpha="0.58"`）設於 `android:background` 確保不拉伸，並透過 [widget_bg_clip_mask.xml](app/src/main/res/drawable/widget_bg_clip_mask.xml) 與 `clipToOutline` 精準裁切於 `20dp` 圓角內。
    3. **雙層霧面玻璃高光邊框**：[widget_bg_frosted_rim.xml](app/src/main/res/drawable/widget_bg_frosted_rim.xml)（淺色）與 [drawable-night/widget_bg_frosted_rim.xml](app/src/main/res/drawable-night/widget_bg_frosted_rim.xml)（深色），兼顧淺色與深色桌布輪廓清晰度。
  - 更新 [WidgetAppearance.kt](app/src/main/java/com/example/notepad/widget/WidgetAppearance.kt)：於 `WidgetOpacityLogic` 新增 `toFrostNoiseAlphaInt`（峰值 `217`）與 `toFrostRimAlphaInt`（峰值 `235`）兩端平滑淡入淡出包絡計算，更新等級標籤為「`輕霧高透明`／`柔霧半透明`／`濃霧微透明`」；`applySurfaceOpacity` 同步切換三層可見度與透明度，`applyCardBackgroundOpacity` 於半透明區間改以乳白（`#FFFFFF`）與冷煙灰（`#363E4F`）柔霧著色（文字、圖示與按鈕維持 100% 不透明，保留既有呼叫介面相容性）。
  - 更新 [WidgetOpacityControl.kt](app/src/main/java/com/example/notepad/widget/WidgetOpacityControl.kt) 與 [AppSettingsDialog.kt](app/src/main/java/com/example/notepad/ui/components/AppSettingsDialog.kt)：內建即時預覽改以相同漸層底板、`ShaderBrush` 重複平鋪 `widget_frost_noise` 與雙層細框誠實呈現三層霧面效果（不套用與實際桌面不符的假桌布高斯模糊），並明確註記受 Android 系統限制，第三方小工具無法對後方即時桌布執行高斯模糊。
- **測試覆蓋擴充**：更新 [WidgetOpacityLogicTest.kt](app/src/test/java/com/example/notepad/widget/WidgetOpacityLogicTest.kt)，補齊霧紋與高光邊框於 `0%`／`5%`／`25%`／`50%`／`75%`／`95%`／`100%` 之邊界與峰值驗證及新繁中等級摘要斷言（全專案 **27 套件、146 項測試** 0 失敗、0 Lint 錯誤，新增資源與程式碼無額外 Lint 警告）。

---

## [1.28.0] - 2026-12-16
### 新增與優化 (Added / Improved)
- **五大桌面小工具背景透明度調整（全域一鍵套用＋單一小工具個別微調，`WidgetAppearance` / `WidgetOpacityControl` / `WidgetAppearanceConfigureActivity`）**：
  - 新增 [WidgetAppearance.kt](app/src/main/java/com/example/notepad/widget/WidgetAppearance.kt)（含 `WidgetOpacityLogic`、`WidgetAppearancePreferences`、`WidgetAppearanceHelper`）：支援 `0%`（完全透明）至 `100%`（完全不透明，預設值）每 `5%` 一階調整；外層底板透過獨立 `ImageView`（`widget_bg_image`）搭配 `setImageAlpha` 渲染，內層卡片（`widget_card_bg`）以 Android 12+ `setColorStateList(notNight, night)` 分層著色（`0.85x` 柔和倍率），確保**文字、圖示、核取方塊與按鈕維持 100% 清晰不透明**，並保留圓角邊框與系統淺／深色模式即時切換。
  - 新增共用調整卡片 [WidgetOpacityControl.kt](app/src/main/java/com/example/notepad/widget/WidgetOpacityControl.kt)：內建模擬漸層桌布即時半透明預覽、`5%` 刻度滑桿（拖曳即時預覽、放手才寫入刷新）與 `0% / 25% / 50% / 75% / 100%` 快捷按鈕。
  - 升級全部五款桌面小工具版面（`widget_quick_note.xml`、`widget_todo.xml`、`widget_today_schedule.xml`、`widget_calendar.xml`、`widget_timetable.xml` 及 `widget_timetable_day_item.xml`）、五組 `AppWidgetProvider`（含 `onDeleted` 孤兒設定清理）、`QuickNoteWidgetService`、`ToDoWidgetRowBinder` 與 `TodayScheduleWidgetRowBinder`。
  - **雙入口調整**：
    - **全域調整**：於 [AppSettingsDialog.kt](app/src/main/java/com/example/notepad/ui/components/AppSettingsDialog.kt)「`月曆與桌面小工具`」分類（由 [AppNavigation.kt](app/src/main/java/com/example/notepad/ui/app/AppNavigation.kt) 串接）一次調整並即時刷新全部五款桌面小工具（隨「重設」恢復 `100%`）。
    - **個別調整**：整合至 [CalendarWidgetConfigureActivity.kt](app/src/main/java/com/example/notepad/widget/CalendarWidgetConfigureActivity.kt) 與 [QuickNoteWidgetConfigureActivity.kt](app/src/main/java/com/example/notepad/widget/QuickNoteWidgetConfigureActivity.kt)，並新增 [WidgetAppearanceConfigureActivity.kt](app/src/main/java/com/example/notepad/widget/WidgetAppearanceConfigureActivity.kt)（於 [AndroidManifest.xml](app/src/main/AndroidManifest.xml) 註冊，搭配 `todo_widget_info.xml`、`today_schedule_widget_info.xml`、`timetable_widget_info.xml` 之 `reconfigurable|configuration_optional`），首次拖放不中斷，長按小工具即可針對單一實例或全部小工具調整透明度。
- **測試覆蓋擴充**：新增 [WidgetOpacityLogicTest.kt](app/src/test/java/com/example/notepad/widget/WidgetOpacityLogicTest.kt)（3 項，驗證範圍限制與 5% 刻度對齊、外層與內層 Alpha 分層換算、ARGB 替換與繁中說明格式化），全專案單元測試達 **27 個測試套件、146 項測試**（0 失敗、0 Lint `NewApi`/`ObsoleteSdkInt`/`UnusedResources`）。

---

## [1.27.0] - 2026-12-15
### 新增與優化 (Added / Improved)
- **優化待辦事項截止日期選擇體驗（`ToDoDueDateLogic` / `ToDoDueDateSection` / `ToDoDatePickerDialog`）**：
  - 新增 [ToDoDueDateLogic.kt](app/src/main/java/com/example/notepad/data/local/entity/ToDoDueDateLogic.kt)：提供午夜時間戳正規化、自動去重之常用快捷日期計算（今天／明天／後天／本週六〔週六當天顯示下週六〕／下週一／7 天後，例如週五自動省略重複的本週六、週日省略重複的下週一）、DST 安全天數差計算、含中文星期格式化、相對倒數／明日警示／逾期狀態分級與安全年月位移（`1900–2100`）。
  - 升級 [ItemDialogs.kt](app/src/main/java/com/example/notepad/ui/components/ItemDialogs.kt) 並由 `AddToDoDialog` 與 `EditToDoDialog` 全面共用（同步涵蓋待辦頁、詳情頁、月曆頁與記事轉待辦全部 6 處入口，維持 Room v8 與既有資料相容）：
    - **移除狹窄的年／月／日 `+-` 步進列與編輯頁陽春勾選框**，改為可點擊的**日期摘要卡**（清楚顯示含星期之完整日期如 `2026年12月18日（週五）`、彩色相對倒數／明日警示／逾期狀態與一鍵 `✕` 清除鈕）。
    - **快捷日期標籤列**：修復既有「今天／明天」標籤未高亮選取狀態的問題，補齊「後天／本週六／下週一／7 天後／自訂日期」並顯示對應精簡日期（如 `本週六 12/19`），支援再次點擊已選標籤一鍵取消。
    - **獨立寬敞月曆選擇彈窗（`ToDoDatePickerDialog`）**：將「瀏覽月份」與「已選日期」狀態分離（翻看上下月不會誤改原已選日期），沿用使用者自訂 `CalendarStyle` 與高對比配色，支援**左右滑動換月**、**點擊「`YYYY年 M月 ▾`」展開年份快捷列＋3×4 月份網格快速跳轉**、「回本月／選今天／清除日期」與**點選日期立即套用關閉**。
- **測試覆蓋擴充**：新增 [ToDoDueDateLogicTest.kt](app/src/test/java/com/example/notepad/data/local/entity/ToDoDueDateLogicTest.kt)（4 項，驗證平日／週末快捷去重、時分正規化比對、星期與相對狀態格式化及跨年邊界位移），全專案單元測試達 **26 個測試套件、143 項測試**（0 失敗、0 Lint `NewApi`/`UnusedResources`）。

---

## [1.26.1] - 2026-12-15
### 介面優化 (UI/UX Polish)
- **課表課程格改為彩色邊框上色（`TimetableScreen` / `TimetableWidgetProvider` / `TimetableWidgetLogic`）**：
  - 調整 [TimetableScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableScreen.kt) 之 `TimetableCourseCell`：課程格由實心色塊底色改為中性卡片底色（`MaterialTheme.colorScheme.surface`）搭配 `2.dp` 課程主題色彩色邊框（`BorderStroke(2.dp, Color(course.color))`），課程名稱與地點／備註文字自動採用淺／深色主題高對比字色（`onSurface`／`onSurfaceVariant`），同步將編輯對話框選色標籤更新為「`課程邊框顏色`」。
  - 同步調整桌面課表小工具 [widget_timetable_cell_bg.xml](app/src/main/res/drawable/widget_timetable_cell_bg.xml)（透明底＋`1.5dp` 圓角邊框）、[TimetableWidgetLogic.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetLogic.kt)（`borderColorInt`）、[TimetableWidgetProvider.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetProvider.kt)（主文字自動適配淺／深色桌面主題）與預覽版面 [widget_preview_layout_timetable.xml](app/src/main/res/layout/widget_preview_layout_timetable.xml)、[widget_preview_timetable.xml](app/src/main/res/drawable/widget_preview_timetable.xml)，並於 [TimetableWidgetLogicTest.kt](app/src/test/java/com/example/notepad/widget/TimetableWidgetLogicTest.kt) 補齊 `borderColorInt` 驗證（25 套件、139 項測試全數通過、0 Lint Error）。

---

## [1.26.0] - 2026-12-15
### 品牌識別與圖示升級 (Branding & Icon)
- **App 更名為 `DayFlow` 並全面升級向量自適應啟動圖示（`strings.xml` / `ic_launcher_*`）**：
  - 於 [strings.xml](app/src/main/res/values/strings.xml) 將應用程式顯示名稱更新為 **`DayFlow`**（完整保留原 `applicationId = com.example.notepad`，覆蓋安裝不遺失既有資料與 Google Drive 授權）。
  - 重新設計並建立品牌一致之向量自適應圖示（Adaptive Icon，所有核心元素落於嚴格安全區內，圓形／方圓／圓角方形皆完整置中不裁切）：
    - [ic_launcher_background.xml](app/src/main/res/drawable/ic_launcher_background.xml)：品牌靛藍對角漸層底色（`#2F6DF6` → `#1E4ED8` → `#14255C`）搭配右上微暖金光暈。
    - [ic_launcher_foreground.xml](app/src/main/res/drawable/ic_launcher_foreground.xml)：柔白圓角筆記頁（右上以平滑負空間弧缺口襯托暖金漸層彎月，呼應農曆與提醒），紙面呈現極簡記事橫線與品牌藍俐落打勾。
    - [ic_launcher_monochrome.xml](app/src/main/res/drawable/ic_launcher_monochrome.xml)：新增 Android 13+ Material You 動態配色單色主題圖示層，並於 [ic_launcher.xml](app/src/main/res/mipmap-anydpi/ic_launcher.xml) 與 [ic_launcher_round.xml](app/src/main/res/mipmap-anydpi/ic_launcher_round.xml) 註冊 `<monochrome>`。
    - 同步以相同幾何重新產生 `mipmap-mdpi`～`xxxhdpi` 備援圖示（具透明圓角邊距）並清除過時點陣前景檔，使 Android Lint `MonochromeLauncherIcon` 與 `IconLauncherShape` 告警同步歸零（0 Error、139 項單元測試全數通過）。

---

## [1.25.0] - 2026-12-15
### 新增與優化 (Added / Improved)
- **主介面導覽列自訂：課表分頁可自由移除／加回、其餘四項核心分頁不可移除、全部分頁（含課表）支援交換位置（`MainNavTab` / `MainNavTabLogic` / `ThemePreferences` / `AppSettingsDialog` / `AppNavigation` / `CloudSyncManager`）**：
  - 擴充 [ThemePreferences.kt](app/src/main/java/com/example/notepad/data/preferences/ThemePreferences.kt) 新增 `MainNavTab`（僅 `TIMETABLE` 設為 `isRemovable = true`，`NOTES`／`TASK`／`CALENDAR`／`SCHEDULE` 皆為不可移除核心分頁）與 `MainNavTabLogic`（順序正規化、可見分頁解析、任意兩分頁互換 `swapTabs`、隱藏課表時越過隱藏項之可見相鄰移動 `moveVisibleTab`、安全編解碼與設定摘要），並於 `PersonalizationSettings` 新增 `showTimetableTab` 與 `navTabOrder` 持久化至 DataStore（維持 Room v8 無需資料庫遷移）。
  - 擴充 [CloudSyncManager.kt](app/src/main/java/com/example/notepad/data/sync/CloudSyncManager.kt) 將主介面課表顯示開關與分頁順序完整納入 Google 雲端硬碟雙向同步（完全向下相容舊版雲端設定快照）。
  - 擴充 [NavigationKeys.kt](app/src/main/java/com/example/notepad/ui/app/NavigationKeys.kt) 提供共用 `toNavRoute()` 與 `navIcon()` 對應，並升級 [AppSettingsDialog.kt](app/src/main/java/com/example/notepad/ui/components/AppSettingsDialog.kt) 新增「`主介面導覽列`」摺疊分類：提供「顯示課表分頁」開關（關閉時保留原課表資料與小工具並提供一鍵加回按鈕）、即時底部導覽預覽列、點選任兩分頁直接交換位置、右側 `↑`／`↓` 微調與一鍵恢復預設順序。
  - 升級 [AppNavigation.kt](app/src/main/java/com/example/notepad/ui/app/AppNavigation.kt) 依使用者設定動態渲染 `NavigationSuiteScaffold` 項目順序與課表顯示狀態；若使用者於課表頁面關閉顯示則自動安全切換至首個可見分頁，並維持透過桌面課表小工具深層連結開啟課表的相容提示。
- **測試覆蓋擴充**：擴充 [ThemePreferencesTest.kt](app/src/test/java/com/example/notepad/data/preferences/ThemePreferencesTest.kt)（+2 項，達 8 項，驗證僅課表可移除約束、含課表任意兩分頁交換、隱藏課表時移動、異常字串正規化與持久化重設）與 [CloudSyncManagerTest.kt](app/src/test/java/com/example/notepad/data/sync/CloudSyncManagerTest.kt)（驗證導覽列設定跨裝置雙向同步），全專案單元測試達 **25 個測試套件、139 項測試**（0 失敗、0 Lint `NewApi`/`ObsoleteSdkInt`/`UnusedResources`）。

---

## [1.24.0] - 2026-12-15
### 新增與優化 (Added / Improved)
- **課表多學期管理（保留當學期、自由新增下學期課表）與「檢視／編輯模式」防誤觸鎖定（`TimetableModels` / `TimetablePreferences` / `TimetableScreen` / `TimetableWidgetLogic` / `CloudSyncManager`）**：
  - 擴充 [TimetableModels.kt](app/src/main/java/com/example/notepad/data/local/entity/TimetableModels.kt) 新增 `TimetableSemester`，升級 `TimetableState` 保存多學期清單（`semesters`）與目前學期識別碼（`activeSemesterId`）並維持 `periods`／`courses` 相容屬性；新增 `suggestNextSemesterName`（如 `115-1` → `115-2` → `116-1`）、`addSemester`（可選擇沿用目前學期節數與時間或套用預設 12 節）、`selectSemester`、`renameSemester` 與 `deleteSemester`（至少保留 1 個學期）；升級 `TimetableCodec` 完整支援多學期 JSON 與雲端 Payload 編解碼，並自動無損升級既有單學期資料與雲端快照。
  - 擴充 [TimetablePreferences.kt](app/src/main/java/com/example/notepad/data/preferences/TimetablePreferences.kt) 與 [CloudSyncManager.kt](app/src/main/java/com/example/notepad/data/sync/CloudSyncManager.kt)：持久化與 Google 雲端硬碟雙向同步全部學期課表與目前學期切換狀態（維持 Room v8 無需資料庫遷移）。
  - 升級 [TimetableWidgetLogic.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetLogic.kt)：存在多個學期時，桌面課表小工具「整週模式」標題自動顯示目前學期名稱（單學期維持「每週課表」），並隨學期切換即時更新桌面顯示。
  - 升級 [TimetableScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableScreen.kt)：
    - **多學期切換與管理**：頂部列新增學期下拉選單，可於不刪除當學期的前提下隨時切換學期、`＋ 新增學期課表`（可自訂名稱並選擇是否沿用目前節數／時間）、`重新命名目前學期` 及 `刪除目前學期`（二次確認並於僅剩 1 學期時保護不可刪除）。
    - **預設唯讀檢視與「編輯」鎖定鍵**：進入課表預設為唯讀檢視模式（`isEditMode = false`），直接點擊節數、時間或空白課程格不會誤觸修改，並隱藏增減列與底部加列控制；點擊已有課程格僅開啟唯讀課程詳情視窗（`CourseDetailReadOnlyDialog`，附「進入編輯模式修改」快捷鍵）。按下頂部顯眼「`編輯`」鍵後解鎖編輯模式（按鈕切換為「`✓ 完成`」），方展開編輯工具列並允許修改節數、時間、課程與增減列。
- **測試覆蓋擴充**：擴充 [TimetableLogicAndCodecTest.kt](app/src/test/java/com/example/notepad/data/local/entity/TimetableLogicAndCodecTest.kt)（+1 項，達 10 項，驗證多學期新增保留原學期、自動建議下學期名稱、切換／重新命名／刪除保護、舊版單學期 JSON 無損升級與 DataStore 持久化）、[TimetableWidgetLogicTest.kt](app/src/test/java/com/example/notepad/widget/TimetableWidgetLogicTest.kt) 與 [CloudSyncManagerTest.kt](app/src/test/java/com/example/notepad/data/sync/CloudSyncManagerTest.kt)（驗證多學期跨裝置雙向同步），全專案單元測試達 **25 個測試套件、137 項測試**（0 失敗、0 Lint `NewApi`/`ObsoleteSdkInt`/`UnusedResources`）。

---

## [1.23.0] - 2026-12-15
### 新增與優化 (Added / Improved)
- **課表一門課一次選擇多節課（支援同日與跨星期多選、`TimetableModels` / `TimetablePreferences` / `TimetableScreen`）**：
  - 擴充 [TimetableModels.kt](app/src/main/java/com/example/notepad/data/local/entity/TimetableModels.kt) 新增 `TimetableSlot` 與選填欄位 `TimetableCourse.groupId`（完整向下相容舊資料與雲端同步快照），並實作 `findRelatedSlots`（`groupId` 精準匹配＋舊版欄位自動歸納）、`findConflictingCourses`、`upsertCourseSlots`、`removeCourseSlots` 與 `formatSelectedSlotsSummary`。
  - 擴充 [TimetablePreferences.kt](app/src/main/java/com/example/notepad/data/preferences/TimetablePreferences.kt) 新增多節原子寫入 `upsertCourseSlots` 與批次清除 `removeCourseSlots`。
  - 升級 [TimetableScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableScreen.kt) 之 `EditTimetableCourseDialog`：新增「週一～週五切換列（顯示每日已選節數）」與「當日 1～N 節多選格」，一門課可一次勾選同日多節或跨星期多節；編輯既有課程時自動帶出同門課全部節次供同步修改或增減節次，勾選已有其他課程的時段即時顯示覆蓋警示，清除時支援「僅清除此格」或「清除整門課（全部 N 節）」（均經二次確認）。
- **測試覆蓋擴充**：擴充 [TimetableLogicAndCodecTest.kt](app/src/test/java/com/example/notepad/data/local/entity/TimetableLogicAndCodecTest.kt)（+1 項，達 9 項，驗證同日／跨日多選、群組編輯、衝突偵測、舊版相容歸納與多節持久化），全專案單元測試達 **25 個測試套件、136 項測試**（0 失敗、0 Lint `NewApi`/`ObsoleteSdkInt`/`UnusedResources`）。

---

## [1.22.0] - 2026-12-14
### 新增與優化 (Added / Improved)
- **課表列數自由增減（1～15 列上限，`TimetableModels` / `TimetablePreferences` / `TimetableScreen`）**：
  - 擴充 [TimetableModels.kt](app/src/main/java/com/example/notepad/data/local/entity/TimetableModels.kt)（`MIN_PERIOD_COUNT = 1`、`DEFAULT_PERIOD_COUNT = 12`、`MAX_PERIOD_COUNT = 15`，補齊第 13～15 節預設時間；新增 `addPeriod`、`removePeriod`、`removeLastPeriod`、`countCoursesInPeriod`；刪除任意列時自動遞補下方節次與課程索引，並完整保留 JSON 與雲端 Payload 動態列數）與 [TimetablePreferences.kt](app/src/main/java/com/example/notepad/data/preferences/TimetablePreferences.kt)。
  - 升級 [TimetableScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableScreen.kt)：頂部列顯示 `目前列數/15 列` 與「`-` 減列／`+ 加列`」按鈕，列表底端提供「`＋ 新增第 N 列（上限 15 列）`」快捷列，編輯節次對話框內亦支援「`刪除此列`」（所有刪列操作均附二次確認並顯示受影響課程堂數）。
- **第五款桌面小工具：雙模式每週課表小工具（`TimetableWidgetProvider` / `TimetableWidgetLogic` / `TimetableWidgetPreferences`）**：
  - 新增 [TimetableWidgetLogic.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetLogic.kt)、[TimetableWidgetPreferences.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetPreferences.kt) 與 [TimetableWidgetProvider.kt](app/src/main/java/com/example/notepad/widget/TimetableWidgetProvider.kt)（註冊於 [AndroidManifest.xml](app/src/main/AndroidManifest.xml)），並於 [QuickNoteWidgetContract.kt](app/src/main/java/com/example/notepad/widget/QuickNoteWidgetContract.kt) 與 [AppNavigation.kt](app/src/main/java/com/example/notepad/ui/app/AppNavigation.kt) 串接 `WidgetDeepLink.OpenTimetableTab`。
  - 支援頂部一鍵切換雙模式：**預設「整週 N×7 課表網格」**（固定表頭、最多 15 列垂直捲動、課程色塊套用圓角染色與 WCAG 自動對比字色、今日欄自動標註）與 **「今日課表清單」**（含星期一～週五切換箭頭與週末自動預覽週一），點擊標題或任一課程直達課表分頁；配備 Android 12+ 擬真即時預覽版面（`widget_preview_layout_timetable`）與選單圖示（`ic_widget_picker_timetable`），並於課表異動、雲端同步與開機復原（[MainActivity.kt](app/src/main/java/com/example/notepad/MainActivity.kt) / [BootCompletedReceiver.kt](app/src/main/java/com/example/notepad/reminder/BootCompletedReceiver.kt)）自動刷新。
- **測試覆蓋擴充**：擴充 [TimetableLogicAndCodecTest.kt](app/src/test/java/com/example/notepad/data/local/entity/TimetableLogicAndCodecTest.kt)（+1 項，驗證 1～15 列邊界、刪列課程遞補與持久化）並新增 [TimetableWidgetLogicTest.kt](app/src/test/java/com/example/notepad/widget/TimetableWidgetLogicTest.kt)（3 項），全專案單元測試達 **25 個測試套件、135 項測試**（0 失敗、0 Lint `NewApi`/`ObsoleteSdkInt`/`UnusedResources`）。

---

## [1.21.0] - 2026-12-14
### 新增 (Added)
- **12×7 每週課表模組（置於「待辦」與「月曆」中間，`TimetableScreen` / `TimetablePreferences` / `TimetableLogic` / `TimetableCodec`）**：
  - 於 [NavigationKeys.kt](app/src/main/java/com/example/notepad/ui/app/NavigationKeys.kt) 新增 `TimetableRoute`，並於 [AppNavigation.kt](app/src/main/java/com/example/notepad/ui/app/AppNavigation.kt) 底部導覽列「待辦」與「月曆」之間加入「`課表`」分頁（`記事`、`待辦`、`課表`、`月曆`、`時間規畫表` 五大主入口）。
  - 新增 [TimetableModels.kt](app/src/main/java/com/example/notepad/data/local/entity/TimetableModels.kt)（12 列 × 7 欄資料結構、預設 12 節與時間、兩行時間智慧拆行、R8 安全顯式 Moshi JSON／雲端 Payload 編解碼）與 [TimetablePreferences.kt](app/src/main/java/com/example/notepad/data/preferences/TimetablePreferences.kt)（DataStore 持久化，維持 Room v8 無需資料庫升級）。
  - 新增 [TimetableScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TimetableScreen.kt)：固定表頭且一屏完整顯示全部 7 欄（第 1 欄「節數」、第 2 欄「時間」、第 3–7 欄「週一～週五」，今日星期自動淡色標註），12 列垂直捲動；點擊任一列的節數或時間可自由修改文字並搭配原生 `TimePickerDialog` 快捷填寫；點擊課程格可編輯「課程名稱、教室／地點、授課教師／備註與自訂底色（自動套用 WCAG 高對比字色）」，清除單一課程、清空全部課程與重設預設節次時間皆附確認防誤刪。
  - 擴充 [SyncMetadata.kt](app/src/main/java/com/example/notepad/data/local/entity/SyncMetadata.kt)（新增 `SyncEntityType.TIMETABLE`）、[CloudSyncManager.kt](app/src/main/java/com/example/notepad/data/sync/CloudSyncManager.kt) 與 [MainActivity.kt](app/src/main/java/com/example/notepad/MainActivity.kt)，將 12×7 課表完整納入離線優先 Google 雲端硬碟雙向同步（LWW 合併）。
- **測試覆蓋擴充**：新增 [TimetableLogicAndCodecTest.kt](app/src/test/java/com/example/notepad/data/local/entity/TimetableLogicAndCodecTest.kt)（7 項）並於 [CloudSyncManagerTest.kt](app/src/test/java/com/example/notepad/data/sync/CloudSyncManagerTest.kt) 補齊課表跨裝置雙向同步測試（+1 項），全專案單元測試達 **24 個測試套件、131 項測試**（0 失敗、0 Lint `NewApi`/`ObsoleteSdkInt`/`UnusedResources`）。

---

## [1.20.1] - 2026-12-09
### 介面優化 (UI/UX Polish)
- **月曆頁面按鈕配置對齊（`CalendarScreen`）**：將 [CalendarScreen.kt](app/src/main/java/com/example/notepad/ui/screens/CalendarScreen.kt) 原本置於「📋 該日待做事項」旁的「`加提醒`」按鈕移至「🔔 該日提醒事項」標題列右側，讓「該日記事 → 加記事」、「該日待做事項 → 加待辦」、「該日提醒事項 → 加提醒」三大區塊各自對應直覺入口並避免標題列擁擠。

---

## [1.20.0] - 2026-12-08
### 新增與優化 (Added / Improved)
- **通知體驗升級（第二階段）：每日摘要通知、勿擾時段、群組折疊＋豐富內文與進階通知診斷設定**：
  - 擴充 [NotificationPreferences.kt](app/src/main/java/com/example/notepad/data/preferences/NotificationPreferences.kt)（`NotificationSettings`、`QuietHoursBehavior`：靜音送達／順延至結束）並納入 [CloudSyncManager.kt](app/src/main/java/com/example/notepad/data/sync/CloudSyncManager.kt) 跨裝置雙向同步（完全向下相容既有雲端檔案與 Room v8）。
  - 新增純業務邏輯 [NotificationExperienceLogic.kt](app/src/main/java/com/example/notepad/reminder/NotificationExperienceLogic.kt)：涵蓋跨午夜與同日勿擾判斷、勿擾結束順延時間計算、每日摘要下次觸發時刻與 `InboxStyle` 內容彙整（逾期／今日到期／今日時間規劃／子步驟進度）、關聯待辦優先級與子步驟進度豐富內文組裝及設定摘要格式化。
  - 新增 [NotificationChannelManager.kt](app/src/main/java/com/example/notepad/reminder/NotificationChannelManager.kt) 統一維護三大系統頻道（任務提醒、勿擾靜音、每日摘要）、多則提醒群組折疊（`GROUP_KEY_REMINDERS` + 空群組摘要自動清理）與一鍵測試通知。
  - 新增 [DailyDigestReceiver.kt](app/src/main/java/com/example/notepad/reminder/DailyDigestReceiver.kt)（註冊於 [AndroidManifest.xml](app/src/main/AndroidManifest.xml)）並擴充 [ReminderScheduler.kt](app/src/main/java/com/example/notepad/reminder/ReminderScheduler.kt) 與 [ReminderReceiver.kt](app/src/main/java/com/example/notepad/reminder/ReminderReceiver.kt)：支援每日固定時刻推送當日摘要並自動排定次日鬧鐘（開機／App 更新與總開關切換自動同步）、勿擾時段靜音或自動順延重排、通知內文自動呈現關聯待辦優先級與子步驟進度。
  - 升級 [AppSettingsDialog.kt](app/src/main/java/com/example/notepad/ui/components/AppSettingsDialog.kt) 與 [AppNavigation.kt](app/src/main/java/com/example/notepad/ui/app/AppNavigation.kt)：「提醒與系統通知」分類新增 Android 12+ 精準鬧鐘權限檢查與導向、每日摘要開關與時間選擇（含快捷預設與 `TimePickerDialog`）、勿擾時段起迄時間與行為切換、系統音效頻道直達與「發送測試通知」按鈕。
- **測試覆蓋擴充**：新增 [NotificationExperienceLogicTest.kt](app/src/test/java/com/example/notepad/reminder/NotificationExperienceLogicTest.kt)（8 項），全專案單元測試達 **23 個測試套件、123 項測試**（0 失敗、0 Lint `NewApi`/`ObsoleteSdkInt`/`UnusedResources`）。

---

## [1.19.0] - 2026-12-03
### 新增與優化 (Added / Improved)
- **通知體驗升級：通知列免開 App 快捷動作＋深層連結直達＋App 內提醒卡片快速延後（`ReminderActionLogic` / `ReminderActionReceiver` / `ReminderReceiver` / `ReminderScheduler`）**：
  - 新增 [ReminderActionLogic.kt](app/src/main/java/com/example/notepad/reminder/ReminderActionLogic.kt)（`SnoozeOption`：延後 15 分鐘／延後 1 小時／明天早上 09:00、無碰撞 `PendingIntent` requestCode 計算與提示格式化）與 [ReminderActionReceiver.kt](app/src/main/java/com/example/notepad/reminder/ReminderActionReceiver.kt)（註冊於 [AndroidManifest.xml](app/src/main/AndroidManifest.xml)）。
  - 升級 [ReminderReceiver.kt](app/src/main/java/com/example/notepad/reminder/ReminderReceiver.kt) 系統通知：
    - 內建三顆免開 App 快捷按鈕：**「`✓ 標記完成`」**（連動完成關聯待辦、重複任務自動產生下期、取消其餘未觸發提醒並刷新桌面小工具）、**「`延後 15 分`」**、**「`延後 1 小時`」**（重置 `isFired = false` 並立即重新排程系統鬧鐘）。
    - 點擊通知本體改為深層連結直達：若有關聯待辦直接進入 `TaskDetailScreen`，否則直達「提醒事項」分頁。
  - 升級 [ReminderCard](app/src/main/java/com/example/notepad/ui/components/NotepadComponents.kt) 加入快速延後按鈕（`Icons.Default.Snooze` 下拉選單：延後 15 分鐘／延後 1 小時／明天早上 09:00），並串接至 [TaskScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TaskScreen.kt)（提醒列表＋待辦詳情關聯提醒）與 [CalendarScreen.kt](app/src/main/java/com/example/notepad/ui/screens/CalendarScreen.kt)；同步強化 [ReminderScheduler.kt](app/src/main/java/com/example/notepad/reminder/ReminderScheduler.kt)（取消排程時一併清除通知列卡片，新增共用 `snoozeReminder`）。
- **測試覆蓋擴充**：擴充 [ReminderSchedulerLogicTest](app/src/test/java/com/example/notepad/reminder/ReminderSchedulerLogicTest.kt)（+3 項，達 8 項），全專案單元測試達 **22 個測試套件、115 項測試**（0 失敗、0 Lint `NewApi`/`ObsoleteSdkInt`/`UnusedResources`）。

---

## [1.18.0] - 2026-12-03
### 新增 (Added)
- **記事圖片附件（Android 原生 Photo Picker，`NoteAttachmentLogic` / `NoteImageStorage` / `MIGRATION_7_8`）**：
  - 新增 [NoteAttachment.kt](app/src/main/java/com/example/notepad/data/local/entity/NoteAttachment.kt) 與 [NoteImageStorage.kt](app/src/main/java/com/example/notepad/data/local/NoteImageStorage.kt)，使用 Android 12+ 原生 `PickMultipleVisualMedia` 與 `ImageDecoder`（零額外套件與相簿權限），自動套用 EXIF 方向並將圖片依最長邊 `1600px` 等比壓縮為 JPEG 保存於 App 專屬目錄 `filesDir/note_images/`（單篇最多 9 張）。
  - 完成 [AppDatabase.kt](app/src/main/java/com/example/notepad/data/local/AppDatabase.kt) 無損升級 **Room v7 → v8（`MIGRATION_7_8`）** 新增 `notes.imagePaths`，同步擴充 [NoteDraftPreferences.kt](app/src/main/java/com/example/notepad/data/preferences/NoteDraftPreferences.kt) 草稿持久化與 [CloudSyncManager.kt](app/src/main/java/com/example/notepad/data/sync/CloudSyncManager.kt)（遠端合併文字時保留本機圖片附件）。
  - 新增共用縮圖與全螢幕預覽元件 [NoteAttachmentImage.kt](app/src/main/java/com/example/notepad/ui/components/NoteAttachmentImage.kt)：於 [NoteEditorScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NoteEditorScreen.kt) 顯示圖片縮圖牆、點擊全螢幕放大預覽與二次確認移除；於 [NotesScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NotesScreen.kt) `NoteCard` 顯示最多 3 張縮圖預覽與數量徽章；永久刪除記事、清空回收桶、30 天過期清理或捨棄未存圖片時自動清理本機圖檔。
- **語音轉文字快記（系統原生 `RecognizerIntent`，`VoiceInputHelper`）**：
  - 新增 [VoiceInputHelper.kt](app/src/main/java/com/example/notepad/ui/components/VoiceInputHelper.kt)（預設繁體中文 `zh-TW`，無語音服務裝置安全提示不閃退）。
  - 於 [NoteEditorScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NoteEditorScreen.kt) 編輯器工具列加入「`語音輸入`」按鈕，將辨識文字智慧插入游標處（或取代選取文字）；於 [NotesScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NotesScreen.kt) 加入「`語音快記`」懸浮快捷鈕，說完直接帶入新記事編輯器（[NavigationKeys.kt](app/src/main/java/com/example/notepad/ui/app/NavigationKeys.kt) 新增 `NoteEditorRoute.initialContent`）。
- **測試覆蓋擴充**：新增 [NoteAttachmentLogicTest](app/src/test/java/com/example/notepad/data/local/entity/NoteAttachmentLogicTest.kt)（5 項）並擴充 `NoteRepositoryTest`（+1 項，驗證移至回收桶保留圖檔／永久刪除自動清理）與 `NoteDraftPreferencesTest`（驗證 `imagePaths` 草稿持久化），全專案達 **22 個測試套件、112 項單元測試**（0 失敗、0 Lint `NewApi`/`ObsoleteSdkInt`/`UnusedResources`）。

---

## [1.17.0] - 2026-12-03
### 新增 (Added)
- **記事回收桶（30 天自動永久清除＋一鍵還原，`NoteTrashLogic` / `NoteRepository` / `NotesScreen` / `NoteEditorScreen`）**：
  - 於 [Note.kt](app/src/main/java/com/example/notepad/data/local/entity/Note.kt) 新增軟刪除時間戳欄位 `deletedAt`，並建立 [NoteTrashLogic.kt](app/src/main/java/com/example/notepad/data/local/entity/NoteTrashLogic.kt)（`RETENTION_DAYS = 30`、剩餘天數計算與自動到期清除條件）。
  - 刪除記事改為二次確認後「移至回收桶」（取消釘選、排除於正常列表／搜尋／桌面小工具與月曆外，並隨 Google 雲端硬碟跨裝置同步）；啟動時於背景自動清除逾 30 天之過期記事（`purgeExpiredTrashedNotes`）。
  - 於 [NotesScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NotesScreen.kt) 頂部篩選列新增「`回收桶`」切換入口與 `TrashedNoteCard`，顯示剩餘保留天數並支援「一鍵還原」、「永久刪除（二次確認＋墓碑）」與「清空回收桶（二次確認）」。
- **待辦任務拆解能力（子任務步驟、`Subtask` / `SubtaskLogic` / `SubtaskCodec` / `MIGRATION_6_7`）**：
  - 新增 [Subtask.kt](app/src/main/java/com/example/notepad/data/local/entity/Subtask.kt)（R8 安全顯式 Moshi `JsonReader`/`JsonWriter` 編解碼器、進度計算、增刪排序與下期重置），並完成 [AppDatabase.kt](app/src/main/java/com/example/notepad/data/local/AppDatabase.kt) 無損升級 **Room v6 → v7（`MIGRATION_6_7`）**。
  - 升級 [DeadlineAlertCard](app/src/main/java/com/example/notepad/ui/components/NotepadComponents.kt) 顯示子任務進度條與「步驟 X/Y」徽章，點擊可直接於任務列表或月曆頁展開勾選子步驟；全部子步驟完成時維持手動勾選主待辦結案。
  - 於 [ItemDialogs.kt](app/src/main/java/com/example/notepad/ui/components/ItemDialogs.kt) 抽取共用 `SubtasksEditorSection` 整合至 `AddToDoDialog` 與 `EditToDoDialog`，並於 [TaskScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TaskScreen.kt) 之 `TaskDetailScreen` 新增專屬任務拆解管理卡片（快速新增、勾選、上下排序、刪除）。
  - 整合 [RecurrenceRule.kt](app/src/main/java/com/example/notepad/data/local/entity/RecurrenceRule.kt)（重複任務產生下一期時自動沿用步驟並全數重置為未完成）、[CloudSyncManager.kt](app/src/main/java/com/example/notepad/data/sync/CloudSyncManager.kt)（雙向同步 `subtasks` 與 `deletedAt`）與 [ToDoWidgetLogic.kt](app/src/main/java/com/example/notepad/widget/ToDoWidgetLogic.kt)（桌面小工具顯示 `☑ X/Y` 子任務進度）。
- **測試覆蓋擴充**：新增 [SubtaskAndTrashLogicTest](app/src/test/java/com/example/notepad/data/local/entity/SubtaskAndTrashLogicTest.kt)（4 項）並擴充 `NoteRepositoryTest`（+3 項）、`TaskRepositoryTest`（+1 項）與 `CloudSyncManagerTest`（+1 項），全專案單元測試達 **21 個測試套件、106 項測試**（0 失敗、0 Lint `NewApi`/`ObsoleteSdkInt`/`UnusedResources`）。

---

## [1.16.1] - 2026-12-01
### 文件同步 (Docs)
- **全面稽核並同步專案全部五份 Markdown 文件（`AGENTS.md` / `README.md` / `SPECIFICATION.md` / `.agent/plan.md` / `CHANGELOG.md`）**：
  - 統一更新為目前真實專案規格：`minSdk = 31`（Android 12）~ `targetSdk = 37`、Kotlin `2.2.10`、Room `2.8.4`（**v6** 含 `MIGRATION_5_6`）、DataStore `1.2.1`、Google Play Services Auth `21.3.0` + OkHttp `5.3.2` + Moshi `1.15.2`（Google Drive `appDataFolder` 同步）、4 項底部導覽入口、20 個測試套件／97 項單元測試。
  - 移除已刪除類別與停用後端之過時描述（`FirebaseFirestoreDataSource`、`RoutingCloudRemoteDataSource`、`ToDoWidgetService`、`TodayScheduleWidgetService`、Firebase 備援與 Android 8.0 舊描述），並補齊 `SolarTermAstronomy.kt`、`RecurrenceRule.kt`、`NoteChecklistLogic.kt` 與 Google Drive 同步模組於專案目錄樹與架構圖。
  - 修復所有失效 Markdown 相對連結（移除指向不存在 `LICENSE` 檔之失效連結，並將 `CHANGELOG.md` 歷史條目中已刪除檔案 `RoutingCloudRemoteDataSource.kt` 之連結改為程式碼標記）。

---

## [1.16.0] - 2026-12-01
### 介面優化 (UI/UX Polish)
- **全新 Material 3 設計系統與繁體中文排版層級（`Color.kt` / `Theme.kt` / `Type.kt`）**：
  - 取代預設紫灰樣板色票，導入專屬「靛藍主色 × 柔和冷灰畫布 × 純白立體卡片」高質感淺／深色配色系統（淺色畫布 `#F6F8FC`、純白卡片 `#FFFFFF`、深色畫布 `#0F131A`、高對比深色卡片 `#181D26`），並預設停用非一致的系統動態取色（保留使用者自訂 12 款按鍵色、Hex 色碼、6 款月曆樣式與 WCAG 自動防重色保護）。
  - 補齊 [Type.kt](app/src/main/java/com/example/notepad/ui/theme/Type.kt) 完整 Material 3 繁體中文字級與行高層級（`headlineSmall` 至 `labelSmall`），強化標題與內文層次與閱讀舒適度。
- **頂部工具列去蕪存菁與一鍵切換主題（`AppNavigation.kt`）**：
  - 將原本生硬的 Emoji 頁面標題升級為圓角漸層主色容器向量圖示徽章搭配精練粗體標題，並消除原先三個頂部按鈕皆開啟設定視窗之重複行為：保留「雲端同步（含待同步數 `Badge`）」、「**真正一鍵循環切換外觀模式**（跟隨系統 → 淺色 → 深色 + 即時 Toast）」、「設定中心（通知關閉時於右上顯示紅點提醒）」三項明確功能入口。
- **共用現代化分頁與空狀態元件（`NotepadComponents.kt`）**：
  - 新增 `AppSegmentedTabBar` 圓角膠囊分段切換列與 `AppEmptyStateCard` 圓形底色圖示空狀態卡片，並全面升級 `ColorTag`（精巧膠囊標籤）、`DeadlineAlertCard` 與 `ReminderCard` 為 `16.dp` 圓角、純白／深色 `surface` 立體卡片搭配 `1.dp` 細緻邊框與微陰影。
- **三大主畫面視覺與互動升級（`NotesScreen.kt` / `TaskScreen.kt` / `ScheduleScreen.kt`）**：
  - 記事頁導入 `24.dp` 圓角膠囊搜尋列、立體微邊框 `NoteCard`（釘選記事呈現主色微亮外框）與統一空狀態卡片。
  - 待辦頁與時間規畫表全面改採 `AppSegmentedTabBar` 取代生硬 Emoji＋圖示雙重方框分頁，並於時間規畫表新增「`回到今天`」快捷按鈕（非今日檢視時自動出現），將 `TimeBlockCard` 升級為立體卡片並以 `Icons.Default.Timer` 向量圖示取代原始 `"🍅"` 文字按鈕。

---

## [1.15.1] - 2026-11-26
### 優化與清理 (Optimized / Cleaned Up)
- **全面清除未使用檔案、多餘依賴與冷啟動延遲初始化優化**：
  - 移除 [build.gradle.kts](build.gradle.kts)、[app/build.gradle.kts](app/build.gradle.kts)、[gradle/libs.versions.toml](gradle/libs.versions.toml) 與 [app/proguard-rules.pro](app/proguard-rules.pro) 中 12 個完全未使用之依賴與外掛：`CameraX`（`camera-core`/`camera2`/`lifecycle`/`view`，消除 8 個多餘 `.so` 原生庫）、`Firebase Firestore` / `firebase-bom` / `google-services`、`Coil`、`Retrofit`、`converter-moshi`、`logging-interceptor`、`play-services-location`、`accompanist-permissions` 與 `moshi-kotlin-codegen`。
  - 刪除已無任何主程式引用之遺留檔案：`FirebaseFirestoreDataSource.kt`、`RoutingCloudRemoteDataSource.kt` 與未使用之 `res/drawable/placeholder.png`，並清除 `values/colors.xml` 與 `values-night/colors.xml` 中全部 11 筆未使用色票（Android Lint `UnusedResources` 正式歸零：`12 → 0`）。
  - 優化 [GoogleDriveAuthHelper.kt](app/src/main/java/com/example/notepad/data/sync/GoogleDriveAuthHelper.kt) 與 [GoogleDriveRemoteDataSource.kt](app/src/main/java/com/example/notepad/data/sync/GoogleDriveRemoteDataSource.kt) 改採 `by lazy` 延遲建立 `OkHttpClient`，避免冷啟動階段於未同步時提前配置網路連線池與執行緒池。
  - 產物優化成果：APK 內原生 `.so` 由 `232.7 KB` 降至 `71.9 KB`（**-69%**）、`res/` 資源檔由 `321` 減至 `83` 個（**-74%**）、`classes.dex` 減少 `187.6 KB`。

---

## [1.15.0] - 2026-11-26
### 調整與精簡 (Changed / Cleaned Up)
- **最低支援系統版本升級為 Android 12（`minSdk = 31`）並清理 API 31 以下舊版相容碼**：
  - 於 [app/build.gradle.kts](app/build.gradle.kts) 將 `minSdk` 由 `26` 調整為 **`31`**（Android 12）。
  - 精簡 [ReminderScheduler.kt](app/src/main/java/com/example/notepad/reminder/ReminderScheduler.kt)、[Theme.kt](app/src/main/java/com/example/notepad/ui/theme/Theme.kt)、[QuickNoteWidgetProvider.kt](app/src/main/java/com/example/notepad/widget/QuickNoteWidgetProvider.kt)、[ToDoWidgetProvider.kt](app/src/main/java/com/example/notepad/widget/ToDoWidgetProvider.kt) 與 [TodayScheduleWidgetProvider.kt](app/src/main/java/com/example/notepad/widget/TodayScheduleWidgetProvider.kt) 中所有 API 31 以下之冗餘 `Build.VERSION.SDK_INT` 判斷，移除四份 `res/xml/*_widget_info.xml` 之 `tools:targetApi="s"` 標註，並移除已不再需要的舊版 `ToDoWidgetService` 與 `TodayScheduleWidgetService`（含 `AndroidManifest.xml` 註冊），全面採用 Android 12+ `RemoteCollectionItems` 與原生 `previewLayout` 擬真小工具預覽。

---

## [1.14.2] - 2026-11-26
### 優化 (Improved)
- **全面升級四大桌面小工具「新增小工具」擬真預覽版面與選單圖示（`previewLayout` / `ic_widget_picker_*` / `widget_preview_calendar`）**：
  - 新增四款 Android 12+ 擬真即時預覽版面（[widget_preview_layout_quick_note.xml](app/src/main/res/layout/widget_preview_layout_quick_note.xml)、[widget_preview_layout_todo.xml](app/src/main/res/layout/widget_preview_layout_todo.xml)、[widget_preview_layout_today_schedule.xml](app/src/main/res/layout/widget_preview_layout_today_schedule.xml)、[widget_preview_layout_calendar.xml](app/src/main/res/layout/widget_preview_layout_calendar.xml)），直接沿用實際小工具背景、字色、淺／深色主題切換與真實繁體中文範例內容（含月曆 7 欄星期、週日紅字、立冬／小雪節氣、每週橫線與今日藍框），並於四份 `res/xml/*_widget_info.xml` 註冊 `android:previewLayout`。
  - 重新繪製四款 Launcher 選單圖示（`ic_widget_picker_note`、`ic_widget_picker_todo`、`ic_widget_picker_today`、`ic_widget_picker_calendar`）為迷你小工具卡片外觀，並將 Android 8–11 備援預覽圖 [widget_preview_calendar.xml](app/src/main/res/drawable/widget_preview_calendar.xml) 升級為 7 欄星期列與 5 週橫線排版。

---

## [1.14.1] - 2026-11-26
### 修復 (Fixed)
- **修復二十四節氣錯日問題（改採 VSOP87D 高精度天文太陽黃經演算法）與全面稽核 1900–2100 曆法日期（`SolarTermAstronomy` / `LunarCalendarEngine` / `LunarCalendarFacade`）**：
  - 根因修復：舊版 `LunarCalendarEngine.getSolarTerm` 使用線性近似公式並疊加 UTC+8 偏移，導致全部節氣晚約 7～10 小時，僅 2026 年即造成 10 個節氣錯日（雨水 2/18、驚蟄 3/5、春分 3/20、立夏 5/5、芒種 6/5、夏至 6/21、立秋 8/7、白露 9/7、霜降 10/23、**立冬 11/7**）。
  - 新增 [SolarTermAstronomy.kt](app/src/main/java/com/example/notepad/calendar/SolarTermAstronomy.kt)，實作 Jean Meeus / VSOP87D 地球日心黃經 `L0–L5`、FK5 修正、IAU 黃經章動、光行差與 NASA $\Delta T$，以牛頓切線法求解台灣標準時間（UTC+8）交節時刻（與台灣中央氣象署 2024–2028 年全部 120 個節氣比對誤差小於 1 分鐘、0 錯日），並加入年度查詢快取。
  - 全面校驗 1900–2100 年 2,485 個農曆初一朔日：修正 [LunarCalendarEngine.kt](app/src/main/java/com/example/notepad/calendar/LunarCalendarEngine.kt) 中 2060 年位元表誤差（`0x0a2e0` → `0x092e0`，將 2060 農曆四月初一修正為正確天文日 `2060-04-30`），並加入 1900–2100 範圍外日期邊界防護。
  - 修復 [LunarCalendarFacade.kt](app/src/main/java/com/example/notepad/calendar/LunarCalendarFacade.kt) 閏月初一 `displayLabel` 漏顯示「閏」字的問題（如 2025-07-25 正確顯示「`閏六月`」）。
- **測試覆蓋擴充**：擴充 [LunarCalendarFacadeTest](app/src/test/java/com/example/notepad/calendar/LunarCalendarFacadeTest.kt)（7 項，完整驗證 2024–2028 年全部 120 個節氣、2026 年 12 個農曆初一、閏月標籤、2060 年修正與邊界安全），全專案單元測試達 **98 項**（20 個測試套件，0 失敗、0 略過、0 Lint 錯誤）。

---

## [1.14.0] - 2026-11-26
### 新增與優化 (Added / Improved)
- **小工具月曆日期字體大小調整（`CalendarWidgetLogic` / `CalendarWidgetPreferences` / `CalendarWidgetProvider` / `CalendarWidgetConfigureActivity`）**：
  - 於 [CalendarWidgetLogic.kt](app/src/main/java/com/example/notepad/widget/CalendarWidgetLogic.kt) 新增 `CalendarWidgetDateFontSize` 四段字級列舉（`小 9.5sp`、`標準 11sp`、`大 13.5sp`、`特大 16sp`，並同步縮放農曆與節慶副標 `7sp`～`10sp`），透過 `CalendarWidgetPreferences` 持久化並由 [CalendarWidgetProvider.kt](app/src/main/java/com/example/notepad/widget/CalendarWidgetProvider.kt) 動態套用。
  - 支援從 **App 設定中心（「月曆與桌面小工具」分類）**、**長按桌面小工具設定** 或 **直接點擊小工具左上角月曆圖示** 開啟 [CalendarWidgetConfigureActivity.kt](app/src/main/java/com/example/notepad/widget/CalendarWidgetConfigureActivity.kt) 即時預覽並調整日期字體大小。
- **App 設定中心重構為摺疊式分類選單（`AppSettingsDialog` / `AppNavigation`）**：
  - 重構 [AppSettingsDialog.kt](app/src/main/java/com/example/notepad/ui/components/AppSettingsDialog.kt)，將所有設定歸納為五大摺疊分類（**「主題與按鍵外觀」**、**「月曆與桌面小工具」**、**「全局字體大小」**、**「提醒與系統通知」**、**「Google 雲端硬碟同步」**），預設收合並顯示目前設定摘要，點擊分類項目後才展開細部設定。
- **測試覆蓋擴充**：擴充 [CalendarWidgetLogicTest](app/src/test/java/com/example/notepad/widget/CalendarWidgetLogicTest.kt)（9 項），全專案單元測試達 **95 項**（20 個測試套件，0 失敗、0 略過、0 Lint 錯誤）。

---

## [1.13.0] - 2026-11-26
### 優化與調整 (Changed / Improved)
- **月曆標題、農曆台灣節慶、週日紅字與桌面小工具月曆同步改版（`LunarCalendarEngine` / `CalendarScreen` / `CalendarWidgetProvider`）**：
  - 將月曆分頁頂部標題「📅 農曆萬年曆」改為「📅 月曆」（[AppNavigation.kt](app/src/main/java/com/example/notepad/ui/app/AppNavigation.kt)），並將 App 月曆與桌面小工具月曆之星期日標題「日」與星期日日期數字統一改為高對比紅色（[CalendarThemeResolver.kt](app/src/main/java/com/example/notepad/ui/theme/CalendarThemeResolver.kt)、[widget_calendar.xml](app/src/main/res/layout/widget_calendar.xml)、[CalendarWidgetProvider.kt](app/src/main/java/com/example/notepad/widget/CalendarWidgetProvider.kt)）。
  - 全面將 [LunarCalendarEngine.kt](app/src/main/java/com/example/notepad/calendar/LunarCalendarEngine.kt) 與 [LunarCalendarFacade.kt](app/src/main/java/com/example/notepad/calendar/LunarCalendarFacade.kt) 農曆欄位改為純繁體中文（修正「驚蟄、穀雨、小滿、芒種、處暑」正體字與閏月年份推進邏輯），並改以台灣節慶為主（新增除夕、元旦、二二八和平紀念日、兒童節、母親節、勞動節、端午節、七夕、父親節、中元節、教師節、中秋節、重陽節、雙十國慶日、台灣光復節、尾牙、行憲紀念日等）。
  - 改造桌面小工具月曆與 App 月曆同步：於 App 月曆切換年月時自動同步小工具顯示月份（`CalendarWidgetUpdater.syncDisplayedMonth`）、將小工具年份與月份標題字體放大至 `18sp`、讓小工具週次列依當月實際週數（4／5／6 週）動態增減，並移除每日方框改以每週橫線區隔（[CalendarWidgetLogic.kt](app/src/main/java/com/example/notepad/widget/CalendarWidgetLogic.kt)、[widget_calendar.xml](app/src/main/res/layout/widget_calendar.xml)）。
- **測試覆蓋擴充**：擴充 `LunarCalendarFacadeTest`、`CalendarWidgetLogicTest`（8 項）與 `ColorContrastUtilsTest`，全專案單元測試達 **94 項**（20 個測試套件，0 失敗、0 略過、0 Lint 錯誤）。

---

## [1.12.0] - 2026-11-25
### 新增 (Added)
- **記事內嵌核取方塊（Checklist）與一鍵轉待辦／今日規劃（`NoteChecklistLogic` / `NoteEditorScreen`）**：
  - 新增 [NoteChecklistLogic.kt](app/src/main/java/com/example/notepad/data/repository/NoteChecklistLogic.kt)，支援 Markdown 風格核取清單（`- [ ]`／`- [x]`）之解析、行勾選切換、游標與多行選取插入切換、Enter 自動延續下一項及空項結束清單。
  - 擴充 [NoteEditorScreen.kt](app/src/main/java/com/example/notepad/ui/screens/NoteEditorScreen.kt) 與 [AppNavigation.kt](app/src/main/java/com/example/notepad/ui/app/AppNavigation.kt)：於編輯器內建「插入核取項目 (`- [ ]`)」與「轉待辦 / 排程」快捷選單、選取文字即時浮現一鍵「轉換為待辦事項 (`ToDo`)」與「排入今日時間規劃 (`TimeBlock`)」行動列，並於下方呈現可即時點擊勾選／轉換的互動核取清單卡片。
  - 於 [ItemDialogs.kt](app/src/main/java/com/example/notepad/ui/components/ItemDialogs.kt) 抽取共用 `AddTimeBlockDialog`（並簡化重構 [ScheduleScreen.kt](app/src/main/java/com/example/notepad/ui/screens/ScheduleScreen.kt) 遵循 DRY），同步擴充 `AddToDoDialog` 支援 `initialTitle` 預填帶入。
- **測試覆蓋擴充**：新增 [NoteChecklistLogicTest](app/src/test/java/com/example/notepad/data/repository/NoteChecklistLogicTest.kt)（5 項），全專案單元測試擴充至 **93 項**（20 個測試套件，0 失敗、0 略過、0 Lint 錯誤）。

---

## [1.11.0] - 2026-11-25
### 新增 (Added)
- **自動化重複任務（Recurring Tasks，`RecurrenceRule` / `MIGRATION_5_6`）**：
  - 新增 [RecurrenceRule.kt](app/src/main/java/com/example/notepad/data/local/entity/RecurrenceRule.kt)（`RecurrenceType`：`NONE`／`DAILY`／`WEEKLY`／`MONTHLY` 與 `RecurringTaskLogic`），支援指定每週星期或每月日期（含月底 31 日於短月自動截斷且下期恢復原日期），並於 [ToDo.kt](app/src/main/java/com/example/notepad/data/local/entity/ToDo.kt)、[DatabaseConverters.kt](app/src/main/java/com/example/notepad/data/local/DatabaseConverters.kt) 與 [AppDatabase.kt](app/src/main/java/com/example/notepad/data/local/AppDatabase.kt) 實作無損資料庫升級 **Room v5 → v6（`MIGRATION_5_6`）**。
  - 擴充 `TaskRepository.completeToDoWithRecurrence`、`ReminderScheduler.updateToDoCompletionAndSyncReminders`／`formatCompletionFeedback` 與 `WidgetTaskActions.completeToDo`：無論於任務清單、任務詳情頁、農曆萬年曆或桌面小工具勾選完成當期重複任務時，皆自動產生下一期待辦項目、取消關聯提醒並防止重複衍生（`nextOccurrenceGenerated` 保護）；同步更新 `CloudSyncManager` 支援重複欄位跨裝置雲端同步。
  - 於 [ItemDialogs.kt](app/src/main/java/com/example/notepad/ui/components/ItemDialogs.kt) 抽取共用 `RecurrenceSelectorSection` 整合至 `AddToDoDialog` 與 `EditToDoDialog`，並於 [DeadlineAlertCard](app/src/main/java/com/example/notepad/ui/components/NotepadComponents.kt)、[TaskScreen.kt](app/src/main/java/com/example/notepad/ui/screens/TaskScreen.kt) 與 [CalendarScreen.kt](app/src/main/java/com/example/notepad/ui/screens/CalendarScreen.kt) 顯示重複週期徽章（如 `🔁 每週一`、`🔁 每月15日`）。
- **測試覆蓋擴充**：新增 [RecurringTaskLogicTest](app/src/test/java/com/example/notepad/data/local/entity/RecurringTaskLogicTest.kt)（5 項）並擴充 `PriorityAndConvertersTest`（+1 項）與 `TaskRepositoryTest`（+1 項），全專案單元測試擴充至 **88 項**（19 個測試套件，0 失敗、0 略過、0 Lint 錯誤）。

---

## [1.10.1] - 2026-11-25
### 調整 (Changed)
- **精簡雲端同步對話框為純 Google 雲端硬碟同步介面（`CloudSyncDialog` / `MainActivity`）**：
  - 移除連結 Google 帳號底下的「進階設定（服務切換 / Firebase 備援 / 手動權杖）」與「雲端硬碟備份區別代號」欄位，僅保留 **Google 雲端硬碟帳號連結與雙向同步** 操作介面，並於 [GoogleDriveAuthHelper](app/src/main/java/com/example/notepad/data/sync/GoogleDriveAuthHelper.kt) 補充 `Context.findActivity()` 解包強化授權視窗啟動穩定性。

---

## [1.10.0] - 2026-11-24
### 新增與改版 (Added / Changed)
- **雲端同步全面支援 Google 雲端硬碟（Google Drive `appDataFolder`）並為主介面**：
  - 於 `libs.versions.toml` 與 `app/build.gradle.kts` 導入 `play-services-auth:21.3.0`，透過 Google Play Services `Identity.getAuthorizationClient` 申請 `https://www.googleapis.com/auth/drive.appdata` 專屬隱藏空間權限，不需危險通訊錄帳號權限即可一鍵連結與切換 Google 帳號，並透過 Drive `about` 端點自動帶入帳號信箱與顯示名稱。
  - 新增 [GoogleDriveSyncPayloadSerializer](app/src/main/java/com/example/notepad/data/sync/GoogleDriveSyncPayloadSerializer.kt)、[GoogleDriveAuthHelper](app/src/main/java/com/example/notepad/data/sync/GoogleDriveAuthHelper.kt)、[GoogleDriveRemoteDataSource](app/src/main/java/com/example/notepad/data/sync/GoogleDriveRemoteDataSource.kt) 與 `RoutingCloudRemoteDataSource`（已於 v1.15.1 精簡移除）；於增量上傳時自動先讀回並保留遠端未變動（`NO_OP`）文件再執行合併寫入，完整保留離線優先、刪除墓碑（`SyncTombstone`）與最新修改時間優先（LWW `SyncConflictResolver`）雙向合併機制。
  - 改版 [CloudSyncDialog](app/src/main/java/com/example/notepad/ui/components/CloudSyncDialog.kt)、[AppSettingsDialog](app/src/main/java/com/example/notepad/ui/components/AppSettingsDialog.kt) 與 [AppNavigation](app/src/main/java/com/example/notepad/ui/app/AppNavigation.kt)，預設以 **Google 雲端硬碟同步** 為主操作面板，並保留可折疊的進階備援選項（手動 Access Token 或切換 Firebase Firestore）。
  - 擴充 [SyncPreferences](app/src/main/java/com/example/notepad/data/preferences/SyncPreferences.kt) 加入 `CloudBackendProvider`、`googleAccountEmail`、`googleDisplayName`、`googleDriveSpaceKey` 與 `googleDriveAccessToken` DataStore 持久化。
- **測試覆蓋擴充**：新增 `GoogleDriveSyncPayloadSerializerTest`（2 項）與 `GoogleDriveRemoteDataSourceTest`（3 項），全專案單元測試擴充至 **81 項**（18 個測試套件，0 失敗、0 略過、0 Lint 錯誤）。

---

## [1.9.5] - 2026-11-24
### 新增 (Added)
- **開機完成與 App 更新後自動恢復提醒排程（`BootCompletedReceiver` / `ReminderScheduler`）**：
  - 新增並於 `AndroidManifest.xml` 註冊 [BootCompletedReceiver](app/src/main/java/com/example/notepad/reminder/BootCompletedReceiver.kt)（`android:exported="true"`），監聽 `ACTION_BOOT_COMPLETED`、`ACTION_MY_PACKAGE_REPLACED` 及快速開機廣播 `QUICKBOOT_POWERON`。
  - 擴充 `ReminderDao.getUpcomingUnfiredRemindersOnce` 與 `ReminderScheduler.rescheduleUpcomingReminders` / `filterRemindersToReschedule`，於重開機或應用程式更新後自動核對通知總開關，從本機 Room 資料庫撈取所有未觸發（`isFired = 0`）、未過期且關聯待辦未完成之未來提醒重新向 `AlarmManager` 排程，並同步刷新桌面待辦、今日行程與月曆小工具。
- **測試覆蓋擴充**：擴充 `ReminderSchedulerLogicTest`（新增開機／更新重排篩選與廣播動作白名單驗證），全專案單元測試擴充至 **76 項**（16 個測試套件，0 失敗、0 略過）。

---

## [1.9.4] - 2026-11-16
### 優化 (Improved)
- **全面升級四大桌面小工具圖示與預覽插圖視覺設計（`res/drawable/`）**：
  - 重新繪製四大桌面小工具選單圖示（[ic_widget_picker_note.xml](app/src/main/res/drawable/ic_widget_picker_note.xml)、[ic_widget_picker_todo.xml](app/src/main/res/drawable/ic_widget_picker_todo.xml)、[ic_widget_picker_today.xml](app/src/main/res/drawable/ic_widget_picker_today.xml)、[ic_widget_picker_calendar.xml](app/src/main/res/drawable/ic_widget_picker_calendar.xml)），導入垂直色彩漸層（`<gradient>`）、內緣微高光與專屬功能前景插畫（折頁便箋配畫筆圓章、雙卡打勾清單、暖陽進度儀表、雙環月曆網格配今日高亮與兩色標籤），徹底區分各小工具辨識度。
  - 將小工具頂部導覽圖示（[ic_widget_note.xml](app/src/main/res/drawable/ic_widget_note.xml)、[ic_widget_checklist.xml](app/src/main/res/drawable/ic_widget_checklist.xml)、[ic_widget_today.xml](app/src/main/res/drawable/ic_widget_today.xml)、[ic_widget_calendar.xml](app/src/main/res/drawable/ic_widget_calendar.xml)）升級為圓角雙色識別徽章風格，在深／淺色桌面主題下皆保持高對比一致美感。
  - 翻新全部四款桌面選單預覽插圖（`widget_preview_*.xml`），改用圓角卡片、膠囊按鈕、分區進度條與置中靠上日期＋農曆提示條呈現真實排版。

---

## [1.9.3] - 2026-11-16
### 修復與打包驗證 (Fixed / Verified)
- **修復 Release R8 執行期閃退並完成模擬器實機安裝啟動驗證（`build.gradle.kts` / `proguard-rules.pro`）**：
  - 於 `Pixel_6a` 模擬器實測 Release APK 時發現原先 `packageScope` R8 設定會造成 `Room` 初始化拋出 `IllegalAccessError`（`kotlin.text` 跨套件存取權限異常）。
  - 將 `app/build.gradle.kts` 之 `release` 建置類型調整為標準 `isMinifyEnabled = true`、`isShrinkResources = true` 與 `proguard-android-optimize.txt`，並新增 [app/proguard-rules.pro](app/proguard-rules.pro) 保護 Room、Navigation 3 `@Serializable` 路由、桌面小工具與 `BroadcastReceiver`；Release 產物同步縮減至 **4.01 MB**（已簽章版）。
  - 透過 `apksigner` 完成 APK v2/v3 簽章驗證，並於 `Pixel_6a` 模擬器完成冷啟動與各桌面小工具深度連結導航實測，確認無任何閃退且全部 74 項單元測試與 Lint 通過。

---

## [1.9.2] - 2026-11-16
### 修復 (Fixed)
- **修復二十四節氣跨時區計算與 GitHub CI 測試一致性（`LunarCalendarEngine`）**：
  - 修正 `LunarCalendarEngine.getSolarTerm` 原先使用 JVM 預設時區判定節氣所屬日期的問題，統一以東亞標準時間（`GMT+8`）計算節氣落點，避免於 GitHub Actions（`UTC` 時區）執行時因跨午夜偏移導致如 2026 年「雨水」（GMT+8 `2/19 06:25`／UTC `2/18 22:25`）錯位至前一日。
  - 同步優化 `LunarCalendarEngine.getLunarDate` 日差運算改為提取本地年月日後統一以 `UTC` 計算整數天數差，杜絕全球各時區夏令時間（DST）造成的一日誤差。
  - 已於 `UTC` 時區與本地時區完成 16 個測試套件共 **74 項單元測試** 與 `./gradlew build` 驗證通過。

---

## [1.9.1] - 2026-11-16
### 調整與優化 (Changed / Improved)
- **整合「時間規畫表」與內嵌「番茄鐘」導覽架構（`AppNavigation` / `ScheduleScreen`）**：
  - 將原先底部導覽中的「排程」與獨立「番茄鐘」欄位整合為單一「**時間規畫表**」導覽項目（底部導覽精簡為 `記事`、`待辦`、`月曆`、`時間規畫表` 四大主入口）。
  - 於 `ScheduleScreen` 頂部建立一致的雙分頁切換列（`⏰ 時間規畫` ／ `🍅 番茄鐘`），將 `PomodoroScreen` 整合放置於「時間規畫表」內部；從待辦清單或時間規劃區塊點擊「專注」時，皆自動切換至「時間規畫表＞番茄鐘」分頁並帶入對應任務名稱。

---

## [1.9.0] - 2026-11-15
### 新增 (Added)
- **月曆桌面小工具（`widget/`）**：
  - **完整月份與星期網格顯示**：新增 `CalendarWidgetProvider`、`CalendarWidgetLogic`、`CalendarWidgetPreferences`、`CalendarWidgetConfigureActivity` 與雙主題自適應佈局（`widget_calendar.xml`、`widget_calendar_day_cell.xml`、`calendar_widget_info.xml`），顯示月曆圖示（`ic_widget_calendar.xml`）、完整年月標題、星期列（`日`～`六`）與 6 週 × 7 天（42 格）月曆格網，並支援依個別小工具實例點擊左右箭頭切換上一個月／下一個月（點擊年月標題可快速回到當月）。
  - **日期置中靠上排版與可選農曆日期**：每個日期格之國曆日號採「置中靠上（`top|center_horizontal`）」排版，並可透過小工具頂部「`農曆 ✓`」一鍵切換鈕或長按重設配置頁（`CalendarWidgetConfigureActivity`）自由選擇是否於日號下方顯示農曆日期、傳統節慶與二十四節氣。
  - **今天日期明顯標示**：今天日期格採用專屬藍色背景與藍色外框（`widget_cal_today_bg.xml`）及高對比藍字日號標示，清晰區分當月、非當月與今日。
  - **格內直接顯示圖示＋文字與多筆折疊規則（無小圓點）**：廢除傳統小圓點標記，直接於日期格內顯示附帶專屬小圖示（記事文件圖示 `ic_widget_cal_event_note.xml`、待辦勾選圖示 `ic_widget_cal_event_todo.xml`／已完成核取圖示 `ic_widget_cal_event_todo_done.xml`）的文字膠囊，並以不同底色區分記事（暖琥珀色 `widget_cal_note_pill_bg`）與待辦事項（湛藍色 `widget_cal_todo_pill_bg`／已完成翠綠色 `widget_cal_todo_done_pill_bg`）；每格最多直接顯示 2 筆事項，單行超出寬度自動省略（`ellipsize="end"`），超過 2 筆時自動顯示「`＋N 項`」（如 5 筆顯示 2 筆＋「`＋3 項`」）。
  - **五項完整點擊互動**：
    - 點擊日期格或「`＋N 項`」：直接開啟 `CalendarScreen` 並跳轉至該日期，檢視該日的記事、待辦與提醒清單。
    - 點擊格內記事標籤：直接進入 `NoteEditorScreen` 編輯該篇記事。
    - 點擊格內待辦標籤：直接進入 `TaskDetailScreen` 查看或修改該筆待辦事項。
    - 點擊左右箭頭：切換上一個月／下一個月。
    - 點擊頂部「`+ 新增`」按鈕：開啟月曆快速建立選單，一鍵選擇為該日期快速建立記事（自動帶入該日日期）或待辦事項。
- **四大桌面小工具專屬圖示與桌面選單預覽圖全面升級**：
  - 為 `QuickNoteWidgetProvider`、`ToDoWidgetProvider`、`TodayScheduleWidgetProvider` 與 `CalendarWidgetProvider` 新增桌面小工具選單專屬識別圖示（`ic_widget_picker_note.xml`、`ic_widget_picker_todo.xml`、`ic_widget_picker_today.xml`、`ic_widget_picker_calendar.xml`）與高解析度向量預覽插圖（`widget_preview_quick_note.xml`、`widget_preview_todo.xml`、`widget_preview_today_schedule.xml`、`widget_preview_calendar.xml`）。
  - 於各桌面小工具內部元件補齊語意圖示：快速記事分類資料夾圖示（`ic_widget_category.xml`）、單篇記事文件圖示（`ic_widget_note_doc.xml`）、修改時間時鐘圖示（`ic_widget_clock.xml`）、待辦截止日曆圖示（`ic_widget_due_calendar.xml`）、標籤圖示（`ic_widget_tag.xml`）、今日進度統計圖示（`ic_widget_progress.xml`）與今日行程分區圖示。
- **萬年曆畫面整合當日記事清單與雙向即時刷新**：擴充 `CalendarScreen`（新增「📝 該日記事」區塊、點擊記事編輯、點擊待辦進詳情頁、快速新增記事／待辦選單對話框）、`NoteEditorRoute`（支援 `initialCreatedAtMillis`）、`WidgetTaskActions` 與 `MainActivity`（記事、待辦本機異動與雲端同步拉回後即時觸發 `CalendarWidgetUpdater.notifyDataChanged`）。
- **測試覆蓋擴充**：新增 `CalendarWidgetLogicTest`（7 項跨年月份進退位、42 格週日對齊與今日標示、非本月預設新增日、記事與待辦同日歸類排序、超過 2 筆截斷與「`＋3 項`」標籤計算、農曆顯示切換與節慶／初一標記、深度連結解析測試），全專案單元測試擴充至 **74 項**（16 個測試套件，0 失敗、0 略過）。

---

## [1.8.0] - 2026-11-15
### 新增 (Added)
- **今日行程桌面小工具（`widget/`）**：
  - **顯示今天到期的待辦**：新增 `TodayScheduleWidgetProvider`、`TodayScheduleWidgetService`、`TodayScheduleWidgetLogic`、`TodayScheduleWidgetRowBinder` 與雙主題佈局（`widget_today_schedule.xml`、`widget_today_section_header.xml`、`widget_today_reminder_item.xml`、`widget_today_empty_row.xml`、`today_schedule_widget_info.xml`），重用 `ToDoWidgetLogic` 與 `ToDoWidgetRowBinder` 顯示今日到期的未完成待辦（含高／中／低優先級與直接勾選完成）。
  - **顯示今日完成進度**：於頂部固定進度卡片（`widget_progress_drawable.xml` 水平 `ProgressBar`）彙整今日時間規劃區塊（`TimeBlock`）與今日到期待辦（`ToDo`）之完成數與百分比；抽離共用 `WidgetTaskActions` 確保從任一小工具勾選任務完成皆同步取消關聯提醒並即時刷新進度。
  - **顯示即將到來的提醒**：過濾尚未觸發（`isFired = false`）且晚於目前時間的提醒通知，依時間升冪排序並區分「`今天 HH:mm`」、「`明天 HH:mm`」與跨日時間顯示；點擊可直接跳轉至 `TaskScreen` 提醒事項分軌。
- **通知觸發與雙向即時刷新**：串接 `ReminderReceiver`（提醒觸發標記已處理時）、`TaskRepository.onLocalDataChanged` 與 `CloudSyncManager.onRemoteDataSynced` 至 `TodayScheduleWidgetUpdater.notifyDataChanged`，維持桌面資訊即時同步。
- **測試覆蓋擴充**：新增 `TodayScheduleWidgetLogicTest`（5 項今天到期待辦篩選、今日綜合完成進度計算、即將到來提醒排序與格式、深度連結解析測試），全專案單元測試擴充至 **67 項**（15 個測試套件，0 失敗、0 略過）。

---

## [1.7.0] - 2026-11-15
### 新增 (Added)
- **待辦事項桌面小工具（`widget/`）**：
  - **顯示尚未完成的任務**：新增 `ToDoWidgetProvider`、`ToDoWidgetService`、`ToDoWidgetLogic` 與 `ToDoWidgetRowBinder`，過濾僅顯示未完成待辦（`isCompleted = false`），並依「高＞中＞低優先級、截止日由近到遠、最新建立優先」排序，於頂部膠囊即時統計未完成筆數。
  - **直接勾選完成項目**：點擊任務左側核取方塊即透過背景廣播觸發 `ReminderScheduler.updateToDoCompletionAndSyncReminders` 完成該任務、標記雲端待上傳、取消尚未觸發之關聯提醒鬧鐘，並即時從桌面清單移除已完成項目；支援 Android 12+ `RemoteCollectionItems` 與 Android 8.0–11 `RemoteViewsService` 雙軌相容。
  - **顯示截止日期**：於 `ToDoWidgetLogic.resolveDueDateInfo` 依本地午夜時間判別 `已逾期`（紅字）、`今天到期` / `明天到期`（琥珀警示色）、`截止 MM/dd` 與 `未設截止日` 狀態。
  - **標示高、中、低優先級**：每列待辦皆透過左側高對比識別色條與高／中／低優先級色彩徽章（`高優先`／`中優先`／`低優先`）清楚分級，完整適配淺／深色桌面主題。
- **深度連結與雙向即時刷新**：擴充 `WidgetDeepLink`（`OpenToDoTab`、`OpenToDoDetail`）、`TaskScreen`（支援一鍵開啟 `AddToDoDialog`）、`AppNavigation`、`TaskRepository.onLocalDataChanged` 與 `CloudSyncManager.onRemoteDataSynced` 至 `ToDoWidgetUpdater.notifyDataChanged`，實現桌面與主應用雙向連動。
- **測試覆蓋擴充**：新增 `ToDoWidgetLogicTest`（5 項未完成過濾、優先級與截止日排序、高中低徽章格式、逾期/今日/明日/未來判別、深度連結解析測試），全專案單元測試擴充至 **62 項**（14 個測試套件，0 失敗、0 略過）。

---

## [1.6.0] - 2026-11-15
### 新增 (Added)
- **快速記事桌面小工具（`widget/`）**：
  - **顯示最近記事內容**：新增 `QuickNoteWidgetProvider`、`QuickNoteWidgetService`（`RemoteViewsService`）與自適應淺／深色佈局（`widget_quick_note.xml`、`widget_quick_note_item.xml`、`values-night/colors.xml`），於桌面直接呈現釘選徽章、分類標籤、色條識別、標題／多行摘要預覽與最近修改時間，支援水平與垂直縮放。
  - **點擊即可新增記事**：點擊小工具頂部「+ 新增」按鈕或空狀態提示區，透過 `QuickNoteWidgetContract` 與 `MainActivity` / `AppNavigation` 深度連結直接開啟 `NoteEditorScreen` 新增記事；若小工具已綁定特定分類，自動預帶該分類標籤（`initialCategoryId`）。
  - **點擊記事可進入編輯頁面**：透過 `RemoteViews` `PendingIntentTemplate` + `FillInIntent`（符合 Android 12+/14+ `PendingIntent` 規範），點擊小工具內任一記事卡片即可直接開啟該篇記事的編輯頁面。
  - **可選擇顯示指定分類**：新增 Jetpack Compose `QuickNoteWidgetConfigureActivity` 與 `QuickNoteWidgetPreferences`，於加入桌面時或隨時點擊小工具頂部分類膠囊，選擇顯示「全部記事」、「未分類」或任一既有分類；若原綁定分類遭刪除，由 `QuickNoteWidgetLogic` 安全退回「全部記事」。
- **本機異動與雲端同步即時重新整理小工具**：串接 `NoteRepository.onLocalDataChanged` 與 `CloudSyncManager.onRemoteDataSynced` 至 `QuickNoteWidgetUpdater.notifyDataChanged`，確保新增／編輯／刪除記事或分類異動與雲端同步拉回後桌面小工具即時更新。
- **測試覆蓋擴充**：新增 `QuickNoteWidgetLogicTest`（7 項分類編解碼、排序與分類遺失退回、空白標題／多行超長摘要、深度連結解析測試），全專案單元測試擴充至 **57 項**（13 個測試套件，0 失敗、0 略過）。

---

## [1.5.1] - 2026-11-15
### 優化與規範稽核 (Changed / Improved)
- **全專案規範合規稽核與 UX 回饋強化**：
  - 於 `TaskDetailScreen` 補齊關聯提醒之直接編輯（`EditReminderDialog`）與刪除前二次確認對話框（`ConfirmDeleteDialog`），確保詳情頁操作體驗與主列表完全一致。
  - 於 `ScheduleScreen`、`CalendarScreen` 與 `PomodoroScreen` 完善勾選完成狀態切換與番茄鐘專注完成之即時 `showFeedback` 提示與異常保護。
  - 為 `LunarCalendarEngine`、`LunarCalendarFacade`、`LunarDate`、各資料實體、DAO、導覽元件與共用 UI 元件補齊結構化繁體中文 KDoc 註解，並清理未使用的多餘匯入。
- **全面優化專案 Markdown 文件體系**：
  - 更新 [`AGENTS.md`](AGENTS.md)：完整納入「自訂主題與個人化設定管理規範（含 WCAG 文字防重色）」、「雲端資料同步規範（6 大準則）」與「Android 8.0 (API 26) 系統相容與防遮擋規範」。
  - 優化 [`README.md`](README.md)、[`SPECIFICATION.md`](SPECIFICATION.md)、[`CHANGELOG.md`](CHANGELOG.md) 與 [`.agent/plan.md`](.agent/plan.md)：新增快速導覽目錄、WCAG 對比度公式說明、12 個測試套件／50 項單元測試驗證矩陣，並修正 `.agent/plan.md` 重複標題與過期技術棧描述。

---

## [1.5.0] - 2026-11-11
### 新增 (Added)
- **個人化設定管理中心（`AppSettingsDialog`）**：整合「主題設定」、「字體大小」、「通知開關」與「雲端同步狀態」四大管理區段，可於頂部導覽列一鍵開啟，並支援「重設」為系統預設風格。
- **自訂按鍵顏色與自動高對比防重色引擎（`ColorContrastUtils` / `Theme.kt` / `AppButtonThemeDefaults`）**：提供 12 款精選按鍵色票（含純白、明亮黃、深靛與曜石黑）及 `#RRGGBB` Hex 色碼自訂輸入；依據 WCAG 相對亮度演算法自動切換按鍵內文、圖示、優先級徽章及表面連結之墨黑／純白文字（對比度低於閾值時自動加註外框並調整表面重點色），徹底杜絕文字與背景同色隱形問題。
- **自訂月曆樣式（`CalendarThemeResolver`）**：新增 `CalendarStyle` 六款月曆視覺風格（經典簡約、水墨東方、青翠森境、湛藍晴空、暖陽暮靄、極簡高對比）與可選自訂選日底色，同步套用至 `CalendarScreen` 與多日提醒選日網格（`MonthCalendarGrid`），並對星期／節慶／節氣與農曆字色進行自動高對比反色計算。
- **全局字體大小設定（`AppFontScale`）**：支援「精巧小 (85%)」、「標準中 (100%)」、「舒適大 (115%)」與「特大清晰 (130%)」四段縮放，透過 `LocalDensity` 即時套用至全應用頁面與對話框。
- **個人化設定雲端同步**：擴充 `CloudSyncManager` 與 `AppNavigation`，使用者修改按鍵色、月曆樣式或字體大小時自動標記待同步並跨裝置雙向合併。
- **測試覆蓋擴充**：新增 `ColorContrastUtilsTest`（5 項對比度、Hex 解析與月曆調色測試）並擴充 `ThemePreferencesTest` 與 `CloudSyncManagerTest`，全專案單元測試擴充至 **50 項**（12 個測試套件，0 失敗、0 略過）。

---

## [1.4.1] - 2026-11-11
### 調整與修復 (Changed / Fixed)
- **向下支援 Android 8.0（API 26）**：將 `app/build.gradle.kts` 之 `minSdk` 由 `30` 調整為 `26`，驗證所有依賴套件（Firebase BOM 35.1.0、Room 2.8.4、Navigation 3、Compose M3 Adaptive、CameraX 等）與 Manifest 合併相容，且 Android Lint `NewApi` 相容性錯誤數為 `0`。
- **Android 8.0+ 通知權限與狀態連動優化**：
  - 於 `ReminderScheduler.hasNotificationPermission` 結合 `NotificationManagerCompat.areNotificationsEnabled()`，讓 Android 8.0–12（API 26–32）裝置亦可準確偵測系統通知開關狀態。
  - 於 `AppSettingsDialog` 加入 `ON_RESUME` 生命週期監聽，使用者從系統通知設定返回 App 時自動刷新授權狀態。
  - 於 `ReminderReceiver` 移除不再需要的 `SDK_INT >= Build.VERSION_CODES.O` 條件判斷（消除 Lint `ObsoleteSdkInt` 警告），統一以 `NotificationChannel` 派送高優先級通知。

---

## [1.4.0] - 2026-11-10
### 新增 (Added)
- **Firebase 雲端資料同步架構（本地優先 + 雙向合併）**：整合 Firebase BOM (`35.1.0`) 與 Cloud Firestore（支援有 `google-services.json` 自動初始化，亦可在 UI 手動輸入 Project ID / App ID / Web API Key 動態連線），同步範圍涵蓋記事、分類、待辦事項、提醒、每日時間規劃、番茄鐘紀錄及主題／通知偏好設定。
- **資料庫升級 v5 與同步詮釋資料**：新增 `SyncStatus`（`SYNCED`、`PENDING_UPLOAD`）、`SyncEntityType` 與 `SyncTombstone` 離線刪除墓碑表；為所有核心資料實體擴充唯一索引 `syncId`、`updatedAt` 與 `syncStatus`，並提供 `MIGRATION_4_5` 無損升級遷移。
- **離線保留、斷線重連自動上傳與同步狀態追蹤**：新增 `SyncPreferences`（DataStore 保存 `syncEnabled`、`syncAccountId` 與 `lastSyncAt` 最後同步時間）、`AndroidNetworkMonitor`（`ConnectivityManager` 連線恢復偵測）與 `CloudSyncManager`（於 `NoteRepository`、`TaskRepository` 與偏好設定異動時自動觸發節流同步；雲端拉回提醒時同步更新 `ReminderScheduler` 鬧鐘排程）。
- **智慧衝突解決器與雲端管理介面**：建立 `SyncConflictResolver`（依最新 `updatedAt` 時間戳優先策略解決雙端編輯與刪除墓碑衝突）與 `CloudSyncDialog`，並於 `AppNavigation` 頂部工具列加入即時同步狀態圖示與待同步數量徽章。

### 調整與修復 (Changed / Fixed)
- **建置記憶體配置與格式修正**：調整 `gradle.properties` 之 `org.gradle.jvmargs` 為 `-Xmx4096m -XX:MaxMetaspaceSize=1024m`，並修復檔案尾端編碼格式，確保 R8 混淆與 Dexing 流程穩定建置。
- **測試覆蓋擴充**：新增 `SyncConflictResolverTest`（8 項衝突決策測試）與 `CloudSyncManagerTest`（4 項雙向同步與離線恢復端到端模擬測試），全專案單元測試擴充至 43 項（皆使用記憶體式 Fake DAO／模擬遠端儲存）。

---

## [1.3.0] - 2026-11-10
### 新增 (Added)
- **記事管理與草稿不遺失系統**：新增 `Note` 資料實體、`NoteDao`、`NoteRepository`、`NotesScreen` 與 `NoteEditorScreen`，並透過 `NoteDraftPreferences`（DataStore）保存未儲存草稿，防止切換分頁或重開 App 遺失內容。
- **分類與全文搜尋**：新增 `Category` 資料實體、`CategoryDao`（名稱唯一索引與大小寫防重）、分類管理對話框（刪除分類連動重新歸類記事）、頂部標題／內文全文搜尋列（依 `updatedAt` 降冪排序）與無結果 Empty State 提示。
- **待辦事項優先級管理**：新增 `Priority`（高、中、低）列舉與 `DatabaseConverters`，建立共用 `PrioritySelectorRow`、`PriorityBadge` 與 `AddToDoDialog`，並強制隔離進行中與已完成清單及檢核名稱不得空白。
- **通知總開關與任務連動取消**：新增 `NotificationPreferences` 與 `AppSettingsDialog`，於 `ReminderScheduler` 與 `ReminderReceiver` 雙重驗證開關狀態與權限；待辦任務完成時透過 `updateToDoCompletionAndSyncReminders` 自動取消關聯之尚未觸發提醒。
- **自訂主題切換介面**：建立 `ThemePreferences`（DataStore），支援「淺色模式」、「深色模式」與「跟隨系統模式」，並於全局頂部列提供 1 鍵切換與即時系統欄圖示對比更新（`MainActivity`）。
- **資料庫升級 v4**：`AppDatabase` 升級為 `version = 4`，加入 `MIGRATION_3_4` 無損遷移。
- **專案規範文件化**：建立專案規格書 `SPECIFICATION.md`、版本紀錄 `CHANGELOG.md`，並完善 `AGENTS.md` 中的程式碼管理、操作、功能操作及變更管理規範。

### 調整與修復 (Changed / Fixed)
- **手機導覽列安全防遮擋**：於 `AppNavigation` 外層套用 `statusBarsPadding()`、`navigationBarsPadding()`、`displayCutoutPadding()`，並於編輯器加上 `imePadding()` 及各清單底部安全間距，全面避免底部系統導覽列、狀態欄、挖孔與鍵盤遮擋介面。
- **操作反饋與錯誤捕捉**：於 `NotepadComponents` 新增 `showFeedback`，在待辦、提醒、排程、記事與分類的新增、更新、刪除及異常發生時顯示即時明確提示。
- **測試覆蓋擴充**：新增 `ThemePreferencesTest`、`PriorityAndConvertersTest`、`NoteRepositoryTest`、`TaskRepositoryTest`、`NotificationPreferencesTest`、`NoteDraftPreferencesTest` 與 `ReminderSchedulerLogicTest`，累計 31 項單元測試全數通過。

---

## [1.2.0] - 2026-10-18
### 新增 (Added)
- **手繪風自適應應用程式圖示**：更新筆記本與鉛筆插圖為全解析度（`mdpi` ~ `xxxhdpi`）App Icon 與自適應前景/背景圖層。
- **自由跨月／跨年多日提醒**：升級 `AddMultiDayReminderDialog` 與編輯對話框，支援透過 `MonthNavigatorHeader` 與 `MonthCalendarGrid` 自由挑選任意未來年份與月份的多天提醒。

### 修復 (Fixed)
- **修復 GitHub Actions Android Lint 錯誤**：抽取 `DateFormatter` 工具物件移除 Composable 內非響應式 `Locale.getDefault()` 呼叫，並調整 Gradle Lint 設定確保 CI 順利通過。

---

## [1.1.0] - 2026-10-18
### 新增 (Added)
- **多日提醒、事件編輯與刪除二次確認**：加入 `AlarmManager` 精確排程與 `ReminderReceiver` 系統通知；支援待辦、提醒、時間區塊內容與日期編輯；所有刪除動作皆綁定 `ConfirmDeleteDialog`。
- **農曆月曆、每日排程與番茄鐘**：新增 `CalendarScreen` 月曆網格與當日任務連動、`ScheduleScreen` 每日時間規劃表、以及 `PomodoroScreen` 25/5/15 分鐘番茄鐘計時與統計。
- **頂部狀態欄安全間距**：加入 `statusBarsPadding()` 與 `displayCutoutPadding()` 避開鏡頭挖孔遮擋。
- **自動化同步腳本**：新增 `sync.ps1` 簡化 Git Commit 與 GitHub 推送流程。

---

## [1.0.0] - 2026-10-18
### 新增 (Added)
- **專案初始版本**：建立 Lunar To-Do & Reminder App 基礎架構，包含 Room 資料庫、Repository 模式、`LunarCalendarFacade`（1900–2100 離線農曆演算法引擎）、Jetpack Navigation 3 導航與呼吸警示邊框動態卡片。
