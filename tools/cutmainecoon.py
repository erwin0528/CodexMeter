"""把 Muse 畫的緬因貓單張透明圖整理成 App 用的 1 列 24 格套圖。

用法：python3 -I tools/cutmainecoon.py art/muse/mainecoon <輸出資料夾>
輸出：cat_mainecoon_brown.webp（棕虎斑）、cat_mainecoon_silver.webp（銀虎斑，用程式換毛色）

格子順序：0～7 走路，再來照 FRAMES，最後三格是 EYES 那幾個姿勢的瞇眼笑臉（squint.py），要跟 App 的 MaineCoonFrame 一致。處理：
1. 走路八格：上半身都用 walk.png，肚子和腿由 walkcycle.py 畫，著地的腳每格退的距離一樣。
2. 各張圖畫的大小不一樣，用 SCALE 統一成同一隻貓。
3. 側躺原圖頭在左邊，左右翻過來，跟其他格一樣頭朝右，躺下時頭尾才不會對調。
4. 每格 160×160、腳底貼齊格子底部。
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
FRAMES = [
    "stand", "eat", "pet", "sit", "sleep", "crouch", "air", "land", "loaf", "lie", "groom", "stretch", "held",
]
# 站姿原圖縮到格子大小的比例；所有姿勢都跟著它，改了整套貓的大小都會變
BASE = 0.2448979591836735
# 每張圖要放大幾倍才跟站姿同一隻（以身體面積和頭寬抓的）
SCALE = {
    "walk": 0.975, "stand": 1.0, "eat": 0.98, "pet": 1.0, "sit": 1.02, "sleep": 1.05, "crouch": 0.97,
    "air": 1.0, "land": 1.07, "loaf": 0.98, "lie": 0.95, "groom": 0.93, "stretch": 1.045, "held": 1.045,
}
# 原圖頭朝左、要左右翻過來的姿勢
FLIP = {"lie"}
# 要做瞇眼笑臉的姿勢，眼睛在 4 倍格子裡的（中心 x, y, 半寬, 半高, 順時針轉幾度）；側躺另一隻眼本來就閉著
EYES = {"sit": [(447, 197, 29, 28)], "loaf": [(515, 355, 30, 28)], "lie": [(446, 391, 18, 25, 70)]}
EYE_INK = {"brown": (56, 20, 14), "silver": (14, 14, 16)}


def load(root, name):
    return Image.open(Path(root) / f"{name}.png").convert("RGBA")


def keep_main(im):
    """丟掉跟貓身體沒連在一起的碎塊。"""
    a = np.asarray(im).copy()
    lab, n = ndimage.label(a[..., 3] > 24)
    if n > 1:
        sizes = ndimage.sum(a[..., 3] > 24, lab, range(n + 1))
        a[(lab != int(sizes.argmax())) & (lab > 0)] = 0
    return Image.fromarray(a)


def silver(im):
    """棕虎斑換成銀虎斑：整隻換成冷灰，亮度照原圖拉開，斑紋才夠黑；碗的藍綠色不動。"""
    a = np.asarray(im).astype(float)
    hsv = np.asarray(im.convert("RGB").convert("HSV")).astype(float)
    hue, sat = hsv[..., 0] * 360 / 255, hsv[..., 1] / 255
    lum = a[..., :3] @ np.array([0.299, 0.587, 0.114])
    # 橘毛亮度約 150，拉到淺銀灰；深棕斑紋約 80，壓到炭灰
    gray = np.interp(lum, [0, 35, 90, 150, 215, 255], [12, 26, 66, 172, 238, 255])
    cool = np.stack([gray * 0.965, gray * 0.985, gray * 1.03], -1).clip(0, 255)
    fur = ((hue < 60) | (hue > 345)) & (sat > 0.05)
    a[..., :3] = np.where(fur[..., None], cool, a[..., :3])
    return Image.fromarray(a.astype(np.uint8))


def extent(im):
    alpha = np.asarray(im)[..., 3].astype(float)
    ys, xs = np.nonzero(alpha > 24)
    cx = (alpha.sum(0) * np.arange(alpha.shape[1])).sum() / alpha.sum()
    return cx, xs.min(), xs.max() + 1, ys.min(), ys.max() + 1


def place(im, name, big=1):
    """縮到同一隻貓的大小，擺進 big 倍大的格子；尾巴長的格子對不到正中間，貼邊就好。"""
    cx, l, r, t, b = extent(im)
    z = BASE * SCALE[name] * big
    crop = im.crop((l, t, r, b)).resize((round((r - l) * z), round((b - t) * z)), Image.LANCZOS)
    side, margin = CELL * big, MARGIN * big
    if crop.width > side - 2 * margin or crop.height > side - margin:
        raise SystemExit(f"{name} 縮放後塞不進 {CELL}×{CELL}")
    x = min(max(round(side / 2 - (cx - l) * z), margin), side - margin - crop.width)
    cell = Image.new("RGBA", (side, side))
    cell.alpha_composite(crop, (x, side - margin - crop.height))
    return cell


def walk_cells(im):
    """走路八格，放大 4 倍。原圖腿根的描邊有一段在接縫以上，先塗成毛色。"""
    cat = walkcycle.MAINE_COON
    a = np.asarray(place(im, "walk", 4)).copy()
    y, x = np.mgrid[0 : a.shape[0], 0 : a.shape[1]]
    lum = a[..., :3] @ np.array([0.299, 0.587, 0.114])
    inside = ndimage.binary_erosion(a[..., 3] > 200, iterations=16)
    fore = (lum < 72) & (y > 434) & (x < 456)
    hind = (lum < 134) & (y > 440) & (x > 240) & (x < 300)
    crease = (fore | hind) & inside
    soft = ndimage.gaussian_filter(ndimage.binary_dilation(crease, iterations=5).astype(float), 1.5)[..., None]
    a[..., :3] = a[..., :3] * (1 - soft) + np.array(cat.fur) * soft
    still, cells = Image.fromarray(a), []
    for i in range(walkcycle.FRAMES):
        top = walkcycle.upper_half(cat, still, i)
        cells.append(walkcycle.join(cat, top, walkcycle.lower_half(cat, top, i), i))
    return cells


def main(root, outdir):
    walk = walk_cells(load(root, "walk"))
    poses = {}
    for name in FRAMES:
        im = keep_main(load(root, name))
        poses[name] = im.transpose(Image.FLIP_LEFT_RIGHT) if name in FLIP else im
    Path(outdir).mkdir(parents=True, exist_ok=True)
    for color, paint in (("brown", lambda im: im), ("silver", silver)):
        cells = [paint(c).resize((CELL, CELL), Image.LANCZOS) for c in walk]
        still = {name: place(paint(im), name) for name, im in poses.items()}
        cells += [*still.values(), *(squint(still[n], eyes, EYE_INK[color]) for n, eyes in EYES.items())]
        sheet = Image.new("RGBA", (CELL * len(cells), CELL))
        for i, cell in enumerate(cells):
            sheet.alpha_composite(cell, (i * CELL, 0))
        sheet.save(Path(outdir) / f"cat_mainecoon_{color}.webp", "WEBP", lossless=True, method=6)
    print(f"{len(cells)} 格")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    main(sys.argv[1], sys.argv[2])
