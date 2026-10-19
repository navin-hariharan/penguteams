"""Procedural, Minecraft-like top-down terrain and claim overlays for the branding art.

Everything is generated from a seed: value noise for height and moisture, a block-colour palette,
simple hill shading and per-block jitter. One image pixel = one block unless scaled.
"""
import math
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFont

UNIFONT = '/usr/share/fonts/opentype/unifont/unifont.otf'

# block colours
DEEP = np.array([31, 58, 138])
WATER = np.array([52, 96, 204])
SHALLOW = np.array([72, 128, 222])
SAND = np.array([219, 205, 146])
GRASS = np.array([98, 158, 62])
GRASS2 = np.array([84, 140, 52])
FOREST = np.array([46, 104, 40])
HILL = np.array([88, 128, 64])
STONE = np.array([128, 128, 130])
SNOW = np.array([238, 242, 246])

TEAM_COLORS = {
    'aurora': (47, 196, 160),
    'wolves': (232, 84, 84),
    'moss': (230, 190, 60),
    'market': (140, 99, 232),
    'spawn': (56, 182, 232),
    'quill': (90, 140, 240),
}


def value_noise(w, h, cell, rng):
    gw, gh = w // cell + 3, h // cell + 3
    grid = rng.random((gh, gw)).astype(np.float32)
    img = Image.fromarray(grid, mode='F').resize((gw * cell, gh * cell), Image.BICUBIC)
    a = np.asarray(img)
    ox, oy = rng.integers(0, cell), rng.integers(0, cell)
    return a[oy:oy + h, ox:ox + w]


def fbm(w, h, rng, base=96, octaves=5):
    total = np.zeros((h, w), np.float32)
    amp, norm, cell = 1.0, 0.0, base
    for _ in range(octaves):
        total += amp * value_noise(w, h, max(2, int(cell)), rng)
        norm += amp
        amp *= 0.5
        cell /= 2
    return total / norm


class World:
    """A w x h block terrain. colors: uint8 (h, w, 3)."""

    def __init__(self, w, h, seed=7, water=0.47, base=110):
        rng = np.random.default_rng(seed)
        height = fbm(w, h, rng, base)
        height = (height - height.min()) / (height.max() - height.min())
        moist = fbm(w, h, rng, 70, 4)
        jitter = rng.random((h, w)).astype(np.float32)
        self.w, self.h, self.height, self.water_level = w, h, height, water
        c = np.zeros((h, w, 3), np.float32)
        hh = height[..., None]
        sea = water
        # water with depth gradient
        depth = np.clip((sea - hh) / sea, 0, 1)
        water_col = SHALLOW * (1 - depth * 1.6).clip(0, 1) + WATER * np.clip(depth * 1.6, 0, 1)
        water_col = water_col * (1 - np.clip(depth * 2 - 0.6, 0, 1)) + DEEP * np.clip(depth * 2 - 0.6, 0, 1)
        land = height >= sea
        c[:] = water_col
        sand = land & (height < sea + 0.025)
        grass = land & ~sand & (height < 0.72)
        hill = land & (height >= 0.72) & (height < 0.79)
        stone = land & (height >= 0.79) & (height < 0.87)
        snow = land & (height >= 0.87)
        forest = grass & (moist > 0.55)
        c[sand] = SAND
        c[grass] = np.where((jitter[grass] > 0.5)[:, None], GRASS, GRASS2)
        c[forest] = FOREST
        tree_dots = forest & (jitter > 0.82)
        c[tree_dots] = FOREST * 0.72
        c[hill] = HILL
        c[stone] = STONE
        c[snow] = SNOW
        # hill shading from the height gradient (light from the north-west)
        gy, gx = np.gradient(height)
        shade = 1.0 - (gx + gy) * 38
        shade = np.where(land, np.clip(shade, 0.72, 1.25), 1.0)
        c *= shade[..., None]
        c *= (0.95 + jitter * 0.08)[..., None]
        self.colors = np.clip(c, 0, 255).astype(np.uint8)
        self.land = land

    def is_land(self, x, z):
        return bool(self.land[int(z) % self.h, int(x) % self.w])

    def image(self, x0=0, z0=0, w=None, h=None):
        w = w or self.w
        h = h or self.h
        return Image.fromarray(self.colors[z0:z0 + h, x0:x0 + w], 'RGB')

    def land_chunks(self, cx, cz, n, rng, taken=()):
        """Grows a blob of n chunks (16x16) that are mostly land, starting at chunk (cx, cz)."""
        cells, frontier = {(cx, cz)}, [(cx, cz)]
        tries = 0
        while len(cells) < n and tries < 5000:
            tries += 1
            x, z = rng.choice(frontier)
            dx, dz = rng.choice([(1, 0), (-1, 0), (0, 1), (0, -1)])
            c = (x + dx, z + dz)
            if c in cells or c in taken:
                continue
            if not (0 <= c[0] * 16 < self.w and 0 <= c[1] * 16 < self.h):
                continue
            if not self.is_land(c[0] * 16 + 8, c[1] * 16 + 8):
                continue
            cells.add(c)
            frontier.append(c)
        return cells


def mix(a, b, t):
    return tuple(int(round(a[i] * (1 - t) + b[i] * t)) for i in range(3))


def draw_claims(img, claims, scale, origin=(0, 0), fill_alpha=0.38, border=None, loaded_style='hatch'):
    """Overlays claims on a map image.

    claims: {(cx, cz): (rgb, force_loaded)} in chunk coordinates; scale: image px per block;
    origin: block coordinate of the image's top-left pixel.
    """
    img = img.convert('RGBA')
    over = Image.new('RGBA', img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(over)
    cs = 16 * scale
    bw = border or max(1, scale)
    ox, oz = origin
    for (cx, cz), (col, loaded) in claims.items():
        x = (cx * 16 - ox) * scale
        y = (cz * 16 - oz) * scale
        a = int(255 * (fill_alpha + (0.14 if loaded else 0)))
        d.rectangle([x, y, x + cs - 1, y + cs - 1], fill=col + (a,))
        if loaded and loaded_style == 'hatch':
            step = max(4, cs // 4)
            for k in range(-cs, cs, step):
                d.line([(x + max(0, k), y + max(0, -k)), (x + min(cs - 1, cs - 1 + k), y + min(cs - 1, cs - 1 - k))],
                       fill=mix(col, (255, 255, 255), 0.55) + (210,), width=max(1, scale - 1))
    img = Image.alpha_composite(img, over)
    d = ImageDraw.Draw(img)
    for (cx, cz), (col, loaded) in claims.items():
        x = (cx * 16 - ox) * scale
        y = (cz * 16 - oz) * scale
        bc = mix(col, (255, 255, 255), 0.25) + (255,)
        if claims.get((cx, cz - 1), (None,))[0] != col:
            d.rectangle([x, y, x + cs - 1, y + bw - 1], fill=bc)
        if claims.get((cx, cz + 1), (None,))[0] != col:
            d.rectangle([x, y + cs - bw, x + cs - 1, y + cs - 1], fill=bc)
        if claims.get((cx - 1, cz), (None,))[0] != col:
            d.rectangle([x, y, x + bw - 1, y + cs - 1], fill=bc)
        if claims.get((cx + 1, cz), (None,))[0] != col:
            d.rectangle([x + cs - bw, y, x + cs - 1, y + cs - 1], fill=bc)
    return img


def chunk_grid(img, scale, origin=(0, 0), alpha=40, color=(0, 0, 0)):
    img = img.convert('RGBA')
    over = Image.new('RGBA', img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(over)
    cs = 16 * scale
    ox, oz = origin
    offx = (-ox * scale) % cs
    offy = (-oz * scale) % cs
    for x in range(offx, img.width, cs):
        d.line([(x, 0), (x, img.height)], fill=color + (alpha,))
    for y in range(offy, img.height, cs):
        d.line([(0, y), (img.width, y)], fill=color + (alpha,))
    return Image.alpha_composite(img, over)


def pixel_font(size=16):
    try:
        return ImageFont.truetype(UNIFONT, size)
    except OSError:
        return ImageFont.load_default()


def mc_text(draw, xy, text, fill=(255, 255, 255), font=None, shadow=True, scale=1):
    """Draws text with a hard drop shadow, Minecraft style."""
    font = font or pixel_font(16)
    draw.fontmode = '1'
    x, y = xy
    if shadow:
        sh = tuple(int(c * 0.25) for c in fill[:3])
        draw.text((x + scale, y + scale), text, font=font, fill=sh)
    draw.text((x, y), text, font=font, fill=fill)


def text_width(text, font=None):
    font = font or pixel_font(16)
    return int(font.getlength(text))


def head(face_seed, skin=(214, 168, 128), hair=None, size=8):
    """An 8x8 pixel 'player face' made up for the mock-ups (not taken from any skin)."""
    r = random.Random(face_seed)
    hair = hair or r.choice([(70, 46, 30), (40, 30, 24), (180, 140, 60), (120, 60, 30), (30, 30, 36), (200, 200, 205)])
    eye = r.choice([(40, 90, 200), (60, 140, 70), (90, 60, 40), (30, 30, 30)])
    im = Image.new('RGB', (8, 8), skin)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 7, 1], fill=hair)
    d.point([(0, 2), (7, 2)], fill=hair)
    if r.random() < 0.5:
        d.point([(1, 2), (6, 2)], fill=hair)
    d.point([(1, 4), (6, 4)], fill=(255, 255, 255))
    d.point([(2, 4), (5, 4)], fill=eye)
    d.point([(3, 5), (4, 5)], fill=mix(skin, (0, 0, 0), 0.2))
    d.rectangle([3, 6, 4, 6], fill=mix(skin, (120, 40, 40), 0.5))
    if size != 8:
        im = im.resize((size, size), Image.NEAREST)
    return im


def penguin_head(size=8):
    """An 8x8 pixel penguin face, used as the mascot's player icon in the mock-ups."""
    K, W, O = (30, 42, 58), (245, 248, 252), (255, 178, 62)
    rows = ['KKKKKKKK',
            'KKWWWWKK',
            'KWWWWWWK',
            'KWKWWKWK',
            'KWWWWWWK',
            'KWWOOWWK',
            'KKWWWWKK',
            'KKKKKKKK']
    im = Image.new('RGB', (8, 8))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            im.putpixel((x, y), {'K': K, 'W': W, 'O': O}[ch])
    if size != 8:
        im = im.resize((size, size), Image.NEAREST)
    return im


def bevel(draw, box, face=(198, 198, 198), light=(255, 255, 255), dark=(85, 85, 85), px=2):
    """A raised, grey, bevelled GUI panel."""
    x0, y0, x1, y1 = box
    draw.rectangle(box, fill=face)
    draw.rectangle([x0, y0, x1 - px, y0 + px - 1], fill=light)
    draw.rectangle([x0, y0, x0 + px - 1, y1 - px], fill=light)
    draw.rectangle([x0 + px, y1 - px + 1, x1, y1], fill=dark)
    draw.rectangle([x1 - px + 1, y0 + px, x1, y1], fill=dark)


def mc_button(draw, box, label, font=None, px=2, hover=False, text_color=(255, 255, 255)):
    x0, y0, x1, y1 = box
    face = (120, 132, 170) if hover else (111, 111, 111)
    draw.rectangle(box, fill=(0, 0, 0))
    bevel(draw, (x0 + px, y0 + px, x1 - px, y1 - px), face=face, light=mix(face, (255, 255, 255), 0.35),
          dark=mix(face, (0, 0, 0), 0.45), px=px)
    font = font or pixel_font(16)
    tw = text_width(label, font)
    mc_text(draw, ((x0 + x1 - tw) // 2, (y0 + y1) // 2 - 9), label, fill=text_color, font=font, scale=px)


def ribbon(img, text='ILLUSTRATION', where='tl'):
    """Stamps a clear 'illustration' label so mock-ups are never mistaken for screenshots."""
    d = ImageDraw.Draw(img)
    font = ImageFont.truetype('/usr/share/fonts/opentype/inter/Inter-Bold.otf', 15) if _has_inter() else pixel_font(16)
    tw = int(font.getlength(text))
    pad = 10
    w, h = tw + pad * 2, 28
    x = 14 if where.endswith('l') else img.width - w - 14
    y = 14 if where.startswith('t') else img.height - h - 14
    d.rounded_rectangle([x, y, x + w, y + h], radius=6, fill=(255, 196, 61), outline=(32, 28, 20), width=2)
    d.text((x + pad, y + 5), text, font=font, fill=(32, 28, 20))
    return img


def _has_inter():
    import os
    return os.path.exists('/usr/share/fonts/opentype/inter/Inter-Bold.otf')
