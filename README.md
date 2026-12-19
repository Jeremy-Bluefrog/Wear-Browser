# 腕上瀏覽器

專為 **Wear OS 6（API 36）以上**設計的獨立手錶瀏覽器，使用 Kotlin、Jetpack Compose for Wear OS 與 **Wear Compose Material 3 Expressive**，針對**圓形螢幕**優化。

瀏覽引擎為打包進 APK 的 **Mozilla GeckoView 162.0**（arm64-v8a only）——Wear OS 手錶沒有預裝系統 WebView，所以引擎必須隨 App 打包，APK 約 98 MB。

## 功能

- Material 3 Expressive：expressive MotionScheme、大圓角（最大 40dp）、動態色彩全面套用（含 Tile 跟隨錶面、設定可開關、回前景自動刷新、對比守門）
- 圓形螢幕優化：AppScaffold/TimeText、ScreenScaffold 弧形 ScrollIndicator、EdgeButton（Medium，首頁為設定）
- 首頁頂部按鈕（參考 Wear 版 Google Maps 截圖佈局，圖示為自有 Material 圖示）：第一列左邊寬膠囊高亮「搜尋」+ 右邊圓形「語音搜尋」，第二列兩顆等寬膠囊「歷史紀錄」「下載紀錄」；純圖示無文字標籤（無障礙朗讀保留），高度 52–60dp 依螢幕寬自適應，內縮避圓邊；下方繼續瀏覽/分頁/快速開啟/書籤/最近瀏覽維持
- 全螢幕瀏覽（預設開，設定/選單可關）：隱藏網址膠囊、底部控制、進度弧與 TimeText，網頁佔滿圓屏；底部邊緣上滑/頂部下滑或返回鍵喚回控制，4 秒自動隱藏，捲動依 Gecko dynamic toolbar 訊號隱藏/顯示；影片全螢幕接 onFullScreen，返回鍵退出
- 網頁頁弧形載入進度（沿螢幕上緣）、網址膠囊依寬度內縮避開圓邊、底部控制沿圓弧排列（40–48dp）
- 旋轉表冠捲動：清單與網頁（Gecko PanZoomController）都支援，網頁捲動有加速曲線（小角度精確、快轉加速）
- 網頁頁底部控制沿圓弧排列（兩端較高、中央最低），小圓屏不溢出
- 分頁：最多 5 個（含私密分頁，不寫歷史、不還原），圓屏清單切換/關閉；同時存活 session 上限 3 個，較舊分頁休眠省記憶體
- 頁內尋找：關鍵字、上一筆/下一筆、筆數顯示
- 追蹤保護（ContentBlocking ETP）與只用 HTTPS 開關
- 翻譯網站：Firefox Translations（Bergamot）整頁離線翻譯，預設繁體中文；偵測到外語時網頁頁出現一鍵翻譯橫幅，已翻譯可一鍵還原；首次需下載模型（約 20–50 MB），模型可在翻譯頁查看與刪除
- 搜尋畫面 + 本機建議（書籤/快速開啟/歷史，不外送）；快速開啟可自訂新增/刪除/排序
- 下載管理：查看、開啟、刪除已下載檔案
- Wear OS Tile：錶面滑動搜尋/繼續瀏覽/書籤
- 手機連動：手機 companion（`:phone` 模組，同 package/簽章）分享連結到手錶開啟、書籤雙向同步（Wear Data Layer）
- 省電模式：手動或低電量（<20%）自動啟用，停圖片/自動播放、減少動畫、停預熱
- 更新檢查：使用者自訂更新資訊 JSON 網址檢查/下載新版，或匯入本機 APK 安裝
- App 圖示：使用者提供的 SVG 地球儀轉 vector drawable（adaptive icon + monochrome）
- 引擎預熱、離線狀態顯示與連線恢復自動重試、背景暫停渲染、低記憶體休眠分頁
- TransformingLazyColumn 捲動變形、ListHeader、ListSubHeader
- Button、FilledTonalButton、OutlinedButton、ChildButton、CompactButton
- IconButton、FilledIconButton、FilledTonalIconButton、OutlinedIconButton、IconToggleButton
- Card、TitleCard、AppCard、OutlinedCard
- SwitchButton、CheckboxButton、RadioButton、Slider
- CircularProgressIndicator 與自繪弧形進度
- AlertDialog、SuccessConfirmationDialog、FailureConfirmationDialog
- 手錶原生語音／鍵盤輸入搜尋或網址
- Google、Bing、DuckDuckGo 搜尋引擎
- 快速開啟網站（可自訂）、繼續瀏覽、書籤與歷史紀錄
- 上一頁、下一頁、重新整理／停止、首頁、分頁、書籤與選單
- 桌面模式、JavaScript、圖片載入、深色網站、媒體自動播放與文字大小設定
- 長按連結：開啟、在新分頁開啟、書籤、複製、分享
- 檔案下載、檔案上傳選擇、JavaScript 對話框
- SSL/憑證與 Safe Browsing 錯誤由 Gecko 內建錯誤頁呈現
- 可接收其他 App 傳來的 `http`／`https` 連結

## 系統需求

- Wear OS 6 以上（`minSdk = 36`）
- `targetSdk = 36`
- 因 GeckoView 162 AAR metadata 要求，`compileSdk = 37.2`（release(37) + minorApiLevel 2）

## 建置

需要 JDK 17、Android SDK Platform 37.2 與 Build Tools 36。相依包含 Mozilla Maven 的 `org.mozilla.geckoview:geckoview-arm64-v8a:162.0.20261204170453`（需加入 https://maven.mozilla.org/maven2/ repository）。

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

Debug APK 會產生在：

```text
app/build/outputs/apk/debug/app-debug.apk
```

## 安裝到手錶

先在手錶開啟開發者選項與 ADB 除錯，連接後執行：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

也可以使用 Android Studio 的 Wear OS 裝置配對功能安裝。

## 隱私

書籤、歷史紀錄與設定只保存在手錶本機。清除瀏覽資料會刪除歷史、Cookie、快取與網站資料，但保留書籤。

## 圓形螢幕操作

- **表冠/錶圈**：在首頁、書籤、歷史、設定清單與網頁頁都可旋轉捲動。
- **返回**：系統右滑返回（或底部圓弧控制的上一頁按鈕，無上一頁時回首頁）；刻意不做左右滑返回/前進，避免與系統手勢和網頁觸控衝突。
- **主要動作**：每頁底部 EdgeButton（搜尋/首頁/完成）貼合圓弧，大面積好按。
- 小圓屏（約 192dp 寬）與大圓屏（213dp 以上）都會自動調整內縮與按鈕大小，不溢出、不被圓邊裁切。

版本紀錄見 `CHANGELOG.md`。

## 簽章

正式簽章金鑰（keystore 與密碼）不在此儲存庫內，也不會提交到 Git。自行建置請使用自己的 debug 或 release 金鑰簽章；換簽章安裝前需先備份書籤並移除舊版。手機 companion 與手錶版須使用相同簽章才能配對連動。
