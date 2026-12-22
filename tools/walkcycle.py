"""走路八格的共用畫法：上半身用畫好的圖，肚子和四條腿用程式畫。

為什麼不用畫好的走路圖：走路要不滑，著地的腳每格都得往後退一樣的距離。AI 畫的圖腳掌位置
會差 10～50 像素，怎麼排都會滑；這裡直接算位置，誤差是 0。

座標都是格子的 4 倍（640×640），頭朝右。胖胖貓（cutchubby.py）和緬因貓（cutmainecoon.py）
共用步伐，體型和毛色寫在 Build。
"""
from dataclasses import dataclass

import numpy as np
from PIL import Image
from scipy import ndimage

SIDE = 640
FRAMES = 8
STANCE = 5  # 每條腿踩地 5 格、往前擺 3 格
STEP = 42  # 踩地的腳每格往後退多少；一輪身體前進 STEP × FRAMES
# 踩地起點（第幾格落地）：近後、近前、遠後、遠前，貓走路的固定順序
CONTACT = {"near_hind": 0, "near_fore": 2, "far_hind": 4, "far_fore": 6}
GROUND = {"near": 631, "far": 621}  # 腳底高度，遠側的腳高一點才有前後
SWING = [(-1.55, 24), (0.1, 34), (1.6, 18)]  # 擺盪三格的（前後位置＝幾個 STEP, 離地高度）

LINE_WIDTH = 6.0


@dataclass(frozen=True)
class Build:
    """一隻貓的體型和毛色。hip、shoulder 是從軀幹左緣、右緣往內算的距離。"""

    seam: int  # 上半身用圖、以下用程式畫的分界；在下巴以下、腿根以上
    tail_root: int  # 這一列以上、tail_right 以左的只有尾巴，走路時會晃
    tail_right: int
    sway: float  # 尾巴尖左右晃多少
    hip: int
    hind_home: int
    shoulder: int
    fore_home: int
    thick: float  # 腿的粗細倍數
    raised: int  # 肚子和腿根比胖胖貓高多少；分界低的貓要往上提，腿才不會太短
    bone: float  # 腿骨長度倍數
    fur: tuple
    fur_shade: tuple
    far: tuple
    far_shade: tuple
    belly: tuple
    chest: tuple
    line: tuple


CHUBBY = Build(
    seam=444, tail_root=350, tail_right=250, sway=16,
    hip=75, hind_home=55, shoulder=125, fore_home=141, thick=1.0, raised=0, bone=1.0,
    fur=(235, 173, 104), fur_shade=(206, 140, 82), far=(190, 129, 86), far_shade=(160, 100, 66),
    belly=(226, 180, 138), chest=(238, 203, 163), line=(70, 38, 26),
)
MAINE_COON = Build(
    seam=468, tail_root=298, tail_right=170, sway=12,
    hip=84, hind_home=66, shoulder=122, fore_home=134, thick=1.12, raised=18, bone=0.92,
    fur=(212, 130, 78), fur_shade=(186, 104, 60), far=(164, 90, 52), far_shade=(140, 74, 42),
    belly=(188, 106, 63), chest=(241, 204, 189), line=(56, 20, 14),
)

Y, X = np.mgrid[0:SIDE, 0:SIDE].astype(float)


def paw_at(leg, frame):
    """這條腿第 frame 格的腳掌：（離中心幾個 STEP, 離地多高, 腳尖往下轉幾度）。"""
    i = (frame - CONTACT[leg]) % FRAMES
    if i < STANCE:
        return (STANCE - 1) / 2 - i, 0.0, 0.0
    x, lift = SWING[i - STANCE]
    return x, float(lift), (50.0, 28.0, -6.0)[i - STANCE]


def capsule(p, q, rp, rq):
    """兩端粗細不同的圓棒，傳回每個像素到邊緣的距離（裡面是負的）。"""
    (px, py), (qx, qy) = p, q
    dx, dy = qx - px, qy - py
    h = np.clip(((X - px) * dx + (Y - py) * dy) / max(dx * dx + dy * dy, 1e-6), 0, 1)
    return np.hypot(X - px - h * dx, Y - py - h * dy) - (rp + (rq - rp) * h)


def melt(a, b, k):
    """兩個形狀黏在一起，接縫處用半徑約 k 的圓角。"""
    h = np.clip(0.5 + 0.5 * (b - a) / k, 0, 1)
    return b + (a - b) * h - k * h * (1 - h)


def bend(top, end, upper, lower, side):
    """兩段骨頭的中間關節位置；side=1 往前（右）彎、-1 往後彎。搆不到就拉直。"""
    v = np.subtract(end, top).astype(float)
    dist = min(np.hypot(*v), upper + lower - 0.5)
    along = (upper**2 - lower**2 + dist**2) / (2 * dist)
    out = np.sqrt(max(upper**2 - along**2, 0))
    u = v / np.hypot(*v)
    return tuple(np.asarray(top) + u * along + np.array([u[1], -u[0]]) * out * side)


def paw(ankle, tilt, r):
    """腳掌：從腳踝往前的一小段。傳回（形狀, 腳尖中心）。"""
    a = np.radians(tilt)
    toe = (ankle[0] + 19 * np.cos(a), ankle[1] + 19 * np.sin(a))
    return capsule(ankle, toe, r, r - 1), toe


def leg_shape(cat, leg, frame, left, right):
    """傳回一條腿的形狀，還有腳趾線要畫的位置。"""
    side, end = leg.split("_")
    x, lift, tilt = paw_at(leg, frame)
    far = side == "far"
    k, bob = cat.thick, bob_of(frame)
    r = 16.5 * k
    floor = GROUND[side] - r
    if end == "hind":
        hip = (left + cat.hip + 56 * far, cat.seam + 24 - 12 * far - cat.raised + bob)
        home = left + cat.hind_home + 58 * far
        ankle = (home + x * STEP, floor - lift)
        back = 14 + 9 * max(0, -x) + tilt * 0.55  # 腳往後時腳跟抬高、小腿往前倒
        hock = (ankle[0] - 14 + (back - 14) * 0.2, ankle[1] - 46 + tilt * 0.25)
        if x < 0:
            hock = (hock[0] + 5 * -x, hock[1])
        knee = bend(hip, hock, 64 * cat.bone, 62 * cat.bone, 1)
        body = melt(capsule(hip, knee, 40 if far else 63, k * (30 if far else 35)), capsule(knee, hock, k * (29 if far else 36), k * 21), 26)
        body = melt(body, capsule(hock, ankle, k * 20, r), 14)
    else:
        shoulder = (right - cat.shoulder + 58 * far, cat.seam + 18 - cat.raised + bob)
        home = right - cat.fore_home + 64 * far
        ankle = (home + x * STEP, floor - lift)
        wrist = (ankle[0] - 3 - tilt * 0.12, ankle[1] - 30)
        elbow = bend(shoulder, wrist, 66 * cat.bone, 74 * cat.bone, -1)
        body = melt(capsule(shoulder, elbow, k * (34 if far else 42), k * 30), capsule(elbow, wrist, k * 29, k * 19), 24)
        body = melt(body, capsule(wrist, ankle, k * 19, r), 12)
    foot, toe = paw(ankle, tilt, r)
    return melt(body, foot, 9), toe, tilt, r


def cover(d):
    """距離換成 0～1 的覆蓋率，邊緣一個像素內反鋸齒。"""
    return np.clip(0.5 - d, 0, 1)


def paint(canvas, d, color, ink_color, line):
    """疊一層：先塗毛色、再畫描邊。line 是描邊濃度（0～1，可以整張或一個數）。"""
    ink = cover(-d - LINE_WIDTH)[..., None] * np.asarray(line)[..., None]
    rgb = color * (1 - ink) + np.asarray(ink_color) * ink
    a = cover(d)[..., None]
    alpha = a + canvas[..., 3:] * (1 - a)
    canvas[..., :3] = (rgb * a + canvas[..., :3] * canvas[..., 3:] * (1 - a)) / np.maximum(alpha, 1e-6)
    canvas[..., 3:] = alpha


def shaded(d, base, shade, reach):
    """離邊緣近的地方深一點，毛才有圓的感覺。"""
    k = np.clip(1 + d / reach, 0, 1)[..., None] * 0.75
    return np.asarray(base) * (1 - k) + np.asarray(shade) * k


def toes(canvas, toe, tilt, r, ink_color):
    a = np.radians(tilt)
    for off in (3, 11):
        cx, cy = toe[0] + off * np.cos(a) - 5, toe[1] + off * np.sin(a) + 5
        d = capsule((cx - 1.5, cy - 4), (cx, cy + r * 0.45), 1.6, 1.9)
        k = (cover(d) * 0.85)[..., None]
        canvas[..., :3] = canvas[..., :3] * (1 - k) + np.asarray(ink_color) * k


def trunk(stand, seam, raised):
    """軀幹下半：左右邊緣照站姿那張的寬度接下來，肚子收成一條微彎的線。"""
    xs = np.nonzero(stand[seam, :, 3] > 128)[0]
    left, right = xs.min(), xs.max()
    low = seam - raised
    rump = capsule((left + 74, low - 10), (left + 82, low + 2), 74, 74)
    chest = capsule((right - 66, low - 14), (right - 82, low + 14), 66, 60)
    middle = capsule((left + 84, low + 10), (right - 82, low + 14), 76, 62)
    return melt(melt(rump, middle, 20), chest, 20), left, right


def bob_of(frame):
    """身體上下起伏：一輪兩次，每次上下各 3 點（格子上不到 1 個像素）。"""
    return round(3 * np.cos(4 * np.pi * frame / FRAMES))


def upper_half(cat, still, frame):
    """畫好的那張跟著步伐輕輕起伏，尾巴左右晃；越靠尾巴尖晃越多，尾巴根部不動。"""
    a = np.asarray(still).astype(float)
    a[..., :3] *= a[..., 3:] / 255
    sway = cat.sway * np.sin(2 * np.pi * frame / FRAMES)
    height = np.clip((cat.tail_root - Y) / cat.tail_root, 0, 1) ** 1.5 * np.clip((cat.tail_right - X) / 20, 0, 1)
    at = [Y - bob_of(frame), X - sway * height]
    a = np.dstack([ndimage.map_coordinates(a[..., c], at, order=1) for c in range(4)])
    a[..., :3] /= np.maximum(a[..., 3:], 1) / 255
    return Image.fromarray(a.clip(0, 255).astype(np.uint8))


def lower_half(cat, top, frame):
    """第 frame 格接縫以下的樣子。top 是 upper_half 處理過的圖。"""
    canvas = np.zeros((SIDE, SIDE, 4))
    seam = cat.seam + bob_of(frame)
    body, left, right = trunk(np.asarray(top), seam, cat.raised)
    low = seam - cat.raised
    for leg in ("far_hind", "far_fore"):
        d, toe, tilt, r = leg_shape(cat, leg, frame, left, right)
        color = shaded(d, cat.far, cat.far_shade, 20)
        dark = np.clip((low + 116 - Y) / 45, 0, 1)[..., None] * 0.5  # 肚子的影子
        paint(canvas, d, color * (1 - dark) + np.asarray(cat.far_shade) * dark, cat.line, 1.0)
        toes(canvas, toe, tilt, r, cat.line)
    under = np.clip((Y - low - 48) / 34, 0, 1)[..., None]
    color = shaded(body, cat.fur, cat.fur_shade, 18) * (1 - under) + np.asarray(cat.belly) * under
    patch = cover((np.hypot((X - right + 38) / 46, (Y - low + 4) / 72) - 1) * 14)[..., None]
    paint(canvas, body, color * (1 - patch) + np.asarray(cat.chest) * patch, cat.line, 1.0)
    for leg in ("near_hind", "near_fore"):
        d, toe, tilt, r = leg_shape(cat, leg, frame, left, right)
        # 腿根融進身體：描邊從腿根往下慢慢變明顯；身體外緣那段一定要有線
        fade = np.maximum(np.clip((Y - low - 38) / 40, 0, 1), cover(-body - LINE_WIDTH))
        shade = np.clip((Y - low - 56) / 60, 0, 1)[..., None]
        color = np.asarray(cat.fur) * (1 - shade) + shaded(d, cat.fur, cat.fur_shade, 24) * shade
        merge = ndimage.gaussian_filter(cover(d + 6), 5)[..., None]
        soft = np.clip((Y - seam - 26) / 26, 0, 1)[..., None]
        keep = (1 - soft) * (1 - merge)
        paint(canvas, d + 200 * (Y < seam + 8), canvas[..., :3] * keep + color * (1 - keep), cat.line, fade)
        toes(canvas, toe, tilt, r, cat.line)
    canvas[..., 3] *= 255
    return Image.fromarray(canvas.clip(0, 255).astype(np.uint8))


def join(cat, top, legs, frame, blend=12):
    """上半身和腿在接縫處慢慢混過去；腿左右拉到跟身體一樣寬，輪廓才接得起來。"""
    seam = cat.seam + bob_of(frame)

    def span(im):
        xs = np.nonzero(np.asarray(im)[seam, :, 3] > 128)[0]
        return xs.min(), xs.max()

    (tl, tr), (ll, lr) = span(top), span(legs)
    k = (lr - ll) / (tr - tl)
    legs = legs.transform((SIDE, SIDE), Image.AFFINE, (k, 0, ll - tl * k, 0, 1, 0), Image.BICUBIC)
    w = np.clip((np.arange(SIDE) - seam + blend) / (2 * blend), 0, 1)[:, None, None]
    t, low = np.asarray(top).astype(float), np.asarray(legs).astype(float)
    alpha = t[..., 3:] * (1 - w) + low[..., 3:] * w
    rgb = (t[..., :3] * t[..., 3:] * (1 - w) + low[..., :3] * low[..., 3:] * w) / np.maximum(alpha, 1)
    return Image.fromarray(np.dstack([rgb, alpha]).clip(0, 255).astype(np.uint8))
