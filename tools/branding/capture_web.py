#!/usr/bin/env python3
"""Takes the real web panel screenshots in docs/images/ (web-*.png incl. web-trust.png, web-claims-drag.gif).

Starts tools/web_mock.py (the stdlib mock of the panel backend, serving src/main/resources/web) on a
spare port, drives the panel with headless Chromium through Playwright and saves the pictures.

    python3 tools/branding/capture_web.py [--port 8196]

Needs: pip install playwright pillow, plus a Chromium build (set PLAYWRIGHT_BROWSERS_PATH or PENGU_CHROMIUM).
"""
import argparse
import io
import os
import subprocess
import sys
import time
import urllib.request

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from render import ROOT, IMAGES, browser, save_gif  # noqa: E402

DESKTOP = {'width': 1440, 'height': 900}
PHONE = {'width': 390, 'height': 844}


def wait_for_server(base, timeout=15):
    end = time.time() + timeout
    while time.time() < end:
        try:
            urllib.request.urlopen(base + '/', timeout=1).read()
            return
        except OSError:
            time.sleep(0.2)
    raise SystemExit('web mock did not start on ' + base)


def settle(page, ms=600):
    page.wait_for_timeout(ms)


def open_panel(b, base, viewport, theme='dark', scale=1):
    ctx = b.new_context(viewport=viewport, device_scale_factor=scale)
    ctx.add_init_script("try { localStorage.setItem('pengu-theme', %r); } catch (e) {}" % theme)
    page = ctx.new_page()
    page.goto(base + '/auth?token=Kestrel')
    page.wait_for_selector('#shell:not(.hidden)')
    settle(page, 800)
    return ctx, page


def go(page, route, ms=900):
    page.evaluate('location.hash = %r' % ('#/' + route))
    page.wait_for_timeout(ms)
    # let the claims map fetch its terrain tiles
    if route == 'claims':
        page.wait_for_timeout(6000)
    page.mouse.move(2, 2)


def shot(page, name, full_page=False):
    path = os.path.join(IMAGES, name)
    page.screenshot(path=path, full_page=full_page)
    Image.open(path).save(path, optimize=True)
    print('wrote', os.path.relpath(path, ROOT))


def grab(page, size=None, crop=None):
    img = Image.open(io.BytesIO(page.screenshot())).convert('RGB')
    if crop:
        img = img.crop(crop)
    if size:
        img = img.resize(size, Image.LANCZOS)
    return img


def claim_drag_gif(b, base):
    ctx, page = open_panel(b, base, {'width': 1200, 'height': 760})
    go(page, 'claims')
    # centre the map on the party base (block 221, -140) and drag a rectangle over the land east of it
    page.fill('input[placeholder="X"]', '221')
    page.fill('input[placeholder="Z"]', '-140')
    page.click('button[title="Jump to coordinates"]')
    page.wait_for_timeout(2500)
    box = page.locator('canvas.map-canvas').bounding_box()
    cx, cy = box['x'] + box['width'] / 2, box['y'] + box['height'] / 2
    x0, y0 = cx + 66, cy - 98
    x1, y1 = cx + 112, cy - 22
    crop = (246, 76, 1194, 760)     # toolbar, map and side panel; leaves out the navigation
    out = (832, 600)
    frames, durations = [], []

    def add(ms):
        frames.append(grab(page, out, crop))
        durations.append(ms)

    page.mouse.move(x0 - 60, y0 - 50)
    page.wait_for_timeout(200)
    add(700)
    for i in range(1, 6):
        page.mouse.move(x0 - 60 + 12 * i, y0 - 50 + 10 * i)
        page.wait_for_timeout(40)
        add(60)
    page.mouse.down()
    steps = 14
    for i in range(1, steps + 1):
        t = i / steps
        page.mouse.move(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t)
        page.wait_for_timeout(50)
        add(90)
    add(500)
    page.mouse.up()
    page.wait_for_timeout(700)
    add(400)
    page.mouse.move(box['x'] + box['width'] + 60, y1)
    page.wait_for_timeout(500)
    add(2600)
    path = save_gif(frames, 'web-claims-drag.gif', durations)
    print('wrote', os.path.relpath(path, ROOT), len(frames), 'frames')
    ctx.close()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--port', type=int, default=8196)
    args = ap.parse_args()
    base = 'http://127.0.0.1:%d' % args.port
    os.makedirs(IMAGES, exist_ok=True)
    mock = subprocess.Popen([sys.executable, os.path.join(ROOT, 'tools', 'web_mock.py'), '--port', str(args.port), '--quiet'],
                            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        wait_for_server(base)
        with browser() as b:
            ctx, page = open_panel(b, base, DESKTOP)
            for route, name in [('dashboard', 'web-dashboard.png'), ('team', 'web-team.png'), ('friends', 'web-friends.png'),
                                ('chat', 'web-chat.png'), ('claims', 'web-claims.png'), ('trust', 'web-trust.png'),
                                ('admin', 'web-admin.png')]:
                go(page, route)
                shot(page, name)
            ctx.close()

            ctx, page = open_panel(b, base, DESKTOP, theme='light')
            go(page, 'team')
            shot(page, 'web-light.png')
            ctx.close()

            ctx, page = open_panel(b, base, PHONE, scale=2)
            go(page, 'dashboard')
            shot(page, 'web-phone.png')
            ctx.close()

            claim_drag_gif(b, base)
    finally:
        mock.terminate()
        mock.wait(5)


if __name__ == '__main__':
    main()
