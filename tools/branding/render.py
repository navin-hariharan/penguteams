"""Small helpers shared by the branding scripts: render HTML/SVG with headless Chromium (Playwright)."""
import base64
import io
import os
from contextlib import contextmanager

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
IMAGES = os.path.join(ROOT, 'docs', 'images')

os.environ.setdefault('PLAYWRIGHT_BROWSERS_PATH', '/opt/pw-browsers')


def _chromium():
    """Uses PENGU_CHROMIUM, else the newest Chromium under PLAYWRIGHT_BROWSERS_PATH, else Playwright's default."""
    exe = os.environ.get('PENGU_CHROMIUM')
    if exe:
        return exe
    import glob
    base = os.environ['PLAYWRIGHT_BROWSERS_PATH']
    for pattern in ('chromium_headless_shell-*/chrome-*/*headless_shell', 'chromium-*/chrome-linux*/chrome'):
        found = sorted(glob.glob(os.path.join(base, pattern)))
        if found:
            return found[-1]
    return None


@contextmanager
def browser():
    from playwright.sync_api import sync_playwright
    with sync_playwright() as p:
        b = p.chromium.launch(executable_path=_chromium())
        try:
            yield b
        finally:
            b.close()


def render_html(b, html, width, height, scale=1, transparent=False):
    """Renders an HTML document at width x height CSS px and returns a PIL image."""
    page = b.new_page(viewport={'width': width, 'height': height}, device_scale_factor=scale)
    try:
        page.set_content(html, wait_until='load')
        page.wait_for_timeout(50)
        png = page.screenshot(omit_background=transparent, clip={'x': 0, 'y': 0, 'width': width, 'height': height})
    finally:
        page.close()
    return Image.open(io.BytesIO(png)).convert('RGBA')


def svg_page(svg, width, height):
    return ('<!doctype html><html><head><meta charset="utf-8"><style>html,body{margin:0;background:transparent}'
            'svg{display:block;width:%dpx;height:%dpx}</style></head><body>%s</body></html>' % (width, height, svg))


def data_uri(img_or_path, fmt='PNG'):
    if isinstance(img_or_path, str):
        with open(img_or_path, 'rb') as f:
            raw = f.read()
        mime = 'image/svg+xml' if img_or_path.endswith('.svg') else 'image/png'
    else:
        buf = io.BytesIO()
        img_or_path.save(buf, fmt)
        raw = buf.getvalue()
        mime = 'image/png'
    return 'data:%s;base64,%s' % (mime, base64.b64encode(raw).decode())


def save_png(img, name):
    path = os.path.join(IMAGES, name)
    img.save(path, optimize=True)
    return path


def save_gif(frames, name, duration, loop=0):
    """frames: list of RGB(A) PIL images; duration: ms per frame (int or list)."""
    path = os.path.join(IMAGES, name)
    pal = [f.convert('RGB').quantize(colors=255, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE) for f in frames]
    pal[0].save(path, save_all=True, append_images=pal[1:], duration=duration, loop=loop, optimize=True, disposal=1)
    return path
