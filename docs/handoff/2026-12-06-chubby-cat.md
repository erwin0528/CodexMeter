# 交接：胖胖貓畫風＋貓咪掉幀修正（2026-12-06）

## 做了什麼
1. **新畫風「胖胖貓」**（設定 → 貓咪畫風，第三個選項；舊的麻糬圓貓、流線貓、Q 版直立都保留）
   - 素材：阿蝕 12/05 給的 Gemini 交接包（`codexmeter_cat_assets.zip`）裡的單張透明圖，原檔放 `art/gemini/chubby/`。
   - `tools/cutchubby.py`：去掉圖邊的碎塊（隔壁貓的尾巴尖）、挖掉腿縫裡沒去乾淨的白底、三種顏色同比例縮放、腳底對齊、以身體重心置中（走路六格不左右跳）。
   - 格子：0～5 走路循環、6 站、7 低頭吃、8 吃飽瞇眼、9 側坐、10 蜷睡、11 被摸開心（`ChubbyFrame`）。
   - 深色模式的黑貓自動換發光線稿（跟流線貓一樣）。
   - 存值 `cat_style = "chubby"`。
2. **掉幀修正**
   - 貓（首頁卡片那層、帳號／設定頁亂跑那層）和講話泡泡，改用 `graphicsLayer` 的 translation 移動，取代 `Modifier.offset`。
     原因：offset 每幀改位置會讓「上一層圖層」整個重新錄繪圖指令（整個首頁的卡片、熱力圖都跟著重錄）；圖層位移只改自己的位置。
   - 帳號／設定頁的講話泡泡原本在組合（composition）階段讀貓的位置，講話期間那隻貓每幀重組；改成在圖層階段讀。
   - `squash()` 改回傳 `ScaleFactor`（不配置物件），原本回傳 `Pair<Float, Float>` 每幀每隻貓產生 3 個物件。
3. **PR 檢查**：新增 `.github/workflows/pr-check.yml`，開 PR 就跑 detekt、單元測試、lint，並重拍貓咪截圖放進 artifact（不碰簽章、不發版）。

## 還沒做／待確認
- 實機（S23 Ultra）上的順暢度要阿蝕看：可在「開發人員選項 → GPU 呈現模式分析（Profile HWUI rendering）→ 在螢幕上顯示為長條圖」看綠線以上的長條多不多。
- Gemini 交接包裡的擺飾（串燈、盆栽、碗、貓城堡…）這次沒換；專案裡已經有上一套 Gemini 擺飾。
- `outline_dark` 的 `alt_*` 那組圖（manifest 寫有第三列，但套圖只有兩列）沒用到。
