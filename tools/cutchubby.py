"""把 Gemini 第二套「圓滾側身貓」單張透明圖整理成 App 用的 1 列 12 格套圖。

用法：python3 -I tools/cutchubby.py art/gemini/chubby <輸出資料夾>
輸出：cat_chubby_orange.webp、cat_chubby_black.webp、cat_chubby_outline_dark.webp
（深色線稿貓多 6 格備用姿勢 alt_*，排在第 12～17 格，共 18 格）

處理：
1. 去掉貼在圖邊的小碎塊（隔壁那隻貓的尾巴尖）。
2. 把夾在腿縫、尾巴圈裡的白色背景洞挖掉（Gemini 去背只去外圈）。
3. 三種顏色用同一個縮放比例，每格 160×160，腳底貼齊格子底部；
   水平用「身體重心」對齊格子中線，走路六格換來換去身體不會左右跳。
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage

CELL = 160
MARGIN = 2
FRAMES = [
    "walk_0", "walk_1", "walk_2", "walk_3", "walk_4", "walk_5",
    "stand_idle", "eat_bowl", "eat_happy", "sit_idle", "sleep_curled", "tap_react",
]
# 只有深色線稿貓有備用姿勢（站、吃、吃飽、坐、睡、被摸各一張），接在原本 12 格後面
ALT_FRAMES = ["alt_" + n for n in FRAMES[6:]]
VARIANTS = {"orange": "orange", "black_flow": "black", "outline_dark": "outline_dark"}
WITH_ALT = {"outline_dark"}


def drop_edge_bits(a):
    """碰到圖邊、又比身體小很多的連通塊，是隔壁貓的尾巴尖，丟掉。"""
    solid = a[..., 3] > 24
    grown = ndimage.binary_dilation(solid, iterations=2)  # 線稿貓的線有斷點，先加粗再找連通塊
    lab, n = ndimage.label(grown, structure=np.ones((3, 3)))
    if n <= 1:
        return a
    sizes = ndimage.sum(grown, lab, range(n + 1))
    biggest = sizes.max()
    edge = set(np.unique(np.concatenate([lab[:, 0], lab[:, -1], lab[0], lab[-1]]))) - {0}
    out = a.copy()
    for i in edge:
        if sizes[i] < biggest * 0.08:
            out[lab == i, 3] = 0
    return out


def punch_white_holes(a):
    """被身體包住的純白背景洞（腿縫、尾巴圈）改成透明，邊上偏白的一圈也一起淡掉。"""
    rgb = a[..., :3].astype(int)
    mn, mx = rgb.min(2), rgb.max(2)
    white = (a[..., 3] > 200) & (mn > 228) & ((mx - mn) < 16)
    lab, n = ndimage.label(white)
    out = a.copy()
    for i in range(1, n + 1):
        hole = lab == i
        if hole.sum() < 40:  # 小白點是眼睛高光，留著
            continue
        ring = ndimage.binary_dilation(hole, iterations=2) & ~hole & (mn > 190)
        out[hole, 3] = 0
        # 邊緣半透明，越白越透明，避免留下一圈白邊
        fade = np.clip((255 - mn[ring]) / 65.0, 0, 1)
        out[ring, 3] = (out[ring, 3] * fade).astype(np.uint8)
    return out


def load(root, variant, name):
    a = np.asarray(Image.open(Path(root) / variant / f"{name}.png").convert("RGBA")).copy()
    return punch_white_holes(drop_edge_bits(a))


def extent(a):
    """回傳 (重心 x, 左, 右, 上, 下)，都以像素計。"""
    alpha = a[..., 3].astype(float)
    ys, xs = np.nonzero(alpha > 24)
    cx = (alpha.sum(0) * np.arange(alpha.shape[1])).sum() / alpha.sum()
    return cx, xs.min(), xs.max() + 1, ys.min(), ys.max() + 1


def main(root, outdir):
    frames = {v: [load(root, v, n) for n in FRAMES + (ALT_FRAMES if v in WITH_ALT else [])] for v in VARIANTS}
    # 三種顏色共用一個縮放比例：找最寬（以重心為中線）和最高的那格，剛好塞進格子。
    # 只用原本 12 格算，加了備用姿勢也不會改到已經在用的套圖；備用姿勢塞不下就直接報錯。
    need = 1.0
    for arrs in frames.values():
        for a in arrs[: len(FRAMES)]:
            cx, l, r, t, b = extent(a)
            need = max(need, 2 * max(cx - l, r - cx) / (CELL - 2 * MARGIN), (b - t) / (CELL - MARGIN))
    scale = 1.0 / need
    Path(outdir).mkdir(parents=True, exist_ok=True)
    for variant, arrs in frames.items():
        sheet = Image.new("RGBA", (CELL * len(arrs), CELL), (0, 0, 0, 0))
        for i, a in enumerate(arrs):
            cx, l, r, t, b = extent(a)
            fits = 2 * max(cx - l, r - cx) * scale <= CELL - 2 * MARGIN + 1 and (b - t) * scale <= CELL - MARGIN + 1
            if not fits:
                raise SystemExit(f"{variant} 第 {i} 格縮放後塞不進 {CELL}×{CELL}")
            crop = Image.fromarray(a).crop((l, t, r, b))
            w = max(1, round((r - l) * scale))
            h = max(1, round((b - t) * scale))
            crop = crop.resize((w, h), Image.LANCZOS)
            x = i * CELL + round(CELL / 2 - (cx - l) * scale)
            y = CELL - MARGIN - h
            sheet.alpha_composite(crop, (x, y))
        name = f"cat_chubby_{VARIANTS[variant]}.webp"
        sheet.save(Path(outdir) / name, "WEBP", lossless=True, method=6)
        print(name, f"scale={scale:.3f}")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    main(sys.argv[1], sys.argv[2])
