#!/usr/bin/env python3
"""Tests the web panel against tools/web_mock.py: the trust and claim-list endpoints over HTTP, and the
Trust page / claims summary in headless Chromium (when Playwright and a Chromium build are available).

    python3 tools/webtest/mock_test.py            # API + UI
    python3 tools/webtest/mock_test.py --no-ui    # API only

The mock implements the same rules as the mod (dev.penguteams.claims.ClaimActions); the server side uses that
shared class for both the commands and the panel, so these tests pin down the contract the frontend relies on.
"""
import argparse
import http.cookiejar
import json
import os
import socket
import subprocess
import sys
import time
import urllib.error
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
PASSED = 0
FAILED = 0


def check(name, ok, detail=''):
    global PASSED, FAILED
    if ok:
        PASSED += 1
        print('  ok   ' + name)
    else:
        FAILED += 1
        print('  FAIL ' + name + (('  -- ' + str(detail)[:300]) if detail else ''))


def free_port():
    with socket.socket() as s:
        s.bind(('127.0.0.1', 0))
        return s.getsockname()[1]


class Client:
    """One browser-like session: cookie jar + CSRF header."""

    def __init__(self, base, name):
        self.base = base
        self.jar = http.cookiejar.CookieJar()
        self.op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))
        self.op.open(base + '/auth?token=' + name).read()
        self.session = self.get('/api/session')[1]
        self.me = self.session['player']['uuid']

    def req(self, method, path, body=None, csrf=True):
        data = None
        headers = {'Accept': 'application/json'}
        if method == 'POST':
            data = json.dumps(body or {}).encode()
            headers['Content-Type'] = 'application/json'
            if csrf:
                headers['X-Pengu-CSRF'] = self.session['csrf']
        r = urllib.request.Request(self.base + path, data=data, method=method, headers=headers)
        try:
            with self.op.open(r) as res:
                return res.status, json.loads(res.read() or b'null')
        except urllib.error.HTTPError as e:
            raw = e.read()
            try:
                return e.code, json.loads(raw or b'null')
            except ValueError:
                return e.code, None

    def get(self, path):
        return self.req('GET', path)

    def post(self, path, body=None, csrf=True):
        return self.req('POST', path, body, csrf)


def team_id(c, name):
    for t in c.get('/api/teams')[1]:
        if t['name'] == name:
            return t['id']
    raise SystemExit('no team ' + name)


def levels_of(c, tid):
    return {e['name']: e['level'] for e in c.get('/api/teams/%s/trust' % tid)[1]['trusted']}


def api_tests(base):
    print('API')
    kestrel = Client(base, 'Kestrel')   # op + owner of Aurora
    pip = Client(base, 'Pip')           # officer of Aurora (not op)
    marlowe = Client(base, 'Marlowe')   # plain member of Aurora
    halcyon = Client(base, 'Halcyon')   # solo player with manager trust in Aurora
    quill = Client(base, 'Quill')       # solo player, no trust
    aur = team_id(pip, 'Aurora Collective')
    T = '/api/teams/%s/trust' % aur

    # list
    st, d = pip.get(T)
    check('list 200 for officer', st == 200 and d['team']['canManage'] and d['team']['canGrantManager'], d)
    check('list shape', {'uuid', 'name', 'online', 'level', 'editable'} <= set(d['trusted'][0]) and [l['id'] for l in d['levels']] == ['access', 'container', 'build', 'manager'], d)
    check('list sorted by level desc', [e['level'] for e in d['trusted']] == sorted([e['level'] for e in d['trusted']], key=['access', 'container', 'build', 'manager'].index, reverse=True))
    st, d = marlowe.get(T)
    check('member may view, not manage', st == 200 and not d['team']['canManage'], d)
    st, d = halcyon.get(T)
    check('manager may manage but not grant manager', st == 200 and d['team']['canManage'] and not d['team']['canGrantManager']
          and d['team']['myTrust'] == 'manager' and not [l for l in d['levels'] if l['id'] == 'manager'][0]['grantable'], d)
    check('manager entry not editable for manager', all(e['editable'] == (e['level'] != 'manager') for e in d['trusted']), d)
    check('stranger cannot view (403)', quill.get(T)[0] == 403)
    st, d = halcyon.get('/api/trust/teams')
    check('trust teams: own + trusting teams', st == 200 and d[0]['own'] and any(t['id'] == aur and t['myTrust'] == 'manager' for t in d), d)
    st, d = kestrel.get('/api/trust/teams')
    check('admin sees every team', st == 200 and len(d) == len(kestrel.get('/api/admin/teams')[1]), len(d))

    # add / change / remove
    st, d = pip.post(T, {'player': 'Quill', 'level': 'access'})
    check('add by name', st == 200 and d['ok'] and levels_of(pip, aur).get('Quill') == 'access' and 'trust' in d, d)
    st, d = pip.post(T, {'player': quill.me, 'level': 'build'})
    check('change level by uuid', st == 200 and d['ok'] and levels_of(pip, aur)['Quill'] == 'build' and 'changed' in d['message'], d)
    st, d = pip.post(T, {'player': 'Quill', 'level': 'build'})
    check('same level refused', st == 200 and d['ok'] is False and 'already' in d['message'], d)
    st, d = pip.post(T, {'player': 'Marlowe', 'level': 'build'})
    check('member refused', d['ok'] is False and 'member' in d['message'], d)
    st, d = pip.post(T, {'player': 'Pip', 'level': 'build'})
    check('self refused', d['ok'] is False, d)
    st, d = pip.post(T, {'player': 'NoSuchPlayer', 'level': 'build'})
    check('unknown player refused', d['ok'] is False and 'Unknown player' in d['message'], d)
    st, d = pip.post(T, {'player': 'Quill', 'level': 'owner'})
    check('invalid level -> 400', st == 400, (st, d))
    st, d = pip.post(T, {'player': 'Quill', 'level': 'access'}, csrf=False)
    check('missing csrf -> 403', st == 403 and 'csrf' in d['error'], d)
    st, d = pip.post(T + '/remove', {'player': 'Quill'})
    check('remove', d['ok'] and 'Quill' not in levels_of(pip, aur), d)
    st, d = pip.post(T + '/remove', {'player': 'Quill'})
    check('remove untrusted refused', d['ok'] is False and "isn't trusted" in d['message'], d)

    # permission denials
    st, d = marlowe.post(T, {'player': 'Quill', 'level': 'access'})
    check('member (not officer/manager) cannot add', st == 200 and d['ok'] is False and "can't manage" in d['message'], d)
    st, d = marlowe.post(T + '/remove', {'player': 'Rook'})
    check('member cannot remove', d['ok'] is False and 'Rook' in levels_of(pip, aur), d)
    st, d = marlowe.post(T + '/clear', {})
    check('member cannot clear', d['ok'] is False and len(levels_of(pip, aur)) >= 4, d)
    st, d = quill.post(T, {'player': 'Wren', 'level': 'access'})
    check('stranger cannot add', d['ok'] is False, d)
    st, d = halcyon.post(T, {'player': 'Quill', 'level': 'manager'})
    check('manager cannot grant manager', d['ok'] is False and 'permission trust' in d['message'] and 'Quill' not in levels_of(pip, aur), d)
    st, d = halcyon.post(T, {'player': 'Quill', 'level': 'build'})
    check('manager can grant build', d['ok'] and levels_of(pip, aur)['Quill'] == 'build', d)
    pip.post(T, {'player': 'Wren', 'level': 'manager'})
    st, d = halcyon.post(T + '/remove', {'player': 'Wren'})
    check('manager cannot remove another manager', d['ok'] is False and levels_of(pip, aur).get('Wren') == 'manager', d)
    st, d = halcyon.post(T, {'player': 'Wren', 'level': 'access'})
    check('manager cannot downgrade another manager', d['ok'] is False and levels_of(pip, aur).get('Wren') == 'manager', d)

    # remove all: a manager keeps managers, an officer removes everyone
    st, d = halcyon.post(T + '/clear', {})
    lv = levels_of(pip, aur)
    check('manager clear keeps managers', d['ok'] and set(lv.values()) == {'manager'} and 'Kept' in d['message'], (d, lv))
    st, d = pip.post(T + '/clear', {})
    check('officer clear removes all', d['ok'] and levels_of(pip, aur) == {}, d)
    st, d = pip.post(T + '/clear', {})
    check('clear on empty list refused', d['ok'] is False, d)
    check('former manager lost access', halcyon.get(T)[0] == 403)

    # claims summary + abandon all
    own = '/api/teams/%s' % quill.get('/api/state')[1]['team']['id']
    st, d = quill.get(own + '/claims/summary')
    check('summary shape', st == 200 and d['claimed'] > 0 and d['dimensions'] and {'id', 'name', 'claimed', 'forceLoaded'} <= set(d['dimensions'][0])
          and sum(x['claimed'] for x in d['dimensions']) == d['claimed'], d)
    check('summary of other team -> 403', marlowe.get(own + '/claims/summary')[0] == 403)
    check('admin may read any summary', kestrel.get(own + '/claims/summary')[0] == 200)
    st, d = marlowe.post(own + '/claims/abandon-all', {})
    check('abandon-all of other team -> 403', st == 403, (st, d))
    st, d = quill.post(own + '/claims/abandon-all', {})
    check('abandon all', st == 200 and d['ok'] and d['count'] > 0, d)
    check('summary after abandon all', quill.get(own + '/claims/summary')[1]['claimed'] == 0)
    st, d = quill.post(own + '/claims/abandon-all', {})
    check('abandon all with no claims refused', d['ok'] is False, d)

    # rate limit
    codes = [pip.post(T + '/clear', {})[0] for _ in range(32)]
    check('rate limited -> 429', 429 in codes, codes[-3:])


def ui_tests(base):
    try:
        from playwright.sync_api import sync_playwright
    except ImportError:
        print('UI  (skipped: playwright is not installed)')
        return
    sys.path.insert(0, os.path.join(ROOT, 'tools', 'branding'))
    exe = None
    try:
        from render import _chromium  # noqa: E402
        exe = _chromium()
    except Exception:  # noqa: BLE001 - fall back to Playwright's own lookup
        exe = None
    print('UI')
    with sync_playwright() as p:
        try:
            b = p.chromium.launch(executable_path=exe) if exe else p.chromium.launch()
        except Exception as e:  # noqa: BLE001
            print('  (skipped: no Chromium: %s)' % str(e).splitlines()[0])
            return
        try:
            errors = []
            page = b.new_page(viewport={'width': 1280, 'height': 900})
            page.on('pageerror', lambda e: errors.append(str(e)))
            page.goto(base + '/auth?token=Pip')
            page.wait_for_selector('#shell:not(.hidden)')
            check('nav has Trust', page.locator('.nav-item[data-route="trust"]').count() == 1)
            page.evaluate("location.hash = '#/trust'")
            page.wait_for_selector('.trust-levels')
            check('four levels explained', page.locator('.trust-level').count() == 4)
            rows = page.locator('.view table tbody tr')
            n0 = rows.count()
            check('trusted players listed', n0 >= 4, n0)
            # add a player with autocomplete and a level
            page.fill('.trust-add input[role=combobox]', 'Qui')
            page.wait_for_selector('.trust-add .ac-list.open .ac-item')
            page.click('.trust-add .ac-item >> text=Quill')
            page.select_option('.trust-add select', 'container')
            page.click('.trust-add button[type=submit]')
            page.wait_for_function('n => document.querySelectorAll(".view table tbody tr").length === n + 1', arg=n0)
            row = page.locator('.view tbody tr', has_text='Quill')
            check('added player appears with level', row.locator('select').input_value() == 'container')
            # change the level from the dropdown
            row.locator('select').select_option('build')
            page.wait_for_selector('.toast.success:has-text("Build")')
            other = Client(base, 'Kestrel')
            aur = team_id(other, 'Aurora Collective')
            check('level change saved', levels_of(other, aur).get('Quill') == 'build')
            # remove one
            page.locator('.view tbody tr', has_text='Quill').locator('button', has_text='Remove').click()
            page.click('.modal .btn-danger')
            page.wait_for_function('n => document.querySelectorAll(".view table tbody tr").length === n', arg=n0)
            check('remove works', page.locator('.view tbody tr', has_text='Quill').count() == 0)
            # live update: a change made elsewhere (another session) shows up via SSE
            other.post('/api/teams/%s/trust' % aur, {'player': 'Saffron', 'level': 'access'})
            page.wait_for_selector('.view tbody tr:has-text("Saffron")', timeout=5000)
            check('live update via SSE', True)
            # remove all with confirm
            page.click('.card-actions button:has-text("Remove all")')
            page.wait_for_selector('.modal')
            check('remove all asks to confirm', page.locator('.modal-title').inner_text().startswith('Remove all'))
            page.click('.modal .btn-danger')
            page.wait_for_selector('.view .empty:has-text("Nobody is trusted")')
            check('remove all empties the list', page.locator('.view table tbody tr').count() == 0)
            # member view is read-only
            mp = b.new_page(viewport={'width': 1280, 'height': 900})
            mp.on('pageerror', lambda e: errors.append(str(e)))
            mp.goto(base + '/auth?token=Marlowe')
            mp.wait_for_selector('#shell:not(.hidden)')
            mp.evaluate("location.hash = '#/trust'")
            mp.wait_for_selector('.trust-levels')
            check('member sees read-only notice', mp.locator('.notice:has-text("Only the owner")').count() == 1 and mp.locator('.trust-add').count() == 0)
            # claims summary + abandon all on the claims map (solo player)
            qp = b.new_page(viewport={'width': 1280, 'height': 900})
            qp.on('pageerror', lambda e: errors.append(str(e)))
            qp.goto(base + '/auth?token=Wren')
            qp.wait_for_selector('#shell:not(.hidden)')
            qp.evaluate("location.hash = '#/claims'")
            qp.wait_for_selector('.summary-card .dim-list .claim-item')
            check('claims summary per dimension', 'Overworld' in qp.locator('.summary-card .dim-list').inner_text())
            qp.click('.summary-card button:has-text("Abandon all claims")')
            qp.wait_for_selector('.modal input')
            check('abandon all needs typed confirmation', qp.locator('.modal .btn-danger').is_disabled())
            qp.fill('.modal input', 'Wren')
            qp.click('.modal .btn-danger')
            qp.wait_for_selector('.summary-card p:has-text("No claims")', timeout=5000)
            check('abandon all done', True)
            # phone width: no horizontal scroll on the trust page
            ph = b.new_page(viewport={'width': 390, 'height': 844})
            ph.goto(base + '/auth?token=Pip')
            ph.wait_for_selector('#shell:not(.hidden)')
            ph.evaluate("location.hash = '#/trust'")
            ph.wait_for_selector('.trust-levels')
            check('phone: no horizontal scroll', ph.evaluate('document.documentElement.scrollWidth <= window.innerWidth + 1'))
            check('no JS errors', not errors, errors)
        except Exception as e:  # noqa: BLE001
            check('UI flow', False, e)
        finally:
            b.close()


def with_mock(fn):
    port = free_port()
    base = 'http://127.0.0.1:%d' % port
    proc = subprocess.Popen([sys.executable, os.path.join(ROOT, 'tools', 'web_mock.py'), '--port', str(port), '--no-sim', '--quiet', '--no-bluemap'],
                            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        for _ in range(100):
            try:
                urllib.request.urlopen(base + '/', timeout=1).read()
                break
            except OSError:
                time.sleep(0.1)
        else:
            raise SystemExit('web mock did not start')
        fn(base)
    finally:
        proc.terminate()
        proc.wait(5)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--no-ui', action='store_true')
    args = ap.parse_args()
    with_mock(api_tests)
    if not args.no_ui:
        with_mock(ui_tests)  # fresh demo data
    print('\n%d passed, %d failed' % (PASSED, FAILED))
    sys.exit(1 if FAILED else 0)


if __name__ == '__main__':
    main()
