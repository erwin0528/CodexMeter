"""把 Gemini 第二套「圓滾側身貓」單張透明圖整理成 App 用的 1 列 12 格套圖。

用法：python3 -I tools/cutchubby.py art/gemini/chubby art/muse/chubby <輸出資料夾>
輸出：cat_chubby_orange.webp、cat_chubby_black.webp、cat_chubby_outline_dark.webp
第 0～11 格是 Gemini 的圖，第 12～18 格是 Muse 補畫的七個動作（MUSE_POSES）。
（深色線稿貓多 6 格備用姿勢 alt_*，排在第 19～24 格，共 25 格）

第 0～3 格是走路，第 4 格蹲低、第 5 格拉長（起跳、飛撲用）：Gemini 給的六格走路裡有兩格是
壓低身體、尾巴甩平的，混在走路裡會一直上下彈，所以抽出來給跳躍用，見 WALK_ORDER。

處理：
1. 去掉貼在圖邊的小碎塊（隔壁那隻貓的尾巴尖）。
2. 把夾在腿縫、尾巴圈裡的白色背景洞挖掉（Gemini 去背只去外圈）。
3. 走路第 5 張、低頭吃的原圖尾巴尖被切平，拿同一隻貓第 0 張的尾巴補上。
4. 三種顏色用同一個縮放比例，每格 160×160，腳底貼齊格子底部；
   水平用「身體重心」對齊格子中線，走路六格換來換去身體不會左右跳。
5. 黑貓、線稿貓原稿的六張走路，後腳姿勢全都一樣（沒有交換），走起來像用滑的。
   所以走路四格的上半身用自己的第 0 張，腿接橘貓的：黑貓換成黑毛色，線稿貓用 glow_lines 轉線條。
6. Muse 的七格只有橘貓、黑貓；線稿版由 glow_lines 從橘貓那張的描邊轉出來，線才會一樣粗。
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage

CELL = 160
MARGIN = 2
POSES = [
    "stand_idle", "eat_bowl", "eat_happy", "sit_idle", "sleep_curled", "tap_react",
]
# 每種顏色壓低身體的是不同張：前 4 張走路（身高、尾巴一致），再來蹲低、拉長
WALK_ORDER = {
    # 橘貓的順序是照落腳排的：近後腳、近前腳、遠後腳、遠前腳輪流往前
    "orange": [0, 5, 2, 3, 4, 1],
    "black_flow": [0, 2, 3, 5, 4, 1],
    "outline_dark": [0, 1, 3, 5, 4, 2],
}
WALK_FRAMES = 4  # 上面每一列的前幾張是走路循環
# Muse 補畫的動作，以及要縮到原圖幾倍才跟站姿同一隻貓（以身體面積抓的，原圖是 800×640）
MUSE_POSES = {
    "crouch": 0.216, "air": 0.225, "land": 0.22, "loaf": 0.23, "lie": 0.25, "groom": 0.219, "held": 0.255,
}
# 只有深色線稿貓有備用姿勢（站、吃、吃飽、坐、睡、被摸各一張），接在最後面
ALT_FRAMES = ["alt_" + n for n in POSES]
# 尾巴被切掉的圖：(從第 0 張的哪一列, 接到這張的哪一列)，兩列都在尾巴最細、最靠左的地方
TAIL_FIX = {
    ("orange", "walk_5"): (72, 68), ("black_flow", "walk_5"): (72, 66),
    ("orange", "eat_bowl"): (75, 80), ("black_flow", "eat_bowl"): (71, 76),
}
# 走路的腿要借橘貓的顏色；接縫在格子第 LEG_SEAM 列（下巴以下、腿根以上），上下各 SEAM_BLEND 列慢慢混過去
BORROW_LEGS = {"black_flow", "outline_dark"}
LEG_SEAM = 111
SEAM_BLEND = 3
# 橘毛亮度換成黑貓毛色的對照：描邊、遠側的腳、身體（白胸毛也當身體）
INK_LUM = [0, 45, 75, 118, 140, 165, 255]
INK_RGB = [(9, 10, 15), (12, 13, 18), (24, 26, 33), (37, 39, 48), (41, 43, 53), (52, 55, 67), (52, 55, 67)]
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
    line = np.where(eye, 0, ink)
    line = np.clip(ndimage.gaussian_filter(line, 1.0) * 1.15, 0, 1)
    iris = ndimage.gaussian_filter(eye.astype(float), 1.0)
    pupil = ndimage.gaussian_filter(ndimage.binary_erosion(eye, iterations=6).astype(float), 1.0)
    light = np.maximum(line, iris * (1 - 0.75 * np.clip(pupil * 1.4, 0, 1)))
    halo = np.clip(ndimage.gaussian_filter(np.maximum(line, iris), 4) * 1.6, 0, 0.75)
    alpha = np.maximum(light, halo)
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


def borrow_legs(top, orange, glow, big=4):
    """上半身用 top，接縫以下換成橘貓那格的腿；腿左右拉到跟身體一樣寬，輪廓才接得起來。"""
    side, seam, blend = CELL * big, LEG_SEAM * big, SEAM_BLEND * big
    legs = glow_lines(orange) if glow else black_fur(orange)
    if glow:  # glow_lines 的線比 Gemini 原稿淡約兩成，補回來
        legs.putalpha(legs.getchannel("A").point(lambda v: min(255, round(v * 1.2))))

    def span(im):
        xs = np.nonzero(np.asarray(im)[seam, :, 3] > 128)[0]
        return xs.min(), xs.max()

    (tl, tr), (ll, lr) = span(top), span(legs)
    k = (lr - ll) / (tr - tl)
    legs = legs.transform((side, side), Image.AFFINE, (k, 0, ll - tl * k, 0, 1, 0), Image.BICUBIC)
    w = np.clip((np.arange(side) - seam + blend) / (2 * blend), 0, 1)[:, None, None]
    t, l = np.asarray(top).astype(float), np.asarray(legs).astype(float)
    alpha = t[..., 3:] * (1 - w) + l[..., 3:] * w
    rgb = (t[..., :3] * t[..., 3:] * (1 - w) + l[..., :3] * l[..., 3:] * w) / np.maximum(alpha, 1)
    return Image.fromarray(np.dstack([rgb, alpha]).clip(0, 255).astype(np.uint8)).resize((CELL, CELL), Image.LANCZOS)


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


def frames_of(variant):
    walk = [f"walk_{i}" for i in WALK_ORDER[variant]]
    return walk + POSES + (ALT_FRAMES if variant in WITH_ALT else [])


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


def main(root, muse, outdir):
    frames = {v: [load(root, v, n) for n in frames_of(v)] for v in VARIANTS}
    # 三種顏色共用一個縮放比例：找最寬（以重心為中線）和最高的那格，剛好塞進格子。
    # 只用原本 12 格算，加了備用姿勢也不會改到已經在用的套圖；備用姿勢塞不下就直接報錯。
    need = 1.0
    for v, arrs in frames.items():
        for a in arrs[: len(WALK_ORDER[v]) + len(POSES)]:
            cx, l, r, t, b = extent(a)
            need = max(need, 2 * max(cx - l, r - cx) / (CELL - 2 * MARGIN), (b - t) / (CELL - MARGIN))
    scale = 1.0 / need
    Path(outdir).mkdir(parents=True, exist_ok=True)
    for variant, arrs in frames.items():
        base = len(WALK_ORDER[variant]) + len(POSES)
        sheet = Image.new("RGBA", (CELL * (len(arrs) + len(MUSE_POSES)), CELL), (0, 0, 0, 0))
        for i, pose in enumerate(MUSE_POSES):
            sheet.alpha_composite(muse_cell(muse, VARIANTS[variant], pose), ((base + i) * CELL, 0))
        for i, a in enumerate(arrs):
            if variant in BORROW_LEGS and i < WALK_FRAMES:
                legs = big_cell(frames["orange"][i], scale)
                cell = borrow_legs(big_cell(load(root, variant, "walk_0"), scale), legs, variant == "outline_dark")
                sheet.alpha_composite(cell, (i * CELL, 0))
                continue
            cx, l, r, t, b = extent(a)
            fits = 2 * max(cx - l, r - cx) * scale <= CELL - 2 * MARGIN + 1 and (b - t) * scale <= CELL - MARGIN + 1
            if not fits:
                raise SystemExit(f"{variant} 第 {i} 格縮放後塞不進 {CELL}×{CELL}")
            crop = Image.fromarray(a).crop((l, t, r, b))
            w = max(1, round((r - l) * scale))
            h = max(1, round((b - t) * scale))
            crop = crop.resize((w, h), Image.LANCZOS)
            slot = i if i < base else i + len(MUSE_POSES)  # 備用姿勢排在 Muse 的格子後面
            x = slot * CELL + round(CELL / 2 - (cx - l) * scale)
            y = CELL - MARGIN - h
            sheet.alpha_composite(crop, (x, y))
        name = f"cat_chubby_{VARIANTS[variant]}.webp"
        sheet.save(Path(outdir) / name, "WEBP", lossless=True, method=6)
        print(name, f"scale={scale:.3f}")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        raise SystemExit(__doc__)
    main(sys.argv[1], sys.argv[2], sys.argv[3])
