"""把 Muse 畫的緬因貓單張透明圖整理成 App 用的 1 列 19 格套圖。

用法：python3 -I tools/cutmainecoon.py art/muse/mainecoon <輸出資料夾>
輸出：cat_mainecoon_brown.webp（棕虎斑）、cat_mainecoon_silver.webp（銀虎斑，用程式換毛色）

格子順序見 FRAMES，要跟 App 的 MaineCoonFrame 一致。處理：
1. 走路八張的尾巴尖被原圖上緣切平，拿站姿的尾巴尖放大補上。
2. 走路第 8 張近側前腳的邊缺了描邊，順著輪廓補一條。
3. 走路畫得比其他姿勢大，用 SCALE 統一成同一隻貓的大小。
4. 側躺原圖頭在左邊，左右翻過來，跟其他格一樣頭朝右，躺下時頭尾才不會對調。
5. 每格 160×160、腳底貼齊格子底部；走路八格共用同一個位置，身體才不會左右抖。
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage

CELL = 160
MARGIN = 2
WALK = [f"walk_{i}" for i in range(1, 9)]
FRAMES = WALK + [
    "stand", "eat", "pet", "sit", "sleep", "crouch", "air", "land", "loaf", "lie", "groom",
]
# 走路那張的身體是站姿的幾倍大
WALK_ZOOM = 1.118
# 其他姿勢要放大幾倍才跟走路同一隻（以身體面積和頭寬抓的）
SCALE = {
    "stand": 1.0, "eat": 0.98, "pet": 1.0, "sit": 1.02, "sleep": 1.05, "crouch": 0.97,
    "air": 1.0, "land": 1.07, "loaf": 0.98, "lie": 0.95, "groom": 0.93,
}
# 原圖頭朝左、要左右翻過來的姿勢
FLIP = {"lie"}
PAD = 60  # 走路圖上面補的空白，放得下整條尾巴


def load(root, name):
    return Image.open(Path(root) / f"{name}.png").convert("RGBA")


def tail_span(a, y):
    """第 y 列尾巴（最左邊那段實心）的左右範圍。"""
    solid = a[y, :, 3] > 128
    left = int(np.argmax(solid))
    return left, left + int(np.argmin(solid[left:]))


def graft_tail(walk, stand):
    """走路圖上緣以上接上站姿的尾巴尖：找站姿尾巴跟走路圖第 SEAM 列一樣寬的那一列對齊。"""
    seam = 6
    a = np.pad(np.asarray(walk), ((PAD, 0), (0, 0), (0, 0))).copy()
    s = np.asarray(stand.resize((round(stand.width * WALK_ZOOM), round(stand.height * WALK_ZOOM)), Image.LANCZOS))
    left, right = tail_span(a, PAD + seam)
    top = int(np.nonzero((s[:, : s.shape[1] // 3, 3] > 128).any(1))[0][0])
    # 從尾巴尖往下，第一個跟接縫一樣寬的列
    donor = next(y for y in range(top + 4, top + 120) if np.diff(tail_span(s, y))[0] >= right - left)
    dl, dr = tail_span(s, donor)
    dx = round((left + right - dl - dr) / 2)
    rows = donor - top + 1
    reach = s.shape[1] // 3
    piece = s[donor - rows + 1 : donor + 1, :reach]
    y0 = PAD + seam - rows + 1
    a[y0 : PAD + seam + 1, :reach] = 0
    out = Image.fromarray(a)
    x0 = max(0, dx)
    out.alpha_composite(Image.fromarray(piece[:, max(0, -dx) :]), (x0, y0))
    return out


def ink_edge(im, box):
    """box 範圍內先把毛邊磨平，再順著輪廓補一條深棕描邊。"""
    a = np.asarray(im).copy()
    x0, y0, x1, y1 = box
    part = a[y0:y1, x0:x1]
    solid = ndimage.gaussian_filter((part[..., 3] > 128).astype(float), 3) > 0.5
    inner = ndimage.distance_transform_edt(solid)
    line = np.clip(4.5 - inner, 0, 1)[..., None] * solid[..., None]
    rgb = part[..., :3] * (1 - line) + np.array([48, 22, 14]) * line
    part[..., :3] = rgb.astype(np.uint8)
    part[..., 3] = (np.clip(inner, 0, 1) * 255).astype(np.uint8)
    return Image.fromarray(a)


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


def main(root, outdir):
    stand = load(root, "stand")
    frames = {}
    for name in FRAMES:
        im = load(root, name)
        if name in FLIP:
            im = im.transpose(Image.FLIP_LEFT_RIGHT)
        if name in WALK:
            if name == "walk_8":
                im = ink_edge(im, (400, 430, 505, 560))
            im = graft_tail(im, stand)
        frames[name] = (keep_main(im), 1.0 if name in WALK else WALK_ZOOM * SCALE[name])
    boxes = {n: extent(im) for n, (im, _) in frames.items()}
    walk_cx = np.mean([boxes[n][0] for n in WALK])
    walk_bottom = max(boxes[n][4] for n in WALK)
    room = CELL - 2 * MARGIN
    k = min(min(room / ((r - l) * z), room / ((b - t) * z)) for n, (_, z) in frames.items() for _, l, r, t, b in [boxes[n]])
    Path(outdir).mkdir(parents=True, exist_ok=True)
    for color, paint in (("brown", lambda im: im), ("silver", silver)):
        sheet = Image.new("RGBA", (CELL * len(FRAMES), CELL))
        for i, name in enumerate(FRAMES):
            im, zoom = frames[name]
            cx, l, r, t, b = boxes[name]
            if name in WALK:
                cx, b = walk_cx, walk_bottom
            z = zoom * k
            crop = paint(im).crop((l, t, r, b))
            crop = crop.resize((round((r - l) * z), round((b - t) * z)), Image.LANCZOS)
            x = round(CELL / 2 - (cx - l) * z)
            x = min(max(x, MARGIN), CELL - MARGIN - crop.width)  # 尾巴長的格子對不到正中間，貼邊就好
            sheet.alpha_composite(crop, (i * CELL + x, CELL - MARGIN - crop.height))
        sheet.save(Path(outdir) / f"cat_mainecoon_{color}.webp", "WEBP", lossless=True, method=6)
    print(f"{len(FRAMES)} 格，scale={k:.3f}")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    main(sys.argv[1], sys.argv[2])
