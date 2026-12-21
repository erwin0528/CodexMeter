"""把 Gemini 生成的兩張素材圖去背、切開、對齊成 App 用的透明圖。

用法：python3 -I cutsprites.py <cats.jpg> <decor.jpg> <輸出資料夾>
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage

CELL = 160          # 貓咪每格 160×160，底部對齊、水平置中
FRAMES = 13
BLINK, HAPPY = 3, 4  # 對應 SpriteCatArt.kt 的 SpriteFrame


def find_dark_band(rgb):
    """找出深色底那一列從哪一個 y 開始。"""
    rows = rgb.mean(axis=(1, 2))
    for y in range(len(rows) // 2, len(rows)):
        if rows[y] < 80 and rgb[y, 5].mean() < 80:
            return y
    raise SystemExit("找不到深色底那一列")


def remove_bg(rgb, bg, tol=60, soft=14, border_only=True, keep_small_holes=80):
    """
    去背：跟背景色很接近的像素變透明。
    border_only=True 只去掉「從四邊連過來」的背景（保留碗裡的白色）；
    False 則連被包起來的背景洞（尾巴圈住的空隙）也去掉，但很小的洞（眼睛高光）保留。
    邊緣用距離做半透明，並把背景色從邊緣像素扣掉，避免白邊／藍邊。
    """
    f = rgb.astype(np.float32)
    dist = np.abs(f - np.array(bg, np.float32)).max(axis=2)
    bgish = dist < tol
    labels, n = ndimage.label(bgish)
    if border_only:
        edge = set(np.unique(np.concatenate([labels[0], labels[-1], labels[:, 0], labels[:, -1]]))) - {0}
        mask = np.isin(labels, list(edge))
    else:
        sizes = ndimage.sum(np.ones_like(labels), labels, range(n + 1))
        big = [i for i in range(1, n + 1) if sizes[i] > keep_small_holes]
        mask = np.isin(labels, big)
    alpha = np.ones(dist.shape, np.float32)
    alpha[mask] = np.clip((dist[mask] - soft) / (tol - soft), 0, 1)
    a = alpha[..., None]
    bgc = np.array(bg, np.float32)
    color = np.where(a > 0.01, (f - (1 - a) * bgc) / np.maximum(a, 0.01), 0)
    out = np.dstack([np.clip(color, 0, 255), alpha * 255]).astype(np.uint8)
    return out


def by_components(row, want=FRAMES):
    """
    深色那列是線稿，一隻貓的尾巴常常伸到隔壁格：照欄位切會切到別隻。
    改成找連通塊：先把線稍微加粗讓鬍鬚、耳朵連回身體，最大的 13 塊就是 13 隻貓，
    其他小塊（斷開的尾巴尖、鬍鬚）併到離它最近的那隻。
    """
    m = row[..., 3] > 60
    grown = ndimage.binary_dilation(m, iterations=4)
    labels, n = ndimage.label(grown, structure=np.ones((3, 3)))
    sizes = ndimage.sum(grown, labels, range(n + 1))
    order = sorted(range(1, n + 1), key=lambda i: -sizes[i])
    typical = float(np.median([sizes[i] for i in order[:want]]))
    # 真正的貓身體很大；比一般小很多的只是斷掉的尾巴或鬍鬚
    big = [i for i in order[:want] if sizes[i] > typical * 0.3]
    bodies = sorted(big, key=lambda i: ndimage.center_of_mass(grown, labels, i)[1])
    order = big + [i for i in order if i not in big]
    all_boxes = ndimage.find_objects(labels)
    boxes = {i: all_boxes[i - 1] for i in bodies}
    owner = {i: i for i in bodies}
    for i in order[want:]:
        cy, cx = ndimage.center_of_mass(grown, labels, i)
        def gap(b):
            sl = boxes[b]
            dx = max(sl[1].start - cx, 0, cx - sl[1].stop)
            dy = max(sl[0].start - cy, 0, cy - sl[0].stop)
            return dx * dx + dy * dy
        owner[i] = min(bodies, key=gap)
    out = []
    for b in bodies:
        mine = [i for i, o in owner.items() if o == b]
        keep = np.isin(labels, mine) & m
        piece = row.copy()
        piece[~keep, 3] = 0
        xs = np.where(keep.any(axis=0))[0]
        out.append(piece[:, xs.min():xs.max() + 1])
    # 兩隻貓碰在一起（尾巴搭到隔壁）會變成一大塊：在最寬那塊的投影最低點切開
    while len(out) < want:
        widest = max(range(len(out)), key=lambda i: out[i].shape[1])
        piece = out[widest]
        proj = (piece[..., 3] > 60).sum(axis=0)
        third = piece.shape[1] // 3
        cut = third + int(np.argmin(proj[third:-third]))
        out[widest:widest + 1] = [piece[:, :cut], piece[:, cut:]]
    return out


# 深色那列最後兩隻（壓低 A、壓低 B）：A 的耳尖貼著 B 的尾巴，投影切會把 A 的頭切成兩半。
# 照原圖手描一條分界線（整張原圖的 x, y），左邊算 A、右邊算 B。
CROUCH_SPLIT = [(2263, 797), (2263, 889), (2270, 906), (2284, 943), (2288, 981), (2263, 1018), (2261, 1093)]

# A 後腳斷掉的那段線（整張原圖的 x, y）
BROKEN_LEG = [(2116, 1024), (2125, 1040), (2131, 1068)]


def split_dark_crouch(rgb, alpha_row, y0, outer_x):
    """
    重切深色列最後兩格。A 的腳邊線條有斷，去背會從缺口灌進身體變成鏤空：
    先補好斷線、填滿成整塊剪影，剪影裡面一律用原圖顏色、不透明。
    outer_x 是前一隻貓的右邊界。
    """
    h, w = alpha_row.shape[:2]
    ys = np.arange(h) + y0
    cut = np.interp(ys, [p[1] for p in CROUCH_SPLIT], [p[0] for p in CROUCH_SPLIT])[:, None]
    xs = np.arange(w)[None, :]
    line = alpha_row[..., 3] > 128
    out = []
    for side in ((xs >= outer_x) & (xs < cut), xs >= cut):
        part = drop_specks(np.where(side[..., None], alpha_row, 0).astype(np.uint8), min_area=30)
        m = (part[..., 3] > 128) & line
        # 在斷線的地方補一筆，線稿才圍得起來；其他地方不動，凹進去的地方才不會被塗滿
        bridge = np.zeros_like(m)
        for (ax, ay), (bx, by) in zip(BROKEN_LEG, BROKEN_LEG[1:]):
            t = np.linspace(0, 1, 200)
            bridge[np.rint(ay + (by - ay) * t).astype(int) - y0, np.rint(ax + (bx - ax) * t).astype(int)] = True
        m = m | (ndimage.binary_dilation(bridge, iterations=2) & side)
        solid = ndimage.binary_fill_holes(ndimage.binary_closing(np.pad(m, 20))[20:-20, 20:-20])
        # 鬍鬚這種細線不是身體，收掉
        solid = ndimage.binary_opening(solid, iterations=3)
        inside = solid & (ndimage.distance_transform_edt(solid) > 2)
        part[inside, :3] = rgb[y0:y0 + h][inside]
        part[inside, 3] = 255
        cols = np.where(part[..., 3].max(axis=0) > 20)[0]
        out.append(part[:, cols.min():cols.max() + 1])
    return out


def drop_specks(piece, min_area=400):
    """拿掉格子裡的小雜點（旁邊那隻貓的尾巴尖、JPEG 噪點），只留大塊的。"""
    piece = piece.copy()
    m = piece[..., 3] > 20
    labels, n = ndimage.label(m, structure=np.ones((3, 3)))
    if n == 0:
        return piece
    sizes = ndimage.sum(m, labels, range(n + 1))
    keep = np.isin(labels, [i for i in range(1, n + 1) if sizes[i] >= min_area])
    piece[~keep, 3] = 0
    return piece


def bands(mask, axis, min_gap, min_size):
    """沿某個方向投影，找出被空白隔開的區段。"""
    proj = mask.sum(axis=axis) > 0
    segs, start, gap = [], None, 0
    for i, v in enumerate(proj):
        if v:
            if start is None:
                start = i
            gap = 0
            end = i
        elif start is not None:
            gap += 1
            if gap >= min_gap:
                if end - start >= min_size:
                    segs.append((start, end + 1))
                start = None
    if start is not None and end - start >= min_size:
        segs.append((start, end + 1))
    return segs


def split_to(segs, mask, want):
    """區段數比預期少（兩隻黏在一起）就在最寬那段的投影最低點切開。"""
    segs = list(segs)
    while len(segs) < want:
        widest = max(range(len(segs)), key=lambda i: segs[i][1] - segs[i][0])
        a, b = segs[widest]
        proj = mask[:, a:b].sum(axis=0)
        third = (b - a) // 3
        cut = a + third + int(np.argmin(proj[third:-third]))
        segs[widest:widest + 1] = [(a, cut), (cut, b)]
    return segs[:want]


def cut_cats(path, out):
    rgb = np.asarray(Image.open(path).convert("RGB"))
    dark_y = find_dark_band(rgb)
    light = rgb[:dark_y]
    dark = rgb[dark_y:]
    light_rgba = remove_bg(light, (255, 255, 255), border_only=False)
    dark_bg = tuple(int(v) for v in np.median(dark[:, :8].reshape(-1, 3), axis=0))
    dark_rgba = remove_bg(dark, dark_bg, tol=45, soft=10, border_only=True)

    rows = []
    a = light_rgba[..., 3] > 128
    row_segs = bands(a, axis=1, min_gap=6, min_size=60)
    for y0, y1 in row_segs[:2]:
        rows.append(light_rgba[y0:y1])
    a = dark_rgba[..., 3] > 128
    y0, y1 = bands(a, axis=1, min_gap=6, min_size=60)[0]
    rows.append(dark_rgba[y0:y1])
    dark_top = dark_y + y0
    names = ["sand", "black", "outline_dark"]

    report = {}
    guide = None
    for name, row in zip(names, rows):
        m = row[..., 3] > 128
        if guide is None or name != "outline_dark":
            segs = split_to(bands(m, axis=0, min_gap=4, min_size=20), m, FRAMES)
            guide = guide or segs
        else:
            segs = None
        crops = []
        pieces = by_components(row) if segs is None else [drop_specks(row[:, x0:x1]) for x0, x1 in segs]
        if name == "outline_dark":
            pieces[-2:] = split_dark_crouch(rgb, row, dark_top, outer_x=2058)
        for piece in pieces:
            ys = np.where(piece[..., 3].max(axis=1) > 20)[0]
            crops.append(piece[ys[0]:ys[-1] + 1])
        if name != "sand":
            # 黑貓、線稿貓的「閉眼」那格原圖就畫壞（一隻眼睛糊成一團），改用兩眼都瞇起來的「開心」
            crops[BLINK] = crops[HAPPY]
        # 同一列用同一個縮放比例：貓的大小才一致
        scale = min(CELL * 0.96 / max(c.shape[0] for c in crops), CELL * 0.96 / max(c.shape[1] for c in crops))
        sheet = Image.new("RGBA", (CELL * FRAMES, CELL), (0, 0, 0, 0))
        for i, c in enumerate(crops):
            im = Image.fromarray(c, "RGBA")
            w, h = max(1, round(im.width * scale)), max(1, round(im.height * scale))
            im = im.resize((w, h), Image.LANCZOS)
            sheet.paste(im, (i * CELL + (CELL - w) // 2, CELL - h - 2), im)
        sheet.save(out / f"cat_sheet_{name}.webp", lossless=True, quality=100, method=6)
        sheet.save(out / f"preview_{name}.png")
        report[name] = {"frames": len(crops), "widths": [c.shape[1] for c in crops]}
    return report


def cut_decor(path, out):
    rgb = np.asarray(Image.open(path).convert("RGB"))
    rgba = remove_bg(rgb, (255, 255, 255), tol=40, soft=8, border_only=True)
    a = rgba[..., 3] > 100
    h, w = a.shape
    # 上半部是吊飾（星星串＋燈籠），下半部是 6 件擺飾
    split_y = h * 0.42
    top = rgba[: int(split_y)]
    bottom = rgba[int(split_y):]
    report = {}

    # 燈籠：右邊那一塊單獨切出來；星星串是剩下的
    lantern_x = int(w * 0.885)
    def tight(img):
        m = img[..., 3] > 20
        ys, xs = np.where(m)
        return img[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    garland = tight(top[:, :lantern_x])
    lantern = tight(only_hanger(top[:, lantern_x:]))
    save(garland, out / "decor_star_garland.webp", longest=1000)
    save(lantern, out / "decor_lantern.webp")

    m = bottom[..., 3] > 100
    segs = bands(m, axis=0, min_gap=10, min_size=40)
    names = ["plant", "bowl", "fish_cushion", "box_castle", "scratch_post", "cat_bed"]
    report["bottom_segments"] = len(segs)
    for name, (x0, x1) in zip(names, segs):
        piece = tight(bottom[:, x0:x1])
        if name == "bowl":
            split_bowl(piece, out)
        else:
            save(piece, out / f"decor_{name}.webp")
    return report


def split_bowl(piece, out):
    """碗拆成「碗身」和「碗裡那堆魚」：額度越少，魚堆往碗裡沉越多。"""
    m = piece[..., 3] > 100
    widths = m.sum(axis=1)
    # 碗口是整張最寬的那幾列
    rim = int(np.argmax(widths))
    rim_top = rim
    while rim_top > 0 and widths[rim_top - 1] > widths[rim] * 0.9:
        rim_top -= 1
    body = piece[rim_top:]
    pile = piece[:rim_top].copy()
    save(body, out / "bowl_body.webp")
    save(pile, out / "bowl_fish_pile.webp")
    meta = {"rim_top": rim_top, "height": piece.shape[0], "width": piece.shape[1]}
    (out / "bowl.json").write_text(json.dumps(meta))


def only_hanger(img):
    """燈籠上方那條斜斜的星星串線不要：燈籠本體以上只留正中間那根吊繩。"""
    img = img.copy()
    m = img[..., 3] > 60
    widths = m.sum(axis=1)
    body_top = int(np.argmax(widths > widths.max() * 0.5))
    xs = np.where(m[body_top:].any(axis=0))[0]
    cx = (xs.min() + xs.max()) // 2
    img[:body_top, : cx - 10, 3] = 0
    img[:body_top, cx + 10:, 3] = 0
    return img


def save(arr, path, longest=360):
    im = Image.fromarray(arr, "RGBA")
    # 統一縮到長邊 360px：手機上最大也就 100dp 左右，夠清楚又不佔 APK（星星串很長，給 1000px）
    if max(im.size) > longest:
        s = longest / max(im.size)
        im = im.resize((round(im.width * s), round(im.height * s)), Image.LANCZOS)
    im.save(path, lossless=True, quality=100, method=6)
    im.save(path.with_suffix(".png"))


if __name__ == "__main__":
    cats, decor, out = sys.argv[1], sys.argv[2], Path(sys.argv[3])
    out.mkdir(parents=True, exist_ok=True)
    print(json.dumps({"cats": cut_cats(cats, out), "decor": cut_decor(decor, out)}, indent=1))
