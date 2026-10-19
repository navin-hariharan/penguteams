#!/usr/bin/env python3
"""Stand-alone mock of the Pengu's Teams web panel backend (Python 3 stdlib only).

Serves src/main/resources/web/ and implements every endpoint of docs/WEB_API.md with
in-memory demo data, so the single page app can be developed and tested without Minecraft.

    python3 tools/web_mock.py [--port 8095] [--host 127.0.0.1] [--no-bluemap] [--no-sse] [--quiet]

Log in by opening  http://localhost:8095/auth?token=<player name>
(e.g. Kestrel = op & party owner, Pip = officer, Marlowe = member, Quill = solo player, "dev" = Kestrel,
Halcyon = solo player with Permission (manager) trust in the Aurora Collective's claims).
Background threads move players, post team chat and emit SSE events.
"""
import argparse, json, math, os, queue, random, re, secrets, struct, sys, threading, time, uuid, zlib
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler
from urllib.parse import urlparse, parse_qs, unquote

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WEB = os.path.join(ROOT, 'src', 'main', 'resources', 'web')
NS = uuid.UUID('6f1b7a52-0d6e-4c3a-9a51-2a8e3c1d0f00')
NIL = '00000000-0000-0000-0000-000000000000'
LOCK = threading.RLock()
ARGS = None


def now():
    return int(time.time() * 1000)


def uid(s):
    return str(uuid.uuid5(NS, s))


# ---------------------------------------------------------------------------
# Demo data
# ---------------------------------------------------------------------------
PRIVACY = ['allies', 'private', 'public']
PROP_DEFS = [
    # id, type, default, extra
    ('penguteams:display_name', 'string', '', {}),
    ('penguteams:description', 'string', '', {}),
    ('penguteams:color', 'color', '#808080', {}),
    ('penguteams:free_to_join', 'boolean', False, {}),
    ('penguteams:max_msg_history_size', 'int', 500, {'min': 0, 'max': 10000}),
    ('penguteams:allow_fake_players', 'boolean', True, {}),
    ('penguteams:allow_named_fake_players', 'string_list', [], {}),
    ('penguteams:allow_fake_players_by_id', 'boolean', True, {}),
    ('penguteams:entity_interact_mode', 'privacy_mode', 'allies', {'options': PRIVACY}),
    ('penguteams:nonliving_entity_attack_mode', 'privacy_mode', 'allies', {'options': PRIVACY}),
    ('penguteams:allow_explosions', 'boolean', False, {}),
    ('penguteams:allow_mob_griefing', 'boolean', False, {}),
    ('penguteams:claim_visibility', 'privacy_mode', 'public', {'options': PRIVACY}),
    ('penguteams:location_mode', 'privacy_mode', 'allies', {'options': PRIVACY}),
    ('penguteams:allow_pvp', 'boolean', True, {}),
    ('penguteams:block_edit_mode', 'privacy_mode', 'allies', {'options': PRIVACY}),
    ('penguteams:block_interact_mode', 'privacy_mode', 'allies', {'options': PRIVACY}),
    # two mock-only properties so the double and enum editors get exercised
    ('penguteams:mock_border_style', 'enum', 'solid', {'options': ['solid', 'dashed', 'hidden']}),
    ('penguteams:mock_spawn_protection', 'double', 1.5, {'min': 0, 'max': 16}),
]
PLAYER_PROPS = {'penguteams:display_name', 'penguteams:description', 'penguteams:color'} | {p[0] for p in PROP_DEFS if p[0].startswith('penguteams:')}

PLAYERS = {}   # uuid -> {uuid,name,online,op,extraClaims,extraForceLoads,dim,x,y,z}
TEAMS = {}     # id -> team dict
CLAIMS = {}    # (dim,x,z) -> {team, forceLoaded, claimedAt, forceLoadExpiry}
MESSAGES = {}  # team id -> list
SESSIONS = {}  # token -> {player, csrf}
SUBSCRIBERS = []
TILE_CACHE = {}

DIMS = [
    {'id': 'minecraft:overworld', 'name': 'Overworld', 'bluemapMap': 'world'},
    {'id': 'minecraft:the_nether', 'name': 'The Nether', 'bluemapMap': 'world_the_nether'},
    {'id': 'minecraft:the_end', 'name': 'The End', 'bluemapMap': None},
]


def new_team(tid, ttype, name, color, desc='', owner=None, members=None, free=False):
    props = {}
    for pid, ptype, default, _ in PROP_DEFS:
        if ttype == 'player' and pid not in PLAYER_PROPS:
            continue
        props[pid] = json.loads(json.dumps(default))
    props['penguteams:display_name'] = name
    props['penguteams:description'] = desc
    props['penguteams:color'] = color
    if 'penguteams:free_to_join' in props:
        props['penguteams:free_to_join'] = free
    t = {'id': tid, 'type': ttype, 'owner': owner, 'members': dict(members or {}), 'allies': set(), 'invited': set(),
         'props': props, 'created': now() - random.randint(5, 90) * 86400000, 'lastActive': now() - random.randint(0, 72) * 3600000,
         'lives': None, 'trusted': {}}
    TEAMS[tid] = t
    MESSAGES.setdefault(tid, [])
    return t


def tname(t):
    return t['props'].get('penguteams:display_name') or '?'


def tcolor(t):
    return t['props'].get('penguteams:color') or '#808080'


def short_name(t):
    return re.sub(r'[^A-Za-z0-9_]', '_', tname(t)) + '#' + t['id'][:8]


def seed_data():
    rnd = random.Random(42)
    names = [('Kestrel', True, True), ('Pip', True, False), ('Marlowe', False, False), ('Juniper', True, False),
             ('Ottoline', True, False), ('Brask', False, False), ('Fenwick', True, False), ('Saffron', True, False),
             ('Tamsin', False, False), ('Quill', True, False), ('Rook', False, False), ('Wren', True, False),
             ('Halcyon', False, False), ('Lumen_Forge', False, False), ('xX_Ember_Xx', True, False), ('Bramblecap', False, False)]
    for n, online, op in names:
        u = uid('player:' + n)
        PLAYERS[u] = {'uuid': u, 'name': n, 'online': online, 'op': op, 'extraClaims': 0, 'extraForceLoads': 0,
                      'dim': 'minecraft:overworld', 'x': 0.0, 'y': 70.0, 'z': 0.0, 'lastSeen': now() - rnd.randint(0, 9) * 86400000}
        new_team(u, 'player', n, '#%06x' % rnd.randint(0x404040, 0xe0e0e0), owner=u, members={u: 'owner'})
    P = {p['name']: p['uuid'] for p in PLAYERS.values()}

    aur = new_team(uid('party:aurora'), 'party', 'Aurora Collective', '#2fc4a0', 'Builders of the northern lights base. New friends welcome – ask Pip!',
                   owner=P['Kestrel'], members={P['Kestrel']: 'owner', P['Pip']: 'officer', P['Marlowe']: 'member', P['Juniper']: 'member'})
    aur['props']['penguteams:allow_named_fake_players'] = ['[Create]', 'Deployer_Bot']
    aur['props']['penguteams:allow_explosions'] = False
    aur['lives'] = {'enabled': True, 'remaining': 3, 'max': 5}
    wolves = new_team(uid('party:wolves'), 'party', 'Iron Wolves', '#e8505b', 'Redstone and raids.', owner=P['Ottoline'],
                      members={P['Ottoline']: 'owner', P['Brask']: 'officer', P['Fenwick']: 'member', P['Lumen_Forge']: 'member'})
    moss = new_team(uid('party:moss'), 'party', 'Moss & Stone', '#f2c94c', 'Farmers, gardeners and the occasional castle.', owner=P['Saffron'],
                    members={P['Saffron']: 'owner', P['Tamsin']: 'member'}, free=True)
    spawn = new_team(uid('server:spawn'), 'server', 'Spawn', '#38b6e8', 'Protected spawn area.')
    market = new_team(uid('server:market'), 'server', 'Market', '#8c63e8', 'Trading district.')
    aur['allies'] = {P['Wren'], P['Saffron'], P['Brask']}
    moss['allies'] = {P['Kestrel'], P['Pip']}
    aur['invited'] = {P['Quill']}
    wolves['invited'] = {P['Kestrel'], P['Quill']}
    TEAMS[P['Halcyon']]['props']['penguteams:claim_visibility'] = 'private'
    # per-player trust: uuid -> {'name', 'level'}
    for n, lvl in (('Halcyon', 'manager'), ('Bramblecap', 'build'), ('Tamsin', 'container'), ('Rook', 'access')):
        aur['trusted'][P[n]] = {'name': n, 'level': lvl}
    wolves['trusted'][P['Kestrel']] = {'name': 'Kestrel', 'level': 'container'}

    def blob(team, dim, cx, cz, n, loaded=0):
        cells = {(cx, cz)}
        frontier = [(cx, cz)]
        while len(cells) < n:
            x, z = rnd.choice(frontier)
            dx, dz = rnd.choice([(1, 0), (-1, 0), (0, 1), (0, -1)])
            c = (x + dx, z + dz)
            if c not in cells and (dim, c[0], c[1]) not in CLAIMS:
                cells.add(c)
                frontier.append(c)
        cl = list(cells)
        rnd.shuffle(cl)
        for i, (x, z) in enumerate(cl):
            CLAIMS[(dim, x, z)] = {'team': team['id'], 'forceLoaded': i < loaded, 'claimedAt': now() - rnd.randint(1, 60) * 86400000 - rnd.randint(0, 86400000),
                                   'forceLoadExpiry': (now() + rnd.randint(2, 48) * 3600000) if (i < loaded and i % 3 == 0) else 0}

    ow, ne = 'minecraft:overworld', 'minecraft:the_nether'
    for x in range(-3, 4):
        for z in range(-3, 4):
            CLAIMS[(ow, x, z)] = {'team': spawn['id'], 'forceLoaded': abs(x) <= 1 and abs(z) <= 1, 'claimedAt': now() - 90 * 86400000, 'forceLoadExpiry': 0}
    blob(market, ow, 6, 2, 10)
    blob(aur, ow, 14, -9, 62, loaded=6)
    blob(aur, ne, 2, -2, 12, loaded=2)
    blob(wolves, ow, -18, 13, 44, loaded=4)
    blob(wolves, ne, -6, 5, 10)
    blob(moss, ow, 26, 18, 30, loaded=1)
    blob(TEAMS[P['Quill']], ow, -9, -20, 6)
    blob(TEAMS[P['Halcyon']], ow, 40, -30, 5)
    blob(TEAMS[P['Wren']], ow, 20, -2, 4)

    for p in PLAYERS.values():
        p['x'] = rnd.uniform(-400, 500)
        p['z'] = rnd.uniform(-300, 400)
    PLAYERS[P['Kestrel']].update(x=226.0, z=-139.0)
    PLAYERS[P['Juniper']].update(dim=ne, x=40.0, z=-30.0)

    lines = [('Pip', 'Morning! Anyone up for the ocean monument tonight?'), ('Marlowe', 'Count me in, I just finished the guardian farm schematic'),
             ('Kestrel', 'Sounds good. I force-loaded the iron farm chunks so it keeps running'), ('Juniper', 'Nether hub is lit, portals are linked :)'),
             ('Pip', 'Wren asked to join as a friend, I added them'), ('Marlowe', 'Who keeps stealing the shulker boxes from the storage room?'),
             ('Kestrel', 'Not me! Check the logs'), ('Juniper', 'Heading out, see you later')]
    base = now() - 26 * 3600000
    for i, (n, text) in enumerate(lines):
        MESSAGES[aur['id']].append({'sender': P[n], 'senderName': n, 'date': base + i * 1700000 + (20 * 3600000 if i >= 5 else 0), 'text': text})
    MESSAGES[wolves['id']].append({'sender': P['Ottoline'], 'senderName': 'Ottoline', 'date': now() - 3600000, 'text': 'Raid at dusk.'})


# ---------------------------------------------------------------------------
# Model helpers
# ---------------------------------------------------------------------------
RANK_POWER = {'owner': 100, 'officer': 75, 'member': 50, 'ally': 25, 'invited': 10, 'none': 0, 'enemy': -10}


def party_of(pu):
    for t in TEAMS.values():
        if t['type'] == 'party' and pu in t['members']:
            return t
    return None


def team_of(pu):
    return party_of(pu) or TEAMS.get(pu)


def rank_in(t, pu):
    if pu in t['members']:
        return t['members'][pu]
    if pu in t['allies']:
        return 'ally'
    if pu in t['invited']:
        return 'invited'
    return 'none'


def find_player(s):
    s = (s or '').strip()
    if s in PLAYERS:
        return PLAYERS[s]
    for p in PLAYERS.values():
        if p['name'].lower() == s.lower():
            return p
    return None


def team_claims(t):
    c = [v for v in CLAIMS.values() if v['team'] == t['id']]
    return len(c), sum(1 for v in c if v['forceLoaded'])


def team_limits(t):
    members = list(t['members']) or []
    if t['type'] == 'server':
        return -1, -1
    extra_c = sum(PLAYERS[m]['extraClaims'] for m in members if m in PLAYERS)
    extra_f = sum(PLAYERS[m]['extraForceLoads'] for m in members if m in PLAYERS)
    return 80 + 20 * max(0, len(members) - 1) + extra_c, 12 + 4 * max(0, len(members) - 1) + extra_f


def player_dto(p):
    t = team_of(p['uuid'])
    return {'uuid': p['uuid'], 'name': p['name'], 'online': p['online'], 'teamId': t['id'], 'teamName': tname(t), 'teamColor': tcolor(t)}


def team_ref(t):
    return {'id': t['id'], 'name': tname(t), 'color': tcolor(t), 'type': t['type'], 'memberCount': len(t['members'])}


def person(u):
    p = PLAYERS.get(u)
    return {'uuid': u, 'name': p['name'] if p else u[:8], 'online': bool(p and p['online'])}


def team_dto(t, viewer, admin):
    my = rank_in(t, viewer)
    can_edit = RANK_POWER[my] >= 75 or admin
    props = []
    for pid, ptype, default, extra in PROP_DEFS:
        if pid not in t['props']:
            continue
        d = {'id': pid, 'type': ptype, 'value': t['props'][pid], 'default': default, 'editable': can_edit}
        d.update(extra)
        props.append(d)
    claimed, loaded = team_claims(t)
    mc, mf = team_limits(t)
    return {'id': t['id'], 'shortName': short_name(t), 'type': t['type'], 'name': tname(t), 'description': t['props'].get('penguteams:description', ''),
            'color': tcolor(t), 'freeToJoin': bool(t['props'].get('penguteams:free_to_join', False)), 'owner': t['owner'] or NIL, 'myRank': my,
            'members': [dict(person(u), rank=r) for u, r in t['members'].items()],
            'allies': [person(u) for u in t['allies']], 'invited': [person(u) for u in t['invited']],
            'properties': props,
            'claims': {'claimed': claimed, 'forceLoaded': loaded, 'maxClaims': mc, 'maxForceLoads': mf},
            'lives': t['lives'] or {'enabled': False, 'remaining': 0, 'max': 0}}


def relation(t, viewer):
    vt = team_of(viewer)
    if t['id'] == vt['id']:
        return 'own'
    if viewer in t['allies'] or any(m in vt['allies'] for m in t['members']):
        return 'ally'
    return 'other'


def visible(t, viewer, admin):
    if admin:
        return True
    mode = t['props'].get('penguteams:claim_visibility', 'public')
    rel = relation(t, viewer)
    return mode == 'public' or rel == 'own' or (mode == 'allies' and rel == 'ally')


def broadcast(event, data):
    msg = 'event: %s\ndata: %s\n\n' % (event, json.dumps(data))
    for q in list(SUBSCRIBERS):
        q.put(msg)


# ---------------------------------------------------------------------------
# Trust (same rules as dev.penguteams.claims.ClaimActions)
# ---------------------------------------------------------------------------
TRUST_LEVELS = ['access', 'container', 'build', 'manager']
TRUST_LABEL = {'access': 'Access', 'container': 'Container', 'build': 'Build', 'manager': 'Permission'}
TRUST_LIMIT = {}  # session token -> [timestamps] (30 changes per minute, like the server)


def trust_authority(t, viewer, admin):
    if admin or RANK_POWER[rank_in(t, viewer)] >= 75:
        return 'full'
    return 'manager' if t['trusted'].get(viewer, {}).get('level') == 'manager' else 'none'


def can_grant(auth, level):
    return auth == 'full' or (auth == 'manager' and level != 'manager')


def can_view_trust(t, viewer, admin):
    return admin or RANK_POWER[rank_in(t, viewer)] >= 50 or viewer in t['trusted']


def trust_team_info(t, viewer, admin):
    auth = trust_authority(t, viewer, admin)
    d = team_ref(t)
    d.update(myTrust=t['trusted'].get(viewer, {}).get('level'), canManage=auth != 'none', canGrantManager=can_grant(auth, 'manager'))
    return d


def trust_dto(t, viewer, admin):
    auth = trust_authority(t, viewer, admin)
    rows = []
    for u, e in t['trusted'].items():
        p = PLAYERS.get(u)
        rows.append({'uuid': u, 'name': p['name'] if p else e['name'], 'online': bool(p and p['online']), 'level': e['level'],
                     'editable': can_grant(auth, e['level'])})
    rows.sort(key=lambda r: (-TRUST_LEVELS.index(r['level']), r['name'].lower()))
    return {'team': trust_team_info(t, viewer, admin), 'trusted': rows,
            'levels': [{'id': l, 'name': TRUST_LABEL[l], 'grantable': can_grant(auth, l)} for l in TRUST_LEVELS]}


def trust_rate_ok(token):
    q = [x for x in TRUST_LIMIT.get(token, []) if now() - x < 60000]
    q.append(now())
    TRUST_LIMIT[token] = q[-60:]
    return len(q) <= 30


# ---------------------------------------------------------------------------
# Terrain tiles (value noise → RGBA PNG, 1 px per block)
# ---------------------------------------------------------------------------
def _h(ix, iz, seed):
    n = (ix * 374761393 + iz * 668265263 + seed * 2147483647) & 0xffffffff
    n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
    return ((n ^ (n >> 16)) & 0xffff) / 65535.0


def _grid(x0, z0, size, step, cell, seed):
    """Value noise sampled on a size×size grid starting at block (x0,z0) with `step` blocks spacing."""
    out = []
    lat = {}
    def L(ix, iz):
        k = (ix, iz)
        v = lat.get(k)
        if v is None:
            v = lat[k] = _h(ix, iz, seed)
        return v
    for j in range(size):
        z = (z0 + j * step) / cell
        iz = math.floor(z); fz = z - iz; fz = fz * fz * (3 - 2 * fz)
        row = []
        for i in range(size):
            x = (x0 + i * step) / cell
            ix = math.floor(x); fx = x - ix; fx = fx * fx * (3 - 2 * fx)
            a = L(ix, iz); b = L(ix + 1, iz); c = L(ix, iz + 1); d = L(ix + 1, iz + 1)
            row.append(a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz)
        out.append(row)
    return out


def png(width, height, rows):
    raw = b''.join(b'\x00' + r for r in rows)
    def chunk(tag, data):
        return struct.pack('>I', len(data)) + tag + data + struct.pack('>I', zlib.crc32(tag + data) & 0xffffffff)
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 6, 0, 0, 0)) +
            chunk(b'IDAT', zlib.compress(raw, 6)) + chunk(b'IEND', b''))


def render_tile(dim, rx, rz):
    lim = {'minecraft:overworld': 3, 'minecraft:the_nether': 1, 'minecraft:the_end': 1}.get(dim)
    if lim is None or abs(rx) > lim or abs(rz) > lim:
        return None
    S = 2           # blocks per sample
    N = 512 // S
    x0, z0 = rx * 512, rz * 512
    seed = {'minecraft:overworld': 1, 'minecraft:the_nether': 7, 'minecraft:the_end': 13}[dim]
    o1 = _grid(x0, z0, N, S, 220, seed); o2 = _grid(x0, z0, N, S, 70, seed + 1); o3 = _grid(x0, z0, N, S, 18, seed + 2)
    moist = _grid(x0, z0, N, S, 300, seed + 5)
    radius = {'minecraft:overworld': 1650, 'minecraft:the_nether': 700, 'minecraft:the_end': 600}[dim]
    edge = _grid(x0, z0, N, S, 90, seed + 9)
    rows = []
    prev_h = None
    for j in range(N):
        line = bytearray()
        hs = []
        bz = z0 + j * S
        for i in range(N):
            bx = x0 + i * S
            hgt = o1[j][i] * 0.62 + o2[j][i] * 0.28 + o3[j][i] * 0.10
            hs.append(hgt)
            dist = math.hypot(bx, bz)
            if dist > radius + (edge[j][i] - 0.5) * 380:
                line += b'\x00\x00\x00\x00'
                continue
            west = hs[i - 1] if i else hgt
            north = prev_h[i] if prev_h else hgt
            shade = 1.0 + (hgt - west) * 9 + (hgt - north) * 9
            jit = (_h(bx, bz, seed + 3) - 0.5) * 0.08
            m = moist[j][i]
            if dim == 'minecraft:overworld':
                if hgt < 0.40:
                    deep = (0.40 - hgt) / 0.40
                    c = (40 - 20 * deep, 92 - 40 * deep, 168 - 50 * deep); shade = 1.0
                elif hgt < 0.425:
                    c = (219, 206, 150)
                elif hgt < 0.66:
                    if m > 0.55:
                        c = (52, 110, 48) if _h(bx // 3, bz // 3, 77) > 0.35 else (70, 130, 60)
                    elif m < 0.27:
                        c = (196, 184, 120)
                    else:
                        c = (98, 150, 70)
                elif hgt < 0.75:
                    c = (112, 118, 104)
                else:
                    c = (232, 236, 240)
            elif dim == 'minecraft:the_nether':
                if hgt < 0.38:
                    c = (214, 96, 24); shade = 1.0 + (_h(bx, bz, 5) - 0.5) * 0.3
                elif m > 0.62:
                    c = (150, 30, 40)
                elif m < 0.3:
                    c = (34, 110, 104)
                else:
                    c = (112, 48, 46)
            else:
                if hgt < 0.47:
                    line += b'\x00\x00\x00\x00'
                    continue
                c = (222, 222, 160)
            f = max(0.55, min(1.35, shade + jit))
            r, g, b = (max(0, min(255, int(v * f))) for v in c)
            line += bytes((r, g, b, 255))
        prev_h = hs
        full = bytes(b for k in range(0, len(line), 4) for b in line[k:k + 4] * S)
        for _ in range(S):
            rows.append(full)
    return png(512, 512, rows)


def get_tile(dim, rx, rz):
    key = (dim, rx, rz)
    with LOCK:
        if key in TILE_CACHE:
            return TILE_CACHE[key]
    data = render_tile(dim, rx, rz)
    with LOCK:
        TILE_CACHE[key] = data
    return data


# ---------------------------------------------------------------------------
# HTTP handler
# ---------------------------------------------------------------------------
MIME = {'.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8',
        '.svg': 'image/svg+xml', '.png': 'image/png', '.ico': 'image/x-icon', '.json': 'application/json', '.woff2': 'font/woff2'}


class Fail(Exception):
    def __init__(self, status, msg):
        super().__init__(msg)
        self.status, self.msg = status, msg


def refuse(msg, **extra):
    d = {'ok': False, 'message': msg}
    d.update(extra)
    return d


class Handler(BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    server_version = 'PenguTeamsWebMock/1.0'

    def log_message(self, fmt, *a):
        if not ARGS.quiet:
            sys.stderr.write('[mock] %s %s\n' % (self.address_string(), fmt % a))

    # -- plumbing ---------------------------------------------------------
    def send(self, status, body, ctype='application/json', headers=None):
        if isinstance(body, (dict, list)):
            body = json.dumps(body).encode()
        elif isinstance(body, str):
            body = body.encode()
        self.send_response(status)
        self.send_header('Content-Type', ctype)
        self.send_header('Content-Length', str(len(body)))
        self.send_header('Cache-Control', 'no-store' if ctype == 'application/json' else 'no-cache')
        for k, v in (headers or {}).items():
            self.send_header(k, v)
        self.end_headers()
        if self.command != 'HEAD':
            self.wfile.write(body)

    def session(self):
        ck = self.headers.get('Cookie', '')
        m = re.search(r'(?:^|;\s*)pengu_session=([^;]+)', ck)
        return SESSIONS.get(m.group(1)) if m else None

    def do_HEAD(self):
        self.do_GET()

    def do_GET(self):
        self.route('GET')

    def do_POST(self):
        self.route('POST')

    def route(self, method):
        u = urlparse(self.path)
        path, qs = u.path, {k: v[0] for k, v in parse_qs(u.query).items()}
        try:
            if path == '/auth':
                return self.auth(qs.get('token', ''))
            if path.startswith('/bluemap-mock'):
                return self.send(200, BLUEMAP_PAGE, 'text/html; charset=utf-8')
            if not path.startswith('/api/'):
                return self.static(path)
            if path == '/api/events' and ARGS.no_sse:
                raise Fail(404, 'not found')
            sess = self.session()
            if not sess:
                raise Fail(401, 'unauthorized')
            body = {}
            if method == 'POST':
                if self.headers.get('X-Pengu-CSRF') != sess['csrf']:
                    raise Fail(403, 'invalid csrf token')
                n = int(self.headers.get('Content-Length') or 0)
                raw = self.rfile.read(n) if n else b''
                try:
                    body = json.loads(raw or b'{}')
                except ValueError:
                    raise Fail(400, 'invalid json')
                if not isinstance(body, dict):
                    raise Fail(400, 'body must be an object')
            viewer = sess['player']
            admin = PLAYERS[viewer]['op']
            if path == '/api/events':
                return self.events()
            if path.startswith('/api/map/tile/'):
                return self.tile(path)
            with LOCK:
                res = self.api(method, path, qs, body, viewer, admin, sess)
            if isinstance(res, tuple):
                return self.send(*res)
            self.send(200, res)
        except Fail as f:
            self.send(f.status, {'error': f.msg})
        except (BrokenPipeError, ConnectionResetError):
            pass

    def static(self, path):
        rel = unquote(path).lstrip('/') or 'index.html'
        full = os.path.normpath(os.path.join(WEB, rel))
        if not full.startswith(WEB) or not os.path.isfile(full):
            raise Fail(404, 'not found')
        with open(full, 'rb') as f:
            data = f.read()
        self.send(200, data, MIME.get(os.path.splitext(full)[1], 'application/octet-stream'))

    def auth(self, token):
        p = find_player('Kestrel' if token == 'dev' else token)
        if not p:
            return self.send(403, '<!doctype html><meta charset=utf-8><title>Link expired</title><body style="font:16px system-ui;padding:40px">'
                                  '<h1>This login link is invalid or has expired</h1><p>Run <code>/penguteams web</code> in game to get a new one.</p>',
                             'text/html; charset=utf-8')
        tok = secrets.token_urlsafe(24)
        SESSIONS[tok] = {'player': p['uuid'], 'csrf': secrets.token_urlsafe(18)}
        self.send(302, b'', 'text/plain', {'Location': '/', 'Set-Cookie': 'pengu_session=%s; HttpOnly; SameSite=Lax; Path=/' % tok})

    def tile(self, path):
        m = re.match(r'^/api/map/tile/([a-z0-9_.-]+)~([a-z0-9_./-]+)/(-?\d+)/(-?\d+)\.png$', path)
        if not m:
            raise Fail(400, 'bad tile path')
        data = get_tile('%s:%s' % (m.group(1), m.group(2)), int(m.group(3)), int(m.group(4)))
        if data is None:
            raise Fail(404, 'no map data')
        self.send(200, data, 'image/png', {'Cache-Control': 'max-age=60'})

    def events(self):
        q = queue.Queue()
        SUBSCRIBERS.append(q)
        try:
            self.send_response(200)
            self.send_header('Content-Type', 'text/event-stream')
            self.send_header('Cache-Control', 'no-cache')
            self.send_header('Connection', 'keep-alive')
            self.end_headers()
            self.wfile.write(b': connected\n\n')
            self.wfile.flush()
            while True:
                try:
                    msg = q.get(timeout=15)
                except queue.Empty:
                    msg = ': ping\n\n'
                self.wfile.write(msg.encode())
                self.wfile.flush()
        except (BrokenPipeError, ConnectionResetError, OSError):
            pass
        finally:
            SUBSCRIBERS.remove(q)
            self.close_connection = True

    # -- API --------------------------------------------------------------
    def api(self, method, path, qs, body, viewer, admin, sess):
        vp = PLAYERS[viewer]
        G = method == 'GET'
        if G and path == '/api/session':
            host = self.headers.get('Host', 'localhost:%d' % ARGS.port)
            return {'player': {'uuid': viewer, 'name': vp['name']}, 'admin': admin, 'csrf': sess['csrf'],
                    'server': {'name': 'Northwind SMP', 'motd': 'A friendly survival server · season 4', 'version': '1.21.1'},
                    'bluemap': {'enabled': not ARGS.no_bluemap, 'url': '' if ARGS.no_bluemap else 'http://%s/bluemap-mock' % host},
                    'features': {'claims': True, 'forceLoad': True, 'teams': True}}
        if method == 'POST' and path == '/api/logout':
            for k in [k for k, v in SESSIONS.items() if v is sess]:
                del SESSIONS[k]
            return (200, {'ok': True}, 'application/json', {'Set-Cookie': 'pengu_session=; Max-Age=0; Path=/'})
        if G and path == '/api/state':
            t = team_of(viewer)
            claimed, loaded = team_claims(t)
            mc, mf = team_limits(t)
            return {'self': player_dto(vp), 'team': team_dto(t, viewer, admin),
                    'invites': [team_ref(x) for x in TEAMS.values() if viewer in x['invited']],
                    'limits': {'claims': {'used': claimed, 'max': mc}, 'forceLoads': {'used': loaded, 'max': mf}},
                    'settings': {'pvpMode': 'per_team', 'partyLimitMode': 'largest', 'maxPartySize': 8}}
        if G and path == '/api/players':
            return [player_dto(p) for p in PLAYERS.values()]
        if G and path == '/api/teams':
            return [team_ref(t) for t in TEAMS.values() if t['type'] != 'player' or admin]
        if G and path == '/api/dimensions':
            return DIMS
        if G and path == '/api/trust/teams':
            own = team_of(viewer)
            out = [dict(trust_team_info(own, viewer, admin), own=True)]
            for t in TEAMS.values():
                if t is not own and (admin or viewer in t['trusted']):
                    out.append(dict(trust_team_info(t, viewer, admin), own=False))
            return out
        if G and path == '/api/positions':
            dim = qs.get('dim', 'minecraft:overworld')
            out = []
            for p in PLAYERS.values():
                if not p['online'] or p['dim'] != dim:
                    continue
                t = team_of(p['uuid'])
                mode = t['props'].get('penguteams:location_mode', 'allies')
                rel = relation(t, viewer)
                if p['uuid'] == viewer or admin or mode == 'public' or rel == 'own' or (mode == 'allies' and rel == 'ally'):
                    out.append({'uuid': p['uuid'], 'name': p['name'], 'x': round(p['x'], 1), 'y': round(p['y'], 1), 'z': round(p['z'], 1)})
            return out
        if G and path == '/api/claims':
            return self.get_claims(qs, viewer, admin)
        if method == 'POST' and path == '/api/claims':
            return self.post_claims(body, viewer, admin)
        if method == 'POST' and path == '/api/party/create':
            if party_of(viewer):
                return refuse('You are already in a party – leave it first.')
            name = str(body.get('name', '')).strip()[:32]
            if not name:
                return refuse('A party needs a name.')
            col = body.get('color') if re.match(r'^#[0-9a-fA-F]{6}$', str(body.get('color', ''))) else '#4f7cf0'
            t = new_team(str(uuid.uuid4()), 'party', name, col.lower(), str(body.get('description', ''))[:200], owner=viewer, members={viewer: 'owner'})
            for c in CLAIMS.values():   # personal claims move to the new party, as in the mod
                if c['team'] == viewer:
                    c['team'] = t['id']
            for x in TEAMS.values():
                x['invited'].discard(viewer)
            broadcast('team', {'teamId': t['id']})
            return {'ok': True, 'teamId': t['id']}
        m = re.match(r'^/api/teams/([^/]+)(?:/(.+))?$', path)
        if m:
            return self.team_api(method, unquote(m.group(1)), m.group(2) or '', qs, body, viewer, admin, sess)
        if path.startswith('/api/admin/'):
            if not admin:
                raise Fail(403, 'forbidden')
            return self.admin_api(method, path[len('/api/admin/'):], body)
        raise Fail(404, 'unknown endpoint')

    def get_claims(self, qs, viewer, admin):
        try:
            dim = qs['dim']
            x1, z1, x2, z2 = (int(qs[k]) for k in ('x1', 'z1', 'x2', 'z2'))
        except (KeyError, ValueError):
            raise Fail(400, 'dim, x1, z1, x2, z2 are required')
        if x2 < x1 or z2 < z1 or x2 - x1 + 1 > 256 or z2 - z1 + 1 > 256:
            raise Fail(400, 'area too large (max 256×256 chunks)')
        chunks, teams = [], {}
        for (d, x, z), c in CLAIMS.items():
            if d != dim or not (x1 <= x <= x2 and z1 <= z <= z2):
                continue
            t = TEAMS.get(c['team'])
            if not t or not visible(t, viewer, admin):
                continue
            chunks.append({'x': x, 'z': z, 'team': t['id'], 'forceLoaded': c['forceLoaded'], 'claimedAt': c['claimedAt'], 'forceLoadExpiry': c['forceLoadExpiry']})
            teams[t['id']] = {'name': tname(t), 'color': tcolor(t), 'relation': relation(t, viewer), 'type': t['type']}
        return {'chunks': chunks, 'teams': teams}

    def post_claims(self, body, viewer, admin):
        dim, action, chunks = body.get('dim'), body.get('action'), body.get('chunks')
        if dim not in [d['id'] for d in DIMS] or action not in ('claim', 'unclaim', 'load', 'unload') or not isinstance(chunks, list):
            raise Fail(400, 'invalid claim request')
        if len(chunks) > 4096:
            raise Fail(400, 'too many chunks')
        if body.get('team') and not admin:
            raise Fail(403, 'team override is admin only')
        team = TEAMS.get(body.get('team')) if body.get('team') else team_of(viewer)
        if not team:
            return refuse('Unknown team.')
        mc, mf = team_limits(team)
        results, ok = [], 0
        for pair in chunks:
            try:
                x, z = int(pair[0]), int(pair[1])
            except (TypeError, ValueError, IndexError):
                raise Fail(400, 'chunks must be [[x,z],…]')
            key = (dim, x, z)
            c = CLAIMS.get(key)
            claimed, loaded = team_claims(team)
            res, msg = 'success', ''
            if action == 'claim':
                if c:
                    res, msg = ('penguteams.claims.claim_result.already_claimed', 'Already claimed by ' + tname(TEAMS[c['team']]))
                elif dim == 'minecraft:the_end' and abs(x) < 4 and abs(z) < 4:
                    res, msg = 'penguteams.claims.claim_result.dimension_forbidden', 'Claiming is not allowed around the End island'
                elif mc >= 0 and claimed >= mc:
                    res, msg = 'penguteams.claims.claim_result.not_enough_power', 'Not enough claim power'
                else:
                    CLAIMS[key] = {'team': team['id'], 'forceLoaded': False, 'claimedAt': now(), 'forceLoadExpiry': 0}
            elif not c:
                res, msg = 'penguteams.claims.claim_result.not_claimed', 'Chunk is not claimed'
            elif c['team'] != team['id'] and not admin:
                res, msg = 'penguteams.claims.claim_result.not_owner', 'You do not own this chunk'
            elif action == 'unclaim':
                del CLAIMS[key]
            elif action == 'load':
                if c['forceLoaded']:
                    res, msg = 'penguteams.claims.claim_result.already_loaded', 'Already force-loaded'
                elif mf >= 0 and loaded >= mf:
                    res, msg = 'penguteams.claims.claim_result.not_enough_power', 'Force-load limit reached'
                else:
                    c['forceLoaded'] = True
            elif action == 'unload':
                if not c['forceLoaded']:
                    res, msg = 'penguteams.claims.claim_result.not_loaded', 'Chunk is not force-loaded'
                else:
                    c['forceLoaded'] = False
                    c['forceLoadExpiry'] = 0
            ok += res == 'success'
            results.append({'x': x, 'z': z, 'result': res, 'message': msg or 'Done'})
        if ok:
            team['lastActive'] = now()
            broadcast('claims', {'dim': dim})
        return {'ok': True, 'results': results, 'summary': {'success': ok, 'failed': len(results) - ok}}

    def team_api(self, method, tid, sub, qs, body, viewer, admin, sess=None):
        t = TEAMS.get(tid)
        if not t:
            raise Fail(404, 'team not found')
        my = rank_in(t, viewer)
        pw = RANK_POWER[my]
        if method == 'GET' and sub == '':
            if t['type'] == 'player' and t['id'] != viewer and not admin:
                raise Fail(403, 'forbidden')
            return team_dto(t, viewer, admin)
        if sub in ('trust', 'trust/remove', 'trust/clear', 'claims/summary', 'claims/abandon-all'):
            return self.trust_api(method, t, sub, body, viewer, admin, sess)
        if method == 'GET' and sub == 'messages':
            if pw < 50 and not admin:
                raise Fail(403, 'members only')
            since = int(qs.get('since', '0') or 0)
            return [m for m in MESSAGES.get(t['id'], []) if m['date'] > since]
        if method != 'POST':
            raise Fail(405, 'method not allowed')
        if sub == 'messages':
            if pw < 50:
                raise Fail(403, 'members only')
            text = str(body.get('text', '')).strip()
            if not text:
                return refuse('Message is empty.')
            MESSAGES[t['id']].append({'sender': viewer, 'senderName': PLAYERS[viewer]['name'], 'date': now(), 'text': text[:256]})
            broadcast('chat', {'teamId': t['id']})
            return {'ok': True}
        if sub == 'properties':
            if pw < 75 and not admin:
                raise Fail(403, 'officers only')
            vals = body.get('values')
            if not isinstance(vals, dict):
                raise Fail(400, 'values must be an object')
            defs = {p[0]: p for p in PROP_DEFS}
            for k, v in vals.items():
                if k not in t['props']:
                    return refuse('Unknown property ' + k)
                ptype, extra = defs[k][1], defs[k][3]
                bad = ((ptype == 'boolean' and not isinstance(v, bool)) or (ptype in ('int', 'double') and (isinstance(v, bool) or not isinstance(v, (int, float)))) or
                       (ptype == 'int' and isinstance(v, float) and not v.is_integer()) or
                       (ptype in ('int', 'double') and (('min' in extra and v < extra['min']) or ('max' in extra and v > extra['max']))) or
                       (ptype == 'color' and not re.match(r'^#[0-9a-fA-F]{6}$', str(v))) or
                       (ptype in ('enum', 'privacy_mode') and v not in extra.get('options', [])) or
                       (ptype in ('string_list', 'string_set') and not (isinstance(v, list) and all(isinstance(s, str) for s in v))) or
                       (ptype == 'string' and not isinstance(v, str)))
                if bad:
                    return refuse('Invalid value for %s' % k)
            for k, v in vals.items():
                t['props'][k] = int(v) if defs[k][1] == 'int' else v
            broadcast('team', {'teamId': t['id']})
            return {'ok': True}
        if sub in ('join', 'decline', 'leave'):
            return self.membership(t, sub, viewer, my)
        target = find_player(str(body.get('player', '')))
        if sub in ('invite', 'kick', 'promote', 'demote', 'transfer', 'allies/add', 'allies/remove') and not target:
            return refuse('Unknown player "%s".' % body.get('player', ''))
        if t['type'] != 'party':
            return refuse('This only works for parties.')
        tu = target['uuid']
        tr = rank_in(t, tu)
        if sub == 'invite':
            if pw < 75:
                return refuse('Only officers can invite players.')
            if tr in ('owner', 'officer', 'member'):
                return refuse('%s is already a member.' % target['name'])
            if tu in t['invited']:
                return refuse('%s has already been invited.' % target['name'])
            t['invited'].add(tu)
        elif sub == 'kick':
            if pw < 75 or RANK_POWER[tr] >= pw or RANK_POWER[tr] < 50:
                return refuse('You cannot kick %s.' % target['name'])
            del t['members'][tu]
        elif sub in ('promote', 'demote', 'transfer'):
            if my != 'owner':
                return refuse('Only the owner can do that.')
            if sub == 'promote':
                if tr != 'member':
                    return refuse('%s is not a member.' % target['name'])
                t['members'][tu] = 'officer'
            elif sub == 'demote':
                if tr != 'officer':
                    return refuse('%s is not an officer.' % target['name'])
                t['members'][tu] = 'member'
            else:
                if RANK_POWER[tr] < 50 or tu == viewer:
                    return refuse('%s is not a member.' % target['name'])
                t['members'][viewer] = 'officer'
                t['members'][tu] = 'owner'
                t['owner'] = tu
        elif sub == 'allies/add':
            if pw < 75:
                return refuse('Only officers can manage allies.')
            if tu in t['members']:
                return refuse('%s is a member of this party.' % target['name'])
            if tu in t['allies']:
                return refuse('%s is already an ally.' % target['name'])
            t['allies'].add(tu)
        elif sub == 'allies/remove':
            if pw < 75:
                return refuse('Only officers can manage allies.')
            if tu not in t['allies']:
                return refuse('%s is not an ally.' % target['name'])
            t['allies'].discard(tu)
        else:
            raise Fail(404, 'unknown team action')
        t['lastActive'] = now()
        broadcast('team', {'teamId': t['id']})
        return {'ok': True}

    def trust_api(self, method, t, sub, body, viewer, admin, sess):
        if method == 'GET' and sub == 'trust':
            if not can_view_trust(t, viewer, admin):
                raise Fail(403, 'Only members, trusted players and operators can see who is trusted in the claims of %s' % tname(t))
            return trust_dto(t, viewer, admin)
        if method == 'GET' and sub == 'claims/summary':
            if RANK_POWER[rank_in(t, viewer)] < 50 and not admin:
                raise Fail(403, 'members only')
            claimed, loaded = team_claims(t)
            mc, mf = team_limits(t)
            dims = []
            for d in sorted({k[0] for k, c in CLAIMS.items() if c['team'] == t['id']}):
                cs = [c for k, c in CLAIMS.items() if k[0] == d and c['team'] == t['id']]
                dims.append({'id': d, 'name': next((x['name'] for x in DIMS if x['id'] == d), d), 'claimed': len(cs), 'forceLoaded': sum(1 for c in cs if c['forceLoaded'])})
            return {'claimed': claimed, 'forceLoaded': loaded, 'maxClaims': mc, 'maxForceLoads': mf, 'dimensions': dims, 'team': team_ref(t)}
        if method != 'POST':
            raise Fail(405, 'method not allowed')
        if sub == 'trust':
            level = str(body.get('level', '')).strip().lower()
            if level not in TRUST_LEVELS:
                raise Fail(400, 'level must be one of access, container, build, manager')
        if sess is not None and not trust_rate_ok(id(sess)):
            raise Fail(429, 'too many requests, slow down')
        if sub == 'claims/abandon-all':
            if RANK_POWER[rank_in(t, viewer)] < 50 and not admin:
                raise Fail(403, 'members only')
            keys = [k for k, c in CLAIMS.items() if c['team'] == t['id']]
            if not keys:
                return refuse('%s has no claims' % tname(t))
            for k in keys:
                del CLAIMS[k]
            broadcast('team', {'teamId': t['id']})
            for d in DIMS:
                broadcast('claims', {'dim': d['id']})
            return {'ok': True, 'message': 'Unclaimed %d chunks' % len(keys), 'count': len(keys)}
        auth = trust_authority(t, viewer, admin)
        if auth == 'none':
            return refuse("You can't manage trust in the claims of %s" % tname(t))
        res = None
        if sub == 'trust':
            if not can_grant(auth, level):
                return refuse('Only the team owner, officers and operators can give permission trust')
            target = find_player(str(body.get('player', ''))[:64])
            if not target:
                return refuse('Unknown player: %s' % body.get('player', ''))
            tu, name = target['uuid'], target['name']
            cur = t['trusted'].get(tu, {}).get('level')
            if tu == viewer:
                return refuse("You can't change your own trust")
            if RANK_POWER[rank_in(t, tu)] >= 50:
                return refuse("%s is a member of %s and doesn't need trust" % (name, tname(t)))
            if cur == level:
                return refuse('%s already has %s trust in the claims of %s' % (name, TRUST_LABEL[level], tname(t)))
            if cur and not can_grant(auth, cur):
                return refuse('%s has permission trust; only the team owner, officers and operators can change that' % name)
            t['trusted'][tu] = {'name': name, 'level': level}
            res = ('%s now has %s trust in the claims of %s' % (name, TRUST_LABEL[level], tname(t)) if not cur else
                   "%s's trust in the claims of %s changed from %s to %s" % (name, tname(t), TRUST_LABEL[cur], TRUST_LABEL[level]), 1)
        elif sub == 'trust/remove':
            arg = str(body.get('player', ''))[:64]
            tu = arg if arg in t['trusted'] else next((u for u, e in t['trusted'].items() if e['name'].lower() == arg.lower()), None)
            target = PLAYERS.get(tu) if tu else find_player(arg)
            if not tu and not target:
                return refuse('Unknown player: %s' % arg)
            name = target['name'] if target else t['trusted'][tu]['name']
            if not tu:
                return refuse("%s isn't trusted in the claims of %s" % (name, tname(t)))
            if not can_grant(auth, t['trusted'][tu]['level']):
                return refuse('%s has permission trust; only the team owner, officers and operators can change that' % name)
            del t['trusted'][tu]
            res = ('%s is no longer trusted in the claims of %s' % (name, tname(t)), 1)
        else:
            if not t['trusted']:
                return refuse('Nobody is trusted in the claims of %s' % tname(t))
            kept = [u for u, e in t['trusted'].items() if not can_grant(auth, e['level'])]
            n = len(t['trusted']) - len(kept)
            t['trusted'] = {u: e for u, e in t['trusted'].items() if u in kept}
            msg = 'Removed %d trusted players from the claims of %s' % (n, tname(t))
            if kept:
                msg += '\nKept %d players with permission trust; only the team owner, officers and operators can remove them' % len(kept)
            res = (msg, n)
        broadcast('trust', {'teamId': t['id']})
        return {'ok': True, 'message': res[0], 'count': res[1], 'trust': trust_dto(t, viewer, admin)}

    def membership(self, t, sub, viewer, my):
        if sub == 'decline':
            if viewer not in t['invited']:
                return refuse('You have no invitation from %s.' % tname(t))
            t['invited'].discard(viewer)
        elif sub == 'join':
            if party_of(viewer):
                return refuse('You are already in a party – leave it first.')
            if t['type'] != 'party' or (viewer not in t['invited'] and not t['props'].get('penguteams:free_to_join')):
                return refuse('You need an invitation to join %s.' % tname(t))
            if len(t['members']) >= 8:
                return refuse('%s is full.' % tname(t))
            t['invited'].discard(viewer)
            t['members'][viewer] = 'member'
            if t['trusted'].pop(viewer, None):  # members don't need trust (the mod drops it too)
                broadcast('trust', {'teamId': t['id']})
        else:
            if RANK_POWER[my] < 50 or t['type'] != 'party':
                return refuse('You are not a member of %s.' % tname(t))
            if my == 'owner' and len(t['members']) > 1:
                return refuse('Transfer ownership before leaving your party.')
            del t['members'][viewer]
            if not t['members']:
                for k in [k for k, c in CLAIMS.items() if c['team'] == t['id']]:
                    CLAIMS[k]['team'] = viewer  # the mod gives the claims back to the last player
                del TEAMS[t['id']]
                broadcast('claims', {'dim': 'minecraft:overworld'})
        broadcast('team', {'teamId': t['id']})
        return {'ok': True}

    def admin_api(self, method, sub, body):
        if method == 'GET' and sub == 'teams':
            out = []
            for t in TEAMS.values():
                c, f = team_claims(t)
                d = team_ref(t)
                d.update(claimed=c, forceLoaded=f, owner=t['owner'] or NIL, lastActive=t['lastActive'])
                out.append(d)
            return out
        if method == 'GET' and sub == 'config':
            return {'chunks': {'max_claimed_chunks': 80, 'max_force_loaded_chunks': 12, 'force_load_mode': 'default', 'disable_protection': False,
                               'claim_dimension_blacklist': ['minecraft:the_end'], 'party_limit_mode': 'largest', 'hard_team_claim_limit': 0,
                               'pvp_mode': 'per_team', 'ally_mode': 'default', 'max_idle_days_before_unclaim': 0.0, 'piston_protection': True},
                    'teams': {'disable_party_creation': False, 'max_party_size': 8, 'default_party_name_suffix': "'s Party", 'hide_offline_players': False},
                    'web': {'enabled': True, 'bind_address': '0.0.0.0', 'port': ARGS.port, 'public_url': '', 'token_ttl_minutes': 10, 'session_hours': 24,
                            'bluemap_url': '', 'allow_non_op_claim_editing': True, 'admin_permission_level': 2}}
        if method != 'POST':
            raise Fail(405, 'method not allowed')
        if sub == 'server-team':
            name = str(body.get('name', '')).strip()[:32]
            if not name:
                return refuse('A server team needs a name.')
            if any(tname(t).lower() == name.lower() for t in TEAMS.values() if t['type'] == 'server'):
                return refuse('A server team called %s already exists.' % name)
            col = body.get('color') if re.match(r'^#[0-9a-fA-F]{6}$', str(body.get('color', ''))) else '#38b6e8'
            t = new_team(str(uuid.uuid4()), 'server', name, col, str(body.get('description', ''))[:200])
            broadcast('team', {'teamId': t['id']})
            return {'ok': True, 'teamId': t['id']}
        m = re.match(r'^players/([^/]+)/limits$', sub)
        if m:
            p = PLAYERS.get(unquote(m.group(1)))
            if not p:
                raise Fail(404, 'player not found')
            try:
                p['extraClaims'], p['extraForceLoads'] = int(body.get('extraClaims', 0)), int(body.get('extraForceLoads', 0))
            except (TypeError, ValueError):
                raise Fail(400, 'numbers expected')
            broadcast('team', {'teamId': team_of(p['uuid'])['id']})
            return {'ok': True}
        m = re.match(r'^teams/([^/]+)/(delete|unclaim-all|unload-all)$', sub)
        if m:
            t = TEAMS.get(unquote(m.group(1)))
            if not t:
                raise Fail(404, 'team not found')
            act = m.group(2)
            if act == 'delete':
                if t['type'] == 'player':
                    return refuse('Player teams cannot be deleted.')
                for k in [k for k, c in CLAIMS.items() if c['team'] == t['id']]:
                    del CLAIMS[k]
                del TEAMS[t['id']]
            elif act == 'unclaim-all':
                for k in [k for k, c in CLAIMS.items() if c['team'] == t['id']]:
                    del CLAIMS[k]
            else:
                for c in CLAIMS.values():
                    if c['team'] == t['id']:
                        c['forceLoaded'] = False
            broadcast('team', {'teamId': t['id']})
            for d in DIMS:
                broadcast('claims', {'dim': d['id']})
            return {'ok': True}
        raise Fail(404, 'unknown admin endpoint')


BLUEMAP_PAGE = """<!doctype html><meta charset=utf-8><title>BlueMap (mock)</title>
<style>html,body{margin:0;height:100%;font:14px system-ui;color:#cfe;background:radial-gradient(circle at 30% 30%,#1d4a6b,#0a1a26)}
div{position:absolute;inset:0;display:grid;place-items:center;text-align:center}code{color:#7fd}</style>
<div><p><b style="font-size:22px">BlueMap live map (mock)</b><br>3D map would render here.<br><code id=h></code></p></div>
<script>function u(){document.getElementById('h').textContent=location.hash||'#world'}u();addEventListener('hashchange',u)</script>"""


# ---------------------------------------------------------------------------
# Background simulation
# ---------------------------------------------------------------------------
CHATTER = ['brb, grabbing more torches', 'Anyone seen my horse?', 'The wheat farm is ready for harvest', 'Creeper blew up part of the wall again…',
           'Trading hall has mending now!', 'Who wants to go to the end this weekend?', 'Don\'t forget to vote for the server today', 'gg',
           'I claimed the beach next to the lighthouse', 'Need 3 more blaze rods if anyone has spares']


def simulate():
    rnd = random.Random()
    tick = 0
    while True:
        time.sleep(2)
        tick += 1
        with LOCK:
            for p in PLAYERS.values():
                if p['online']:
                    p['x'] += rnd.uniform(-6, 6)
                    p['z'] += rnd.uniform(-6, 6)
            if tick % 12 == 0:
                aur = TEAMS.get(uid('party:aurora'))
                if aur:
                    speakers = [u for u in aur['members'] if PLAYERS[u]['online'] and PLAYERS[u]['name'] != 'Kestrel']
                    if speakers:
                        u = rnd.choice(speakers)
                        MESSAGES[aur['id']].append({'sender': u, 'senderName': PLAYERS[u]['name'], 'date': now(), 'text': rnd.choice(CHATTER)})
                        broadcast('chat', {'teamId': aur['id']})
            if tick % 45 == 0:
                cands = [p for p in PLAYERS.values() if p['name'] not in ('Kestrel', 'Pip', 'Marlowe', 'Quill')]
                p = rnd.choice(cands)
                p['online'] = not p['online']
                broadcast('players', {})


def main():
    global ARGS
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--host', default='127.0.0.1')
    ap.add_argument('--port', type=int, default=8095)
    ap.add_argument('--no-bluemap', action='store_true', help='report BlueMap as unavailable')
    ap.add_argument('--no-sse', action='store_true', help='make /api/events return 404 (tests the polling fallback)')
    ap.add_argument('--no-sim', action='store_true', help='disable background chat/movement simulation')
    ap.add_argument('--quiet', action='store_true')
    ARGS = ap.parse_args()
    seed_data()
    if not ARGS.no_sim:
        threading.Thread(target=simulate, daemon=True).start()
    srv = ThreadingHTTPServer((ARGS.host, ARGS.port), Handler)
    srv.daemon_threads = True
    print("Pengu's Teams web mock on http://%s:%d  –  log in: http://localhost:%d/auth?token=Kestrel" % (ARGS.host, ARGS.port, ARGS.port), flush=True)
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == '__main__':
    main()
