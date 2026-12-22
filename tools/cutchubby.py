"""把 Gemini 第二套「圓滾側身貓」單張透明圖整理成 App 用的 1 列 25 格套圖。

用法：python3 -I tools/cutchubby.py art/gemini/chubby art/muse/chubby <輸出資料夾>
輸出：cat_chubby_orange.webp、cat_chubby_black.webp、cat_chubby_outline_dark.webp
格子順序要跟 App 的 ChubbyFrame 一致：
0～7 走路、8 伸懶腰（Muse）、9～14 是 POSES（Gemini）、15～21 是 MUSE_POSES（Muse）、
22～24 是坐著、母雞蹲、趴平的瞇眼笑臉。
深色線稿貓多 7 格備用姿勢（alt_* 六張＋備用坐姿的笑臉），排在第 25～31 格，共 32 格。

處理：
1. 去掉貼在圖邊的小碎塊（隔壁那隻貓的尾巴尖）。
2. 把夾在腿縫、尾巴圈裡的白色背景洞挖掉（Gemini 去背只去外圈）。
3. 低頭吃的原圖尾巴尖被切平，拿同一隻貓走路第 0 張的尾巴補上。
4. 三種顏色用同一個縮放比例，每格 160×160，腳底貼齊格子底部，水平用「身體重心」對齊格子中線。
5. 走路八格：上半身都用站姿那張，停下來頭才不會突然變大；肚子和腿由 walkcycle.py 畫，
   著地的腳每格退的距離一樣，走起來才不會滑。黑貓、線稿貓的腿從橘貓那版換色。
6. Muse 的圖只有橘貓、黑貓；線稿版由 glow_lines 從橘貓那張的描邊轉出來，線才會一樣粗。
7. 笑臉由 squint.py 從同一格改眼睛，身體不動，被摸時才不會跳。
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage

sys.path.insert(0, str(Path(__file__).resolve().parent))  # 用 -I 執行時不會自動找同資料夾的檔案
import walkcycle  # noqa: E402
from squint import squint  # noqa: E402

CELL = 160
MARGIN = 2
POSES = [
    "stand_idle", "eat_bowl", "eat_happy", "sit_idle", "sleep_curled", "tap_react",
]
# 原圖縮到格子大小的比例；三種顏色、所有姿勢共用，改了整套貓的大小都會變
SCALE = 0.5940737254395121
# Muse 補畫的動作，以及要縮到原圖幾倍才跟站姿同一隻貓（以身體面積抓的，原圖是 800×640）
MUSE_POSES = {
    "stretch": 0.245, "crouch": 0.216, "air": 0.225, "land": 0.22, "loaf": 0.23, "lie": 0.25, "groom": 0.219, "held": 0.255,
}
# 只有深色線稿貓有備用姿勢（站、吃、吃飽、坐、睡、被摸各一張），接在最後面
ALT_FRAMES = ["alt_" + n for n in POSES]
# 尾巴被切掉的圖：(從第 0 張的哪一列, 接到這張的哪一列)，兩列都在尾巴最細、最靠左的地方
TAIL_FIX = {
    ("orange", "eat_bowl"): (75, 80), ("black_flow", "eat_bowl"): (71, 76),
}
# 橘毛亮度換成黑貓毛色的對照：描邊、遠側的腳、身體（白胸毛也當身體）
INK_LUM = [0, 45, 75, 118, 140, 165, 255]
INK_RGB = [(9, 10, 15), (12, 13, 18), (24, 26, 33), (37, 39, 48), (41, 43, 53), (52, 55, 67), (52, 55, 67)]
VARIANTS = {"orange": "orange", "black_flow": "black", "outline_dark": "outline_dark"}
WITH_ALT = {"outline_dark"}
# 要做瞇眼笑臉的姿勢，和兩隻眼睛在 4 倍格子裡的（中心 x, y, 半寬, 半高）；側臉只看得到一隻
EYES = {
    "orange": {
        "sit_idle": [(375, 262, 35, 30), (451, 254, 20, 27)],
        "loaf": [(498, 402, 33, 30)],
        "lie": [(444, 471, 36, 31), (523, 461, 18, 29)],
    },
    "black_flow": {
        "sit_idle": [(365, 296, 40, 37), (453, 290, 28, 34)],
        "loaf": [(497, 405, 38, 36)],
        "lie": [(444, 472, 37, 34), (523, 463, 19, 31)],
    },
    "outline_dark": {
        "sit_idle": [(348, 311, 34, 30), (431, 302, 22, 28)],
        "alt_sit_idle": [(364, 299, 35, 31), (454, 287, 23, 30)],
        "loaf": [(498, 402, 32, 29)],
        "lie": [(444, 470, 34, 29), (523, 461, 18, 27)],
    },
}
EYE_INK = {"orange": (70, 38, 26), "black_flow": (8, 9, 14), "outline_dark": (215, 239, 248)}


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


def round_eyes(eye):
    """眼睛的反光會把整塊深色挖出缺口，看起來像眼珠裂開：張開的眼睛補成完整的橢圓。

    傳回（全部眼睛, 只有張開的眼睛）；閉著的眼睛是扁的弧線，維持原樣。
    """
    opened = np.zeros_like(eye)
    y, x = np.mgrid[0 : eye.shape[0], 0 : eye.shape[1]]
    for rows, cols in ndimage.find_objects(ndimage.label(ndimage.binary_closing(eye, iterations=4))[0]):
        h, w = rows.stop - rows.start, cols.stop - cols.start
        if min(h, w) >= 14 and w < h * 1.6:
            cy, cx = (rows.start + rows.stop - 1) / 2, (cols.start + cols.stop - 1) / 2
            opened |= np.hypot((y - cy) / (h / 2), (x - cx) / (w / 2)) <= 1
    return eye | opened, opened


def glow_lines(orange):
    """深色線稿版：把橘貓的深棕描邊換成亮線，外圍加一圈深青藍，眼睛塗亮。傳入、傳回都是格子大小的 4 倍圖。"""
    a = np.asarray(orange).astype(float)
    solid = a[..., 3] / 255
    lum = a[..., :3] @ np.array([0.299, 0.587, 0.114])
    # 毛色亮度約 160，描邊約 40～90
    ink = np.clip((108 - lum) / 40, 0, 1) * solid
    # 眼睛是一大塊深色，不是線：侵蝕之後還留著的就是
    core = ndimage.binary_erosion(ink > 0.5, iterations=5)
    eye = ndimage.binary_dilation(core, iterations=7) & (solid > 0.5)
    eye, open_eye = round_eyes(eye)
    line = np.where(eye, 0, ink)
    line = np.clip(ndimage.gaussian_filter(line, 1.0) * 1.15, 0, 1)
    iris = ndimage.gaussian_filter(eye.astype(float), 1.0)
    # 外圈亮、中間一圈暗、最裡面再亮，跟 Gemini 的線稿貓同一種眼睛
    depth = ndimage.distance_transform_edt(open_eye)
    gap = ndimage.gaussian_filter(((depth > 4) & (depth < 9)).astype(float), 1.0)
    light = np.maximum(line, iris * (1 - 0.8 * gap))
    halo = np.clip(ndimage.gaussian_filter(np.maximum(line, iris), 4) * 1.6, 0, 0.75)
    alpha = np.minimum(np.maximum(light, halo) * 1.2, 1)  # 不補這兩成，線會比 Gemini 原稿淡
    bright, dim = np.array([215, 239, 248.0]), np.array([70, 93, 107.0])
    rgb = dim + (bright - dim) * light[..., None]
    return Image.fromarray(np.dstack([rgb, alpha * 255]).clip(0, 255).astype(np.uint8))


def big_cell(a, scale, big=4):
    """一張圖照套圖的位置擺進 big 倍大的格子。"""
    cx, l, r, t, b = extent(a)
    k = scale * big
    crop = Image.fromarray(a).crop((l, t, r, b)).resize((round((r - l) * k), round((b - t) * k)), Image.LANCZOS)
    cell = Image.new("RGBA", (CELL * big, CELL * big))
    cell.alpha_composite(crop, (round(CELL * big / 2 - (cx - l) * k), (CELL - MARGIN) * big - crop.height))
    return cell


def black_fur(im):
    """橘貓換成黑貓毛色。"""
    a = np.asarray(im).astype(float)
    lum = a[..., :3] @ np.array([0.299, 0.587, 0.114])
    for c in range(3):
        a[..., c] = np.interp(lum, INK_LUM, [rgb[c] for rgb in INK_RGB])
    return Image.fromarray(a.astype(np.uint8))


def walk_cells(stands, color):
    """走路八格。stands 是三種顏色放大 4 倍的站姿；腿照橘貓畫，再換成這隻貓的顏色。"""
    cat, cells = walkcycle.CHUBBY, []
    for i in range(walkcycle.FRAMES):
        legs = walkcycle.lower_half(cat, walkcycle.upper_half(cat, stands["orange"], i), i)
        if color == "black_flow":
            legs = black_fur(legs)
        if color == "outline_dark":
            legs = glow_lines(legs)
        cell = walkcycle.join(cat, walkcycle.upper_half(cat, stands[color], i), legs, i)
        cells.append(cell.resize((CELL, CELL), Image.LANCZOS))
    return cells


def muse_cell(root, color, name):
    """Muse 的一格：縮到跟站姿同大小，腳底貼齊、重心對中線；尾巴太長對不到中間就貼邊。"""
    big = 4
    glow = color == "outline_dark"
    im = Image.open(Path(root) / f"{'orange' if glow else color}_{name}.png").convert("RGBA")
    cx, l, r, t, b = extent(np.asarray(im))
    k = MUSE_POSES[name] * big
    crop = im.crop((l, t, r, b)).resize((round((r - l) * k), round((b - t) * k)), Image.LANCZOS)
    side = CELL * big
    x = min(max(round(side / 2 - (cx - l) * k), MARGIN * big), side - MARGIN * big - crop.width)
    if x < 0 or crop.height > side - MARGIN * big:
        raise SystemExit(f"{name} 縮放後塞不進 {CELL}×{CELL}")
    cell = Image.new("RGBA", (side, side))
    cell.alpha_composite(crop, (x, side - MARGIN * big - crop.height))
    return (glow_lines(cell) if glow else cell).resize((CELL, CELL), Image.LANCZOS)


def tail_span(a, y):
    """第 y 列最左邊那段連續實心像素（就是尾巴）的左右範圍。"""
    solid = a[y, :, 3] > 128
    left = int(np.argmax(solid))
    return left, left + int(np.argmin(solid[left:]))


def graft_tail(a, donor, donor_y, y):
    """把 a 第 y 列以上的尾巴換成 donor 第 donor_y 列以上的尾巴，接縫對齊尾巴中心。"""
    dl, dr = tail_span(donor, donor_y)
    al, ar = tail_span(a, y)
    dx = round((al + ar) / 2 - (dl + dr) / 2)
    pad = 24
    out = np.pad(a, ((pad, 0), (pad, 0), (0, 0)))
    reach = a.shape[1] // 3  # 尾巴只在左邊三分之一，不會碰到頭
    out[: y + pad, : reach + pad] = 0
    tail = donor[:donor_y, :reach]
    top, left = y + pad - donor_y, pad + dx
    out[top : top + tail.shape[0], left : left + tail.shape[1]] = tail
    return out


def load(root, variant, name):
    a = np.asarray(Image.open(Path(root) / variant / f"{name}.png").convert("RGBA")).copy()
    a = punch_white_holes(drop_edge_bits(a))
    if (variant, name) in TAIL_FIX:
        a = graft_tail(a, load(root, variant, "walk_0"), *TAIL_FIX[variant, name])
    return a


def extent(a):
    """回傳 (重心 x, 左, 右, 上, 下)，都以像素計。"""
    alpha = a[..., 3].astype(float)
    ys, xs = np.nonzero(alpha > 24)
    cx = (alpha.sum(0) * np.arange(alpha.shape[1])).sum() / alpha.sum()
    return cx, xs.min(), xs.max() + 1, ys.min(), ys.max() + 1


def pose_cell(a, name):
    """Gemini 的一格：重心對中線、腳底貼齊。"""
    cx, l, r, t, b = extent(a)
    if 2 * max(cx - l, r - cx) * SCALE > CELL - 2 * MARGIN + 1 or (b - t) * SCALE > CELL - MARGIN + 1:
        raise SystemExit(f"{name} 縮放後塞不進 {CELL}×{CELL}")
    crop = Image.fromarray(a).crop((l, t, r, b))
    crop = crop.resize((max(1, round((r - l) * SCALE)), max(1, round((b - t) * SCALE))), Image.LANCZOS)
    cell = Image.new("RGBA", (CELL, CELL))
    cell.alpha_composite(crop, (round(CELL / 2 - (cx - l) * SCALE), CELL - MARGIN - crop.height))
    return cell


def main(root, muse, outdir):
    stands = {v: big_cell(load(root, v, "stand_idle"), SCALE) for v in VARIANTS}
    Path(outdir).mkdir(parents=True, exist_ok=True)
    for variant, color in VARIANTS.items():
        drawn = {n: muse_cell(muse, color, n) for n in MUSE_POSES}
        cells = walk_cells(stands, variant) + [drawn.pop("stretch")]
        still = {n: pose_cell(load(root, variant, n), n) for n in POSES} | drawn
        alt = {n: pose_cell(load(root, variant, n), n) for n in ALT_FRAMES} if variant in WITH_ALT else {}

        def smile(name):
            return squint((still | alt)[name], EYES[variant][name], EYE_INK[variant], hollow=variant == "outline_dark")

        cells += [*still.values(), smile("sit_idle"), smile("loaf"), smile("lie"), *alt.values()]
        if alt:
            cells.append(smile("alt_sit_idle"))
        sheet = Image.new("RGBA", (CELL * len(cells), CELL), (0, 0, 0, 0))
        for i, cell in enumerate(cells):
            sheet.alpha_composite(cell, (i * CELL, 0))
        name = f"cat_chubby_{color}.webp"
        sheet.save(Path(outdir) / name, "WEBP", lossless=True, method=6)
        print(name, f"{len(cells)} 格")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        raise SystemExit(__doc__)
    main(sys.argv[1], sys.argv[2], sys.argv[3])
