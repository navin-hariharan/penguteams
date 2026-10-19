#!/usr/bin/env python3
"""Draws every texture of the core module (flat 16x16 pixel-art icons, GUI pieces, colour
wheel, fallback faces, the icon item). Output: src/main/resources/assets/penguteams/textures/...
Run from anywhere: python3 tools/textures/core.py"""
import math
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT = os.path.join(ROOT, 'src/main/resources/assets/penguteams/textures')

# palette (flat, slightly muted)
K = (24, 26, 32, 255)          # outline
W = (236, 239, 244, 255)       # white
G1 = (180, 186, 196, 255)      # light grey
G2 = (120, 128, 140, 255)      # grey
G3 = (70, 76, 88, 255)         # dark grey
RED = (214, 72, 72, 255)
RED2 = (150, 40, 44, 255)
GRN = (96, 190, 96, 255)
GRN2 = (52, 120, 56, 255)
BLU = (82, 140, 214, 255)
BLU2 = (44, 84, 150, 255)
CYN = (110, 196, 214, 255)
YEL = (238, 204, 88, 255)
YEL2 = (186, 140, 40, 255)
ORG = (226, 140, 64, 255)
PUR = (164, 110, 200, 255)
BRN = (140, 96, 60, 255)
BRN2 = (96, 62, 36, 255)
SKIN = (232, 190, 150, 255)
T = (0, 0, 0, 0)


def save(img, rel):
    path = os.path.join(OUT, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def canvas(n=16):
    img = Image.new('RGBA', (n, n), T)
    return img, ImageDraw.Draw(img)


def rect(d, x0, y0, x1, y1, fill, outline=None):
    d.rectangle([x0, y0, x1, y1], fill=fill, outline=outline)


def disc(d, cx, cy, r, fill, outline=K):
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=fill, outline=outline)


def poly(d, pts, fill, outline=K):
    d.polygon(pts, fill=fill, outline=outline)


def line(d, pts, c, w=1):
    d.line(pts, fill=c, width=w)


def px(d, pts, c):
    for p in pts:
        d.point(p, fill=c)


# 3x5 glyphs for tiny labels
GLYPHS = {
    'A': ['010', '101', '111', '101', '101'], 'B': ['110', '101', '110', '101', '110'],
    'D': ['110', '101', '101', '101', '110'], 'F': ['111', '100', '110', '100', '100'],
    'I': ['111', '010', '010', '010', '111'], 'L': ['100', '100', '100', '100', '111'],
    'S': ['011', '100', '010', '001', '110'], 'T': ['111', '010', '010', '010', '010'],
    'Z': ['111', '001', '010', '100', '111'], '[': ['11', '10', '10', '10', '11'],
    ']': ['11', '01', '01', '01', '11'], '{': ['011', '010', '110', '010', '011'],
    '}': ['110', '010', '011', '010', '110'], '"': ['101', '101', '000', '000', '000'],
}


def text(d, x, y, s, c):
    for ch in s:
        g = GLYPHS[ch]
        for r, row in enumerate(g):
            for col, v in enumerate(row):
                if v == '1':
                    d.point((x + col, y + r), fill=c)
        x += len(g[0]) + 1


def grey(img):
    out = img.copy()
    p = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = p[x, y]
            v = int(0.3 * r + 0.59 * g + 0.11 * b)
            v = int(v * 0.8 + 30)
            p[x, y] = (v, v, v, a)
    return out


def tint(img, col):
    out = img.copy()
    p = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = p[x, y]
            if a and (r, g, b) != K[:3]:
                v = (r + g + b) / (3 * 255)
                p[x, y] = (int(col[0] * v + 40 * v), int(col[1] * v), int(col[2] * v), a)
    return out


# ---------------------------------------------------------------- icons
ICONS = {}


def icon(name):
    def deco(fn):
        ICONS[name] = fn
        return fn
    return deco


def arrow(direction):
    img, d = canvas()
    pts = {'up': [(8, 2), (14, 9), (10, 9), (10, 14), (6, 14), (6, 9), (2, 9)]}['up']
    poly(d, pts, BLU)
    return img.rotate({'up': 0, 'left': 90, 'down': 180, 'right': 270}[direction])


for _d in ('up', 'down'):
    ICONS[_d] = (lambda dd: (lambda: arrow(dd)))(_d)


@icon('accept')
def _():
    img, d = canvas()
    line(d, [(2, 8), (6, 12), (14, 3)], K, 4)
    line(d, [(2, 8), (6, 12), (14, 3)], GRN, 2)
    return img


@icon('add')
def _():
    img, d = canvas()
    rect(d, 6, 1, 9, 14, GRN, K)
    rect(d, 1, 6, 14, 9, GRN, K)
    rect(d, 7, 2, 8, 13, GRN)
    return img


@icon('remove')
def _():
    img, d = canvas()
    rect(d, 1, 6, 14, 9, RED, K)
    return img


@icon('info')
def _():
    img, d = canvas()
    disc(d, 7.5, 7.5, 7, BLU)
    rect(d, 7, 3, 8, 4, W)
    rect(d, 7, 6, 8, 12, W)
    return img


ICONS['accept_gray'] = lambda: grey(ICONS['accept']())
ICONS['remove_gray'] = lambda: grey(ICONS['remove']())
def gear(body, hub):
    img, d = canvas()
    for i in range(8):
        a = i * math.pi / 4
        cx, cy = 7.5 + math.cos(a) * 6, 7.5 + math.sin(a) * 6
        rect(d, round(cx - 1.5), round(cy - 1.5), round(cx + 1.5), round(cy + 1.5), body, K)
    disc(d, 7.5, 7.5, 5.5, body)
    disc(d, 7.5, 7.5, 2, hub)
    return img


ICONS['settings'] = lambda: gear(G1, G3)
@icon('cancel')
def _():
    img, d = canvas()
    line(d, [(2, 2), (13, 13)], K, 4)
    line(d, [(13, 2), (2, 13)], K, 4)
    line(d, [(2, 2), (13, 13)], RED, 2)
    line(d, [(13, 2), (2, 13)], RED, 2)
    return img


ICONS['back'] = lambda: arrow('left')
def person(d, ox, oy, body, scale=1):
    disc(d, ox + 4, oy + 3, 3, SKIN)
    d.rounded_rectangle([ox, oy + 7, ox + 8, oy + 12], 2, fill=body, outline=K)


@icon('player')
def _():
    img, d = canvas()
    disc(d, 7.5, 4.5, 3.5, SKIN)
    d.rounded_rectangle([2, 9, 13, 15], 3, fill=BLU, outline=K)
    return img


@icon('online')
def _():
    img, d = canvas()
    disc(d, 7.5, 7.5, 5, GRN)
    px(d, [(6, 5), (5, 6)], W)
    return img


@icon('friends')
def _():
    img, d = canvas()
    person(d, 7, 2, GRN2)
    person(d, 1, 3, BLU)
    return img


@icon('friends_group')
def _():
    img, d = canvas()
    person(d, 7, 1, PUR)
    person(d, 0, 1, GRN2)
    person(d, 3, 3, BLU)
    return img


@icon('map')
def _():
    img, d = canvas()
    poly(d, [(1, 3), (5, 1), (10, 3), (14, 1), (14, 12), (10, 14), (5, 12), (1, 14)], (220, 206, 160, 255))
    line(d, [(5, 1), (5, 12)], BRN)
    line(d, [(10, 3), (10, 14)], BRN)
    px(d, [(3, 7), (7, 6), (8, 8), (12, 7)], RED)
    return img


@icon('color_blank')
def _():
    img, d = canvas()
    rect(d, 0, 0, 15, 15, W, K)
    return img


@icon('color_rgb')
def _():
    img = Image.new('RGBA', (16, 16), T)
    p = img.load()
    centres = [((7.5, 5), (255, 0, 0)), ((5, 10), (0, 255, 0)), ((10, 10), (0, 0, 255))]
    for y in range(16):
        for x in range(16):
            c = [0, 0, 0]
            hit = False
            for (cx, cy), col in centres:
                if math.hypot(x - cx, y - cy) <= 4.6:
                    hit = True
                    c = [min(255, a + b) for a, b in zip(c, col)]
            if hit:
                p[x, y] = (c[0], c[1], c[2], 255)
    return img


@icon('notes')
def _():
    img, d = canvas()
    rect(d, 2, 1, 13, 14, W, K)
    for y in (4, 7, 10):
        line(d, [(4, y), (11, y)], G2)
    return img


@icon('chat')
def _():
    img, d = canvas()
    d.rounded_rectangle([0, 1, 15, 11], 3, fill=W, outline=K)
    poly(d, [(3, 11), (7, 11), (3, 14)], W)
    px(d, [(4, 6), (7, 6), (10, 6)], G3)
    return img


@icon('bin')
def _():
    img, d = canvas()
    rect(d, 1, 2, 14, 4, G2, K)
    rect(d, 6, 0, 9, 2, G2, K)
    poly(d, [(2, 4), (13, 4), (12, 15), (3, 15)], G1)
    for x in (5, 7, 10):
        line(d, [(x, 6), (x, 13)], G2)
    return img


@icon('beacon')
def _():
    img, d = canvas()
    rect(d, 1, 10, 14, 15, (60, 200, 210, 255), K)
    rect(d, 4, 4, 11, 10, (190, 240, 250, 140), K)
    rect(d, 7, 0, 8, 6, W)
    return img


@icon('time')
def _():
    img, d = canvas()
    disc(d, 7.5, 7.5, 7, W)
    line(d, [(7.5, 7.5), (7.5, 3)], K)
    line(d, [(7.5, 7.5), (11, 9)], RED)
    return img


@icon('globe')
def _():
    img, d = canvas()
    disc(d, 7.5, 7.5, 7, BLU)
    poly(d, [(4, 3), (8, 3), (9, 6), (6, 8), (4, 6)], GRN, GRN)
    poly(d, [(9, 9), (12, 8), (12, 12), (10, 13)], GRN, GRN)
    return img


@icon('heart')
def _():
    img, d = canvas()
    disc(d, 4.5, 5.5, 3.5, RED, RED)
    disc(d, 10.5, 5.5, 3.5, RED, RED)
    poly(d, [(1, 6), (14, 6), (7.5, 14)], RED, RED)
    d.arc([1, 2, 8, 9], 150, 360, fill=K)
    d.arc([7, 2, 14, 9], 180, 30, fill=K)
    line(d, [(1, 7), (7.5, 14), (14, 7)], K)
    px(d, [(4, 4)], W)
    return img


def lock(open_):
    img, d = canvas()
    if open_:
        d.arc([7, 0, 14, 9], 180, 360, fill=K, width=3)
        d.arc([7, 0, 14, 9], 180, 360, fill=G1, width=1)
    else:
        d.arc([3, 0, 12, 10], 180, 360, fill=K, width=3)
        d.arc([3, 0, 12, 10], 180, 360, fill=G1, width=1)
    rect(d, 2, 6, 13, 15, YEL, K)
    rect(d, 7, 9, 8, 12, YEL2)
    return img


ICONS['lock'] = lambda: lock(False)
ICONS['lock_open'] = lambda: lock(True)


def dropdown(up):
    img, d = canvas()
    rect(d, 0, 0, 15, 15, G3, K)
    if up:
        poly(d, [(3, 10), (12, 10), (7.5, 4)], W, W)
    else:
        poly(d, [(3, 5), (12, 5), (7.5, 11)], W, W)
    return img


ICONS['dropdown_out'] = lambda: dropdown(False)
def eye(hidden):
    img, d = canvas()
    d.ellipse([0, 4, 15, 11], fill=W, outline=K)
    disc(d, 7.5, 7.5, 2.5, BLU2)
    if hidden:
        line(d, [(1, 14), (14, 1)], K, 3)
        line(d, [(1, 14), (14, 1)], RED, 1)
    return img


ICONS['visibility_show'] = lambda: eye(False)
ICONS['visibility_hide'] = lambda: eye(True)


def chevrons(outward):
    img, d = canvas()
    if outward:
        poly(d, [(7.5, 0), (13, 5), (2, 5)], W)
        poly(d, [(7.5, 15), (13, 10), (2, 10)], W)
    else:
        poly(d, [(7.5, 6), (13, 1), (2, 1)], W)
        poly(d, [(7.5, 9), (13, 14), (2, 14)], W)
    return img


ICONS['expand'] = lambda: chevrons(True)
ICONS['collapse'] = lambda: chevrons(False)


def hsv(h, s, v):
    i = int(h * 6) % 6
    f = h * 6 - int(h * 6)
    p, q, t = v * (1 - s), v * (1 - f * s), v * (1 - (1 - f) * s)
    r, g, b = [(v, t, p), (q, v, p), (p, v, t), (p, q, v), (t, p, v), (v, p, q)][i]
    return int(r * 255), int(g * 255), int(b * 255)


# ---------------------------------------------------------------- NBT type icons
def nbt(label, col):
    img, d = canvas()
    d.rounded_rectangle([0, 0, 15, 15], 3, fill=col, outline=K)
    w = sum(len(GLYPHS[c][0]) + 1 for c in label) - 1
    # draw the glyphs doubled so they stay readable when shown at 8x8
    big = Image.new('RGBA', (w, 5), T)
    text(ImageDraw.Draw(big), 0, 0, label, W)
    big = big.resize((w * 2, 10), Image.NEAREST)
    img.alpha_composite(big, ((16 - w * 2) // 2, 3))
    return img


NBT = {
    'byte': ('B', (200, 96, 96, 255)), 'short': ('S', (200, 140, 80, 255)), 'int': ('I', (90, 160, 210, 255)),
    'long': ('L', (110, 110, 200, 255)), 'float': ('F', (90, 170, 120, 255)), 'double': ('D', (60, 130, 90, 255)),
    'string': ('"', (150, 150, 150, 255)), 'list': ('[]', (190, 150, 60, 255)), 'compound': ('{}', (70, 150, 70, 255)),
    'byte_array': ('B', (150, 60, 60, 255)), 'int_array': ('I', (50, 100, 160, 255)), 'long_array': ('L', (70, 70, 150, 255)),
}


def nbt_closed():
    img, d = canvas()
    rect(d, 9, 9, 15, 15, (20, 20, 20, 210))
    rect(d, 11, 12, 13, 12, W)
    rect(d, 12, 11, 12, 13, W)
    return img


# ---------------------------------------------------------------- GUI pieces
def panel_bg():
    img, d = canvas()
    rect(d, 0, 0, 15, 15, (198, 198, 198, 255))
    line(d, [(0, 0), (15, 0)], W)
    line(d, [(0, 0), (0, 15)], W)
    line(d, [(0, 15), (15, 15)], (85, 85, 85, 255))
    line(d, [(15, 0), (15, 15)], (85, 85, 85, 255))
    d.point((0, 0), fill=T)
    d.point((15, 15), fill=T)
    return img


def nord_button(fill, top, border):
    img = Image.new('RGBA', (200, 20), T)
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([0, 0, 199, 19], 3, fill=fill, outline=border)
    d.line([(3, 1), (196, 1)], fill=top)
    return img


def missing_image():
    img, d = canvas()
    for y in range(16):
        for x in range(16):
            d.point((x, y), fill=(200, 0, 200, 255) if (x // 4 + y // 4) % 2 == 0 else (16, 16, 16, 255))
    return img


def colour_wheel(n=256):
    img = Image.new('RGBA', (n, n), T)
    p = img.load()
    c = (n - 1) / 2
    for y in range(n):
        for x in range(n):
            dx, dy = x - c, c - y
            r = math.hypot(dx, dy)
            if r <= c + 0.5:
                h = (math.atan2(dx, dy) / (2 * math.pi)) % 1.0
                rr, gg, bb = hsv(h, min(1.0, r / c), 1.0)
                a = 255 if r <= c - 0.5 else int(255 * (c + 0.5 - r))
                p[x, y] = (rr, gg, bb, a)
    return img


def face(hostile):
    img, d = canvas()
    base = (110, 150, 90, 255) if hostile else (205, 170, 130, 255)
    dark = (60, 90, 50, 255) if hostile else (150, 110, 80, 255)
    rect(d, 0, 0, 15, 15, base, K)
    rect(d, 1, 1, 14, 3, dark)
    eye = (20, 20, 20, 255) if hostile else W
    rect(d, 3, 6, 5, 8, eye)
    rect(d, 10, 6, 12, 8, eye)
    if not hostile:
        rect(d, 4, 7, 4, 8, BLU2)
        rect(d, 11, 7, 11, 8, BLU2)
        rect(d, 5, 11, 10, 12, dark)
    else:
        rect(d, 6, 9, 9, 13, (20, 20, 20, 255))
        rect(d, 4, 11, 5, 14, (20, 20, 20, 255))
        rect(d, 10, 11, 11, 14, (20, 20, 20, 255))
    return img


def icon_item():
    img, d = canvas()
    d.rounded_rectangle([0, 0, 15, 15], 4, fill=BLU2, outline=K)
    d.rounded_rectangle([2, 2, 13, 13], 3, fill=BLU)
    pts = []
    for i in range(10):
        a = -math.pi / 2 + i * math.pi / 5
        r = 5 if i % 2 == 0 else 2.2
        pts.append((7.5 + math.cos(a) * r, 8 + math.sin(a) * r))
    d.polygon(pts, fill=YEL, outline=YEL2)
    return img


def main():
    names = sorted(ICONS)
    for n in names:
        img = ICONS[n]()
        assert img.size == (16, 16), n
        save(img, 'core/icons/%s.png' % n)
    for n, (label, col) in NBT.items():
        save(nbt(label, col), 'core/icons/nbt/%s.png' % n)
    save(nbt_closed(), 'core/icons/nbt/closed.png')
    save(panel_bg(), 'core/gui/background.png')
    save(nord_button((76, 86, 106, 255), (94, 105, 126, 255), (46, 52, 64, 255)), 'core/gui/nord_button.png')
    save(nord_button((94, 129, 172, 255), (129, 161, 193, 255), (46, 52, 64, 255)), 'core/gui/nord_button_hovered.png')
    save(nord_button((59, 66, 82, 255), (67, 76, 94, 255), (46, 52, 64, 255)), 'core/gui/nord_button_disabled.png')
    save(missing_image(), 'core/gui/missing_image.png')
    save(colour_wheel(), 'core/gui/color_wheel.png')
    save(face(False), 'core/faces/normal.png')
    save(face(True), 'core/faces/hostile.png')
    # items must live under textures/item to be stitched onto the block/item atlas
    save(icon_item(), 'item/library/icon_item.png')
    print('wrote %d icons + %d nbt icons + gui/faces/item textures' % (len(names), len(NBT) + 1))


if __name__ == '__main__':
    main()
