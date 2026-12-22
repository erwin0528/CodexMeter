"""把畫好的一格貓改成瞇眼笑：抹掉眼睛、畫上「^」形的弧線，身體一個像素都不動。

坐著、趴著被摸要有表情，身形又不能跳，所以從同一格改，不另外畫圖。
"""
import numpy as np
from PIL import Image
from scipy import ndimage

from walkcycle import SIDE, X, Y, capsule, cover


def fill_from_edges(a, hole):
    """hole 裡面用周圍的顏色平滑補滿。"""
    grid = np.argwhere(hole)
    (y0, x0), (y1, x1) = grid.min(0) - 2, grid.max(0) + 3
    part, inside = a[y0:y1, x0:x1].copy(), hole[y0:y1, x0:x1]
    part[inside] = part[~inside].mean(0)
    for _ in range(1200):
        near = (np.roll(part, 1, 0) + np.roll(part, -1, 0) + np.roll(part, 1, 1) + np.roll(part, -1, 1)) / 4
        part[inside] = near[inside]
    a[y0:y1, x0:x1] = part


def squint(cell, eyes, ink, width=3.2, hollow=False):
    """cell 是 App 用的一格。hollow 給線稿貓用：身體是透明的，眼睛直接挖空。

    eyes 是放大 4 倍座標的（中心 x, y, 半寬, 半高[, 順時針轉幾度]）。"""
    a = np.asarray(cell.resize((SIDE, SIDE), Image.BICUBIC)).astype(float)
    a[..., :3] *= a[..., 3:] / 255
    changed = np.zeros((SIDE, SIDE), bool)
    for cx, cy, rx, ry, *_ in eyes:
        hole = np.hypot((X - cx) / rx, (Y - cy) / ry) <= 1
        if hollow:
            a[hole] = 0
        else:
            fill_from_edges(a, hole)
        changed |= hole
    for cx, cy, rx, ry, *turn in eyes:
        t = np.radians(turn[0] if turn else 0)
        half = (ry if turn else rx) * 0.62
        u = np.linspace(-1, 1, 13)
        px, py = u * half, (u**2 - 0.45) * half * 0.62
        pts = np.stack([cx + px * np.cos(t) - py * np.sin(t), cy + px * np.sin(t) + py * np.cos(t)], 1)
        thick = width * (1 - 0.45 * u**2)
        arc = np.min([capsule(pts[i], pts[i + 1], thick[i], thick[i + 1]) for i in range(12)], 0)
        k = cover(arc)[..., None]
        a = a * (1 - k) + np.array([*ink, 255.0]) * k
    a[..., :3] /= np.maximum(a[..., 3:], 1) / 255
    small = Image.fromarray(a.clip(0, 255).astype(np.uint8)).resize(cell.size, Image.LANCZOS)
    # 只換眼睛那一小塊，其他地方原封不動
    touched = Image.fromarray((ndimage.binary_dilation(changed, iterations=3) * 255).astype(np.uint8))
    out = cell.copy()
    out.paste(small, (0, 0), touched.resize(cell.size, Image.BOX).point(lambda v: 255 * (v > 0)))
    return out
