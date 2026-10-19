#!/usr/bin/env python3
"""Regenerates every piece of Pengu's Teams artwork in docs/images/ (and the mod/web logos).

    python3 tools/branding/build_branding.py            # everything except the web screenshots
    python3 tools/branding/build_branding.py card_trust # only the named pieces
    python3 tools/branding/capture_web.py               # real web panel screenshots (run first for feature-web.png)

All art is original and generated here: the logo is hand-written SVG (tools/branding/logo.svg),
terrain is procedural noise (pixelworld.py), and SVG/HTML compositions are rendered by headless
Chromium through Playwright. Needs Python 3, Pillow, NumPy and Playwright with a Chromium build
(PLAYWRIGHT_BROWSERS_PATH or PENGU_CHROMIUM). Fonts: Inter and Unifont (falls back to defaults).
"""
import math
import os
import random
import shutil
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from render import HERE, ROOT, IMAGES, browser, render_html, svg_page, data_uri, save_png, save_gif  # noqa: E402
from pixelworld import (World, TEAM_COLORS, draw_claims, chunk_grid, pixel_font, mc_text, text_width, head,  # noqa: E402
                        penguin_head, mix, ribbon)

LOGO_SVG = os.path.join(HERE, 'logo.svg')
MOD_LOGO = os.path.join(ROOT, 'src', 'main', 'resources', 'penguteams_logo.png')
WEB_LOGO = os.path.join(ROOT, 'src', 'main', 'resources', 'web', 'logo.svg')

FONT_STACK = "'Inter', 'Inter Display', system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif"
INK = '#0c121a'
AURORA = TEAM_COLORS['aurora']
WOLVES = TEAM_COLORS['wolves']
MOSS = TEAM_COLORS['moss']
MARKET = TEAM_COLORS['market']


def log(path):
    print('wrote', os.path.relpath(path, ROOT))


# ---------------------------------------------------------------------------------------------
# shared pieces
# ---------------------------------------------------------------------------------------------
def penguin_svg(scarf=('#ff8f5e', '#f2516a'), tail='#e2475f', uid='p', flag=None):
    """The mascot without its background, viewBox 0 0 512 512 (same drawing as the logo)."""
    a, b = scarf
    flag_svg = ''
    if flag:
        fa, fb = flag
        flag_svg = f'''
  <linearGradient id="{uid}-flag" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="{fa}"/><stop offset="1" stop-color="{fb}"/></linearGradient>
  <line x1="374" y1="84" x2="374" y2="452" stroke="#f4f8fc" stroke-width="14" stroke-linecap="round"/>
  <circle cx="374" cy="78" r="15" fill="#ffd166"/>
  <path d="M381 98 C412 84 440 112 472 98 L472 200 C440 214 412 186 381 200 Z" fill="url(#{uid}-flag)"/>
  <g fill="#ffffff"><rect x="407" y="127" width="19" height="19" rx="4"/><rect x="430" y="127" width="19" height="19" rx="4" opacity=".55"/>
  <rect x="407" y="150" width="19" height="19" rx="4" opacity=".55"/><rect x="430" y="150" width="19" height="19" rx="4" fill="#ffd166"/></g>'''
    arm = ('<path d="M326 300 Q352 256 388 258 Q396 280 352 334 Z" fill="url(#%s-body)"/>' % uid) if flag else \
          ('<path d="M350 300 Q394 362 374 418 Q340 392 328 336 Z" fill="url(#%s-body)"/>' % uid)
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512">
  <defs>
    <linearGradient id="{uid}-body" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#26394f"/><stop offset="1" stop-color="#16222f"/></linearGradient>
    <linearGradient id="{uid}-belly" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#ffffff"/><stop offset="1" stop-color="#dde9f3"/></linearGradient>
    <linearGradient id="{uid}-scarf" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="{a}"/><stop offset="1" stop-color="{b}"/></linearGradient>
  </defs>
  <ellipse cx="232" cy="460" rx="128" ry="16" fill="#0b1520" opacity=".22"/>{flag_svg}
  <path d="M110 300 Q66 362 86 418 Q120 392 132 336 Z" fill="url(#{uid}-body)"/>
  <ellipse cx="230" cy="322" rx="128" ry="136" fill="url(#{uid}-body)"/>
  <circle cx="230" cy="198" r="102" fill="url(#{uid}-body)"/>
  <ellipse cx="230" cy="354" rx="92" ry="98" fill="url(#{uid}-belly)"/>
  <g fill="#ffffff"><circle cx="195" cy="202" r="55"/><circle cx="265" cy="202" r="55"/><ellipse cx="230" cy="240" rx="72" ry="44"/></g>
  <ellipse cx="180" cy="236" rx="15" ry="9" fill="#ff8fa3" opacity=".7"/>
  <ellipse cx="280" cy="236" rx="15" ry="9" fill="#ff8fa3" opacity=".7"/>
  <circle cx="203" cy="200" r="16" fill="#16222f"/><circle cx="257" cy="200" r="16" fill="#16222f"/>
  <circle cx="209" cy="193" r="5.5" fill="#ffffff"/><circle cx="263" cy="193" r="5.5" fill="#ffffff"/>
  <path d="M212 226 Q230 216 248 226 Q240 250 230 252 Q220 250 212 226 Z" fill="#ffb23e"/>
  <path d="M120 276 Q230 312 340 276 L344 308 Q230 346 116 308 Z" fill="url(#{uid}-scarf)"/>
  <path d="M276 314 L302 378 L272 386 L256 320 Z" fill="{tail}"/>
  {arm}
  <ellipse cx="186" cy="458" rx="36" ry="14" fill="#ffb23e"/><ellipse cx="274" cy="458" rx="36" ry="14" fill="#ffb23e"/>
</svg>'''


def page(body, css, w, h):
    return f'''<!doctype html><html><head><meta charset="utf-8"><style>
*{{box-sizing:border-box;margin:0;padding:0}}
html,body{{width:{w}px;height:{h}px;overflow:hidden;background:{INK};font-family:{FONT_STACK};color:#eef3f8;-webkit-font-smoothing:antialiased}}
{css}</style></head><body>{body}</body></html>'''


def rgb(c):
    return '#%02x%02x%02x' % tuple(c)


def ui_icon(name, size=22, color='currentColor'):
    paths = {
        'team': '<circle cx="9" cy="8" r="3.2"/><path d="M3 19c.6-3.3 3-5 6-5s5.4 1.7 6 5"/><circle cx="17" cy="9" r="2.6"/><path d="M16 14c2.6 0 4.4 1.6 5 4.5"/>',
        'shield': '<path d="M12 3l7.5 3v5.5c0 4.6-3.2 8.2-7.5 9.5-4.3-1.3-7.5-4.9-7.5-9.5V6z"/><path d="M8.6 12.2l2.4 2.4 4.5-4.6"/>',
        'map': '<path d="M3.5 6.5l5.5-2 6 2 5.5-2v13l-5.5 2-6-2-5.5 2z"/><path d="M9 4.5v13M15 6.5v13"/>',
        'pin': '<path d="M12 21s-6.5-6.2-6.5-11a6.5 6.5 0 0113 0c0 4.8-6.5 11-6.5 11z"/><circle cx="12" cy="10" r="2.4"/>',
        'web': '<rect x="3" y="4.5" width="18" height="15" rx="2.5"/><path d="M3 9h18M6.5 6.8h.01M9 6.8h.01"/>',
        'plug': '<path d="M9 3.5v5M15 3.5v5M6.5 8.5h11v3a5.5 5.5 0 01-11 0z"/><path d="M12 17v3.5"/>',
        'key': '<circle cx="8" cy="15" r="4"/><path d="M11 12l8.5-8.5M16 7l2.5 2.5M14 9l2 2"/>',
    }
    return (f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="1.9" '
            f'stroke-linecap="round" stroke-linejoin="round">{paths[name]}</svg>')


WORLD = None


def world():
    global WORLD
    if WORLD is None:
        WORLD = World(960, 600, seed=21)
    return WORLD


BANNER_SPEC = [(AURORA, (52, 12), 30, 0.18), (WOLVES, (44, 20), 16, 0.1), (MOSS, (57, 19), 12, 0.1), (MARKET, (49, 7), 7, 0.0)]


def team_claims(w, seed=4, spec=None):
    """A believable set of claims on the shared world: chunk -> (rgb, force_loaded)."""
    rng = random.Random(seed)
    claims = {}
    spec = spec or [(AURORA, (24, 14), 34, 0.18), (WOLVES, (12, 22), 22, 0.1), (MOSS, (36, 22), 18, 0.1),
            (MARKET, (31, 9), 9, 0.0), (TEAM_COLORS['quill'], (17, 8), 5, 0.0), (AURORA, (45, 11), 6, 0.3)]
    spec = list(spec)
    for col, (cx, cz), n, loaded in spec:
        start = (cx, cz)
        if not w.is_land(cx * 16 + 8, cz * 16 + 8):
            for r in range(1, 8):
                cand = [(cx + dx, cz + dz) for dx in range(-r, r + 1) for dz in range(-r, r + 1)
                        if w.is_land((cx + dx) * 16 + 8, (cz + dz) * 16 + 8) and (cx + dx, cz + dz) not in claims]
                if cand:
                    start = cand[0]
                    break
        for c in w.land_chunks(start[0], start[1], n, rng, taken=claims):
            claims[c] = (col, rng.random() < loaded)
    return claims


def base_center(claims, col=AURORA):
    """Block position near the middle of a team's largest group of claims."""
    cs = [c for c, (cc, _) in claims.items() if cc == col]
    mx = sum(c[0] for c in cs) / len(cs)
    mz = sum(c[1] for c in cs) / len(cs)
    best = min(cs, key=lambda c: (c[0] - mx) ** 2 + (c[1] - mz) ** 2)
    return best[0] * 16 + 8, best[1] * 16 + 8


def map_markers(img, scale, origin, players=(), waypoints=(), font=None):
    """Draws player heads and waypoint diamonds (with pixel-font labels) onto a map image."""
    d = ImageDraw.Draw(img)
    font = font or pixel_font(16)
    ox, oz = origin
    for (bx, bz, name, face) in players:
        x, y = int((bx - ox) * scale), int((bz - oz) * scale)
        hs = 20
        d.rectangle([x - hs // 2 - 2, y - hs // 2 - 2, x + hs // 2 + 1, y + hs // 2 + 1], fill=(255, 255, 255))
        img.paste(face.resize((hs, hs), Image.NEAREST), (x - hs // 2, y - hs // 2))
        if name:
            tw = text_width(name, font)
            d.rectangle([x - tw // 2 - 4, y - hs // 2 - 24, x + tw // 2 + 4, y - hs // 2 - 6], fill=(10, 14, 20))
            mc_text(d, (x - tw // 2, y - hs // 2 - 24), name, font=font, shadow=False)
    for (bx, bz, name, col) in waypoints:
        x, y = int((bx - ox) * scale), int((bz - oz) * scale)
        r = 9
        d.polygon([(x, y - r - 2), (x + r + 2, y), (x, y + r + 2), (x - r - 2, y)], fill=(12, 16, 22))
        d.polygon([(x, y - r), (x + r, y), (x, y + r), (x - r, y)], fill=col)
        d.polygon([(x, y - r + 4), (x + r - 4, y), (x, y), (x - r + 4, y)], fill=mix(col, (255, 255, 255), 0.45))
        if name:
            mc_text(d, (x + r + 6, y - 9), name, fill=(255, 255, 255), font=font)
    return img


# ---------------------------------------------------------------------------------------------
# logo
# ---------------------------------------------------------------------------------------------
def build_logo(b):
    svg = open(LOGO_SVG, encoding='utf-8').read()
    big = render_html(b, svg_page(svg, 1024, 1024), 1024, 1024, transparent=True)
    logo512 = big.resize((512, 512), Image.LANCZOS)
    log(save_png(logo512, 'logo.png'))
    log(save_png(big.resize((128, 128), Image.LANCZOS), 'icon-128.png'))
    shutil.copyfile(LOGO_SVG, os.path.join(IMAGES, 'logo.svg'))
    log(os.path.join(IMAGES, 'logo.svg'))
    big.resize((256, 256), Image.LANCZOS).save(MOD_LOGO, optimize=True)
    log(MOD_LOGO)
    shutil.copyfile(LOGO_SVG, WEB_LOGO)
    log(WEB_LOGO)
    return logo512


# ---------------------------------------------------------------------------------------------
# banner
# ---------------------------------------------------------------------------------------------
def build_banner(b):
    w = world()
    claims = team_claims(w, spec=BANNER_SPEC)
    ox, oz = 140, 60
    bg = w.image(ox, oz, 800, 250).resize((1600, 500), Image.NEAREST)
    bg = chunk_grid(bg, 2, (ox, oz), alpha=26)
    bg = draw_claims(bg, claims, 2, (ox, oz), fill_alpha=0.34)
    font = pixel_font(16)
    map_markers(bg, 2, (ox, oz),
                players=[(base_center(claims)[0], base_center(claims)[1], 'Kestrel', penguin_head()), (58 * 16, 23 * 16, 'Saffron', head(5))],
                waypoints=[(48 * 16, 7 * 16, 'Lighthouse', (255, 209, 102)), (55 * 16 + 4, 26 * 16, 'Home', (79, 209, 165))], font=font)
    css = '''
.bg{position:absolute;inset:0;background-size:cover;image-rendering:pixelated}
.shade{position:absolute;inset:0;background:linear-gradient(90deg,rgba(9,14,21,.97) 0%,rgba(9,14,21,.93) 36%,rgba(9,14,21,.55) 58%,rgba(9,14,21,.08) 80%,rgba(9,14,21,0) 100%)}
.glow{position:absolute;left:-120px;top:-160px;width:760px;height:760px;border-radius:50%;background:radial-gradient(circle,rgba(63,214,171,.22),rgba(63,214,171,0) 62%)}
.logo{position:absolute;left:78px;top:110px;width:280px;height:280px;filter:drop-shadow(0 18px 40px rgba(0,0,0,.45))}
.text{position:absolute;left:400px;top:122px;width:820px}
h1{font-family:'Inter Display','Inter',sans-serif;font-weight:800;font-size:104px;letter-spacing:-2.5px;line-height:1;color:#fff}
h1 span{background:linear-gradient(90deg,#4fe0b6,#5aa6ff);-webkit-background-clip:text;background-clip:text;color:transparent}
p{margin-top:20px;font-size:30px;line-height:1.3;color:#c9d4e0;font-weight:500}
.chips{margin-top:30px;display:flex;gap:12px;flex-wrap:wrap}
.chip{font-size:19px;font-weight:600;padding:9px 16px;border-radius:999px;background:rgba(255,255,255,.08);border:1px solid rgba(255,255,255,.16);color:#e8eef5}
.chip.k{background:rgba(79,209,165,.16);border-color:rgba(79,209,165,.45);color:#7ff0cc}
'''
    body = f'''<div class="bg" style="background-image:url({data_uri(bg)})"></div><div class="shade"></div><div class="glow"></div>
<img class="logo" src="{data_uri(LOGO_SVG)}">
<div class="text"><h1>Pengu's <span>Teams</span></h1>
<p>Teams, chunk claims, maps and a web control panel<br>in one NeoForge mod.</p>
<div class="chips"><span class="chip k">Minecraft 1.21.1 · NeoForge</span><span class="chip">Parties &amp; allies</span><span class="chip">Claims &amp; force-loading</span><span class="chip">Minimap &amp; waypoints</span><span class="chip">Web panel</span></div></div>'''
    img = render_html(b, page(body, css, 1600, 500), 1600, 500)
    log(save_png(img.convert('RGB'), 'banner.png'))
    # a smaller social/store header (CurseForge / Modrinth gallery friendly 16:9)
    css2 = css.replace('.logo{position:absolute;left:78px;top:110px;width:280px;height:280px',
                       '.logo{position:absolute;left:80px;top:150px;width:300px;height:300px') \
              .replace('.text{position:absolute;left:400px;top:122px;width:820px}', '.text{position:absolute;left:420px;top:178px;width:760px}')
    bg2 = w.image(ox, oz, 640, 360).resize((1280, 720), Image.NEAREST)
    bg2 = chunk_grid(bg2, 2, (ox, oz), alpha=26)
    bg2 = draw_claims(bg2, claims, 2, (ox, oz), fill_alpha=0.34)
    body2 = body.replace(data_uri(bg), data_uri(bg2))
    img2 = render_html(b, page(body2, css2 + 'h1{font-size:92px}p{font-size:27px}', 1280, 720), 1280, 720)
    log(save_png(img2.convert('RGB'), 'social-card.png'))


# ---------------------------------------------------------------------------------------------
# feature cards (960 x 540)
# ---------------------------------------------------------------------------------------------
CARD_W, CARD_H = 960, 540
CARD_CSS = '''
.card{position:absolute;inset:0;overflow:hidden;border-radius:0}
.bg{position:absolute;inset:0;background-size:cover;image-rendering:pixelated}
.shade{position:absolute;inset:0;background:linear-gradient(160deg,rgba(9,14,21,.94) 0%,rgba(9,14,21,.78) 30%,rgba(9,14,21,.12) 62%,rgba(9,14,21,0) 100%)}
.text{position:absolute;left:44px;top:40px;width:470px}
.ico{width:52px;height:52px;border-radius:14px;display:grid;place-items:center;background:linear-gradient(135deg,#3fd6ab,#2a73d4);color:#fff;box-shadow:0 8px 24px rgba(0,0,0,.35)}
h2{margin-top:18px;font-family:'Inter Display','Inter',sans-serif;font-size:46px;font-weight:800;letter-spacing:-1px;line-height:1.05;color:#fff}
.text p{margin-top:12px;font-size:21px;line-height:1.4;color:#c8d3df;font-weight:500}
.panel{position:absolute;background:rgba(14,19,27,.9);border:1px solid rgba(255,255,255,.12);border-radius:16px;box-shadow:0 18px 50px rgba(0,0,0,.45);padding:16px 18px;color:#e9eef4;backdrop-filter:blur(4px)}
.panel h3{font-size:15px;letter-spacing:.08em;text-transform:uppercase;color:#8b97a8;font-weight:700;margin-bottom:10px}
.row{display:flex;align-items:center;gap:10px;padding:7px 0;font-size:18px;font-weight:500;border-top:1px solid rgba(255,255,255,.06)}
.row:first-of-type{border-top:0}
.row .v{margin-left:auto;font-size:15px;font-weight:700;padding:3px 10px;border-radius:999px}
.on{background:rgba(79,209,165,.16);color:#6ff0c6}.off{background:rgba(239,94,106,.16);color:#ff8a94}.al{background:rgba(106,168,255,.16);color:#8fbcff}
.sw{width:14px;height:14px;border-radius:4px;flex:none}
.tag{position:absolute;font-size:15px;font-weight:800;letter-spacing:.06em;text-transform:uppercase;padding:6px 12px;border-radius:8px;background:#ffc43d;color:#201c14}
'''


def card(b, name, icon, title, text, bg_img=None, extra='', bg_css=None, shade=True):
    bg = f'<div class="bg" style="background-image:url({data_uri(bg_img)})"></div>' if bg_img is not None else \
        f'<div class="bg" style="{bg_css}"></div>'
    body = (f'<div class="card">{bg}{"<div class=shade></div>" if shade else ""}{extra}'
            f'<div class="text"><div class="ico">{ui_icon(icon, 28, "#fff")}</div><h2>{title}</h2><p>{text}</p></div></div>')
    img = render_html(b, page(body, CARD_CSS, CARD_W, CARD_H), CARD_W, CARD_H)
    log(save_png(img.convert('RGB'), name))
    return img


def card_teams(b):
    peng = [penguin_svg(('#ff8f5e', '#f2516a'), '#e2475f', 'a', flag=('#ff8f5e', '#f2516a')),
            penguin_svg(('#4fe0b6', '#2fb08f'), '#24977a', 'b'),
            penguin_svg(('#ffd166', '#f0a830'), '#d98f1c', 'c'),
            penguin_svg(('#8fb8ff', '#5a7fe0'), '#4a6bd0', 'd')]
    extra = f'''
<div style="position:absolute;left:0;right:0;bottom:-40px;height:190px;background:radial-gradient(ellipse at 40% 30%,#f2fbff 0%,#d8eefb 55%,rgba(216,238,251,0) 72%)"></div>
<img src="{data_uri_svg(peng[1])}" style="position:absolute;left:40px;top:250px;width:230px">
<img src="{data_uri_svg(peng[2])}" style="position:absolute;left:330px;top:262px;width:215px">
<img src="{data_uri_svg(peng[0])}" style="position:absolute;left:160px;top:205px;width:300px">
<div class="panel" style="right:36px;top:54px;width:340px">
  <h3>Aurora Collective · Party</h3>
  <div class="row"><img src="{data_uri(penguin_head(8).resize((24, 24), Image.NEAREST))}" style="image-rendering:pixelated;border-radius:5px">Kestrel<span class="v" style="background:rgba(255,196,61,.18);color:#ffd166">Owner</span></div>
  <div class="row"><img src="{data_uri(head(2).resize((24, 24), Image.NEAREST))}" style="image-rendering:pixelated;border-radius:5px">Pip<span class="v al">Officer</span></div>
  <div class="row"><img src="{data_uri(head(3).resize((24, 24), Image.NEAREST))}" style="image-rendering:pixelated;border-radius:5px">Juniper<span class="v on">Member</span></div>
  <div class="row"><img src="{data_uri(head(9).resize((24, 24), Image.NEAREST))}" style="image-rendering:pixelated;border-radius:5px">Marlowe<span class="v on">Member</span></div>
  <div class="row" style="color:#8b97a8"><span class="sw" style="background:#e85454"></span>Ally: Iron Wolves<span class="v al">Friends</span></div>
</div>
<img src="{data_uri_svg(peng[3])}" style="position:absolute;right:300px;top:330px;width:150px;opacity:.95">'''
    card(b, 'feature-teams.png', 'team', 'Teams &amp; parties',
         'Player, party and server teams with ranks, invites, allies, team chat and shared lives.',
         extra=extra, bg_css='background:linear-gradient(160deg,#123a4a 0%,#1b5f7a 45%,#2a73d4 100%)', shade=False)


def data_uri_svg(svg):
    import base64
    return 'data:image/svg+xml;base64,' + base64.b64encode(svg.encode()).decode()


def card_claims(b):
    w = world()
    claims = team_claims(w)
    ox, oz = 300, 150
    scale = 4
    bg = w.image(ox, oz, 240, 135).resize((960, 540), Image.NEAREST)
    bg = chunk_grid(bg, scale, (ox, oz), alpha=34)
    bg = draw_claims(bg, claims, scale, (ox, oz), fill_alpha=0.36, border=3)
    extra = '''
<div class="panel" style="right:34px;top:150px;width:330px">
  <h3>Protection · Aurora Collective</h3>
  <div class="row">Block editing<span class="v al">Allies</span></div>
  <div class="row">Doors &amp; chests<span class="v al">Allies</span></div>
  <div class="row">Explosions<span class="v off">Off</span></div>
  <div class="row">Mob griefing<span class="v off">Off</span></div>
  <div class="row">PvP<span class="v on">On</span></div>
  <div class="row">Force-loaded<span class="v on">6 / 25</span></div>
</div>'''
    card(b, 'feature-claims.png', 'shield', 'Claims &amp; protection',
         'Claim chunks, force-load farms and decide exactly what allies and strangers may do.', bg_img=bg, extra=extra)


def minimap_image(w, claims, cx, cz, radius=48, scale=3, players=(), waypoints=()):
    size = radius * 2
    img = w.image(cx - radius, cz - radius, size, size).resize((size * scale, size * scale), Image.NEAREST)
    img = draw_claims(img, claims, scale, (cx - radius, cz - radius), fill_alpha=0.3, border=2)
    d = ImageDraw.Draw(img)
    m = size * scale // 2
    d.polygon([(m, m - 11), (m + 8, m + 9), (m, m + 4), (m - 8, m + 9)], fill=(255, 255, 255), outline=(16, 20, 26))
    for (bx, bz, col) in waypoints:
        x, y = (bx - cx + radius) * scale, (bz - cz + radius) * scale
        x, y = max(8, min(size * scale - 8, x)), max(8, min(size * scale - 8, y))
        d.polygon([(x, y - 7), (x + 7, y), (x, y + 7), (x - 7, y)], fill=col, outline=(16, 20, 26))
    return img


def card_maps(b):
    w = world()
    claims = team_claims(w)
    ox, oz = 200, 80
    bg = w.image(ox, oz, 480, 270).resize((960, 540), Image.NEAREST)
    bg = chunk_grid(bg, 2, (ox, oz), alpha=22)
    bg = draw_claims(bg, claims, 2, (ox, oz), fill_alpha=0.34)
    map_markers(bg, 2, (ox, oz), players=[(24 * 16 + 9, 14 * 16 + 5, 'Kestrel', penguin_head()), (13 * 16, 23 * 16, 'Ottoline', head(7)),
                                          (36 * 16, 21 * 16, 'Saffron', head(5))])
    mm = minimap_image(w, claims, 24 * 16 + 9, 14 * 16 + 5, 40, 3, waypoints=[(30 * 16 + 4, 19 * 16, (79, 209, 165)), (44 * 16, 7 * 16, (255, 209, 102))])
    extra = f'''
<div style="position:absolute;right:40px;top:40px;width:252px;padding:6px;background:#0e131b;border-radius:10px;border:2px solid rgba(255,255,255,.75);box-shadow:0 16px 40px rgba(0,0,0,.5)">
  <img src="{data_uri(mm)}" style="display:block;width:240px;height:240px;image-rendering:pixelated;border-radius:5px">
  <div style="position:absolute;left:50%;top:-14px;transform:translateX(-50%);font-weight:800;font-size:15px;background:#0e131b;border:2px solid rgba(255,255,255,.75);border-radius:999px;width:28px;height:28px;display:grid;place-items:center">N</div>
</div>
<div style="position:absolute;right:40px;top:310px;width:252px;text-align:right;font-family:'DejaVu Sans Mono',monospace;font-size:17px;line-height:1.55;color:#fff;text-shadow:0 2px 0 rgba(0,0,0,.6)">
  <div style="color:#6ff0c6;font-weight:700">Aurora Collective</div><div>393, 71, 229</div><div>Forest</div><div>Day 42 · 14:20</div></div>'''
    card(b, 'feature-maps.png', 'map', 'World map &amp; minimap',
         'A full-screen map and a minimap drawn as you explore, with claims, players and biomes.', bg_img=bg, extra=extra)


def card_waypoints(b):
    w = world()
    claims = team_claims(w)
    ox, oz = 330, 120
    scale = 3
    bg = w.image(ox, oz, 320, 180).resize((960, 540), Image.NEAREST)
    bg = chunk_grid(bg, scale, (ox, oz), alpha=24)
    bg = draw_claims(bg, claims, scale, (ox, oz), fill_alpha=0.3)
    d = ImageDraw.Draw(bg)
    # dashed route from the player to "Home"
    p0, p1 = ((470 - ox) * scale, (240 - oz) * scale), ((560 - ox) * scale, (190 - oz) * scale)  # player -> Home
    n = 18
    for i in range(0, n, 2):
        a = (p0[0] + (p1[0] - p0[0]) * i / n, p0[1] + (p1[1] - p0[1]) * i / n)
        c = (p0[0] + (p1[0] - p0[0]) * (i + 1) / n, p0[1] + (p1[1] - p0[1]) * (i + 1) / n)
        d.line([a, c], fill=(255, 255, 255), width=4)
    map_markers(bg, scale, (ox, oz), players=[(470, 240, '', penguin_head())],
                waypoints=[(560, 190, 'Home', (79, 209, 165)), (610, 260, 'Iron farm', (106, 168, 255)),
                           (520, 272, 'Nether portal', (180, 120, 255)), (620, 150, 'Lookout', (255, 209, 102))])
    # death point
    x, y = (500 - ox) * scale, (215 - oz) * scale
    d.ellipse([x - 12, y - 12, x + 12, y + 12], fill=(16, 20, 26))
    d.line([x - 6, y - 6, x + 6, y + 6], fill=(239, 94, 106), width=4)
    d.line([x - 6, y + 6, x + 6, y - 6], fill=(239, 94, 106), width=4)
    mc_text(d, (x + 18, y - 9), 'Death #3', fill=(255, 160, 168))
    extra = '''
<div class="panel" style="left:34px;bottom:34px;width:300px">
  <h3>Waypoints</h3>
  <div class="row"><span class="sw" style="background:#4fd1a5"></span>Home<span class="v on">128 m</span></div>
  <div class="row"><span class="sw" style="background:#6aa8ff"></span>Iron farm<span class="v al">212 m</span></div>
  <div class="row"><span class="sw" style="background:#b478ff"></span>Nether portal<span class="v al">186 m</span></div>
  <div class="row"><span class="sw" style="background:#ef5e6a"></span>Death #3<span class="v off">97 m</span></div>
</div>'''
    card(b, 'feature-waypoints.png', 'pin', 'Waypoints',
         'Mark places, see them in the world and on every map, share them in chat. Death points included.', bg_img=bg, extra=extra)


def card_web(b):
    dash = os.path.join(IMAGES, 'web-claims.png')
    phone = os.path.join(IMAGES, 'web-phone.png')
    if not (os.path.exists(dash) and os.path.exists(phone)):
        print('skipped feature-web.png (run tools/branding/capture_web.py first)')
        return
    extra = f'''
<div style="position:absolute;left:300px;top:262px;width:780px;border-radius:12px;overflow:hidden;box-shadow:0 30px 70px rgba(0,0,0,.55);border:1px solid rgba(255,255,255,.14);background:#0d1014">
  <div style="height:30px;display:flex;align-items:center;gap:7px;padding:0 12px;background:#1a1e25"><i style="width:11px;height:11px;border-radius:50%;background:#ef5e6a"></i><i style="width:11px;height:11px;border-radius:50%;background:#f0b44c"></i><i style="width:11px;height:11px;border-radius:50%;background:#4fd1a5"></i>
  <span style="margin-left:14px;font-size:13px;color:#8a93a2;background:#12151a;border-radius:6px;padding:3px 12px">panel.example.com/#/claims</span></div>
  <img src="{data_uri(dash)}" style="display:block;width:100%">
</div>
<div style="position:absolute;right:40px;top:120px;width:190px;border-radius:28px;overflow:hidden;border:6px solid #05080c;box-shadow:0 30px 60px rgba(0,0,0,.6)">
  <img src="{data_uri(phone)}" style="display:block;width:100%"></div>'''
    card(b, 'feature-web.png', 'web', 'Web control panel',
         'Manage your team, chat, claims and trust from any browser. Built in.',
         extra=extra, bg_css='background:radial-gradient(circle at 15% 10%,#1d4d5a 0%,#101820 55%,#0a0f15 100%)', shade=False)


def iso_terrain(w, x0, z0, n, claims, tile=12, team_labels=True):
    """Isometric voxel view of an n x n block area, with claimed chunks shown as floating marker planes."""
    th, bh = tile // 2, tile // 2
    levels = [[int(max(w.height[z0 + z, x0 + x], w.water_level) * 26) for x in range(n)] for z in range(n)]
    sea = int(w.water_level * 26)
    base = min(min(r) for r in levels) - 2
    W, H = n * tile + 40, n * th + (max(max(r) for r in levels) - base) * bh + 120
    img = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, 'RGBA')
    ox, oy = W // 2, 70 + (max(max(r) for r in levels) - base) * bh

    def scr(x, z, y):
        return ox + (x - z) * tile / 2, oy + (x + z) * th / 2 - (y - base) * bh

    for s in range(2 * n - 1):
        for x in range(max(0, s - n + 1), min(n, s + 1)):
            z = s - x
            y = levels[z][x]
            col = tuple(int(c) for c in w.colors[z0 + z, x0 + x])
            if y <= sea and not w.land[z0 + z, x0 + x]:
                col = (64, 112, 214)
            top = [scr(x, z, y), scr(x + 1, z, y), scr(x + 1, z + 1, y), scr(x, z + 1, y)]
            left = [scr(x, z + 1, y), scr(x + 1, z + 1, y), scr(x + 1, z + 1, base), scr(x, z + 1, base)]
            right = [scr(x + 1, z, y), scr(x + 1, z + 1, y), scr(x + 1, z + 1, base), scr(x + 1, z, base)]
            d.polygon(left, fill=mix(col, (0, 0, 0), 0.35))
            d.polygon(right, fill=mix(col, (0, 0, 0), 0.2))
            d.polygon(top, fill=col)
    # claim marker planes, drawn a few blocks above the highest point
    over = Image.new('RGBA', img.size, (0, 0, 0, 0))
    od = ImageDraw.Draw(over, 'RGBA')
    my = max(max(r) for r in levels) + 3
    for (cx, cz), (col, _) in claims.items():
        bx, bz = cx * 16 - x0, cz * 16 - z0
        if not (0 <= bx < n and 0 <= bz < n):
            continue
        poly = [scr(bx, bz, my), scr(bx + 16, bz, my), scr(bx + 16, bz + 16, my), scr(bx, bz + 16, my)]
        od.polygon(poly, fill=col + (92,))
    for (cx, cz), (col, _) in claims.items():
        bx, bz = cx * 16 - x0, cz * 16 - z0
        if not (0 <= bx < n and 0 <= bz < n):
            continue
        edges = []
        if claims.get((cx, cz - 1), (None,))[0] != col:
            edges.append(((bx, bz), (bx + 16, bz)))
        if claims.get((cx, cz + 1), (None,))[0] != col:
            edges.append(((bx, bz + 16), (bx + 16, bz + 16)))
        if claims.get((cx - 1, cz), (None,))[0] != col:
            edges.append(((bx, bz), (bx, bz + 16)))
        if claims.get((cx + 1, cz), (None,))[0] != col:
            edges.append(((bx + 16, bz), (bx + 16, bz + 16)))
        for (a, c) in edges:
            od.line([scr(a[0], a[1], my), scr(c[0], c[1], my)], fill=col + (255,), width=3)
    img = Image.alpha_composite(img, over)
    return img


def card_integrations(b):
    w = world()
    claims = team_claims(w)
    x0, z0, n = 368, 200, 64
    iso = iso_terrain(w, x0, z0, n, claims, tile=10)
    ox, oz = 340, 170
    flat = w.image(ox, oz, 140, 140).resize((420, 420), Image.NEAREST)
    flat = draw_claims(flat, claims, 3, (ox, oz), fill_alpha=0.42, border=3)
    d = ImageDraw.Draw(flat)
    d.rectangle([0, 0, flat.width - 1, flat.height - 1], outline=(255, 255, 255), width=3)
    extra = f'''
<img src="{data_uri(iso)}" style="position:absolute;left:24px;bottom:-30px;width:{int(iso.width * 0.78)}px;filter:drop-shadow(0 20px 30px rgba(0,0,0,.45))">
<span class="tag" style="left:60px;bottom:40px">BlueMap · 3D web map</span>
<div style="position:absolute;right:40px;top:60px;width:380px;height:380px;border-radius:14px;overflow:hidden;box-shadow:0 24px 60px rgba(0,0,0,.55);transform:rotate(2deg)">
  <img src="{data_uri(flat)}" style="width:100%;height:100%;image-rendering:pixelated;display:block"></div>
<div class="panel" style="right:150px;top:260px;padding:8px 14px;font-size:16px;transform:rotate(2deg)"><span class="sw" style="display:inline-block;background:#2fc4a0;vertical-align:-2px;margin-right:6px"></span><b>Aurora Collective</b> · 34 chunks</div>
<span class="tag" style="right:56px;top:460px">JourneyMap overlay</span>'''
    card(b, 'feature-integrations.png', 'plug', 'BlueMap &amp; JourneyMap',
         'Claims appear on BlueMap\'s 3D web map and in JourneyMap, where you can also claim chunks.',
         extra=extra, bg_css='background:radial-gradient(circle at 30% 0%,#22406a 0%,#121b28 60%,#0b1119 100%)', shade=False)


TRUST_LEVELS = [
    ('1', 'Access', '/accesstrust', 'Doors, buttons, levers, beds'),
    ('2', 'Container', '/containertrust', 'Chests, animals, villagers'),
    ('3', 'Build', '/trust', 'Break and place blocks'),
    ('4', 'Permission', '/permissiontrust', 'Manage the trust list'),
]

TRUST_CSS = '''<style>
.lv{display:flex;align-items:center;gap:12px;padding:9px 0;border-top:1px solid rgba(255,255,255,.07)}
.lv:first-of-type{border-top:0}
.lv .n{width:26px;height:26px;border-radius:7px;display:grid;place-items:center;font-size:14px;font-weight:800;background:rgba(79,209,165,.18);color:#6ff0c6;flex:none}
.lv b{display:block;font-size:18px;font-weight:700}
.lv small{display:block;font-size:14px;color:#9aa6b6;margin-top:2px}
.lv code{margin-left:auto;font-family:'DejaVu Sans Mono',monospace;font-size:14px;color:#ffd166;background:rgba(255,209,102,.1);padding:3px 8px;border-radius:6px}
</style>'''


def card_trust(b):
    w = world()
    claims = team_claims(w)
    ox, oz = 330, 165
    scale = 3
    bg = w.image(ox, oz, 320, 180).resize((960, 540), Image.NEAREST)
    bg = chunk_grid(bg, scale, (ox, oz), alpha=26)
    bg = draw_claims(bg, claims, scale, (ox, oz), fill_alpha=0.32, border=3)
    rows = ''.join(
        f'<div class="lv"><span class="n">{n}</span><div><b>{name}</b><small>{desc}</small></div><code>{cmd}</code></div>'
        for (n, name, cmd, desc) in TRUST_LEVELS)
    people = [('Halcyon', 'Permission', 4), ('Bramblecap', 'Build', 6), ('Tamsin', 'Container', 3), ('Rook', 'Access', 9)]
    plist = ''.join(
        f'<div class="row"><img src="{data_uri(head(seed).resize((24, 24), Image.NEAREST))}" '
        f'style="image-rendering:pixelated;border-radius:5px">{who}<span class="v al">{lvl}</span></div>'
        for (who, lvl, seed) in people)
    extra = TRUST_CSS + f'''
<div class="panel" style="right:34px;top:34px;width:420px">
  <h3>Trust levels</h3>{rows}
</div>
<div class="panel" style="left:34px;bottom:34px;width:300px">
  <h3>Trusted players</h3>{plist}
</div>
<div class="panel" style="right:34px;bottom:34px;width:420px;font-family:'DejaVu Sans Mono',monospace;font-size:15px;line-height:1.6">
  <div style="color:#9aa6b6">&gt; /trust Bramblecap</div>
  <div>Bramblecap now has <span style="color:#6ff0c6">Build</span> trust in the claims of Aurora Collective</div>
</div>'''
    card(b, 'feature-trust.png', 'key', 'Trust',
         'Let single players use your claims without making them allies.',
         bg_img=bg, extra=extra)


def mock_journeymap():
    """JourneyMap's fullscreen map with Claim Mode on, plus the right-click menu used when it is off."""
    w = world()
    claims = team_claims(w)
    ox, oz = 300, 120
    g = w.image(ox, oz, GW, GH)
    g = chunk_grid(g, 1, (ox, oz), alpha=40)
    g = draw_claims(g, claims, 1, (ox, oz), fill_alpha=0.25, border=1).convert('RGB')
    m = Mock(g)
    d = m.d
    # a generic fullscreen-map toolbar along the top; the last button is the Claim Mode toggle
    tx0 = GW // 2 - 4 * 19
    d.rectangle([tx0 - 4, 2, tx0 + 8 * 19, 21], fill=(14, 17, 22, 200))
    for i, k in enumerate(['grid', 'pin', 'compass', 'globe', 'users', 'gear', 'info']):
        dark_button(d, (tx0 + i * 19, 4, tx0 + i * 19 + 15, 19))
        gui_icon(d, tx0 + i * 19, 4, k)
    bx = tx0 + 7 * 19
    d.rectangle([bx - 1, 3, bx + 16, 20], fill=(47, 160, 128), outline=(255, 255, 255))
    d.line([(bx + 5, 6), (bx + 5, 17)], fill=(255, 255, 255))
    d.polygon([(bx + 6, 6), (bx + 13, 8), (bx + 6, 11)], fill=(255, 209, 102))
    d.line([(bx + 3, 17), (bx + 8, 17)], fill=(255, 255, 255))
    # its tooltip (the button's real tooltip text)
    tips = ['Claim Mode: On', 'Claim chunks straight from this map', 'Left click or drag: claim', 'Right click or drag: release',
            'Hold Shift: force-load / stop force-loading']
    tw = 196
    tx, ty = bx + 8 - tw // 2, 26
    d.rectangle([tx, ty, tx + tw, ty + 8 + 10 * len(tips)], fill=(16, 8, 24, 235), outline=(80, 0, 160))
    for i, t in enumerate(tips):
        m.text(tx + 5, ty + 4 + i * 10, t, fill=(255, 255, 255) if i == 0 else (190, 190, 200))
    # a drag in progress: the chunks covered so far are previewed in green (claim)
    # start just east of the team's main base, on free land in the left half of the view
    base = [c for c, (col, _) in claims.items() if col == AURORA and 60 <= c[0] * 16 - ox <= 220 and 70 <= c[1] * 16 - oz <= 190]
    cx, cz = max(base, key=lambda c: (c[0], -abs(c[1] * 16 - oz - 130)))
    drag = [(cx + 1 + i, cz + j) for i in range(3) for j in range(2)
            if (cx + 1 + i, cz + j) not in claims and w.is_land((cx + 1 + i) * 16 + 8, (cz + j) * 16 + 8)]
    for (x, z) in drag:
        x0, y0 = x * 16 - ox, z * 16 - oz
        d.rectangle([x0, y0, x0 + 15, y0 + 15], fill=(85, 255, 85, 90))
    for (x, z) in drag:
        x0, y0 = x * 16 - ox, z * 16 - oz
        for (nx, nz, line) in [(x, z - 1, [(x0, y0), (x0 + 15, y0)]), (x, z + 1, [(x0, y0 + 15), (x0 + 15, y0 + 15)]),
                               (x - 1, z, [(x0, y0), (x0, y0 + 15)]), (x + 1, z, [(x0 + 15, y0), (x0 + 15, y0 + 15)])]:
            if (nx, nz) not in drag:
                d.line(line, fill=(255, 255, 255, 235))
    lx, lz = max(drag, key=lambda c: (c[0] + c[1]))
    cur_x, cur_y = lx * 16 - ox + 10, lz * 16 - oz + 10
    arrow = ['X', 'XX', 'XWX', 'XWWX', 'XWWWX', 'XWWWWX', 'XWWWWWX', 'XWWWXXXX', 'XWXWX', 'XX XWX', '   XWX', '    XX']
    for j, row in enumerate(arrow):
        for i, ch in enumerate(row):
            if ch in 'XW':
                d.point((cur_x + i, cur_y + j), fill=(10, 10, 12) if ch == 'X' else (255, 255, 255))
    # legend: what each gesture does and the colour of its preview
    lg = [((85, 255, 85), 'Left drag', 'claim'), ((255, 85, 85), 'Right drag', 'release'),
          ((255, 170, 0), 'Shift + left', 'force-load'), ((170, 170, 170), 'Shift + right', 'stop force-loading')]
    gx0, gy0 = 6, GH - 8 - 12 * len(lg) - 14
    d.rectangle([gx0, gy0, gx0 + 168, GH - 6], fill=(14, 17, 22, 215), outline=(56, 62, 74))
    m.text(gx0 + 5, gy0 + 4, 'Claim Mode on', fill=(111, 240, 198))
    for i, (col, k, v) in enumerate(lg):
        y = gy0 + 18 + i * 12
        d.rectangle([gx0 + 5, y + 1, gx0 + 12, y + 8], fill=col, outline=(255, 255, 255))
        m.text(gx0 + 17, y, k, fill=(170, 178, 190))
        m.text(gx0 + 163, y, v, fill=(255, 255, 255), align='right')
    # inset: with Claim Mode off, right-click opens the map menu with a Pengu's Teams entry
    ix0, iy0 = GW - 186, GH - 104
    d.rectangle([ix0, iy0, GW - 6, GH - 6], fill=(14, 17, 22, 225), outline=(56, 62, 74))
    m.text(ix0 + 5, iy0 + 4, 'Claim Mode off: right-click', fill=(255, 209, 102))
    mx, my = ix0 + 6, iy0 + 20
    d.rectangle([mx, my, mx + 70, my + 13], fill=(58, 66, 80), outline=(16, 18, 22))
    m.text(mx + 4, my + 2, "Pengu's Teams", fill=(255, 255, 255))
    m.text(mx + 66, my + 2, '>', fill=(255, 255, 255), align='right')
    items = ['Claim Chunk', 'Release Chunk', 'Force-load Chunk', 'Stop Force-loading Chunk', 'Claims']
    sx0, sy0 = mx + 72, my
    d.rectangle([sx0, sy0, GW - 10, sy0 + 2 + 13 * len(items)], fill=(40, 45, 54), outline=(16, 18, 22))
    for i, t in enumerate(items):
        if i == 0:
            d.rectangle([sx0 + 1, sy0 + 1, GW - 11, sy0 + 13], fill=(58, 66, 80))
        m.text(sx0 + 4, sy0 + 2 + i * 13, t, fill=(255, 255, 255))
    img = m.finish()
    log(save_png(ribbon(img), 'feature-journeymap.png'))


COMMANDS_CSS = '''
body{padding:44px 48px}
header{display:flex;align-items:center;gap:22px}
header img{width:84px;height:84px}
h1{font-family:'Inter Display','Inter',sans-serif;font-size:44px;font-weight:800;letter-spacing:-1px}
h1 span{color:#6ff0c6}
header p{margin-top:6px;font-size:18px;color:#9aa6b6}
code{font-family:'DejaVu Sans Mono',monospace}
.grid{margin-top:30px;display:grid;grid-template-columns:1fr 1fr 1fr;gap:22px}
.box{background:#121a24;border:1px solid rgba(255,255,255,.1);border-radius:16px;padding:18px 20px}
.box.wide{grid-column:1 / -1}
.box h2{font-size:15px;letter-spacing:.08em;text-transform:uppercase;color:#8b97a8;font-weight:800;display:flex;justify-content:space-between;align-items:baseline}
.box h2 code{font-size:15px;letter-spacing:0;text-transform:none;color:#ffd166;font-weight:400}
.c{display:flex;flex-direction:column;padding:8px 0;border-top:1px solid rgba(255,255,255,.06)}
.box h2 + .c{margin-top:8px;border-top:0}
.c code{font-size:16px;color:#eef3f8}
.c code i{font-style:normal;color:#8fbcff}
.c .t{display:flex;align-items:baseline;gap:10px}
.c em{margin-left:auto;font-style:normal;font-family:'DejaVu Sans Mono',monospace;font-size:14px;color:#6ff0c6;background:rgba(79,209,165,.12);padding:1px 8px;border-radius:6px;white-space:nowrap}
.c small{font-size:14px;color:#9aa6b6;margin-top:2px}
.cols{display:grid;grid-template-columns:1fr 1fr;column-gap:36px}
'''


def _esc(t):
    return t.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')


def _cmd(cmd, desc, short=None):
    """One command line: literals in white, <arguments> and [optional parts] in blue, short form as a pill."""
    out, depth, angle = [], 0, False
    for ch in cmd:
        opens = ch == '[' or ch == '<'
        if opens and depth == 0 and not angle:
            out.append('<i>')
        if ch == '[':
            depth += 1
        elif ch == ']':
            depth -= 1
        elif ch == '<':
            angle = True
        elif ch == '>':
            angle = False
        out.append(_esc(ch))
        if ch in '>]' and depth == 0 and not angle:
            out.append('</i>')
    pill = f'<em>{short}</em>' if short else ''
    return f'<div class="c"><div class="t"><code>{"".join(out)}</code>{pill}</div><small>{_esc(desc)}</small></div>'


def build_commands(b):
    team = [('info [team]', 'show your team or another one'),
            ('list [parties|server_teams|players]', 'list teams'),
            ('msg <text>', 'write in team chat'),
            ('redirect_chat', 'send your normal chat to the team (toggle)'),
            ('party create [name]', 'start a party'),
            ('party join <team>', 'accept an invitation (decline <team> to refuse)'),
            ('party invite <players>', 'officers: invite players (kick <players>)'),
            ('party allies add <player>', 'officers: add an ally (remove; list for members)'),
            ('party leave', 'leave your party'),
            ('party settings <key> [value]', 'owner: show or change a setting'),
            ('party transfer_ownership <player>', 'owner: hand the party over')]
    claims = [('claim [radius]', 'claim where you stand, or around you (blocks)', '/claim'),
              ('unclaim [radius]', 'release claimed chunks', '/abandonclaim'),
              ('load [radius]', 'force-load your claimed chunks (unload to stop)', None),
              ('unclaim_all', 'release all claims (unload_all: all force-loads)', None),
              ('abandonallclaims confirm', 'release all claims, after a confirmation', '/abandonallclaims'),
              ('claimslist', 'claims and force-loads per dimension, with limits', '/claimslist'),
              ('info [x z [dimension]]', 'who owns a chunk', None),
              ('waypoint add <name> <pos>', 'add a waypoint; then [dimension [color [gui]]]', None)]
    trust = [('accesstrust <player>', 'doors, gates, buttons, levers, beds', '/accesstrust'),
             ('containertrust <player>', 'also chests, animals, villagers, item frames', '/containertrust'),
             ('trust <player>', 'also break and place blocks, buckets', '/trust'),
             ('permissiontrust <player>', 'also manage this list (grant up to Build)', '/permissiontrust'),
             ('untrust <player|all>', 'remove trust', '/untrust'),
             ('trustlist', 'who is trusted here', '/trustlist')]
    admin = [('team server create <name>', 'server teams (delete <team>, settings <team> <key> [value])'),
             ('team force-add <team> <players>', 'party membership (force-remove, force-disband <team>)'),
             ('team party settings_for <team> <key> [value]', 'change another party (transfer_ownership_for)'),
             ('team teamstage <player> add <stage>', 'team stages (remove <stage>, list)'),
             ('claims admin bypass_protection', 'ignore claim protection (toggle); /ignoreclaims'),
             ('claims admin extra_claim_chunks <player> get', 'bonus claims: set <n>, add <n> (extra_force_load_chunks)'),
             ('claims admin claim_as <team> [radius [anchor [dim]]]', 'claim for a team (unclaim_as)'),
             ('claims admin unclaim_dimension [dimension]', 'clear a dimension (unclaim_everything, unload_everything)'),
             ('claims admin view_loaded_chunks [dimension]', 'show loaded chunks on your map (reset to hide)'),
             ('claims admin open_claim_gui_as <team>', 'open the claim manager as a team'),
             ('claims unclaim_all <team>', 'also unload_all <team> and claimslist <team>')]
    body = f'''<header><img src="{data_uri(LOGO_SVG)}"><div><h1>Pengu's Teams <span>commands</span></h1>
<p>Everything lives under <code>/penguteams</code>. The short forms in green work while <code>short_commands</code> is on (the default).</p></div></header>
<div class="grid">
<div class="box"><h2>Teams <code>/penguteams team</code></h2>{''.join(_cmd(c, d) for c, d in team)}</div>
<div class="box"><h2>Claims <code>/penguteams claims</code></h2>{''.join(_cmd(c, d, s) for c, d, s in claims)}</div>
<div class="box"><h2>Trust <code>/penguteams claims</code></h2>{''.join(_cmd(c, d, s) for c, d, s in trust)}
<div class="c"><small>Acts on the claim you stand in, or on your own team outside claims. Owner, officers,
Permission-trusted players and operators may use it.</small></div>
<h2 style="margin-top:18px">Web panel <code>/penguteams web</code></h2>{_cmd('web', 'one-time login link for the web panel')}{_cmd('web logout', 'end all your web sessions')}</div>
<div class="box wide"><h2>Operators <code>permission level 2</code></h2><div class="cols">{''.join(_cmd(c, d) for c, d in admin)}</div></div>
</div>'''
    W = 1440
    pg = b.new_page(viewport={'width': W, 'height': 800})
    try:
        pg.set_content(page(body, COMMANDS_CSS, W, 4000), wait_until='load')
        H = int(math.ceil(pg.evaluate('document.querySelector(".grid").getBoundingClientRect().bottom'))) + 44
    finally:
        pg.close()
    img = render_html(b, page(body, COMMANDS_CSS, W, H), W, H)
    log(save_png(img.convert('RGB'), 'commands.png'))


# ---------------------------------------------------------------------------------------------
# in-game mock-ups (pixel style, clearly labelled as illustrations)
# ---------------------------------------------------------------------------------------------
GUI = 2           # image px per GUI px
GW, GH = 480, 270  # GUI size -> 960 x 540 images


class Mock:
    """Draw shapes at GUI resolution, then text at full resolution with the pixel font."""

    def __init__(self, base=None):
        self.g = base.copy() if base is not None else Image.new('RGB', (GW, GH), (0, 0, 0))
        self.d = ImageDraw.Draw(self.g, 'RGBA')
        self.texts = []
        self.pastes = []

    def text(self, x, y, s, fill=(255, 255, 255), shadow=True, align='left'):
        self.texts.append((x, y, s, fill, shadow, align))

    def paste_full(self, img, x, y):
        self.pastes.append((img, x, y))

    def finish(self):
        img = self.g.resize((GW * GUI, GH * GUI), Image.NEAREST).convert('RGBA')
        for (im, x, y) in self.pastes:
            img.alpha_composite(im.convert('RGBA'), (x * GUI, y * GUI))
        d = ImageDraw.Draw(img)
        font = pixel_font(16)
        for (x, y, s, fill, shadow, align) in self.texts:
            tw = text_width(s, font)
            px = x * GUI - (tw if align == 'right' else tw // 2 if align == 'center' else 0)
            mc_text(d, (px, y * GUI), s, fill=fill, font=font, shadow=shadow, scale=GUI)
        return img.convert('RGB')


def scene():
    """A blocky first-person-ish landscape at GUI resolution (sky, mountains, hills, trees, ground)."""
    rng = random.Random(8)
    img = Image.new('RGB', (GW, GH))
    d = ImageDraw.Draw(img)
    for y in range(GH):
        t = y / (GH * 0.55)
        d.line([(0, y), (GW, y)], fill=mix((92, 140, 238), (176, 208, 255), min(1, t)))
    # clouds
    for (cx, cy, w) in [(60, 26, 48), (210, 18, 64), (380, 34, 40)]:
        d.rectangle([cx, cy, cx + w, cy + 8], fill=(246, 249, 255))
        d.rectangle([cx + 8, cy - 6, cx + w - 12, cy], fill=(246, 249, 255))
    horizon = 132

    def ridge(top, step, amp, col, seed):
        r = random.Random(seed)
        h = top
        for x in range(0, GW, step):
            h = max(top - amp, min(top + amp, h + r.choice([-step, 0, 0, step]) // 2))
            d.rectangle([x, h, x + step - 1, horizon + 40], fill=col)
            if col[1] > 120:
                d.rectangle([x, h, x + step - 1, h + 1], fill=mix(col, (255, 255, 255), 0.25))

    ridge(84, 6, 26, (150, 166, 196), 1)
    ridge(104, 8, 16, (104, 150, 92), 2)
    ridge(118, 10, 10, (86, 140, 66), 3)
    # ground plane with perspective rows of grass blocks
    for i, y in enumerate(range(horizon, GH)):
        t = (y - horizon) / (GH - horizon)
        d.line([(0, y), (GW, y)], fill=mix((90, 146, 60), (110, 168, 72), t))
    rows = [horizon + int((GH - horizon) * (k / 9) ** 1.8) for k in range(1, 10)]
    for y in rows:
        d.line([(0, y), (GW, y)], fill=(76, 128, 52))
    for k in range(-24, 25):
        x_far = GW / 2 + k * 6
        x_near = GW / 2 + k * 60
        d.line([(x_far, horizon), (x_near, GH)], fill=(80, 134, 56))
    # a pond
    d.polygon([(300, 150), (380, 150), (420, 170), (290, 172)], fill=(62, 110, 214))
    d.line([(300, 150), (380, 150)], fill=(120, 170, 240))

    def tree(x, y, s):
        d.rectangle([x - s // 6, y - s, x + s // 6, y], fill=(104, 76, 46))
        d.rectangle([x - s // 2, y - s - s // 2, x + s // 2, y - s + s // 6], fill=(52, 112, 44))
        d.rectangle([x - s // 3, y - s - s // 2 - s // 4, x + s // 3, y - s - s // 2], fill=(60, 126, 50))

    for (x, y, s) in [(70, 150, 24), (120, 142, 14), (240, 140, 10), (440, 160, 30), (30, 200, 44)]:
        tree(x, y, s)
    # a little cabin
    d.rectangle([170, 132, 214, 156], fill=(156, 112, 70))
    d.polygon([(164, 132), (192, 116), (220, 132)], fill=(120, 66, 46))
    d.rectangle([186, 142, 196, 156], fill=(92, 62, 38))
    return img


def hud(m):
    """Crosshair, hearts and hotbar."""
    d = m.d
    cx, cy = GW // 2, GH // 2
    d.rectangle([cx - 4, cy, cx + 4, cy], fill=(255, 255, 255, 220))
    d.rectangle([cx, cy - 4, cx, cy + 4], fill=(255, 255, 255, 220))
    hx = GW // 2 - 91
    hy = GH - 23
    d.rectangle([hx, hy, hx + 181, hy + 21], fill=(20, 20, 20, 200), outline=(90, 90, 90))
    items = [(150, 150, 160), (120, 90, 60), (210, 50, 50), (240, 200, 80), (120, 160, 90), (90, 120, 200), None, None, (200, 200, 210)]
    for i in range(9):
        x = hx + 1 + i * 20
        d.rectangle([x, hy + 1, x + 19, hy + 20], outline=(60, 60, 60))
        if items[i]:
            d.rectangle([x + 5, hy + 5, x + 14, hy + 14], fill=items[i])
            d.rectangle([x + 5, hy + 5, x + 14, hy + 6], fill=mix(items[i], (255, 255, 255), 0.4))
    d.rectangle([hx, hy - 1, hx + 21, hy + 22], outline=(255, 255, 255))
    for i in range(10):
        x = hx + i * 8
        y = hy - 10
        full = i < 8
        c = (220, 40, 40) if full else (60, 20, 20)
        d.rectangle([x + 1, y, x + 2, y], fill=c)
        d.rectangle([x + 4, y, x + 5, y], fill=c)
        d.rectangle([x, y + 1, x + 6, y + 3], fill=c)
        d.rectangle([x + 1, y + 4, x + 5, y + 4], fill=c)
        d.rectangle([x + 2, y + 5, x + 4, y + 5], fill=c)
        d.point((x + 3, y + 6), fill=c)


def mock_minimap():
    w = world()
    claims = team_claims(w)
    m = Mock(scene())
    hud(m)
    px, pz = 24 * 16 + 9, 14 * 16 + 5
    size = 84
    x0, y0 = GW - size - 8, 8
    mm = w.image(px - size // 2, pz - size // 2, size, size)
    mm = draw_claims(mm.resize((size * 2, size * 2), Image.NEAREST), claims, 2, (px - size // 2, pz - size // 2), fill_alpha=0.32, border=2)
    d = m.d
    d.rectangle([x0 - 2, y0 - 2, x0 + size + 1, y0 + size + 1], fill=(16, 18, 22))
    d.rectangle([x0 - 1, y0 - 1, x0 + size, y0 + size], outline=(200, 205, 212))
    full = Image.new('RGBA', (size * 2, size * 2))
    full.paste(mm, (0, 0))
    fd = ImageDraw.Draw(full)
    c = size
    fd.polygon([(c, c - 10), (c + 7, c + 8), (c, c + 3), (c - 7, c + 8)], fill=(255, 255, 255), outline=(10, 10, 14))
    # waypoints at the edge
    for (wx, wy, col) in [(150, 30, (79, 209, 165)), (8, 120, (255, 209, 102))]:
        fd.polygon([(wx, wy - 6), (wx + 6, wy), (wx, wy + 6), (wx - 6, wy)], fill=col, outline=(10, 10, 14))
    # other players
    fd.rectangle([110, 120, 121, 131], fill=(255, 255, 255))
    full.paste(head(5).resize((10, 10), Image.NEAREST), (111, 121))
    m.paste_full(full, x0, y0)
    d.rectangle([x0 + size // 2 - 5, y0 - 6, x0 + size // 2 + 5, y0 + 4], fill=(16, 18, 22))
    m.text(x0 + size // 2, y0 - 6, 'N', align='center')
    ty = y0 + size + 4
    for (s, col) in [('Aurora Collective', AURORA), ('393, 71, 229', (255, 255, 255)), ('Forest', (220, 230, 210)), ('Day 42  14:20', (255, 255, 255))]:
        m.text(GW - 8, ty, s, fill=col, align='right')
        ty += 10
    img = m.finish()
    log(save_png(ribbon(img), 'ingame-minimap.png'))


def gui_icon(d, x, y, kind, col=(230, 234, 240)):
    if kind == 'grid':
        for i in range(3):
            for j in range(3):
                d.rectangle([x + 2 + i * 4, y + 2 + j * 4, x + 4 + i * 4, y + 4 + j * 4], fill=col if (i + j) % 2 == 0 else (79, 209, 165))
    elif kind == 'pin':
        d.polygon([(x + 7, y + 13), (x + 3, y + 7), (x + 3, y + 4), (x + 5, y + 2), (x + 9, y + 2), (x + 11, y + 4), (x + 11, y + 7)], fill=(239, 94, 106))
        d.rectangle([x + 6, y + 5, x + 8, y + 6], fill=(255, 255, 255))
    elif kind == 'gear':
        d.ellipse([x + 3, y + 3, x + 11, y + 11], outline=col, width=2)
        for (a, b2) in [(7, 1), (7, 13), (1, 7), (13, 7)]:
            d.rectangle([x + a - 1, y + b2 - 1, x + a, y + b2], fill=col)
    elif kind == 'info':
        d.ellipse([x + 2, y + 2, x + 12, y + 12], outline=col)
        d.rectangle([x + 7, y + 6, x + 7, y + 10], fill=col)
        d.point((x + 7, y + 4), fill=col)
    elif kind == 'users':
        d.rectangle([x + 3, y + 3, x + 6, y + 6], fill=col)
        d.rectangle([x + 2, y + 8, x + 7, y + 12], fill=col)
        d.rectangle([x + 9, y + 4, x + 11, y + 6], fill=(150, 160, 175))
        d.rectangle([x + 8, y + 8, x + 12, y + 12], fill=(150, 160, 175))
    elif kind == 'map':
        d.polygon([(x + 2, y + 4), (x + 5, y + 3), (x + 9, y + 4), (x + 12, y + 3), (x + 12, y + 11), (x + 9, y + 12),
                   (x + 5, y + 11), (x + 2, y + 12)], fill=(222, 206, 150))
        d.line([(x + 5, y + 3), (x + 5, y + 11)], fill=(150, 130, 90))
        d.line([(x + 9, y + 4), (x + 9, y + 12)], fill=(150, 130, 90))
        d.rectangle([x + 6, y + 6, x + 8, y + 8], fill=(79, 209, 165))
    elif kind == 'compass':
        d.ellipse([x + 2, y + 2, x + 12, y + 12], outline=col)
        d.polygon([(x + 7, y + 3), (x + 9, y + 7), (x + 7, y + 7)], fill=(239, 94, 106))
        d.polygon([(x + 7, y + 11), (x + 5, y + 7), (x + 7, y + 7)], fill=col)
    elif kind == 'globe':
        d.ellipse([x + 2, y + 2, x + 12, y + 12], fill=(64, 112, 214), outline=col)
        d.rectangle([x + 4, y + 5, x + 7, y + 8], fill=(98, 170, 70))
        d.rectangle([x + 8, y + 8, x + 10, y + 10], fill=(98, 170, 70))
    elif kind == 'cancel':
        d.line([(x + 3, y + 3), (x + 11, y + 11)], fill=(239, 94, 106), width=2)
        d.line([(x + 3, y + 11), (x + 11, y + 3)], fill=(239, 94, 106), width=2)
    elif kind == 'list':
        for i in range(3):
            d.rectangle([x + 3, y + 3 + i * 3, x + 4, y + 4 + i * 3], fill=(79, 209, 165))
            d.rectangle([x + 6, y + 3 + i * 3, x + 11, y + 4 + i * 3], fill=col)
    elif kind == 'bin':
        d.rectangle([x + 3, y + 3, x + 11, y + 4], fill=col)
        d.rectangle([x + 4, y + 5, x + 10, y + 12], outline=col)
        d.line([(x + 7, y + 6), (x + 7, y + 11)], fill=col)
    elif kind == 'lock':
        d.rectangle([x + 3, y + 7, x + 11, y + 12], fill=(255, 209, 102))
        d.arc([x + 4, y + 2, x + 10, y + 10], 180, 360, fill=col)
        d.line([(x + 4, y + 6), (x + 4, y + 7)], fill=col)
        d.line([(x + 10, y + 6), (x + 10, y + 7)], fill=col)
    elif kind == 'rect':
        d.rectangle([x + 3, y + 3, x + 11, y + 11], outline=col)
        d.rectangle([x + 5, y + 5, x + 9, y + 9], fill=(79, 209, 165))
    elif kind == 'flag':
        d.line([(x + 4, y + 2), (x + 4, y + 12)], fill=col)
        d.polygon([(x + 5, y + 2), (x + 12, y + 4), (x + 5, y + 7)], fill=(79, 209, 165))
        d.rectangle([x + 2, y + 12, x + 6, y + 12], fill=col)


def dark_button(d, box, hover=False):
    x0, y0, x1, y1 = box
    face = (58, 66, 80) if hover else (40, 45, 54)
    d.rectangle(box, fill=face, outline=(16, 18, 22))
    d.line([(x0 + 1, y0 + 1), (x1 - 1, y0 + 1)], fill=mix(face, (255, 255, 255), 0.18))


def mock_worldmap():
    w = world()
    claims = team_claims(w)
    ox, oz = 250, 110
    g = w.image(ox, oz, GW, GH)
    g = chunk_grid(g.resize((GW * 1, GH * 1)), 1, (ox, oz), alpha=0)
    g = draw_claims(g, claims, 1, (ox, oz), fill_alpha=0.34, border=1).convert('RGB')
    m = Mock(g)
    d = m.d
    # button column on the left, as in the real map screen: claims, waypoints, controls, dimension and death
    # points at the top; ally map sync, minimap info order and settings at the bottom
    d.rectangle([0, 0, 19, GH], fill=(14, 17, 22, 215))
    for i, k in enumerate(['map', 'compass', 'info', 'globe', 'cancel']):
        dark_button(d, (2, 2 + i * 18, 17, 17 + i * 18), hover=(i == 0))
        gui_icon(d, 2, 2 + i * 18, k)
    for i, k in enumerate(['users', 'list', 'gear']):
        y = GH - 54 + i * 18
        dark_button(d, (2, y, 17, y + 15))
        gui_icon(d, 2, y, k)
    # markers
    full = Image.new('RGBA', (GW * GUI, GH * GUI))
    map_markers(full, GUI, (ox, oz),
                players=[(24 * 16 + 9, 14 * 16 + 5, 'Kestrel', penguin_head()), (37 * 16, 22 * 16, 'Saffron', head(5)),
                         (13 * 16 + 6, 22 * 16 + 4, 'Ottoline', head(7))],
                waypoints=[(30 * 16 + 4, 19 * 16, 'Home', (79, 209, 165)), (39 * 16, 8 * 16, 'Lighthouse', (255, 209, 102)),
                           (19 * 16, 12 * 16, 'Nether portal', (180, 120, 255))])
    m.paste_full(full, 0, 0)
    # hover tooltip over a claim
    tx, ty = 300, 150
    d.rectangle([tx, ty, tx + 112, ty + 34], fill=(16, 8, 24, 235), outline=(80, 0, 160))
    d.rectangle([tx + 1, ty + 1, tx + 111, ty + 33], outline=(44, 0, 96))
    m.text(tx + 5, ty + 4, 'Moss & Stone', fill=MOSS)
    m.text(tx + 5, ty + 14, 'Claimed 12 days ago', fill=(190, 190, 200))
    m.text(tx + 5, ty + 23, 'Force-loaded', fill=(255, 209, 102))
    # bottom info
    d.rectangle([20, GH - 14, 218, GH], fill=(14, 17, 22, 200))
    m.text(26, GH - 12, 'X 412  Z 236  Forest  Region 0, 0', fill=(220, 226, 235))
    img = m.finish()
    log(save_png(ribbon(img, where='br'), 'ingame-worldmap.png'))


def mock_claims():
    """The claim manager: a square map of the chunks around the player, header icons above, usage below."""
    w = world()
    claims = team_claims(w)
    n = 13
    bx, bz = base_center(claims)
    pcx, pcz = bx // 16, bz // 16
    ox, oz = (pcx - n // 2) * 16, (pcz - n // 2) * 16
    gx, gy = (GW - n * 16) // 2, 30
    back = w.image(ox - gx, oz - gy, GW, GH).filter(ImageFilter.GaussianBlur(2))
    back = Image.blend(back, Image.new('RGB', back.size, (8, 10, 14)), 0.72)
    m = Mock(back)
    d = m.d
    grid = w.image(ox, oz, n * 16, n * 16)
    sel = None
    for r in range(2, 6):
        for (dx, dz) in [(r, 0), (r, 1), (0, r), (-r - 1, 0), (r, -1), (1, r), (-1, -r - 1)]:
            cand = {(pcx + dx + i, pcz + dz + j) for i in range(2) for j in range(2)}
            if all(c not in claims and w.is_land(c[0] * 16 + 8, c[1] * 16 + 8) for c in cand):
                sel = cand
                break
        if sel:
            break
    grid = draw_claims(grid, claims, 1, (ox, oz), fill_alpha=0.4, border=1)
    grid = chunk_grid(grid, 1, (ox, oz), alpha=60)
    # dialog frame: header (16 px), map, footer (14 px)
    x0, x1 = gx - 1, gx + n * 16
    hy0, fy1 = gy - 17, gy + n * 16 + 15
    d.rectangle([x0 - 1, hy0 - 1, x1 + 1, fy1 + 1], fill=(16, 18, 22), outline=(8, 9, 12))
    d.rectangle([x0, hy0, x1, gy - 2], fill=(40, 45, 54))
    d.rectangle([x0, gy + n * 16 + 1, x1, fy1], fill=(40, 45, 54))
    m.g.paste(grid.convert('RGB'), (gx, gy))
    for (k, bx0) in [('bin', x0 + 2), ('lock', x0 + 18)]:
        gui_icon(d, bx0 - 1, hy0 + 1, k)
    for (k, bx0) in [('rect', x1 - 48), ('info', x1 - 32), ('cancel', x1 - 16)]:
        gui_icon(d, bx0, hy0 + 1, k)
    m.text(x0 + 4, gy + n * 16 + 4, 'Claimed:', fill=(255, 255, 255))
    m.text(x0 + 46, gy + n * 16 + 4, '42 / 500', fill=(85, 255, 85))
    m.text(x1 - 3, gy + n * 16 + 4, '6 / 25', fill=(85, 255, 85), align='right')
    m.text(x1 - 36, gy + n * 16 + 4, 'Force-loaded:', fill=(255, 255, 255), align='right')
    # selection being dragged (white preview)
    sx0 = gx + (min(c[0] for c in sel) * 16 - ox)
    sy0 = gy + (min(c[1] for c in sel) * 16 - oz)
    sx1 = gx + ((max(c[0] for c in sel) + 1) * 16 - ox) - 1
    sy1 = gy + ((max(c[1] for c in sel) + 1) * 16 - oz) - 1
    d.rectangle([sx0, sy0, sx1, sy1], fill=(255, 255, 255, 60), outline=(255, 255, 255))
    # player
    ppx, ppy = gx + (bx - ox), gy + (bz - oz)
    d.rectangle([ppx - 5, ppy - 5, ppx + 4, ppy + 4], fill=(255, 255, 255))
    m.g.paste(penguin_head(8), (ppx - 4, ppy - 4))
    # cursor
    cx, cy = sx1 - 2, sy1 - 2
    arrow = ['X', 'XX', 'XWX', 'XWWX', 'XWWWX', 'XWWWWX', 'XWWWWWX', 'XWWWXXXX', 'XWXWX', 'XX XWX', '   XWX', '    XX']
    for j, row in enumerate(arrow):
        for i, ch in enumerate(row):
            if ch == 'X':
                d.point((cx + i, cy + j), fill=(10, 10, 12))
            elif ch == 'W':
                d.point((cx + i, cy + j), fill=(255, 255, 255))
    # window buttons in the top-left corner: world map, client settings, server settings
    for i, k in enumerate(['map', 'gear', 'gear']):
        dark_button(d, (2, 2 + i * 18, 17, 17 + i * 18))
        gui_icon(d, 2, 2 + i * 18, k, col=(200, 140, 255) if i == 2 else (230, 234, 240))
    # the help screen's mouse controls, as a note beside the dialog
    hx = 8
    hy = gy + 40
    d.rectangle([hx - 4, hy - 6, x0 - 10, hy + 62], fill=(14, 17, 22, 200), outline=(56, 62, 74))
    for i, (k, v) in enumerate([('Left-drag', 'claim'), ('Right-drag', 'release'), ('Shift+left', 'force-load'),
                                ('Shift+right', 'stop loading')]):
        m.text(hx, hy + i * 14, k, fill=(170, 178, 190))
        m.text(x0 - 14, hy + i * 14, v, fill=(255, 255, 255), align='right')
    img = m.finish()
    log(save_png(ribbon(img, where='tr'), 'ingame-claims.png'))


def mock_team():
    back = scene().filter(ImageFilter.GaussianBlur(1.5))
    back = Image.blend(back, Image.new('RGB', back.size, (8, 10, 14)), 0.62)
    m = Mock(back)
    d = m.d
    px0, py0, px1, py1 = 70, 30, 410, 246
    d.rectangle([px0, py0, px1, py1], fill=(24, 28, 35, 240), outline=(8, 9, 12))
    d.rectangle([px0 + 1, py0 + 1, px1 - 1, py1 - 1], outline=(56, 62, 74))
    d.rectangle([px0 + 1, py0 + 1, px1 - 1, py0 + 22], fill=(32, 37, 46))
    d.rectangle([px0 + 1, py0 + 22, px1 - 1, py0 + 23], fill=AURORA)
    d.rectangle([px0 + 8, py0 + 7, px0 + 16, py0 + 15], fill=AURORA, outline=(8, 9, 12))
    m.text(px0 + 22, py0 + 7, 'Aurora Collective', fill=(255, 255, 255))
    m.text(px1 - 8, py0 + 7, 'Party  -  4 members', fill=(150, 160, 175), align='right')
    rows = [(penguin_head(8), 'Kestrel', 'Owner', (255, 209, 102), True), (head(2), 'Pip', 'Officer', (106, 200, 255), True),
            (head(3), 'Juniper', 'Member', (170, 230, 190), True), (head(9), 'Marlowe', 'Member', (170, 230, 190), False),
            (head(12), 'Quill', 'Invited', (160, 160, 170), False)]
    lx0, lx1 = px0 + 8, px0 + 222
    m.text(lx0, py0 + 30, 'Members', fill=(150, 160, 175))
    y = py0 + 42
    for i, (face, name, rank, col, online) in enumerate(rows):
        d.rectangle([lx0, y, lx1, y + 17], fill=(36, 41, 50) if i % 2 == 0 else (30, 34, 42))
        if i == 1:
            d.rectangle([lx0, y, lx1, y + 17], outline=(96, 110, 130))
        m.g.paste(face, (lx0 + 4, y + 4))
        d.rectangle([lx0 + 14, y + 10, lx0 + 16, y + 12], fill=(80, 220, 120) if online else (110, 110, 120))
        m.text(lx0 + 22, y + 4, name, fill=(255, 255, 255) if rank != 'Invited' else (160, 160, 170))
        m.text(lx1 - 6, y + 4, rank, fill=col, align='right')
        y += 19
    m.text(lx0, y + 6, 'Allies', fill=(150, 160, 175))
    y += 18
    for (col, s) in [(WOLVES, 'Iron Wolves'), ((120, 200, 120), 'Saffron'), ((120, 200, 120), 'Wren')]:
        d.rectangle([lx0, y + 2, lx0 + 6, y + 8], fill=col, outline=(8, 9, 12))
        m.text(lx0 + 11, y + 1, s, fill=(225, 230, 238))
        y += 11
    bx0, bx1 = px0 + 234, px1 - 8
    for i, s in enumerate(['Invite...', 'Allies...', 'Settings', 'Team Chat', 'Promote', 'Leave Party']):
        dark_button(d, (bx0, py0 + 30 + i * 22, bx1, py0 + 47 + i * 22), hover=(i == 0))
        m.text((bx0 + bx1) // 2, py0 + 34 + i * 22, s, align='center',
               fill=(255, 140, 140) if s.startswith('Leave') else (255, 255, 255))
    m.text(bx0, py1 - 22, 'Lives', fill=(150, 160, 175))
    for i in range(5):
        x = bx0 + 30 + i * 10
        c = (220, 40, 40) if i < 3 else (70, 30, 34)
        d.rectangle([x + 1, py1 - 21, x + 2, py1 - 21], fill=c)
        d.rectangle([x + 4, py1 - 21, x + 5, py1 - 21], fill=c)
        d.rectangle([x, py1 - 20, x + 6, py1 - 18], fill=c)
        d.rectangle([x + 1, py1 - 17, x + 5, py1 - 17], fill=c)
        d.rectangle([x + 2, py1 - 16, x + 4, py1 - 16], fill=c)
        d.point((x + 3, py1 - 15), fill=c)
    img = m.finish()
    log(save_png(ribbon(img), 'ingame-team.png'))


# ---------------------------------------------------------------------------------------------
# animated demo (illustration)
# ---------------------------------------------------------------------------------------------
def build_demo_gif():
    w = world()
    rng = random.Random(12)
    scale = 3
    VW, VH = 240, 135
    ox, oz = 350, 170
    base_map = chunk_grid(w.image(ox, oz, VW, VH).resize((VW * scale, VH * scale), Image.NEAREST), scale, (ox, oz), alpha=30)
    font_big = ImageFont.truetype('/usr/share/fonts/opentype/inter/Inter-Bold.otf', 22) if os.path.exists(
        '/usr/share/fonts/opentype/inter/Inter-Bold.otf') else pixel_font(16)
    pfont = pixel_font(16)

    def chunk_at(bx, bz):
        return bx // 16, bz // 16

    def scr(bx, bz):
        return (bx - ox) * scale, (bz - oz) * scale

    claims = {}
    # neighbours that are already there
    for c in w.land_chunks(23, 12, 7, rng):
        claims[c] = (WOLVES, False)
    player = (466, 228)
    cursor = [player[0] + 30, player[1] - 40]
    frames, durs = [], []
    waypoint = None
    step_names = ['Drag to claim chunks', 'Force-load a farm', 'Allies claim next door', 'Drop a waypoint']

    def frame(step, ms, sel=None, flash=None, drop=None):
        img = draw_claims(base_map, claims, scale, (ox, oz), fill_alpha=0.36, border=3)
        layer = Image.new('RGBA', img.size, (0, 0, 0, 0))
        d = ImageDraw.Draw(layer)
        if flash:
            for c in flash:
                x, y = scr(c[0] * 16, c[1] * 16)
                d.rectangle([x, y, x + 16 * scale - 1, y + 16 * scale - 1], fill=(255, 255, 255, 110))
        if sel:
            (a, b2) = sel
            x0, y0 = scr(min(a[0], b2[0]) * 16, min(a[1], b2[1]) * 16)
            x1, y1 = scr((max(a[0], b2[0]) + 1) * 16, (max(a[1], b2[1]) + 1) * 16)
            d.rectangle([x0, y0, x1 - 1, y1 - 1], fill=(255, 255, 255, 46), outline=(255, 255, 255), width=3)
            n = (abs(a[0] - b2[0]) + 1) * (abs(a[1] - b2[1]) + 1)
            label = '%d x %d' % (abs(a[0] - b2[0]) + 1, abs(a[1] - b2[1]) + 1)
            mc_text(d, (x1 + 6, y0 - 4), label, font=pfont)
        img = Image.alpha_composite(img, layer)
        d = ImageDraw.Draw(img)
        if waypoint or drop is not None:
            wx, wy = scr(*(waypoint or (472, 214)))
            off = drop if drop is not None else 0
            wy -= off
            d.line([(wx, wy), (wx, wy + off)], fill=(79, 209, 165, 120), width=2)
            r = 11
            d.polygon([(wx, wy - r - 2), (wx + r + 2, wy), (wx, wy + r + 2), (wx - r - 2, wy)], fill=(12, 16, 22))
            d.polygon([(wx, wy - r), (wx + r, wy), (wx, wy + r), (wx - r, wy)], fill=(79, 209, 165))
            if drop is None or drop == 0:
                mc_text(d, (wx + 16, wy - 9), 'Home', font=pfont)
        x, y = scr(*player)
        d.rectangle([x - 12, y - 12, x + 11, y + 11], fill=(255, 255, 255))
        img.paste(penguin_head(8).resize((20, 20), Image.NEAREST), (x - 10, y - 10))
        # cursor
        cx, cy = scr(*cursor)
        d.polygon([(cx, cy), (cx, cy + 22), (cx + 6, cy + 17), (cx + 11, cy + 27), (cx + 15, cy + 25), (cx + 10, cy + 15), (cx + 17, cy + 15)],
                  fill=(255, 255, 255), outline=(10, 12, 16))
        # caption bar
        d.rectangle([0, img.height - 46, img.width, img.height], fill=(10, 14, 20, 225))
        d.text((18, img.height - 36), '%d  %s' % (step + 1, step_names[step]), font=font_big, fill=(255, 255, 255))
        for i in range(4):
            cx2 = img.width - 110 + i * 22
            d.ellipse([cx2, img.height - 28, cx2 + 10, img.height - 18], fill=(79, 209, 165) if i <= step else (70, 80, 92))
        img = ribbon(img.convert('RGB'))
        frames.append(img)
        durs.append(ms)

    def move_to(step, tx, tz, n=8, sel_from=None):
        sx, sz = cursor
        for i in range(1, n + 1):
            t = i / n
            t = t * t * (3 - 2 * t)
            cursor[0], cursor[1] = sx + (tx - sx) * t, sz + (tz - sz) * t
            sel = (sel_from, chunk_at(int(cursor[0]), int(cursor[1]))) if sel_from else None
            frame(step, 70, sel=sel)

    # 1. claim
    frame(0, 900)
    start = (448, 200)
    move_to(0, *start)
    a = chunk_at(*start)
    move_to(0, 503, 262, n=12, sel_from=a)
    b2 = chunk_at(503, 262)
    frame(0, 400, sel=(a, b2))
    new = [(x, z) for x in range(min(a[0], b2[0]), max(a[0], b2[0]) + 1) for z in range(min(a[1], b2[1]), max(a[1], b2[1]) + 1)]
    for c in new:
        claims[c] = (AURORA, False)
    frame(0, 120, flash=new)
    frame(0, 1100)
    # 2. force-load
    mid = sorted(new, key=lambda c: (c[0] - (a[0] + b2[0]) / 2) ** 2 + (c[1] - (a[1] + b2[1]) / 2) ** 2)
    t0 = mid[0]
    t1 = (t0[0], t0[1] + 1) if (t0[0], t0[1] + 1) in new else (t0[0], t0[1] - 1)
    target = (t0, t1)
    move_to(1, t0[0] * 16 + 8, t0[1] * 16 + 8)
    move_to(1, t1[0] * 16 + 8, t1[1] * 16 + 8, n=5, sel_from=t0)
    for c in target:
        claims[c] = (AURORA, True)
    frame(1, 120, flash=list(target))
    frame(1, 1100)
    # 3. allies
    move_to(2, start[0] * 16 + 20, start[1] * 16 + 20, n=6)
    start = min(((x, z) for x in range(30, 36) for z in range(11, 17) if (x, z) not in claims and w.is_land(x * 16 + 8, z * 16 + 8)),
                key=lambda c: (c[0] - 34) ** 2 + (c[1] - 14) ** 2)
    ally = [c for c in w.land_chunks(start[0], start[1], 8, random.Random(5), taken=claims)]
    for c in ally:
        claims[c] = (MOSS, False)
        frame(2, 110, flash=[c])
    frame(2, 1000)
    # 4. waypoint
    move_to(3, 472, 214, n=6)
    for off in (60, 40, 22, 8, 0):
        frame(3, 70, drop=off)
    waypoint = (472, 214)
    frame(3, 2400)
    path = save_gif(frames, 'demo.gif', durs)
    log(path)


def main():
    os.makedirs(IMAGES, exist_ok=True)
    with browser() as b:
        build_logo(b)
        build_banner(b)
        card_teams(b)
        card_claims(b)
        card_trust(b)
        card_maps(b)
        card_waypoints(b)
        card_web(b)
        card_integrations(b)
        build_commands(b)
    mock_journeymap()
    mock_minimap()
    mock_worldmap()
    mock_claims()
    mock_team()
    build_demo_gif()


if __name__ == '__main__':
    only = sys.argv[1:]
    if only:
        g = globals()
        with browser() as b:
            for name in only:
                fn = g[name]
                fn(b) if fn.__code__.co_argcount else fn()
    else:
        main()
