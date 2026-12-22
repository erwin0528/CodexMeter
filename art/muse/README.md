# Muse 畫的素材原檔（2026-12-22）

都是 800×640 已去背的單張透明圖，由 Muse 畫、Claude 審稿。

- `chubby/`：胖胖貓補畫的八個動作（蓄力、騰空、落地、母雞蹲、趴平、理毛、被拎、伸懶腰），橘貓、黑貓各一套。深色線稿版由程式從橘貓的描邊轉出來。
- `mainecoon/`：緬因貓，`walk.png` 是走路用的上半身，另外十三個姿勢。銀虎斑由程式換毛色。

走路的腿和坐著、趴著的笑臉不在這裡，是程式畫的：`tools/walkcycle.py`、`tools/squint.py`。
緬因貓原本八張走路圖（`walk_1`～`walk_8`）腳會滑，已經不用；要看去 git 歷史翻這次改動之前的版本。

重切成 App 用的套圖：

```bash
python3 -I tools/cutchubby.py art/gemini/chubby art/muse/chubby app/src/main/res/drawable-nodpi
python3 -I tools/cutmainecoon.py art/muse/mainecoon app/src/main/res/drawable-nodpi
```
