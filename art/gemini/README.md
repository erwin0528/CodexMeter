# 阿蝕用 Gemini 畫的素材原檔

- `cat_sheet_source.jpg`：流線貓套圖（2026-12-22 已從 App 拿掉，原檔留著），3 列（沙金、炭黑、深色模式發光線稿）× 13 個動作。
- `decor_sheet_source.jpg`：陽台擺飾（星星串、燈籠、盆栽、魚堆碗、魚玩具、紙箱城堡、貓抓柱、貓窩）。

App 用的是切好的透明圖（`app/src/main/res/drawable-nodpi/`）。要重切的話：

```bash
python3 -I tools/cutsprites.py art/gemini/cat_sheet_source.jpg art/gemini/decor_sheet_source.jpg /tmp/sprites
```

然後把 `/tmp/sprites/` 裡 `cat_sheet_*` 以外的 `.webp` 複製回 `drawable-nodpi`。

## 胖胖貓（第二套，2026-12-06）

- `chubby/<orange|black_flow|outline_dark>/`：Gemini 交接包裡已去背的單張透明圖（六格走路＋站、吃、吃飽、坐、睡、被摸）。
- `chubby/outline_dark/alt_*.png`：深色線稿貓的 6 張備用姿勢（站、吃、吃飽、坐、睡、被摸），2026-12-15 加入。
- App 用的套圖是 `drawable-nodpi/cat_chubby_*.webp`（1 列 19 格：4 格走路、貼地伸懶腰、一格沒用到、6 個姿勢，再加 Muse 補畫的 7 個動作，每格 160×160；深色線稿貓多 6 格備用姿勢，共 25 格）。重做：

```bash
python3 -I tools/cutchubby.py art/gemini/chubby art/muse/chubby app/src/main/res/drawable-nodpi
```
