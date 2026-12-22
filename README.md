# DayFlow（農曆萬年曆與雙軌待辦提醒記事）

[![Android CI](https://github.com/bingchiwang/Notepad/actions/workflows/android.yml/badge.svg)](https://github.com/bingchiwang/Notepad/actions/workflows/android.yml)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-purple.svg)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-blue.svg)](https://developer.android.com/jetpack/compose)
[![Navigation 3](https://img.shields.io/badge/Navigation-3.0-orange.svg)](https://developer.android.com/guide/navigation)
[![Min SDK](https://img.shields.io/badge/Min%20SDK-31%20(Android%2012)-teal.svg)](https://developer.android.com)
[![Target SDK](https://img.shields.io/badge/Target%20SDK-37-brightgreen.svg)](https://developer.android.com)
[![Unit Tests](https://img.shields.io/badge/Unit%20Tests-197%20Passed-success.svg)](app/src/test/java/com/example/notepad)

---

## 📑 快速導覽目錄 (Table of Contents)

- [🌟 專案概述 (Overview)](#-專案概述-overview)
- [✨ 核心功能特色 (Key Features)](#-核心功能特色-key-features)
- [🏗️ 系統架構與設計模式 (Architecture)](#-系統架構與設計模式-architecture)
- [🛠️ 技術棧總覽 (Tech Stack)](#-技術棧總覽-tech-stack)
- [📂 專案目錄結構 (Project Structure)](#-專案目錄結構-project-structure)
- [🧪 測試覆蓋與品質保證 (Testing & QA)](#-測試覆蓋與品質保證-testing--qa)
- [📜 專案開發與操作規範摘要 (Guidelines)](#-專案開發與操作規範摘要-guidelines)
- [📚 專案文件導覽 (Documentation)](#-專案文件導覽-documentation)
- [🏁 快速開始與建置指令 (Getting Started)](#-快速開始與建置指令-getting-started)

---

## 🌟 專案概述 (Overview)

**DayFlow** 是一款專為日常高效生產力設計的現代化 Android 應用程式（支援 **Android 12 API 31** 以上裝置）。本應用整合以下八大核心模組於單一清爽介面中：

1. **📝 記事管理、核取清單、圖片附件、語音快記與 30 天回收桶**：支援草稿自動保存、釘選置頂、Markdown 核取方塊（`- [ ]`）一鍵轉待辦／排程、Photo Picker 本機壓縮圖片附件（縮圖＋全螢幕預覽）、繁中語音轉文字快記、30 天自動清除回收桶與防重複分類搜尋。
2. **📋 雙軌待辦事項、子任務拆解、重複任務與多日提醒**：將「待做任務（含高／中／低優先級、子任務步驟拆解與卡片展開勾選、每天／每週／每月自動重複與截止日）」與「自由跨年月多日提醒（精確系統鬧鐘推播、開機自動復原）」分軌管理並支援完成連動取消。
3. **📊 多學期每週課表（1～15 列自由增減與編輯模式鎖定，置於待辦與月曆之間）**：支援不刪除當學期直接新增下學期課表與多學期切換管理；預設唯讀檢視模式防誤觸，支援一鍵折疊／展開時間欄以加寬課程格（本機記憶狀態），按下頂部「`編輯`」鍵解鎖後方可增減或於列間／最上方插入 1～15 列（預設 12 列）、修改節數／時間與一次多選同日／跨日多節課，完整納入 Google 雲端硬碟雙向同步、雙模式桌面小工具，並支援匯出標準 RFC 5545 `.ics` 行事曆檔。
4. **📅 1900–2100 離線農曆月曆**：結合離線農曆位元演算法與 VSOP87D 高精度天文太陽黃經計算二十四節氣（對齊台灣中央氣象署 UTC+8）、天干地支生肖、週日紅字與台灣節慶，支援 6 款自訂月曆視覺風格。
5. **⏰ 每日時間規劃表**：直觀管理每日時段區塊、即時計算完成進度百分比、提供「回到今天」快捷鍵，並可一鍵帶入番茄鐘。
6. **🍅 番茄鐘專注計時器（背景持久計時＋自訂時長與通知）**：整合內嵌於「時間規畫表」分頁中，支援自訂專注（`1..120` 分）／短休（`1..60` 分）／長休（`1..60` 分）時長與獨立音效／震動開關；以牆上時間持久化、`specialUse` 前景服務（鎖屏原生倒數 Chronometer 與暫停／停止按鈕）及 `AlarmManager` 喚醒確保切頁、背景與 Doze 不漂移，完成時自動冪等記錄並依實際分鐘數統計今日總時長。
7. **☁️ 本地優先 Google 雲端硬碟同步、本機 ZIP 備份還原與個人化設定中心**：離線優先寫入 Room v8，連網自動與 Google 雲端硬碟 `appDataFolder` 雙向智慧合併（LWW，含記事圖片附件增量同步、孤兒圖檔清理與小工具全域透明度），並提供 SAF 本機 ZIP 全機備份與合併／覆蓋還原；內建摺疊式六大分類設定、WCAG 自動防重色對比引擎、自訂按鍵色、月曆樣式與 4 段全局字體大小調整。
8. **📲 五大生產力桌面小工具（快速記事／待辦事項／今日行程／月曆／每週課表，支援霧面透明度調整）**：於手機桌面直接瀏覽與操作最近記事、未完成待辦、今日行程概覽、完整月份月曆與雙模式課表（一鍵切換整週 N×7 網格與今日課表清單），全系列支援 `0%`～`100%` 三層霧面磨砂背景透明度調整（全域一次調整或長按單一小工具個別微調，文字與按鈕維持清晰不透明）。

---

## ✨ 核心功能特色 (Key Features)

### 1. 📝 記事管理與草稿不遺失編輯器 (`NotesScreen` / `NoteEditorScreen`)
- **無阻礙快速記事**：每篇記事具備唯一 `id` 與跨裝置 `syncId`，標題與內文均允許留白；儲存或編輯時自動更新 `updatedAt` 時間戳。
- **釘選置頂排序**：支援一鍵釘選／取消釘選，釘選記事固定置於列表最前方（`isPinned DESC, updatedAt DESC`）。
- **草稿即時持久化與 30 天記事回收桶**：透過 `NoteDraftPreferences`（DataStore）於輸入期間即時備份未保存內容；刪除記事先移入回收桶保留 30 天（到期自動永久清除），期間支援隨時一鍵還原、單篇永久刪除與清空回收桶。
- **內嵌核取方塊清單與一鍵轉換**：編輯器支援 Markdown 核取清單（`- [ ]`／`- [x]`）即時勾選、換行自動延續，以及選取文字或清單項目一鍵「轉為待辦事項（ToDo）」或「排入今日時間規劃（TimeBlock）」。
- **圖片附件（Photo Picker）與語音轉文字快記**：採用 Android 12+ 原生 `PickMultipleVisualMedia` 與 `ImageDecoder`（零額外套件與權限），單篇最多附加 9 張自動壓縮（最長邊 1600px JPEG）之本機圖片並提供縮圖牆與全螢幕預覽，永久刪除記事或移除附件時自動清理圖檔；另支援繁體中文（`zh-TW`）系統語音輸入（編輯器游標插入＋列表頁一鍵語音快記）。
- **防重分類與全文檢索**：分類具資料庫唯一索引與不分大小寫防重檢查；刪除分類時可選擇將所屬記事移至「未分類」或轉移至其他分類。全文搜尋同時比對標題與內文，查無結果時提供清晰 Empty State 與一鍵重置。

### 2. 📋 雙軌任務、子任務拆解與自由多日提醒 (`TaskScreen` / `TaskDetailScreen` / `ReminderScheduler`)
- **待辦事項（To-Dos）**：
  - 強制檢核任務名稱不得為空白，支援 **高（`HIGH`）／中（`MEDIUM`）／低（`LOW`）** 三段優先級選擇與高對比色彩徽章。
  - 「進行中」與「已完成」清單嚴格分離，已完成任務絕不混入未完成視圖。
  - **任務拆解子步驟（Subtasks）**：支援於新增／編輯／詳情頁新增、勾選、上下排序與移除子步驟；待辦卡片顯示完成進度條並可展開直接勾選（全步驟完成仍保留手動結案避免誤觸），桌面小工具同步顯示 `☑ X/Y` 進度。
  - **自動化重複任務（Recurring Tasks）**：支援每天、每週（一～日）與每月（1～31 日含月底自動截斷不偏移）例行規則設定；於主應用或桌面小工具勾選完成當期任務時，自動產生下一期待辦（自動沿用子任務步驟並全數重置為未完成）並防止重複衍生。
  - **直覺截止日期選擇**：新增與編輯待辦共用日期摘要卡（顯示星期、倒數／明日警示／逾期狀態與一鍵清除）、自動去重之快捷日期標籤（今天／明天／後天／本週六／下週一／7 天後／自訂日期）與獨立月曆選擇彈窗（左右滑動換月、點擊年月快速跳轉、翻月不誤改已選日期、點選日期一鍵套用），並與提醒通知時間（`Reminder.triggerAt`）分離管理。
  - **明日到期動態警示**：次日到期且未完成的任務，於任務列表與萬年曆同步觸發橘紅呼吸虛線外框（`breathingDashedBorder`）與彈跳「`⚠️ 明日到期！`」徽章（`BouncingBadge`）。
- **提醒通知（Reminders）**：
  - **跨年月自由多選**：內建 `MonthNavigatorHeader` 與 `MonthCalendarGrid`，可跨任意年份與月份勾選多天提醒並設定時／分。
  - **通知列免開 App 快捷操作、豐富內文與群組折疊**：系統通知內建「`✓ 標記完成`」、「`延後 15 分`」、「`延後 1 小時`」三顆動作按鈕，自動顯示關聯待辦優先級與子步驟進度並將多則提醒折疊為群組摘要避免洗版，點擊通知直達對應待辦詳情或提醒分頁；App 內提醒卡片同步提供快速延後選單（15 分鐘／1 小時／明早 09:00）。
  - **每日摘要、勿擾時段與通知診斷**：支援每日固定時間推播逾期、今日待辦與行程總覽（`DailyDigestReceiver`）、跨午夜或同日勿擾時段（可選靜音送達或順延至勿擾結束），並於設定中心整合 Android 12+ 精準鬧鐘狀態檢查、系統音效頻道直達與一鍵發送測試通知。
  - **智慧排程與連動取消**：嚴格攔截過去時間（不安排過期通知）；支援全域「通知總開關」（`NotificationPreferences`）；當關聯待辦勾選完成時，自動呼叫 `AlarmManager.cancel` 取消尚未觸發的提醒通知並清除通知列卡片。

### 3. 🎨 現代化 Material 3 介面、摺疊式設定中心與 WCAG 防重色引擎 (`Theme.kt` / `AppSettingsDialog` / `ColorContrastUtils`)
- **專屬靛藍冷灰設計系統與一致現代化元件**：內建繁體中文優化字級行高、立體微邊框卡片、膠囊搜尋列、膠囊分段分頁切換（`AppSegmentedTabBar`）、統一空狀態卡片（`AppEmptyStateCard`）、頂部一鍵循環切換淺／深／系統主題按鈕與時間規畫表「回到今天」快捷鍵。
- **六大摺疊分類選單（點擊展開設定）與主介面導覽列自訂**：將設定歸納為「主題與按鍵外觀」、「主介面導覽列」、「月曆與桌面小工具」、「全局字體大小」、「提醒與系統通知」、「Google 雲端硬碟同步」六大分類；其中「主介面導覽列」可自由選擇顯示或移除「課表」分頁（其餘四項核心分頁不可移除，隱藏課表時資料完整保留），並支援將全部分頁（含課表）以點選兩項直接交換或 `↑`／`↓` 自由排序並同步雲端。
- **主題與自訂按鍵配色**：支援淺色、深色、跟隨系統三模式；提供 12 款精選按鍵色票與 `#RRGGBB` 色碼自訂輸入。
- **6 款月曆視覺樣式（`CalendarStyle`）**：內建「經典簡約」、「水墨東方」、「青翠森境」、「湛藍晴空」、「暖陽暮靄」、「極簡高對比」6 種風格，並可自訂選日強調色。
- **WCAG 2.1 自動文字對比保護**：當使用者選擇與文字顏色相近或一致的按鍵／月曆底色（如純白、亮黃、珊瑚紅或曜石黑）時，`ColorContrastUtils` 與 `CalendarThemeResolver` 會即時計算相對明度與對比度（$\ge 4.5:1$），自動將文字、圖示、節慶紅字或節氣綠字切換為高對比深墨色（`#121316`）或純白色（`#FFFFFF`），並為近底色按鍵補上細邊框。
- **4 段全局字體大小（`AppFontScale`）**：支援 `85%`（精巧小）、`100%`（標準中）、`115%`（舒適大）、`130%`（特大清晰）即時縮放。
- **通知開關與同步狀態儀表板**：於同一設定視窗內整合通知權限狀態（支援 `ON_RESUME` 自動刷新）與雲端同步儀表板。

### 4. ☁️ 本地優先 Google 雲端硬碟雙向同步 (`CloudSyncManager` / `GoogleDriveRemoteDataSource`)
- **Offline-First 本地優先**：所有新增、修改、刪除操作皆優先寫入本機 Room v8 / DataStore，離線操作零延遲。
- **Google 帳號一鍵授權與全類型同步**：透過 Google Play Services 申請 `drive.appdata` 隱藏空間權限，自動於 Google 雲端硬碟保存與合併記事、分類、待辦、提醒、時間規劃、番茄鐘紀錄與個人化／通知設定。
- **離線墓碑與斷線自動補傳**：離線刪除自動寫入 `SyncTombstone`（`sync_tombstones` 表），待網路恢復時由 `AndroidNetworkMonitor` 自動觸發背景同步並記錄 `lastSyncAt` 最後同步時間。
- **智慧衝突解決（`SyncConflictResolver`）**：雙端異動衝突時採最新修改時間優先（Last-Write-Wins, `updatedAt`）智慧合併。

### 5. 📊 12×7 每週課表、📅 離線農曆月曆、⏰ 時間規畫表（含內嵌 🍅 番茄鐘）
- **多學期 12×7（可擴增至 15 列）每週課表與編輯模式鎖定（`TimetableScreen`）**：於底部導覽「待辦」與「月曆」之間直接進入；支援**多學期切換、新增下學期課表（保留原學期並可沿用節數與時間）、重新命名與刪除保護**；介面預設為**唯讀檢視模式**（直接點擊不會誤改，點擊既有課程顯示唯讀詳情視窗），需按下頂部「`編輯`」鍵解鎖為編輯模式（切換為「`✓ 完成`」）方可修改節數／時間、課程與 1～15 列自由增減；課程編輯支援**一門課一次多選同日與跨星期多節課**（編輯自動帶出同門課全部節次、衝突覆蓋即時提醒、單格或整門課清除），完整納入 Google 雲端硬碟雙向同步。
- **離線農曆月曆（`CalendarScreen`）**：離線推算 1900–2100 年農曆日期、干支生肖年、VSOP87D 高精度天文二十四節氣（對齊台灣中央氣象署 UTC+8）與台灣節慶，週日以紅色醒目標示，任一日期若有記事、待辦或提醒即於下方以最多 3 條圓角長條色帶標記（具 WCAG 低對比細邊框保護），同頁檢視並管理當日記事、待辦與提醒。
- **時間規畫表與番茄鐘整合（`ScheduleScreen` + `PomodoroScreen`）**：底部導覽涵蓋五大核心入口（`記事`、`待辦`、`課表`、`月曆`、`時間規畫表`），於「時間規畫表」內建膠囊分段分頁切換「`時間規畫`」（依日期檢視時段行程、提供「回到今天」快捷鍵、即時計算完成率進度條）與「`番茄鐘`」（25m／5m／15m 環狀動畫倒數、目標任務綁定與今日專注統計）。

### 6. 📲 快速記事桌面小工具 (`QuickNoteWidgetProvider` / `QuickNoteWidgetConfigureActivity`)
- **最近記事即時預覽**：於手機桌面直接瀏覽釘選與最新修改記事，顯示標題、摘要預覽、色條識別、分類標籤與修改時間，支援淺／深色桌面主題與雙向調整大小。
- **一鍵新增與直達編輯**：點擊「+ 新增」或空狀態提示即可透過深度連結直接開啟記事編輯頁（若為特定分類小工具則自動預選該分類）；點擊清單中任一記事可直接開啟該篇編輯畫面。
- **彈性篩選指定分類**：放置或點擊頂部分類標籤時可隨時切換顯示「全部記事」、「未分類」或任一既有分類，本機異動與雲端同步拉回後自動更新桌面清單。

### 7. ✅ 待辦事項桌面小工具 (`ToDoWidgetProvider` / `ToDoWidgetRowBinder` / `ToDoWidgetLogic`)
- **僅顯示未完成任務**：嚴格隔離已完成項目，依高＞中＞低優先級與截止日期由近到遠排序，頂部即時顯示待辦數量。
- **直接勾選完成與提醒連動**：直接在桌面點擊任務左側核取方塊即可完成待辦（重複任務自動建立下期）、標記雲端待同步並自動取消尚未觸發的關聯提醒鬧鐘。
- **截止日緊迫度與高／中／低優先級標示**：明確區分「已逾期」、「今天到期」、「明天到期」、「截止日期」與「未設截止日」，並透過左側色條與色彩徽章清楚標示高、中、低優先級。
- **快速新增與詳情導航**：支援一鍵從桌面彈出新增待辦視窗或點擊任務列直達 `TaskDetailScreen`。

### 8. 🗓️ 今日行程桌面小工具 (`TodayScheduleWidgetProvider` / `TodayScheduleWidgetRowBinder` / `TodayScheduleWidgetLogic`)
- **今天到期的待辦**：篩選截止日為今天的未完成待辦並標示高／中／低優先級，支援直接在桌面勾選完成並即時消除關聯鬧鐘提醒。
- **今日完成進度進度條**：彙整今日所有每日時間規劃與今天到期之待辦事項，顯示即時進度百分比條與完成統計。
- **即將到來的提醒**：列出尚未觸發且未過期的最近提醒，標示「今天」、「明天」或跨日時間並可一鍵直達提醒管理頁面。

### 9. 📆 月曆桌面小工具 (`CalendarWidgetProvider` / `CalendarWidgetConfigureActivity` / `CalendarWidgetLogic`)
- **動態週數、每週橫線區隔與可調日期字體大小**：顯示 `18sp` 放大年月標題、週日紅字星期列與依當月實際週數（4～6 週）動態增減之週次列（每週以橫線區隔）；支援調整 **小／標準／大／特大** 四段日期字體大小（可於 App 設定中心、長按小工具設定或點擊小工具左上角圖示即時調整），並支援一鍵切換台灣農曆、節慶與二十四節氣。
- **格內直接顯示雙行完整標題與 `＋N 項` 摺疊（涵蓋記事／待辦／提醒）**：有記事、待辦或提醒事項的日期直接在格子內顯示雙行緊湊文字膠囊（移除前綴小圖示並縮減邊距以盡量顯示完整標題），並以暖琥珀色、湛藍色／翠綠色與玫紅色底區分記事、待辦與提醒；每格最多顯示 2 筆，超過 2 筆時自動顯示「`＋3 項`」等剩餘筆數標籤。
- **五維度直覺點擊互動與 `@RemoteView` 擬真選單預覽**：點擊日期格或格內提醒開啟該日記事／待辦／提醒清單、點擊記事進入編輯頁、點擊待辦查看或修改詳情、點擊左右箭頭切換月份、點擊「`+ 新增`」快速選擇建立該日記事或待辦；五大桌面小工具均配備符合 Android `@RemoteView` 白名單規範之擬真即時預覽版面（`previewLayout`）與迷你卡片選單圖示，於「新增小工具」選單即所見即所得。

### 10. 📊 雙模式每週課表桌面小工具 (`TimetableWidgetProvider` / `TimetableWidgetLogic` / `TimetableWidgetPreferences`)
- **頂部一鍵雙模式切換與無外框靜態完整格網**：預設顯示 **無外框靜態完整 N×7 課表格網**（15 組均分高度靜態列槽一屏顯示全部節次、不依賴 `ListView` 捲動、隨尺寸自動縮放，僅以清晰 `1dp` 縱橫線條分隔欄與列，並依節數與天數自動調整字級搭配內嵌 `1.5dp` 彩色細邊框課程格），點擊右上按鈕即可切換為 **今日課表清單**（支援週一至週五／日左右切換與週末預覽週一）。
- **直達課表與即時同步**：點擊標題或任一課程直達 App「課表」分頁；增減列、修改課程、雲端同步或重開機後皆自動即時刷新桌面小工具。

---

## 🏗️ 系統架構與設計模式 (Architecture)

```text
┌───────────────────────────────────────────────────────────────────────────┐
│              UI Layer (Jetpack Compose + Material 3 Adaptive)             │
│   AppNavigation (Navigation 3) + 5 Bottom Nav Tabs + AppSettingsDialog    │
│   Theme.kt + ColorContrastUtils (WCAG) + CalendarThemeResolver            │
└───────────────┬───────────────────────────────┬───────────────────────────┘
                │                               │
                ▼                               ▼
┌───────────────────────────────┐ ┌─────────────────────────────────────────┐
│     Domain & Facade Layer     │ │     Sync & Preferences Coordinator      │
│  - LunarCalendarFacade        │ │  - CloudSyncManager + NetworkMonitor    │
│  - LunarCalendarEngine        │ │  - SyncConflictResolver (updatedAt LWW) │
│  - SolarTermAstronomy         │ │  - Theme / Notif / Draft / Sync Prefs   │
│  - ReminderScheduler          │ │  - GoogleDriveAuthHelper                │
└───────────────┬───────────────┘ └─────────────┬───────────────────────────┘
                │                               │
                ▼                               ▼
┌───────────────────────────────────────────────┐ ┌─────────────────────────┐
│    Local Persistence (Room Database v8)       │ │   Remote Cloud Store    │
│  notes | categories | todos | reminders       │ │  Google Drive REST v3   │
│  time_blocks | pomodoro_records | tombstones  │ │  (appDataFolder Sync)   │
└───────────────────────────────────────────────┘ └─────────────────────────┘
```

---

## 🛠️ 技術棧總覽 (Tech Stack)

| 領域 | 採用技術與版本 | 用途說明 |
| :--- | :--- | :--- |
| **開發語言** | Kotlin `2.2.10` | Coroutines、Flow 非同步資料流與序列化 |
| **系統相容版本** | `minSdk = 31` / `targetSdk = 37` | 完整支援 Android 12 至 Android API 37，全面啟用原生 `RemoteCollectionItems`、`previewLayout`、Photo Picker 與 `ImageDecoder` |
| **UI 框架** | Jetpack Compose + Material 3 | 宣告式 UI、專屬靛藍冷灰設計系統、自訂 Canvas 呼吸邊框與深淺色適應 |
| **自適應導覽** | Jetpack Navigation 3 + M3 Adaptive | `NavigationSuiteScaffold` 全局一致 4 項底部導覽與平板雙欄支援 |
| **本機資料庫** | Room Persistence Library `2.8.4` (v9) | 7 張核心資料表，含 `MIGRATION_3_4` ～ `MIGRATION_8_9` 無損升級與 `9.json` Schema 匯出 |
| **偏好設定** | AndroidX DataStore Preferences `1.2.1` | 持久化儲存個人化主題、通知總開關、記事草稿與雲端同步設定 |
| **雲端同步與備份** | Play Services Auth `21.3.0` + OkHttp `5.3.2` + Moshi `1.15.2` + `java.util.zip` | Google Drive REST v3（`appDataFolder`）本地優先雙向同步（含圖片附件增量同步與離線墓碑）與 SAF 本機 ZIP 離線備份還原 |
| **系統提醒排程** | `AlarmManager` + `BroadcastReceiver` | 精確喚醒鬧鐘排程、開機／更新後 `BootCompletedReceiver` 自動復原、通知頻道管理與待辦完成連動取消 |
| **持續整合** | GitHub Actions (`.github/workflows/android.yml`) | 自動執行 JDK 17 編譯、R8 Release、Android Lint 守門（`abortOnError = true`）、184 項單元測試、`compileDebugAndroidTestKotlin` 與報告上傳 |

---

## 📂 專案目錄結構 (Project Structure)

```text
com.example.notepad/
├── DayFlowApplication.kt                   # 應用程式進入點與行程級輕量手動 DI 容器（AppContainer）
├── MainActivity.kt                         # 應用程式主 Activity（Edge-to-Edge、ACTION_SEND／深層連結分派與掛載 AppNavigation）
├── calendar/                               # 離線農曆月曆與天文節氣模組 (Facade Pattern)
│   ├── LunarCalendarEngine.kt              # 1900–2100 年農曆大小月位元遮罩與干支生肖核心演算法
│   ├── SolarTermAstronomy.kt               # VSOP87D 高精度天文太陽黃經與二十四節氣（UTC+8）演算法
│   ├── LunarCalendarFacade.kt              # 封裝農曆、節氣、台灣節慶查詢與午夜時戳正規化介面
│   └── LunarDate.kt                        # 農曆年月日、天干地支生肖與繁體中文格式化資料模型
├── data/                                   # 資料持久層、偏好設定與雲端同步層
│   ├── local/
│   │   ├── AppDatabase.kt                  # Room v8 資料庫定義與 MIGRATION_3_4 / 4_5 / 5_6 / 6_7 / 7_8
│   │   ├── DatabaseConverters.kt           # Priority、RecurrenceType、Subtask、imagePaths、SyncStatus、SyncEntityType 型別轉換器
│   │   ├── NoteImageStorage.kt             # Android 12+ 原生 ImageDecoder 本機壓縮圖片儲存與清理工具
│   │   ├── dao/                            # NoteDao, CategoryDao, ToDoDao, ReminderDao, TimeBlockDao, PomodoroDao, SyncTombstoneDao
│   │   └── entity/                         # Note, NoteTrashLogic, NoteAttachment, Category, ToDo, Subtask, Priority, RecurrenceRule, Reminder, TimeBlock, PomodoroRecord, TimetableModels, SyncTombstone, SyncMetadata
│   ├── preferences/                        # DataStore 持久化封裝
│   │   ├── ThemePreferences.kt             # 主題模式、按鍵色、月曆樣式、字體大小 (PersonalizationSettings)
│   │   ├── NotificationPreferences.kt      # 全域通知總開關、每日摘要與勿擾時段偏好持久化 (NotificationSettings)
│   │   ├── NoteDraftPreferences.kt         # 未保存記事草稿即時持久化
│   │   ├── TimetablePreferences.kt         # 12×7 每週課表（自訂節數／時間與週一至週五課程）持久化
│   │   └── SyncPreferences.kt              # Google 雲端硬碟同步開關、授權帳號資訊與 lastSyncAt
│   ├── repository/                         # 倉儲層 (Repository Pattern)
│   │   ├── NoteChecklistLogic.kt           # 記事內嵌 Markdown 核取方塊清單解析、切換與選字萃取邏輯
│   │   ├── NoteRepository.kt               # 記事與分類 CRUD、防重檢核、全文搜尋與離線墓碑寫入
│   │   └── TaskRepository.kt               # 待辦（含重複任務衍生）、提醒、時間區塊與番茄鐘 CRUD 及離線墓碑寫入
│   └── sync/                               # 本地優先 Google 雲端硬碟雙向同步模組
│       ├── CloudRemoteDataSource.kt        # 雲端遠端資料源抽象介面
│       ├── GoogleDriveAuthHelper.kt        # Google Play Services drive.appdata 授權與延遲 OkHttpClient
│       ├── GoogleDriveRemoteDataSource.kt  # Google Drive REST v3 appDataFolder 增量合併雙向同步實作
│       ├── GoogleDriveSyncPayloadSerializer.kt # Moshi 顯式串流 JSON 序列化（R8 安全）
│       ├── CloudSyncManager.kt             # 雙向同步協調器、離線恢復自動上傳與設定同步
│       ├── CloudSyncModels.kt              # 同步文件模型與 SyncConflictResolver (updatedAt LWW)
│       ├── IcsCalendarExporter.kt          # RFC 5545 標準 .ics 課表匯出工具（連堂合併、CRLF 與 75-octet 折行）
│       └── NetworkMonitor.kt               # ConnectivityManager 網路狀態監聽器
├── reminder/                               # 提醒推播、每日摘要、勿擾策略與通知列快捷操作模組
│   ├── NotificationExperienceLogic.kt      # 勿擾時段判斷與順延、每日摘要彙整與關聯待辦豐富內文純邏輯
│   ├── NotificationChannelManager.kt       # 三大系統通知頻道、多則提醒群組折疊摘要清理與測試通知管理器
│   ├── DailyDigestReceiver.kt              # 每日摘要通知廣播接收器（InboxStyle 推播並自動排定次日鬧鐘）
│   ├── ReminderActionLogic.kt              # 延後提醒（Snooze）時間計算、狀態重置與無碰撞 requestCode 純邏輯
│   ├── ReminderActionReceiver.kt           # 通知列免開 App「標記完成／延後 15 分／延後 1 小時」廣播接收器
│   ├── ReminderScheduler.kt                # 精確鬧鐘與每日摘要排定、精準鬧鐘檢查、總開關連動與開機更新重排協調器
│   ├── ReminderReceiver.kt                 # 鬧鐘廣播接收器、勿擾處理、豐富內文群組通知與三動作建構器
│   └── BootCompletedReceiver.kt            # 開機完成與 App 更新後自動撈取 Room 提醒與每日摘要並重新排程之廣播接收器
├── widget/                                 # 四大生產力桌面小工具模組 (Android 12+ RemoteCollectionItems)
│   ├── QuickNoteWidgetContract.kt          # 跨小工具深度連結動作與 Intent 解析契約
│   ├── QuickNoteWidgetLogic.kt             # 記事小工具分類篩選編解碼、排序與摘要格式化邏輯
│   ├── QuickNoteWidgetPreferences.kt       # 依 appWidgetId 保存記事小工具分類篩選設定
│   ├── QuickNoteWidgetProvider.kt          # 記事小工具 AppWidgetProvider（RemoteCollectionItems）與即時重整協調器
│   ├── QuickNoteWidgetConfigureActivity.kt # 記事小工具分類選擇與重新配置 Compose 介面
│   ├── ToDoWidgetLogic.kt                  # 待辦小工具未完成過濾、優先級排序與截止日緊迫度邏輯
│   ├── ToDoWidgetRowBinder.kt              # 待辦列元件 RemoteViews 共用繫結器（DRY）
│   ├── ToDoWidgetProvider.kt               # 待辦小工具提供者（直接勾選完成／提醒取消）與重整協調器
│   ├── TodayScheduleWidgetLogic.kt         # 今日行程進度統計、今日到期篩選與提醒排序邏輯
│   ├── TodayScheduleWidgetRowBinder.kt     # 今日行程多型態清單列（分區標題／待辦／提醒）繫結器
│   ├── TodayScheduleWidgetProvider.kt      # 今日行程小工具提供者與即時重整協調器
│   ├── CalendarWidgetLogic.kt              # 月曆小工具 4–6 週動態排程、四段日期字體大小、記事/待辦排序與 ＋N 項截斷邏輯
│   ├── CalendarWidgetPreferences.kt        # 依 appWidgetId 保存月曆小工具顯示年月、農曆開關與日期字體大小
│   ├── CalendarWidgetProvider.kt           # 月曆小工具提供者（月份／農曆切換、每週橫線、格內事件直達）與重整協調器
│   ├── CalendarWidgetConfigureActivity.kt  # 月曆小工具農曆與日期字體大小配置及即時預覽 Compose 介面
│   ├── TimetableWidgetLogic.kt             # 雙模式課表小工具整週 1–15 列網格、今日清單與 WCAG 字色計算邏輯
│   ├── TimetableWidgetPreferences.kt       # 依 appWidgetId 保存課表小工具整週／今日模式與檢視星期
│   ├── TimetableWidgetProvider.kt          # 雙模式課表小工具提供者與即時重整協調器
│   └── WidgetTaskActions.kt                # 跨小工具共用待辦完成（含重複任務）與雙向刷新協調器（DRY）
└── ui/                                     # Jetpack Compose 視覺介面層
    ├── app/                                # Navigation 3 多堆疊導覽狀態、頂部一鍵主題切換與系統欄防遮擋容器
    │   ├── AppNavigation.kt
    │   ├── NavigationKeys.kt
    │   ├── NavigationState.kt
    │   └── Navigator.kt
    ├── components/                         # 共用 UI 元件與對話框
    │   ├── AppSettingsDialog.kt            # 摺疊式六大分類個人化設定中心（搭配 AppSettingsComponents.kt）
    │   ├── CloudSyncDialog.kt              # Google 雲端硬碟帳號連結與雙向同步對話框
    │   ├── ItemDialogs.kt                  # 待辦對話框（搭配 ItemDatePickerComponents.kt 與 ReminderAndScheduleDialogs.kt）
    │   ├── NoteAttachmentImage.kt          # 本機記事圖片非同步縮圖與全螢幕預覽對話框
    │   ├── VoiceInputHelper.kt             # 系統原生繁中語音辨識（RecognizerIntent）封裝
    │   └── NotepadComponents.kt            # 膠囊分段分頁、空狀態卡片、色彩標籤、優先級徽章、呼吸邊框與二次確認對話框
    ├── screens/                            # 五大主畫面（含 12×7 課表與內嵌番茄鐘）與子詳情頁
    │   ├── NotesScreen.kt                  # 記事列表、膠囊全文搜尋列、分類篩選與管理、草稿恢復橫幅
    │   ├── NoteEditorScreen.kt             # 記事新增/編輯器（空白容許、草稿保存、核取清單與一鍵轉待辦／排程）
    │   ├── TaskScreen.kt                   # 雙軌待辦/提醒主畫面與 TaskDetailScreen 待辦詳情頁
    │   ├── TimetableScreen.kt              # 多學期每週課表畫面與 .ics 匯出（搭配 TimetableGridComponents.kt、TimetableDialogs.kt）
    │   ├── CalendarScreen.kt               # 月曆畫面（週日紅字、6 款自訂樣式與當日記事/待辦/提醒管理）
    │   ├── ScheduleScreen.kt               # 時間規畫表畫面（膠囊雙分頁切換每日時間規畫、「回到今天」與內嵌番茄鐘）
    │   └── PomodoroScreen.kt               # 番茄鐘專注計時子分頁畫面（內嵌於時間規畫表）
    └── theme/                              # 現代化設計系統與 WCAG 對比度引擎
        ├── Theme.kt                        # NotepadTheme、靛藍冷灰配色、自訂按鍵色彩與全局字體縮放注入
        ├── ColorContrastUtils.kt           # WCAG 2.1 相對明度、對比度計算與自動深淺字色切換
        ├── CalendarThemeResolver.kt        # 6 款月曆樣式調色盤、週日紅字與節慶/節氣文字防重色解析器
        ├── Color.kt                        # 專屬淺／深色設計系統色票
        └── Type.kt                         # 繁體中文優化 Material 3 字級與行高層級
```

---

## 🧪 測試覆蓋與品質保證 (Testing & QA)

本專案包含 **39 個單元測試套件、共 197 項自動化測試案例**（並於 `androidTest` 配置 Room 遷移測試與 `CoreDialogsComposeUiTest`、`TimetableAndNotesComposeUiTest` 兩份 Compose UI 測試），涵蓋所有核心演算法、記事回收桶、圖片附件與語音插入、記事編輯復原重做與粗體斜體巢狀 Markdown 解析切換、跨模組全域搜尋與捷徑、待辦子任務拆解、自動化重複任務與快捷截止日計算、記事核取方塊解析、多學期動態 1～15 列與多節課表邏輯與編解碼、課表課前提醒與 RFC 5545 `.ics` 匯出、主介面導覽列自訂排序邏輯、每日摘要與勿擾邏輯、番茄鐘持久計時狀態機與近 7 日統計、Room `v3→v9` 真實 SQLite 遷移與 Schema 比對、資料倉儲、偏好設定、雲端同步衝突解決、Google Drive API 序列化／合併／二進位附件、本機 ZIP 備份與還原、WCAG 色彩對比計算、五大桌面小工具邏輯（含背景透明度換算與 `@RemoteView` 佈局白名單契約）及 `UiTestTags`／大檔拆分架構維護契約：

| 測試套件類別 | 測試數量 | 驗證範圍說明 |
| :--- | :---: | :--- |
| `LunarCalendarFacadeTest` | 7 | 農曆全年換算、2024–2028 全部 120 個 VSOP87D 天文二十四節氣、閏月初一標籤、2060 位元表修正、台灣節慶與明日到期判定 |
| `PriorityAndConvertersTest` | 5 | 優先級權重排序與 Room `DatabaseConverters`（含 `RecurrenceType`）雙向轉換 |
| `RecurringTaskLogicTest` | 5 | 每天／每週／每月（含月底 31 日保留不偏移）下期計算、標籤格式與防重生成保護 |
| `ToDoDueDateLogicTest` | 4 | 待辦快捷截止日平日／週末自動去重、時分正規化比對、含星期與相對狀態格式化及跨年年月位移 |
| `SubtaskAndTrashLogicTest` | 4 | 30 天回收桶期限與剩餘天數、子任務增刪改排序與重複下期重置、`SubtaskCodec` JSON／雲端轉換、小工具排除回收桶與進度摘要 |
| `NoteAttachmentLogicTest` | 5 | 圖片等比縮放（不放大）、路徑正規化上限、孤兒圖檔比對、`DatabaseConverters` JSON 轉換與繁中／英文語音文字游標插入 |
| `NoteRepositoryTest` | 13 | 記事空白標題/內文保存、`updatedAt` 更新、釘選排序、回收桶軟刪除／還原／30 天自動清除／清空、附件圖檔清理鉤子、分類防重與全文搜尋 |
| `NoteChecklistLogicTest` | 5 | 記事內嵌 Markdown 核取清單（`- [ ]` / `- [x]`）解析、切換、游標插入、換行延續與選字轉待辦標題萃取 |
| `TaskRepositoryTest` | 6 | 待辦空白名稱攔截、進行中/已完成分離、優先級排序、子任務勾選保留手動結案、重複任務自動建下期並重置子任務、離線刪除墓碑 |
| `ReminderSchedulerLogicTest` | 8 | 過期時間攔截、未來時間允許、通知總開關、開機／更新後提醒重排篩選與延後 15m/1h/明早 9:00 計算及通知動作 requestCode 測試 |
| `NotificationExperienceLogicTest` | 8 | 跨午夜與同日勿擾判斷、勿擾結束順延計算、每日摘要排程與逾期／今日／行程彙整、關聯待辦優先級與子步驟豐富內文及設定摘要測試 |
| `ThemePreferencesTest` | 10 | 淺色/深色/系統模式、5 套主題配色、本機記事雙欄網格偏好、Material You 動態色彩、自訂按鍵色、月曆樣式、字體大小、主介面課表分頁顯示開關（僅課表可移除）與全分頁位置交換／排序持久化及重設 |
| `NotificationPreferencesTest` | 1 | 全域通知總開關預設值與切換持久化驗證 |
| `NoteDraftPreferencesTest` | 1 | 未保存記事草稿寫入、跨頁面讀取還原與儲存後清除驗證 |
| `SyncConflictResolverTest` | 8 | 本機與雲端雙向新增、LWW 時間戳比對、本機/雲端刪除墓碑衝突與離線編輯復活決策 |
| `CloudSyncManagerTest` | 8 | 本地優先上傳、雲端拉取合併、離線墓碑排隊與恢復自動上傳、回收桶狀態／子任務與多學期課表同步、圖片附件增量同步與孤兒清理、小工具全域透明度與個人化設定同步 |
| `TimetableLogicAndCodecTest` | 12 | 預設 12 節與 1～15 列動態增減／列間插入（`insertPeriod` 課程與 `groupId` 下移）／刪列遞補、一門課同日／跨日多選與群組編輯／衝突檢查、多學期新增保留原學期／切換／更名／刪除保護與舊版升級、自訂節數時間、JSON／雲端編解碼與持久化（含時間欄折疊偏好） |
| `GoogleDriveSyncPayloadSerializerTest` | 2 | Google 雲端硬碟 JSON 快照之 64 位元整數、空值與各實體／墓碑來回序列化與異常防護 |
| `GoogleDriveRemoteDataSourceTest` | 3 | Google Drive `appDataFolder` 建立與增量更新保留既有文件、HTTP 401 授權提示、二進位圖片附件分頁列舉與無損讀寫／前綴隔離／安全刪除 |
| `ColorContrastUtilsTest` | 6 | WCAG 相對明度與對比度、淺底深字/深底白字自動切換、同色邊框判定、Hex 色碼解析、6 款月曆樣式防重色與週日紅字保持、全 5 套深淺主題配色 WCAG AA 對比檢核 |
| `QuickNoteWidgetLogicTest` | 7 | 記事小工具分類編解碼、釘選與更新時間排序、分類刪除退回、空白標題／多行摘要格式化與深度連結解析 |
| `ToDoWidgetLogicTest` | 5 | 待辦小工具未完成過濾、優先級與截止日排序、徽章標籤格式、逾期／今日／明日判別與深度連結解析 |
| `TodayScheduleWidgetLogicTest` | 5 | 今日行程小工具今日到期待辦、綜合完成進度計算、即將到來提醒排序與格式及深度連結解析 |
| `CalendarWidgetLogicTest` | 11 | 月曆小工具跨年月份切換、4／5／6 週動態週數與週日標記、四段日期字體大小解析與傳遞、記事／待辦／提醒歸類排序、超過 2 筆顯示 `＋3 項`、台灣節慶農曆切換、App 內月曆全事件長條標記與深度連結解析 |
| `TimetableWidgetLogicTest` | 5 | 雙模式課表小工具整週 15 列網格、表頭標籤、課程副標、`resolveGridDensity` 自適應字級、WCAG 對比字色與深度連結解析 |
| `WidgetOpacityLogicTest` | 3 | 桌面小工具霧面背景不透明度範圍限制、5% 刻度對齊、外層／內層卡片與霧紋／高光邊框 Alpha 換算及繁中狀態摘要 |
| `LocalBackupManagerTest` | 4 | 本機 ZIP 備份匯出與預覽、合併（LWW）與完整覆蓋還原、刪除墓碑與孤兒圖檔清理、防 ZIP-Slip 與毀損檔保護 |
| `PomodoroTimerLogicTest` | 4 | 番茄鐘牆上時間狀態轉換、回撥夾限與進位秒數、跨午夜歸日與 `sessionId` 冪等防重、自訂時長與通知深層連結 |
| `AppDatabaseSchemaAndMigrationTest` | 3 | Room `8.json` 匯出與 `ALL_MIGRATIONS` 連續性、真實 SQLite `v3→v8` 無損遷移與欄位／索引／外鍵比對、全新建表驗證 |
| `NoteEditorLogicTest` | 6 | 記事 Undo／Redo 合併快照與分支清除、字數與核取統計、粗體／斜體智慧開關與疊加防碰撞、CommonMark 巢狀／緊鄰／`## - [ ]` 解析與純文字／Markdown 分享輸出 |
| `GlobalSearchLogicTest` | 2 | 跨五大模組全域搜尋（排除回收桶、子任務命中、連堂課去重、多關鍵字）與語音快記捷徑深層連結 |
| `TimetableReminderAndStatsLogicTest` | 2 | 課表課前提醒（時間解析、連堂去重、跨週末）與近 7 日專注時長／待辦完成統計 |
| `IcsCalendarExporterTest` | 3 | RFC 5545 `.ics` 課表匯出（連堂合併、首日對齊、跳脫／CRLF／75-octet 折行、預設時長與檔名淨化） |
| `BackupRulesContractTest` | 2 | 系統自動備份與 D2D 移轉規則（`data_extraction_rules.xml` / `backup_rules.xml`）嚴格白名單與敏感／裝置專屬檔排除契約 |
| `P1TimetableScheduleAndReminderTest` | 4 | 課表週末擴充（含編解碼／小工具／提醒／ICS）、排程重疊／複製／範本、提醒國曆與農曆每年重複及同步映射 |
| `P2ToDoFilterSortAndSyncTest` | 3 | 待辦標籤萃取、多關鍵字搜尋、優先級／到期日／建立時間排序與 `dynamicColorEnabled`／`colorPalette` 同步往返 |
| `WidgetLayoutRemoteViewsContractTest` | 3 | 全專案小工具與預覽佈局 XML 遵守 Android `@RemoteView` 白名單、預覽節點上限與課表無外框靜態完整格網契約 |
| `UiTestTagsContractTest` | 3 | `UiTestTags` 唯一非空與 UI 掛載率、無障礙語意、課表／記事／雲端同步拆檔結構與單檔 `<= 1,400` 行上限、Compose UI 測試契約 |
| `ExampleUnitTest` | 1 | 基礎 JUnit 測試環境驗證 |

---

## 📜 專案開發與操作規範摘要 (Guidelines)

本專案嚴格遵循 [`AGENTS.md`](AGENTS.md) 定義之四大規範體系：
1. **程式碼管理規範**：單一職責、DRY 共用封裝、關鍵邏輯繁體中文註解、具語意命名、向下相容保護、修改後必跑 `./gradlew test` & `./gradlew build`，且每次修改皆上傳 GitHub。
2. **操作與 UX 規範**：主要功能直覺易找、明顯新增按鈕（FAB）、所有刪除前必經 `ConfirmDeleteDialog` 二次確認、儲存成功與錯誤皆有即時清晰反饋、全局統一 `NavigationSuiteScaffold` 底部導覽、提供快捷預設減少點擊步驟。
3. **功能操作規範**：完整落實記事管理、待辦事項、分類搜尋、提醒通知、個人化主題與防重色、本地優先 Google 雲端硬碟同步及 Android 12（API 31）以上系統相容與防遮擋規範。
4. **變更管理五步驟**：確認修改目的 → 確認是否影響其他功能 → 更新相關程式碼 → 執行必要測試 → 更新規格書及版本紀錄並推送 GitHub。

---

## 📚 專案文件導覽 (Documentation)

- **[開發與操作規範 (`AGENTS.md`)](AGENTS.md)**：程式碼管理、操作體驗、功能操作規範與變更管理標準流程。
- **[專案技術規格書 (`SPECIFICATION.md`)](SPECIFICATION.md)**：Room v8 資料表結構、DataStore 模型、WCAG 對比度公式、Google 雲端硬碟同步協議與測試規格。
- **[版本變更紀錄 (`CHANGELOG.md`)](CHANGELOG.md)**：從 `v1.0.0` 至最新版本的完整功能演進、架構升級與修復紀錄。
- **[專案實作計畫 (`.agent/plan.md`)](.agent/plan.md)**：各開發階段（`Task_1` ~ `Task_62`）之實作細節與驗收標準。

---

## 🏁 快速開始與建置指令 (Getting Started)

### 系統環境需求
- **IDE**：Android Studio 最新穩定版（支援 AGP `9.4.1` 與 Kotlin `2.2.10`）
- **JDK**：JDK 17（Android Studio 內建 JBR 21 亦完全相容）
- **Android SDK**：`minSdk = 31`（Android 12）~ `compileSdk = 37`

### 常用 Gradle 指令
```bash
# 1. 執行全部 194 項單元測試
./gradlew testDebugUnitTest

# 2. 建置 Debug APK
./gradlew assembleDebug

# 3. 執行完整專案建置（含 Debug/Release 編譯、R8 壓縮、Android Lint 守門與 androidTest 編譯）
./gradlew build compileDebugAndroidTestKotlin
```

### 正式 Release 簽章設定（選填）
於未進版控的 `local.properties` 或 CI 環境變數填入以下四鍵後，`./gradlew assembleRelease` 將自動套用 `signingConfigs.release` 產出已簽署 APK（未設定時維持產出未簽署 APK）：
```properties
RELEASE_STORE_FILE=path/to/release.jks
RELEASE_STORE_PASSWORD=your_store_password
RELEASE_KEY_ALIAS=your_key_alias
RELEASE_KEY_PASSWORD=your_key_password
```
