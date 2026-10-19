#!/usr/bin/env python3
"""Draws the teams module textures: the 16x16 "my team" sidebar icon (three figures, the front one
highlighted). Output: src/main/resources/assets/penguteams/textures/teams/teams.png
Run from anywhere: python3 tools/textures/teams.py"""
import os
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT = os.path.join(ROOT, 'src/main/resources/assets/penguteams/textures/teams')

K = (24, 26, 32, 255)
BACK = (110, 124, 150, 255)
BACK_HI = (150, 164, 190, 255)
FRONT = (82, 140, 214, 255)
FRONT_HI = (140, 190, 240, 255)


def figure(px, cx, top, head_r, body_w, body_h, fill, hi):
    """A rounded head over a shoulder block, outlined in K."""
    pts = set()
    hx, hy = cx, top + head_r
    for y in range(top, top + 2 * head_r + 1):
        for x in range(cx - head_r, cx + head_r + 1):
            if (x - hx) ** 2 + (y - hy) ** 2 <= head_r * head_r + head_r:
                pts.add((x, y))
    by = top + 2 * head_r + 1
    for y in range(by, by + body_h):
        inset = 1 if y == by else 0
        for x in range(cx - body_w // 2 + inset, cx + body_w // 2 + 1 - inset):
            pts.add((x, y))
    w, h = 16, 16
    # outline
    for (x, y) in pts:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            q = (x + dx, y + dy)
            if q not in pts and 0 <= q[0] < w and 0 <= q[1] < h:
                px[q] = K
    for (x, y) in pts:
        if 0 <= x < w and 0 <= y < h:
            px[x, y] = fill
    # highlight: upper-left pixels of head and body
    for (x, y) in pts:
        if (x - 1, y) not in pts or (x, y - 1) not in pts:
            if 0 <= x < w and 0 <= y < h and x <= cx:
                px[x, y] = hi


def main():
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    figure(px, 4, 2, 2, 6, 6, BACK, BACK_HI)
    figure(px, 11, 2, 2, 6, 6, BACK, BACK_HI)
    figure(px, 7, 5, 2, 8, 6, FRONT, FRONT_HI)
    os.makedirs(OUT, exist_ok=True)
    img.save(os.path.join(OUT, 'teams.png'))


if __name__ == '__main__':
    main()
