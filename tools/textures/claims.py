#!/usr/bin/env python3
"""Draws every texture of the claims module's client: minimap mask/border/pointer/compass letters,
waypoint markers and beam, claim-screen overlays and claim-mode icons, sidebar icons.
Output: src/main/resources/assets/penguteams/textures/claims/
Run from anywhere: python3 tools/textures/claims.py"""
import math
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT = os.path.join(ROOT, 'src/main/resources/assets/penguteams/textures/claims')

K = (24, 26, 32, 255)
W = (240, 242, 246, 255)
G1 = (190, 196, 206, 255)
G2 = (124, 132, 146, 255)
G3 = (66, 72, 84, 255)
RED = (214, 72, 72, 255)
GRN = (96, 190, 96, 255)
BLU = (82, 140, 214, 255)
YEL = (238, 204, 88, 255)
BRN = (150, 108, 66, 255)
T = (0, 0, 0, 0)


def save(img, name):
    os.makedirs(OUT, exist_ok=True)
    img.save(os.path.join(OUT, name + '.png'))


def canvas(n=16):
    img = Image.new('RGBA', (n, n), T)
    return img, ImageDraw.Draw(img)


def smooth(n, scale, draw_fn):
    """Draw at scale x size with draw_fn(draw, size) and downsample for anti-aliased edges."""
    big = Image.new('RGBA', (n * scale, n * scale), T)
    draw_fn(ImageDraw.Draw(big), n * scale)
    return big.resize((n, n), Image.LANCZOS)


# ---------- minimap frame ----------

def minimap_frame():
    n = 128
    save(smooth(n, 4, lambda d, s: d.ellipse([0, 0, s - 1, s - 1], fill=W)), 'circle_mask')
    sq, d = canvas(n)
    d.rectangle([0, 0, n - 1, n - 1], fill=W)
    save(sq, 'square_mask')

    def ring(d, s):
        t = s // 40
        d.ellipse([0, 0, s - 1, s - 1], fill=G3)
        d.ellipse([t, t, s - 1 - t, s - 1 - t], fill=G1)
        d.ellipse([2 * t, 2 * t, s - 1 - 2 * t, s - 1 - 2 * t], fill=T)
    save(smooth(n, 4, ring), 'circle_border')

    img, d = canvas(n)
    d.rectangle([0, 0, n - 1, n - 1], outline=G3, width=2)
    d.rectangle([2, 2, n - 3, n - 3], outline=G1, width=2)
    # small corner ticks
    for (x, y) in ((4, 4), (n - 9, 4), (4, n - 9), (n - 9, n - 9)):
        d.rectangle([x, y, x + 4, y + 4], fill=G2)
    save(img, 'square_border')


def player_pointer():
    def arrow(d, s):
        c = s / 2
        pts = [(c, s * 0.06), (s * 0.84, s * 0.88), (c, s * 0.68), (s * 0.16, s * 0.88)]
        d.polygon(pts, fill=K)
        inner = [(c, s * 0.18), (s * 0.74, s * 0.80), (c, s * 0.62), (s * 0.26, s * 0.80)]
        d.polygon(inner, fill=W)
    save(smooth(32, 4, arrow), 'player')


# 5x7 letter bitmaps, drawn with a dark outline
LETTERS = {
    'n': ["X...X", "XX..X", "X.X.X", "X.X.X", "X..XX", "X...X", "X...X"],
    'e': ["XXXXX", "X....", "X....", "XXXX.", "X....", "X....", "XXXXX"],
    's': [".XXXX", "X....", "X....", ".XXX.", "....X", "....X", "XXXX."],
    'w': ["X...X", "X...X", "X...X", "X.X.X", "X.X.X", "XX.XX", "X...X"],
}


def compass():
    for key, rows in LETTERS.items():
        img, d = canvas(16)
        ox, oy = 5, 4
        cells = [(ox + x, oy + y) for y, row in enumerate(rows) for x, ch in enumerate(row) if ch == 'X']
        for (x, y) in cells:
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    img.putpixel((x + dx, y + dy), K)
        col = RED if key == 'n' else W
        for c in cells:
            img.putpixel(c, col)
        save(img, 'compass_' + key)


# ---------- waypoints ----------

def waypoints():
    # default: a white rhombus with a dark rim (tinted by the waypoint colour at runtime)
    def rhombus(d, s):
        c = s / 2
        d.polygon([(c, 0), (s - 1, c), (c, s - 1), (0, c)], fill=K)
        m = s * 0.14
        d.polygon([(c, m), (s - 1 - m, c), (c, s - 1 - m), (m, c)], fill=W)
        h = s * 0.34
        d.polygon([(c, h), (s - 1 - h, c), (c, s - 1 - h), (h, c)], fill=G1)
    save(smooth(16, 4, rhombus), 'waypoint_default')

    # outside / in-world: a map pin whose tip marks the spot
    def pin(d, s):
        c = s / 2
        r = s * 0.34
        d.polygon([(c - r * 0.82, c - r * 0.25), (c + r * 0.82, c - r * 0.25), (c, s - 1)], fill=K)
        d.ellipse([c - r - 2, s * 0.06 - 2, c + r + 2, s * 0.06 + 2 * r + 2], fill=K)
        d.polygon([(c - r * 0.62, c - r * 0.2), (c + r * 0.62, c - r * 0.2), (c, s * 0.9)], fill=W)
        d.ellipse([c - r, s * 0.06, c + r, s * 0.06 + 2 * r], fill=W)
        d.ellipse([c - r * 0.38, s * 0.06 + r * 0.62, c + r * 0.38, s * 0.06 + r * 1.38], fill=G2)
    save(smooth(16, 4, pin), 'waypoint_default_outside')

    # death: a small tombstone with a cross
    img, d = canvas(16)
    d.rounded_rectangle([3, 1, 12, 14], radius=4, fill=K)
    d.rounded_rectangle([4, 2, 11, 13], radius=3, fill=G1)
    d.rectangle([4, 12, 11, 13], fill=G2)
    d.rectangle([7, 4, 8, 10], fill=G3)
    d.rectangle([5, 6, 10, 7], fill=G3)
    d.rectangle([2, 14, 13, 15], fill=BRN)
    save(img, 'waypoint_death')

    # beam: soft vertical bands, brightest in the middle (coloured per waypoint)
    img = Image.new('RGBA', (16, 64), T)
    for x in range(16):
        f = 1 - abs(x - 7.5) / 8
        for y in range(64):
            wave = 0.85 + 0.15 * math.sin(y / 64 * math.pi * 4)
            v = int(255 * (0.55 + 0.45 * f) * wave)
            img.putpixel((x, y), (v, v, v, int(255 * (0.35 + 0.65 * f))))
    save(img, 'waypoint_beam')


# ---------- claim screen ----------

def claim_overlays():
    # force-loaded: an anchor-like ring in the chunk centre over a faint diagonal hatch
    n = 32
    img = Image.new('RGBA', (n, n), T)
    for i in range(-n, n, 6):
        ImageDraw.Draw(img).line([(i, n), (i + n, 0)], fill=(255, 255, 255, 70), width=1)
    ring = smooth(n, 4, lambda d, s: (d.ellipse([s * 0.3, s * 0.3, s * 0.7, s * 0.7], outline=W, width=int(s * 0.06)),
                                      d.rectangle([s * 0.47, s * 0.12, s * 0.53, s * 0.88], fill=W),
                                      d.rectangle([s * 0.12, s * 0.47, s * 0.88, s * 0.53], fill=W)))
    img.alpha_composite(ring)
    save(img, 'force_loaded')

    img, d = canvas(16)
    for y in range(16):
        for x in range(16):
            if (x // 2 + y // 2) % 2 == 0:
                img.putpixel((x, y), W)
    save(img, 'checkered')

    # claim modes
    img, d = canvas(16)
    d.line([(2, 12), (5, 6), (8, 9), (11, 3), (13, 5)], fill=K, width=3)
    d.line([(2, 12), (5, 6), (8, 9), (11, 3), (13, 5)], fill=W, width=1)
    d.rectangle([1, 11, 3, 13], fill=GRN)
    save(img, 'claim_freehand')

    img, d = canvas(16)
    d.rectangle([2, 3, 13, 12], fill=K)
    d.rectangle([3, 4, 12, 11], fill=(96, 190, 96, 150))
    d.rectangle([3, 4, 12, 11], outline=W)
    save(img, 'claim_rectangle')

    img = smooth(16, 4, lambda d, s: (d.ellipse([s * 0.08, s * 0.08, s * 0.92, s * 0.92], fill=K),
                                      d.ellipse([s * 0.16, s * 0.16, s * 0.84, s * 0.84], fill=W),
                                      d.ellipse([s * 0.24, s * 0.24, s * 0.76, s * 0.76], fill=(96, 190, 96, 230))))
    save(img, 'claim_circle')


# ---------- buttons / sidebar ----------

def icons():
    # minimap info: a small round map with text lines underneath
    img = smooth(16, 4, lambda d, s: (d.ellipse([s * 0.25, 0, s * 0.75, s * 0.5], fill=K),
                                      d.ellipse([s * 0.31, s * 0.06, s * 0.69, s * 0.44], fill=GRN),
                                      d.rectangle([s * 0.47, s * 0.12, s * 0.53, s * 0.3], fill=W)))
    d = ImageDraw.Draw(img)
    for i, w in enumerate((12, 9, 11)):
        y = 9 + i * 2
        d.rectangle([(16 - w) // 2, y, (16 - w) // 2 + w - 1, y], fill=G1)
    save(img, 'minimap_info')

    # sidebar: folded paper map
    img, d = canvas(16)
    panels = [(1, 3, 5, 13), (5, 2, 10, 12), (10, 3, 14, 13)]
    fills = [(214, 196, 150, 255), (236, 222, 180, 255), (214, 196, 150, 255)]
    for (x0, y0, x1, y1), f in zip(panels, fills):
        d.rectangle([x0, y0, x1, y1], fill=f, outline=K)
    d.line([(2, 10), (4, 7), (7, 8), (9, 5), (12, 6)], fill=BLU)
    d.line([(3, 5), (4, 5)], fill=GRN)
    d.rectangle([11, 9, 12, 10], fill=RED)
    save(img, 'sidebar_map')

    # sidebar: a flag planted on a grid cell
    img, d = canvas(16)
    d.rectangle([1, 9, 14, 14], fill=(96, 170, 90, 255), outline=K)
    d.line([(5, 10), (5, 13)], fill=K)
    d.line([(10, 10), (10, 13)], fill=K)
    d.rectangle([7, 1, 7, 11], fill=K)
    d.polygon([(8, 1), (14, 3), (8, 6)], fill=RED, outline=K)
    save(img, 'sidebar_claims')


if __name__ == '__main__':
    minimap_frame()
    player_pointer()
    compass()
    waypoints()
    claim_overlays()
    icons()
    print('claims textures written to', OUT)
