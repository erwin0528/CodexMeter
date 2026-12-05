# 阿蝕用 Gemini 畫的素材原檔

- `cat_sheet_source.jpg`：流線貓套圖，3 列（沙金、炭黑、深色模式發光線稿）× 13 個動作。
- `decor_sheet_source.jpg`：陽台擺飾（星星串、燈籠、盆栽、魚堆碗、魚玩具、紙箱城堡、貓抓柱、貓窩）。

App 用的是切好的透明圖（`app/src/main/res/drawable-nodpi/`）。要重切的話：

```bash
python3 -I tools/cutsprites.py art/gemini/cat_sheet_source.jpg art/gemini/decor_sheet_source.jpg /tmp/sprites
```

然後把 `/tmp/sprites/*.webp` 複製回 `drawable-nodpi`。
