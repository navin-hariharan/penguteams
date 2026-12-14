/* Pengu's Teams – web control panel (single page app, no dependencies). */
'use strict';
(() => {

/* ------------------------------------------------------------------ *
 * Small DOM helpers
 * ------------------------------------------------------------------ */
const $ = (sel, root = document) => root.querySelector(sel);
const PROPS = new Set(['value', 'checked', 'disabled', 'selected', 'htmlFor', 'textContent', 'readOnly', 'indeterminate']);

function h(tag, attrs, ...children) {
  const el = document.createElement(tag);
  if (attrs) {
    for (const [k, v] of Object.entries(attrs)) {
      if (v == null || v === false) continue;
      if (k === 'class') el.className = Array.isArray(v) ? v.filter(Boolean).join(' ') : v;
      else if (k === 'style' && typeof v === 'object') { for (const [sk, sv] of Object.entries(v)) { if (sk.startsWith('--')) el.style.setProperty(sk, String(sv)); else el.style[sk] = sv; } }
      else if (k === 'dataset') Object.assign(el.dataset, v);
      else if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2).toLowerCase(), v);
      else if (PROPS.has(k)) el[k] = v;
      else el.setAttribute(k, v === true ? '' : String(v));
    }
  }
  append(el, children);
  return el;
}
/** replaceChildren that skips null/false (native one would render "null"). */
function rc(el, ...kids) { el.textContent = ''; return append(el, kids); }
function append(el, children) {
  for (const c of children) {
    if (c == null || c === false || c === true) continue;
    if (Array.isArray(c)) append(el, c);
    else el.appendChild(c instanceof Node ? c : document.createTextNode(String(c)));
  }
  return el;
}

/* Hand drawn 24×24 stroke icons. */
const ICONS = {
  dashboard: '<rect x="3.5" y="3.5" width="7" height="8" rx="1.5"/><rect x="13.5" y="3.5" width="7" height="5" rx="1.5"/><rect x="13.5" y="11.5" width="7" height="9" rx="1.5"/><rect x="3.5" y="14.5" width="7" height="6" rx="1.5"/>',
  team: '<path d="M12 3l7.5 3v5.5c0 4.6-3.2 8-7.5 9.5-4.3-1.5-7.5-4.9-7.5-9.5V6z"/><path d="M9 12l2 2 4-4.5"/>',
  friends: '<circle cx="9" cy="8.5" r="3.2"/><path d="M3.5 19.5c.6-3.3 2.8-5.2 5.5-5.2s4.9 1.9 5.5 5.2"/><circle cx="16.5" cy="9.5" r="2.6"/><path d="M15.5 14.4c2.6-.3 4.6 1.3 5.1 4.6"/>',
  chat: '<path d="M4 5.5h16v10H9.5L5 19.5v-4H4z"/><path d="M8 9.5h8M8 12.5h5"/>',
  claims: '<path d="M3.5 6.5l5.5-2.5 6 2.5 5.5-2.5v13.5L15 20l-6-2.5-5.5 2.5z"/><path d="M9 4v13.5M15 6.5V20"/>',
  livemap: '<circle cx="12" cy="12" r="8.5"/><path d="M3.5 12h17M12 3.5c2.4 2.4 3.5 5.2 3.5 8.5s-1.1 6.1-3.5 8.5c-2.4-2.4-3.5-5.2-3.5-8.5s1.1-6.1 3.5-8.5z"/>',
  admin: '<path d="M4 7h9M17 7h3M4 17h3M11 17h9M4 12h5M13 12h7"/><circle cx="15" cy="7" r="2"/><circle cx="9" cy="17" r="2"/><circle cx="11" cy="12" r="2"/>',
  players: '<circle cx="8.5" cy="9" r="3"/><path d="M3.5 19c.5-3 2.4-4.8 5-4.8s4.5 1.8 5 4.8"/><path d="M15 8h5.5M15 12h5.5M16.5 16h4"/>',
  sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2.5v2.5M12 19v2.5M2.5 12H5M19 12h2.5M5.3 5.3l1.8 1.8M16.9 16.9l1.8 1.8M5.3 18.7l1.8-1.8M16.9 7.1l1.8-1.8"/>',
  moon: '<path d="M19.5 14.5A8 8 0 019.5 4.5a8 8 0 1010 10z"/>',
  logout: '<path d="M14 4.5H6.5a1.5 1.5 0 00-1.5 1.5v12a1.5 1.5 0 001.5 1.5H14"/><path d="M10.5 12h10M17 8.5l3.5 3.5-3.5 3.5"/>',
  menu: '<path d="M4 6.5h16M4 12h16M4 17.5h16"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  x: '<path d="M6 6l12 12M18 6L6 18"/>',
  check: '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
  search: '<circle cx="10.5" cy="10.5" r="6"/><path d="M15 15l5 5"/>',
  crown: '<path d="M4 8l4 4 4-6.5 4 6.5 4-4-1.5 10h-13z"/>',
  up: '<path d="M12 19V5M6 11l6-6 6 6"/>',
  down: '<path d="M12 5v14M6 13l6 6 6-6"/>',
  trash: '<path d="M4.5 7h15M9.5 7V4.5h5V7M6.5 7l1 13h9l1-13"/>',
  bolt: '<path d="M13 3L5.5 13.5H12L11 21l7.5-10.5H12z"/>',
  hand: '<path d="M8 12V6.5a1.5 1.5 0 013 0V11M11 10.5V5a1.5 1.5 0 013 0v5.5M14 10.5V6.5a1.5 1.5 0 013 0V14c0 4-2.5 6.5-6 6.5-2.8 0-4.3-1.3-5.8-3.8L3.6 13.5a1.4 1.4 0 012.3-1.6L8 14"/>',
  select: '<path d="M4 8V4h4M16 4h4v4M20 16v4h-4M8 20H4v-4"/><rect x="8" y="8" width="8" height="8" rx="1"/>',
  eraser: '<path d="M4 15.5l9-9a2 2 0 012.8 0l3.7 3.7a2 2 0 010 2.8L13 19.5H8z"/><path d="M8.5 11l5.5 5.5M8 19.5h12"/>',
  unbolt: '<path d="M13 3L5.5 13.5H12L11 21l7.5-10.5H12z"/><path d="M3.5 3.5l17 17"/>',
  refresh: '<path d="M19.5 11A7.5 7.5 0 006 7M4.5 13A7.5 7.5 0 0018 17"/><path d="M5.5 3.5V7.5h4M18.5 20.5v-4h-4"/>',
  external: '<path d="M13.5 4.5h6v6M19.5 4.5l-8.5 8.5"/><path d="M18 14v4.5a1.5 1.5 0 01-1.5 1.5h-11A1.5 1.5 0 014 18.5v-11A1.5 1.5 0 015.5 6H10"/>',
  send: '<path d="M4 12l16-7.5-5.5 16-3-6.5z"/><path d="M11.5 14L20 4.5"/>',
  heart: '<path d="M12 20s-7.5-4.6-7.5-10.2A4.3 4.3 0 0112 7.3a4.3 4.3 0 017.5 2.5C19.5 15.4 12 20 12 20z"/>',
  zoomIn: '<circle cx="10.5" cy="10.5" r="6"/><path d="M15 15l5 5M8 10.5h5M10.5 8v5"/>',
  zoomOut: '<circle cx="10.5" cy="10.5" r="6"/><path d="M15 15l5 5M8 10.5h5"/>',
  target: '<circle cx="12" cy="12" r="7"/><circle cx="12" cy="12" r="2"/><path d="M12 2.5V5M12 19v2.5M2.5 12H5M19 12h2.5"/>',
  layers: '<path d="M12 4l8.5 4.5L12 13 3.5 8.5z"/><path d="M3.5 12.5L12 17l8.5-4.5M3.5 16.5L12 21l8.5-4.5"/>',
  mail: '<rect x="3.5" y="5.5" width="17" height="13" rx="2"/><path d="M4 7l8 6 8-6"/>',
  userPlus: '<circle cx="9.5" cy="8.5" r="3.2"/><path d="M3.5 19.5c.6-3.3 3-5.2 6-5.2 1.4 0 2.6.4 3.6 1.1M18 13v6M15 16h6"/>',
  star: '<path d="M12 3.5l2.6 5.5 6 .7-4.4 4.1 1.2 6-5.4-3-5.4 3 1.2-6-4.4-4.1 6-.7z"/>',
  server: '<rect x="4" y="4" width="16" height="6.5" rx="1.5"/><rect x="4" y="13.5" width="16" height="6.5" rx="1.5"/><path d="M7.5 7.2h.01M7.5 16.7h.01"/>',
  warn: '<path d="M12 4l9 16H3z"/><path d="M12 10v4.5M12 17.4v.01"/>',
  clock: '<circle cx="12" cy="12" r="8.5"/><path d="M12 7.5V12l3 2"/>',
  info: '<circle cx="12" cy="12" r="8.5"/><path d="M12 11v5.5M12 7.6v.01"/>',
  copy: '<rect x="8.5" y="8.5" width="11" height="11" rx="1.5"/><path d="M15.5 8.5V6a1.5 1.5 0 00-1.5-1.5H6A1.5 1.5 0 004.5 6v8A1.5 1.5 0 006 15.5h2.5"/>',
  door: '<path d="M6 20.5V4.5a1 1 0 011-1h10a1 1 0 011 1v16M4 20.5h16M14.5 12.5v.01"/>',
  key: '<circle cx="8" cy="15" r="4.5"/><path d="M11.2 11.8L20 3M16.5 6.5l2.5 2.5M14 9l2 2"/>',
  flag: '<path d="M5.5 21V4"/><path d="M5.5 4.5h11l-2.5 4 2.5 4h-11"/>'
};
function icon(name, size = 18, cls = '') {
  const s = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  s.setAttribute('viewBox', '0 0 24 24');
  s.setAttribute('width', size); s.setAttribute('height', size);
  s.setAttribute('fill', 'none'); s.setAttribute('stroke', 'currentColor');
  s.setAttribute('stroke-width', '1.8'); s.setAttribute('stroke-linecap', 'round'); s.setAttribute('stroke-linejoin', 'round');
  s.setAttribute('aria-hidden', 'true');
  s.setAttribute('class', 'ico ' + cls);
  s.innerHTML = ICONS[name] || ICONS.info; // static markup only
  return s;
}

/* ------------------------------------------------------------------ *
 * Formatting helpers
 * ------------------------------------------------------------------ */
function hashStr(s) { let x = 2166136261; for (let i = 0; i < s.length; i++) { x ^= s.charCodeAt(i); x = Math.imul(x, 16777619); } return x >>> 0; }
function avatar(name, uuid, opts = {}) {
  const n = name || '?';
  const hue = hashStr(uuid || n) % 360;
  const el = h('span', { class: ['avatar', opts.size && 'avatar-' + opts.size], style: { '--av-h': hue }, title: opts.title || n, 'aria-hidden': 'true' },
    n.replace(/[^A-Za-z0-9]/g, '').slice(0, 2).toUpperCase() || '?');
  if (opts.online != null) el.appendChild(h('i', { class: ['presence', opts.online ? 'on' : 'off'] }));
  return el;
}
function fmtNum(n) { return n == null ? '–' : Number(n).toLocaleString(); }
function fmtTime(ms) { return ms ? new Date(ms).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : ''; }
function fmtDate(ms) { return ms ? new Date(ms).toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' }) : '–'; }
function fmtRel(ms) {
  if (!ms) return 'never';
  const d = (Date.now() - ms) / 1000; const fut = d < 0; const a = Math.abs(d);
  let s;
  if (a < 45) s = 'moments'; else if (a < 3600) s = Math.round(a / 60) + ' min'; else if (a < 86400) s = Math.round(a / 3600) + ' h';
  else if (a < 86400 * 45) s = Math.round(a / 86400) + ' d'; else return new Date(ms).toLocaleDateString();
  return fut ? 'in ' + s : (s === 'moments' ? 'just now' : s + ' ago');
}
function validColor(c) { return typeof c === 'string' && /^#[0-9a-fA-F]{6}$/.test(c) ? c : '#808080'; }
function hexToRgb(c) { c = validColor(c); return [parseInt(c.slice(1, 3), 16), parseInt(c.slice(3, 5), 16), parseInt(c.slice(5, 7), 16)]; }
function rgba(c, a) { const [r, g, b] = hexToRgb(c); return `rgba(${r},${g},${b},${a})`; }
function lighten(c, f) { const [r, g, b] = hexToRgb(c); const m = x => Math.round(x + (255 - x) * f); return `rgb(${m(r)},${m(g)},${m(b)})`; }
function teamDot(color, title) { return h('span', { class: 'dot', style: { background: validColor(color) }, title: title || null }); }
const RANK_POWER = { owner: 100, officer: 75, member: 50, ally: 25, invited: 10, none: 0, enemy: -10 };
const RANK_LABEL = { owner: 'Owner', officer: 'Officer', member: 'Member', ally: 'Ally', invited: 'Invited', none: 'Visitor', enemy: 'Enemy' };
const rankPower = r => RANK_POWER[r] ?? 0;
function rankBadge(rank) {
  return h('span', { class: ['badge', 'rank-' + (rank || 'none')] }, rank === 'owner' ? icon('crown', 12) : null, RANK_LABEL[rank] || rank || 'Visitor');
}
function typeBadge(type) { return h('span', { class: ['badge', 'type-' + type] }, { party: 'Party', server: 'Server', player: 'Solo' }[type] || type); }
function onlineBadge(on) { return h('span', { class: ['status', on ? 'on' : 'off'] }, on ? 'Online' : 'Offline'); }
function debounce(fn, ms) { let t; return (...a) => { clearTimeout(t); t = setTimeout(() => fn(...a), ms); }; }
function store(k, v) { try { if (v === undefined) return JSON.parse(localStorage.getItem(k)); localStorage.setItem(k, JSON.stringify(v)); } catch (e) { return null; } return v; }

/* ------------------------------------------------------------------ *
 * API layer
 * ------------------------------------------------------------------ */
class ApiError extends Error { constructor(status, message) { super(message); this.status = status; } }
const S = { session: null, state: null, players: null, playersAt: 0, unreadChat: 0, conn: 'connecting', dims: null };

async function request(method, path, body, retried) {
  const opts = { method, credentials: 'same-origin', headers: { Accept: 'application/json' } };
  if (method === 'POST') {
    opts.headers['Content-Type'] = 'application/json';
    opts.headers['X-Pengu-CSRF'] = (S.session && S.session.csrf) || '';
    opts.body = JSON.stringify(body || {});
  }
  let res;
  try { res = await fetch(path, opts); } catch (e) { throw new ApiError(0, 'Cannot reach the server – check your connection.'); }
  if (res.status === 401) { showLogin(); throw new ApiError(401, 'Your session has expired.'); }
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch (e) { data = null; }
  if (res.status === 403 && method === 'POST' && !retried && data && /csrf/i.test(data.error || '')) {
    await loadSession();
    return request(method, path, body, true);
  }
  if (!res.ok) {
    const msg = (data && (data.error || data.message)) || (res.status === 404 ? 'Not available on this server (404).' : `Request failed (HTTP ${res.status}).`);
    throw new ApiError(res.status, msg);
  }
  return data;
}
const api = { get: p => request('GET', p), post: (p, b) => request('POST', p, b) };

/** POST an action, toast the outcome, refresh state. Returns the response on success or null. */
async function act(path, body, okText) {
  try {
    const r = await api.post(path, body);
    if (r && r.ok === false) { toast(r.message || 'The server refused this action.', 'error'); return null; }
    toast((r && r.message) || okText || 'Done.', 'success');
    refreshStateSoon();
    return r || { ok: true };
  } catch (e) {
    if (e.status !== 401) toast(e.message, 'error');
    return null;
  }
}
const enc = encodeURIComponent;

async function loadSession() { S.session = await api.get('/api/session'); return S.session; }
async function refreshState() {
  try {
    const st = await api.get('/api/state');
    S.state = st;
    emit('state', st);
    updateChrome();
  } catch (e) { if (e.status !== 401) console.warn('state refresh failed', e.message); }
}
const refreshStateSoon = debounce(refreshState, 200);
async function getPlayers(force) {
  if (!force && S.players && Date.now() - S.playersAt < 15000) return S.players;
  try { S.players = (await api.get('/api/players')) || []; S.playersAt = Date.now(); }
  catch (e) { if (!S.players) S.players = []; if (e.status !== 401) toast('Could not load players: ' + e.message, 'error'); }
  return S.players;
}
async function getDims() {
  if (S.dims) return S.dims;
  try { S.dims = (await api.get('/api/dimensions')) || []; } catch (e) { toast('Could not load dimensions: ' + e.message, 'error'); S.dims = []; }
  if (!S.dims.length) S.dims = [{ id: 'minecraft:overworld', name: 'Overworld', bluemapMap: null }];
  return S.dims;
}
const me = () => (S.session && S.session.player) || {};
const myTeam = () => S.state && S.state.team;
const isAdmin = () => !!(S.session && S.session.admin);

/* ------------------------------------------------------------------ *
 * Event bus + live updates (SSE with polling fallback)
 * ------------------------------------------------------------------ */
const listeners = new Map();
function on(evt, fn) { if (!listeners.has(evt)) listeners.set(evt, new Set()); listeners.get(evt).add(fn); return () => listeners.get(evt).delete(fn); }
function emit(evt, data) { const l = listeners.get(evt); if (l) for (const fn of [...l]) { try { fn(data); } catch (e) { console.error(e); } } }

let es = null, pollTimer = null, sseRetryTimer = null, lastPollJson = '';
function setConn(c) {
  S.conn = c;
  const el = $('#conn');
  if (!el) return;
  el.className = 'conn ' + c;
  el.textContent = { live: 'Live updates', polling: 'Polling every 5 s', connecting: 'Connecting…', reconnecting: 'Reconnecting…' }[c] || c;
  el.title = c === 'polling' ? 'The event stream is unavailable, refreshing periodically' : 'Connected to the server event stream';
}
function startEvents() {
  if (es) { es.close(); es = null; }
  if (!window.EventSource) { startPolling(); return; }
  let opened = false, errors = 0;
  try { es = new EventSource('/api/events'); } catch (e) { startPolling(); return; }
  es.onopen = () => { opened = true; errors = 0; stopPolling(); setConn('live'); };
  for (const type of ['team', 'claims', 'chat', 'allychat', 'players', 'trust']) {
    es.addEventListener(type, ev => { let d = {}; try { d = JSON.parse(ev.data || '{}') || {}; } catch (e) { /* ignore */ } serverEvent(type, d); });
  }
  es.onerror = () => {
    errors++;
    if (!opened || errors >= 3 || es.readyState === 2) {
      es.close(); es = null;
      startPolling();
      clearTimeout(sseRetryTimer);
      sseRetryTimer = setTimeout(startEvents, 30000);
    } else setConn('reconnecting');
  };
}
function startPolling() {
  setConn('polling');
  if (pollTimer) return;
  pollTimer = setInterval(async () => {
    if (document.hidden) return;
    try {
      const st = await api.get('/api/state');
      const js = JSON.stringify(st);
      if (js !== lastPollJson) { lastPollJson = js; S.state = st; emit('state', st); updateChrome(); emit('team', { teamId: st.team && st.team.id }); }
    } catch (e) { /* 401 handled in request */ }
    emit('poll', {});
  }, 5000);
}
function stopPolling() { if (pollTimer) { clearInterval(pollTimer); pollTimer = null; } }
function serverEvent(type, d) {
  if (type === 'team') refreshStateSoon();
  if (type === 'claims') refreshStateSoon();
  if (type === 'players') S.playersAt = 0;
  if (type === 'chat') {
    const t = myTeam();
    if (t && d.teamId === t.id && currentRoute.name !== 'chat') { S.unreadChat++; updateChrome(); }
  }
  if (type === 'allychat') {
    const t = myTeam();
    if (t && (d.parties || []).includes(t.id) && d.teamId !== t.id && currentRoute.name !== 'chat') { S.unreadChat++; updateChrome(); }
  }
  emit(type, d);
}

/* ------------------------------------------------------------------ *
 * Toasts, dialogs
 * ------------------------------------------------------------------ */
function toast(msg, kind = 'info', ms) {
  const box = $('#toasts');
  const el = h('div', { class: ['toast', kind], role: kind === 'error' ? 'alert' : 'status' },
    icon(kind === 'success' ? 'check' : kind === 'error' ? 'x' : 'info', 16),
    h('span', { class: 'toast-msg' }, msg),
    h('button', { class: 'toast-x', type: 'button', 'aria-label': 'Dismiss', onclick: () => close() }, icon('x', 14)));
  box.appendChild(el);
  while (box.children.length > 4) box.firstChild.remove();
  let t = setTimeout(close, ms || (kind === 'error' ? 7000 : 4000));
  el.addEventListener('mouseenter', () => clearTimeout(t));
  el.addEventListener('mouseleave', () => { t = setTimeout(close, 2500); });
  function close() { clearTimeout(t); el.classList.add('out'); setTimeout(() => el.remove(), 200); }
}

function modal(build, { onClose, wide } = {}) {
  const root = $('#modal-root');
  const prevFocus = document.activeElement;
  let done = false;
  const backdrop = h('div', { class: 'modal-backdrop' });
  const box = h('div', { class: ['modal', wide && 'modal-wide'], role: 'dialog', 'aria-modal': 'true' });
  backdrop.appendChild(box);
  function close(val) {
    if (done) return; done = true;
    backdrop.classList.add('out');
    document.removeEventListener('keydown', key, true);
    setTimeout(() => backdrop.remove(), 150);
    if (prevFocus && prevFocus.focus) prevFocus.focus();
    if (onClose) onClose(val);
  }
  function key(e) {
    if (e.key === 'Escape') { e.preventDefault(); close(null); }
    if (e.key === 'Tab') { // trap focus
      const f = [...box.querySelectorAll('button,input,select,textarea,a[href]')].filter(x => !x.disabled);
      if (!f.length) return;
      if (e.shiftKey && document.activeElement === f[0]) { e.preventDefault(); f[f.length - 1].focus(); }
      else if (!e.shiftKey && document.activeElement === f[f.length - 1]) { e.preventDefault(); f[0].focus(); }
    }
  }
  backdrop.addEventListener('mousedown', e => { if (e.target === backdrop) close(null); });
  document.addEventListener('keydown', key, true);
  append(box, [build(close)]);
  root.appendChild(backdrop);
  const first = box.querySelector('[autofocus]') || box.querySelector('input,select,textarea') || box.querySelector('.btn-primary,.btn-danger');
  setTimeout(() => first && first.focus(), 30);
  return close;
}

/** Confirm dialog. Resolves true/false. */
function confirmDialog({ title, message, confirm = 'Confirm', danger = false, typeToConfirm = null }) {
  return new Promise(resolve => {
    modal(close => {
      let input = null;
      const ok = h('button', { type: 'submit', class: ['btn', danger ? 'btn-danger' : 'btn-primary'], disabled: !!typeToConfirm }, confirm);
      if (typeToConfirm) {
        input = h('input', { class: 'input', type: 'text', autocomplete: 'off', spellcheck: 'false', placeholder: typeToConfirm,
          oninput: () => { ok.disabled = input.value.trim() !== typeToConfirm; } });
      }
      return h('form', { class: 'modal-body', onsubmit: e => { e.preventDefault(); if (!ok.disabled) close(true); } },
        h('h2', { class: 'modal-title' }, danger ? h('span', { class: 'modal-ico danger' }, icon('trash', 18)) : h('span', { class: 'modal-ico' }, icon('info', 18)), title),
        message ? h('p', { class: 'modal-text' }, message) : null,
        typeToConfirm ? h('label', { class: 'field' }, h('span', { class: 'field-label' }, 'Type ', h('code', null, typeToConfirm), ' to confirm'), input) : null,
        h('div', { class: 'modal-actions' },
          h('button', { type: 'button', class: 'btn btn-ghost', onclick: () => close(false) }, 'Cancel'), ok));
    }, { onClose: v => resolve(!!v) });
  });
}

/** Simple form dialog. fields: [{name,label,type,value,placeholder,required,maxlength,hint}] */
function formDialog({ title, intro, fields, submit = 'Save' }) {
  return new Promise(resolve => {
    modal(close => {
      const inputs = {};
      const form = h('form', { class: 'modal-body', onsubmit: e => {
        e.preventDefault();
        const out = {};
        for (const f of fields) {
          const el = inputs[f.name];
          out[f.name] = f.type === 'number' ? Number(el.value) : el.value.trim();
          if (f.required && !out[f.name] && out[f.name] !== 0) { el.focus(); el.classList.add('invalid'); return; }
        }
        close(out);
      } },
      h('h2', { class: 'modal-title' }, title),
      intro ? h('p', { class: 'modal-text' }, intro) : null,
      fields.map(f => {
        let input;
        if (f.type === 'color') input = colorInput(f.value || randomTeamColor());
        else if (f.type === 'textarea') input = h('textarea', { class: 'input', rows: 3, maxlength: f.maxlength || null, placeholder: f.placeholder || '' }, f.value || '');
        else if (f.type === 'player') { const ac = playerPicker({ placeholder: f.placeholder, filter: f.filter }); input = ac.wrap; inputs[f.name] = ac.input; }
        else if (f.type === 'select') input = h('select', { class: 'input' }, (f.options || []).map(([v, l]) => h('option', { value: v, selected: String(v) === String(f.value) }, l)));
        else input = h('input', { class: 'input', type: f.type || 'text', value: f.value ?? '', min: f.min ?? null, max: f.max ?? null, step: f.step ?? null,
          maxlength: f.maxlength || null, placeholder: f.placeholder || '', required: !!f.required, autocomplete: 'off', list: f.list || null });
        if (!inputs[f.name]) inputs[f.name] = input.matches && input.matches('.color-field') ? input.querySelector('input[type=text]') : input;
        return h('label', { class: 'field' }, h('span', { class: 'field-label' }, f.label), input, f.hint ? h('span', { class: 'field-hint' }, f.hint) : null);
      }),
      h('div', { class: 'modal-actions' },
        h('button', { type: 'button', class: 'btn btn-ghost', onclick: () => close(null) }, 'Cancel'),
        h('button', { type: 'submit', class: 'btn btn-primary' }, submit)));
      return form;
    }, { onClose: v => resolve(v) });
  });
}

const TEAM_COLORS = ['#e8505b', '#f28c38', '#f2c94c', '#6fcf6a', '#2fc4a0', '#38b6e8', '#4f7cf0', '#8c63e8', '#d65cc9', '#a9b2bd'];
function randomTeamColor() { return TEAM_COLORS[Math.floor(Math.random() * TEAM_COLORS.length)]; }

/** Color picker + hex text, kept in sync. The text input holds the canonical value. */
function colorInput(value, onChange) {
  const v = validColor(value);
  const text = h('input', { class: 'input mono', type: 'text', value: v, maxlength: 7, spellcheck: 'false', 'aria-label': 'Hex colour' });
  const pick = h('input', { type: 'color', value: v, 'aria-label': 'Pick colour' });
  pick.addEventListener('input', () => { text.value = pick.value; onChange && onChange(pick.value); });
  text.addEventListener('input', () => {
    let t = text.value.trim(); if (t && t[0] !== '#') t = '#' + t;
    if (/^#[0-9a-fA-F]{6}$/.test(t)) { pick.value = t.toLowerCase(); text.classList.remove('invalid'); onChange && onChange(t.toLowerCase()); }
    else text.classList.add('invalid');
  });
  const swatches = h('div', { class: 'swatches' }, TEAM_COLORS.map(c => h('button', { type: 'button', class: 'swatch', style: { background: c }, title: c, 'aria-label': 'Use ' + c,
    onclick: () => { pick.value = c; text.value = c; text.classList.remove('invalid'); onChange && onChange(c); } })));
  return h('div', { class: 'color-field' }, h('div', { class: 'color-row' }, pick, text), swatches);
}

/* ------------------------------------------------------------------ *
 * Player autocomplete
 * ------------------------------------------------------------------ */
function playerPicker({ placeholder = 'Player name', filter, onPick, buttonText, buttonIcon = 'plus', onSubmit } = {}) {
  const input = h('input', { class: 'input', type: 'text', placeholder, autocomplete: 'off', spellcheck: 'false', role: 'combobox', 'aria-autocomplete': 'list', 'aria-expanded': 'false' });
  const list = h('ul', { class: 'ac-list', role: 'listbox' });
  let items = [], active = -1;
  const wrap = h('div', { class: 'ac' }, h('span', { class: 'ac-ico' }, icon('search', 15)), input, list);
  async function update() {
    const q = input.value.trim().toLowerCase();
    const all = await getPlayers();
    items = all.filter(p => (!filter || filter(p)) && (!q || p.name.toLowerCase().includes(q) || p.uuid === q))
      .sort((a, b) => (b.online - a.online) || (a.name.toLowerCase().startsWith(q) ? -1 : 0) - (b.name.toLowerCase().startsWith(q) ? -1 : 0) || a.name.localeCompare(b.name))
      .slice(0, 8);
    active = items.length ? 0 : -1;
    render();
  }
  function render() {
    rc(list, ...items.map((p, i) => h('li', { class: ['ac-item', i === active && 'active'], role: 'option',
      onmousedown: e => { e.preventDefault(); choose(p); } },
      avatar(p.name, p.uuid, { online: p.online, size: 'sm' }), h('span', { class: 'ac-name' }, p.name),
      p.teamName ? h('span', { class: 'ac-team' }, teamDot(p.teamColor), p.teamName) : null)));
    const open = items.length > 0 && document.activeElement === input;
    list.classList.toggle('open', open);
    input.setAttribute('aria-expanded', String(open));
  }
  function choose(p) { input.value = p.name; items = []; render(); onPick && onPick(p); }
  input.addEventListener('input', update);
  input.addEventListener('focus', update);
  input.addEventListener('blur', () => setTimeout(() => list.classList.remove('open'), 120));
  input.addEventListener('keydown', e => {
    if (e.key === 'ArrowDown' && items.length) { e.preventDefault(); active = (active + 1) % items.length; render(); }
    else if (e.key === 'ArrowUp' && items.length) { e.preventDefault(); active = (active - 1 + items.length) % items.length; render(); }
    else if (e.key === 'Enter') {
      if (list.classList.contains('open') && items[active] && items[active].name !== input.value) { e.preventDefault(); choose(items[active]); }
      else if (onSubmit) { e.preventDefault(); list.classList.remove('open'); onSubmit(input.value.trim()); }
    } else if (e.key === 'Escape') { list.classList.remove('open'); }
  });
  let row = wrap;
  if (onSubmit) {
    const btn = h('button', { type: 'button', class: 'btn btn-primary', onclick: () => onSubmit(input.value.trim()) }, icon(buttonIcon, 16), buttonText || 'Add');
    row = h('div', { class: 'ac-row' }, wrap, btn);
  }
  return { wrap: row, input, clear: () => { input.value = ''; } };
}

/* ------------------------------------------------------------------ *
 * Generic UI pieces
 * ------------------------------------------------------------------ */
function card(title, body, opts = {}) {
  return h('section', { class: ['card', opts.class] },
    title ? h('header', { class: 'card-head' }, h('h2', { class: 'card-title' }, opts.icon ? icon(opts.icon, 17) : null, title), opts.actions ? h('div', { class: 'card-actions' }, opts.actions) : null) : null,
    h('div', { class: ['card-body', opts.flush && 'flush'] }, body));
}
function meter(label, used, max, opts = {}) {
  const unlimited = max == null || max < 0;
  const pct = unlimited ? 0 : max === 0 ? 100 : Math.min(100, (used / max) * 100);
  const level = pct >= 100 ? 'full' : pct >= 80 ? 'high' : '';
  return h('div', { class: 'meter' },
    h('div', { class: 'meter-head' }, h('span', { class: 'meter-label' }, opts.icon ? icon(opts.icon, 15) : null, label),
      h('span', { class: 'meter-val' }, h('strong', null, fmtNum(used)), ' / ', unlimited ? '∞' : fmtNum(max))),
    h('div', { class: ['meter-bar', level], role: 'progressbar', 'aria-valuemin': 0, 'aria-valuemax': unlimited ? null : max, 'aria-valuenow': used, 'aria-label': label },
      h('span', { style: { width: (unlimited ? 4 : pct) + '%' } })));
}
function empty(iconName, title, text, action) {
  return h('div', { class: 'empty' }, h('div', { class: 'empty-ico' }, icon(iconName, 26)), h('strong', null, title), text ? h('p', null, text) : null, action || null);
}
function loading(text = 'Loading…') { return h('div', { class: 'loading' }, h('div', { class: 'spinner' }), h('span', null, text)); }
function errorBox(msg, retry) {
  return h('div', { class: 'empty error' }, h('div', { class: 'empty-ico' }, icon('info', 26)), h('strong', null, 'Something went wrong'), h('p', null, msg),
    retry ? h('button', { class: 'btn', type: 'button', onclick: retry }, icon('refresh', 16), 'Try again') : null);
}
function btn(text, opts = {}) {
  return h('button', { type: 'button', class: ['btn', opts.kind && 'btn-' + opts.kind, opts.size && 'btn-' + opts.size], disabled: opts.disabled, title: opts.title || null,
    onclick: async e => {
      if (!opts.onClick) return;
      const b = e.currentTarget; b.disabled = true; b.classList.add('busy');
      try { await opts.onClick(e); } finally { if (b.isConnected) { b.disabled = !!opts.disabled; b.classList.remove('busy'); } }
    } }, opts.icon ? icon(opts.icon, opts.size === 'sm' ? 14 : 16) : null, text);
}
function teamName(t) {
  return h('span', { class: 'team-name' }, teamDot(t.color), h('span', null, t.name));
}

/* ------------------------------------------------------------------ *
 * Team actions (shared by several views)
 * ------------------------------------------------------------------ */
async function createPartyFlow() {
  const v = await formDialog({ title: 'Create a party', intro: 'Parties share claims, chat and allies. You will become the owner.', submit: 'Create party', fields: [
    { name: 'name', label: 'Party name', required: true, maxlength: 32, placeholder: 'e.g. Northern Outpost' },
    { name: 'description', label: 'Description', type: 'textarea', maxlength: 200, placeholder: 'What is your party about?' },
    { name: 'color', label: 'Colour', type: 'color' }] });
  if (!v) return;
  if (!/^#[0-9a-fA-F]{6}$/.test(v.color)) v.color = randomTeamColor();
  const r = await act('/api/party/create', v, `Party “${v.name}” created.`);
  if (r) { await refreshState(); emit('team', {}); }
}
async function invitePlayerFlow(team) {
  const memberIds = new Set([...(team.members || []), ...(team.invited || [])].map(m => m.uuid));
  const v = await formDialog({ title: 'Invite a player', intro: `They will receive an invitation to join ${team.name}.`, submit: 'Send invite',
    fields: [{ name: 'player', label: 'Player', type: 'player', required: true, placeholder: 'Start typing a name…', filter: p => !memberIds.has(p.uuid) }] });
  if (v && v.player) await act(`/api/teams/${enc(team.id)}/invite`, { player: v.player }, `Invited ${v.player}.`);
}
async function addAllyFlow(team) {
  const ids = new Set([...(team.members || []), ...(team.allies || [])].map(m => m.uuid));
  const v = await formDialog({ title: 'Add an allied player', intro: 'Allies are trusted in your claims according to your team settings.', submit: 'Add ally',
    fields: [{ name: 'player', label: 'Player', type: 'player', required: true, placeholder: 'Start typing a name…', filter: p => !ids.has(p.uuid) }] });
  if (v && v.player) await act(`/api/teams/${enc(team.id)}/allies/add`, { player: v.player }, `${v.player} is now an ally.`);
}
async function respondInvite(t, accept) {
  if (accept) {
    const ok = await confirmDialog({ title: `Join ${t.name}?`, message: 'You will become a member of this party and share its claims.', confirm: 'Join party' });
    if (!ok) return;
    if (await act(`/api/teams/${enc(t.id)}/join`, {}, `You joined ${t.name}.`)) emit('team', {});
  } else if (await act(`/api/teams/${enc(t.id)}/decline`, {}, `Declined the invitation from ${t.name}.`)) emit('team', {});
}
async function leaveFlow(team) {
  const disband = team.myRank === 'owner' && (team.members || []).length <= 1;
  const ok = await confirmDialog(disband
    ? { title: 'Disband party?', message: `${team.name} will be deleted. Claims are released and allies are removed. This cannot be undone.`, confirm: 'Disband party', danger: true, typeToConfirm: team.name }
    : { title: 'Leave party?', message: `You will lose access to ${team.name}'s claims and chat. You need a new invite to come back.`, confirm: 'Leave party', danger: true });
  if (!ok) return;
  if (await act(`/api/teams/${enc(team.id)}/leave`, {}, disband ? 'Party disbanded.' : `You left ${team.name}.`)) { await refreshState(); location.hash = '#/dashboard'; }
}

/* ------------------------------------------------------------------ *
 * Router
 * ------------------------------------------------------------------ */
const ROUTES = {
  dashboard: { title: 'Dashboard', icon: 'dashboard', render: viewDashboard, group: 'Team' },
  team: { title: 'My team', group: 'Team', icon: 'team', render: viewTeam },
  friends: { title: 'Allies', group: 'Team', icon: 'friends', render: viewFriends },
  chat: { title: 'Chat', group: 'Team', icon: 'chat', render: viewChat, show: () => feature('teams') },
  claims: { title: 'Claims map', icon: 'claims', render: viewClaims, show: () => feature('claims'), group: 'Land' },
  myclaims: { title: 'My claims', group: 'Land', icon: 'flag', render: viewMyClaims, show: () => feature('claims') },
  trust: { title: 'Trust', group: 'Land', icon: 'key', render: viewTrust, show: () => feature('claims') },
  market: { title: 'Market', group: 'Land', icon: 'star', render: viewMarket, show: () => feature('claims') },
  livemap: { title: 'Live map', group: 'Server', icon: 'livemap', render: viewLiveMap, show: () => !!(S.session && S.session.bluemap && S.session.bluemap.enabled) },
  players: { title: 'Players', group: 'Server', icon: 'players', render: viewPlayers },
  admin: { title: 'Admin', group: 'Server', icon: 'admin', render: viewAdmin, show: isAdmin }
};
function feature(f) { const fs = S.session && S.session.features; return !fs || fs[f] !== false; }
let currentRoute = { name: null, cleanups: [] };

function buildNav() {
  const nav = $('#nav');
  const items = [];
  let group = null;
  for (const [k, r] of Object.entries(ROUTES)) {
    if (r.show && !r.show()) continue;
    if (r.group !== group) { group = r.group; items.push(h('div', { class: 'nav-section' }, group)); }
    items.push(h('a', { href: '#/' + k, class: 'nav-item', dataset: { route: k } }, icon(r.icon, 19), h('span', null, r.title), h('span', { class: 'nav-badge', dataset: { badge: k } })));
  }
  rc(nav, ...items);
}
function updateChrome() {
  const sess = S.session; if (!sess) return;
  $('#brand-name').textContent = (sess.server && sess.server.name) || 'Control Panel';
  $('#brand-sub').textContent = "Pengu's Teams" + (sess.server && sess.server.version ? ' · ' + sess.server.version : '');
  const p = me();
  rc($('#me'), avatar(p.name, p.uuid, { size: 'sm' }), h('span', { class: 'me-name' }, p.name, isAdmin() ? h('span', { class: 'badge type-admin' }, 'Admin') : null));
  const inv = (S.state && S.state.invites || []).length;
  setBadge('dashboard', inv);
  setBadge('chat', S.unreadChat);
  for (const a of document.querySelectorAll('.nav-item')) a.classList.toggle('active', a.dataset.route === currentRoute.name);
}
function setBadge(k, n) { const b = document.querySelector(`[data-badge="${k}"]`); if (b) { b.textContent = n > 99 ? '99+' : n || ''; b.classList.toggle('show', n > 0); } }

function route() {
  const raw = (location.hash || '').replace(/^#\/?/, '');
  const [name, ...rest] = raw.split('/');
  let r = ROUTES[name];
  if (!r || (r.show && !r.show())) { if (raw !== 'dashboard') { location.replace('#/dashboard'); } r = ROUTES.dashboard; }
  const routeName = Object.keys(ROUTES).find(k => ROUTES[k] === r);
  for (const fn of currentRoute.cleanups) { try { fn(); } catch (e) { console.error(e); } }
  const ctx = { name: routeName, arg: rest.map(decodeURIComponent).join('/') || null, cleanups: [], alive: true };
  ctx.on = (evt, fn) => ctx.cleanups.push(on(evt, fn));
  ctx.every = (fn, ms) => { const t = setInterval(() => { if (!document.hidden) fn(); }, ms); ctx.cleanups.push(() => clearInterval(t)); };
  ctx.cleanups.push(() => { ctx.alive = false; });
  currentRoute = ctx;
  if (routeName === 'chat') S.unreadChat = 0;
  closeSidebar();
  const view = $('#view');
  view.className = 'view view-' + routeName;
  rc(view, loading());
  $('#page-title').textContent = r.title;
  document.title = r.title + ' · ' + ((S.session && S.session.server && S.session.server.name) || 'Control Panel') + " – Pengu's Teams";
  updateChrome();
  Promise.resolve().then(() => r.render(view, ctx)).catch(e => {
    console.error(e);
    if (ctx.alive && e.status !== 401) rc(view, errorBox(e.message || String(e), route));
  });
  view.scrollTop = 0; window.scrollTo(0, 0);
}
function closeSidebar() { document.body.classList.remove('nav-open'); }

/* ------------------------------------------------------------------ *
 * View: Dashboard
 * ------------------------------------------------------------------ */
async function viewDashboard(view, ctx) {
  await getPlayers();
  const render = () => {
    if (!ctx.alive) return;
    const st = S.state || {}; const team = st.team; const sess = S.session; const p = me();
    const players = S.players || [];
    const online = players.filter(x => x.online);
    const isParty = team && team.type !== 'player';
    const members = (team && team.members) || [];
    const canManage = team && rankPower(team.myRank) >= RANK_POWER.officer && isParty;
    const limits = st.limits || {};

    const hero = h('div', { class: 'hero' },
      avatar(p.name, p.uuid, { size: 'lg' }),
      h('div', { class: 'hero-text' }, h('h2', null, 'Welcome back, ', h('span', { class: 'accent' }, p.name)),
        h('p', { class: 'muted' }, (sess.server && sess.server.motd) || 'Manage your team, allies and land from your browser.')),
      h('div', { class: 'hero-chips' },
        h('span', { class: 'chip' }, icon('server', 14), (sess.server && sess.server.name) || 'Server', sess.server && sess.server.version ? ' · ' + sess.server.version : ''),
        h('span', { class: 'chip' }, h('i', { class: 'presence-inline on' }), `${online.length} online`)));

    let teamCard;
    if (!team) teamCard = card('My team', errorBox('Team information is not available.'), { icon: 'team' });
    else if (!isParty) {
      teamCard = card('My team', empty('team', 'You are not in a party', 'Create a party to share claims, chat with teammates and team up with other parties – or accept an invitation below.',
        h('div', { class: 'row gap' }, btn('Create party', { kind: 'primary', icon: 'plus', onClick: createPartyFlow }))), { icon: 'team' });
    } else {
      const onl = members.filter(m => m.online).length;
      teamCard = h('section', { class: 'card team-card', style: { '--team': validColor(team.color) } },
        h('div', { class: 'team-card-band' }),
        h('div', { class: 'card-body' },
          h('div', { class: 'team-card-head' },
            h('div', { class: 'team-emblem' }, (team.name || '?').slice(0, 1).toUpperCase()),
            h('div', null, h('h2', { class: 'team-card-name' }, team.name), h('div', { class: 'row gap-sm wrap' }, typeBadge(team.type), rankBadge(team.myRank), h('span', { class: 'muted small mono' }, team.shortName || '')))),
          team.description ? h('p', { class: 'team-desc' }, team.description) : null,
          h('div', { class: 'stack-avatars' }, members.slice(0, 10).map(m => avatar(m.name, m.uuid, { online: m.online, title: `${m.name} (${RANK_LABEL[m.rank] || m.rank})` })),
            members.length > 10 ? h('span', { class: 'avatar more' }, '+' + (members.length - 10)) : null),
          h('p', { class: 'muted small' }, `${members.length} member${members.length === 1 ? '' : 's'} · ${onl} online · ${(team.allies || []).length + ((team.alliances && team.alliances.allied) || []).length} all${(team.allies || []).length + ((team.alliances && team.alliances.allied) || []).length === 1 ? 'y' : 'ies'}`),
          team.war && team.war.enemy ? h('a', { class: 'war-banner sm', href: '#/friends' }, icon('target', 18),
            h('div', { class: 'grow' }, h('strong', null, `At war with ${team.war.enemy.name}`), h('div', { class: 'small' }, 'You may raid each other’s claims')),
            h('div', { class: 'war-time' }, countdown(team.war.end))) : null,
          team.war && (team.war.incoming || []).length ? h('a', { class: 'notice notice-danger', href: '#/friends' }, icon('target', 16),
            `${team.war.incoming.map(t => t.name).join(', ')} declared war on your party – answer on the Allies page`) : null,
          h('div', { class: 'row gap wrap' },
            h('a', { class: 'btn btn-primary', href: '#/team' }, icon('team', 16), 'Manage team'),
            h('a', { class: 'btn', href: '#/chat' }, icon('chat', 16), 'Team chat'))));
    }

    const limCard = card('Limits', [
      meter('Claimed chunks', limits.claims && limits.claims.used, limits.claims && limits.claims.max, { icon: 'claims' }),
      meter('Force-loaded chunks', limits.forceLoads && limits.forceLoads.used, limits.forceLoads && limits.forceLoads.max, { icon: 'bolt' }),
      team && team.lives && team.lives.enabled ? livesView(team.lives) : null,
      feature('claims') ? h('div', { class: 'row gap-sm' }, h('a', { class: 'btn grow', href: '#/claims' }, icon('claims', 16), 'Claims map'), h('a', { class: 'btn grow', href: '#/myclaims' }, icon('flag', 16), 'My claims')) : null
    ], { icon: 'claims' });

    const invites = st.invites || [];
    const invCard = card('Invitations', invites.length ? h('ul', { class: 'list' }, invites.map(t => h('li', { class: 'list-item' },
      h('div', { class: 'team-emblem sm', style: { '--team': validColor(t.color) } }, (t.name || '?').slice(0, 1).toUpperCase()),
      h('div', { class: 'grow' }, h('strong', null, t.name), h('div', { class: 'muted small' }, `${typeBadgeText(t.type)} · ${t.memberCount} member${t.memberCount === 1 ? '' : 's'}`)),
      h('div', { class: 'row gap-sm' },
        btn('Accept', { kind: 'primary', size: 'sm', icon: 'check', onClick: () => respondInvite(t, true) }),
        btn('Decline', { size: 'sm', onClick: () => respondInvite(t, false) })))))
      : empty('mail', 'No pending invitations', 'When someone invites you to their party it shows up here.'),
    { icon: 'mail', actions: invites.length ? h('span', { class: 'badge accent' }, String(invites.length)) : null });

    const quick = card('Quick actions', h('div', { class: 'quick' },
      isParty ? (canManage ? quickBtn('userPlus', 'Invite player', () => invitePlayerFlow(team), 'Send a party invitation') : null) : quickBtn('plus', 'Create party', createPartyFlow, 'Start your own party'),
      isParty && canManage ? quickLink('friends', 'Allies', '#/friends', 'Ally with players and parties') : null,
      feature('claims') ? quickLink('claims', 'Claim land', '#/claims', 'Select chunks on the map') : null,
      feature('claims') ? quickLink('flag', 'My claims', '#/myclaims', 'Names, rules and trust per claim') : null,
      feature('claims') ? quickLink('star', 'Market', '#/market', 'Buy, sell and rent claims') : null,
      sess.bluemap && sess.bluemap.enabled ? quickLink('livemap', 'Live map', '#/livemap', 'BlueMap in the browser') : quickLink('players', 'Players', '#/players', 'Who is around')), { icon: 'star' });

    const s = st.settings || {};
    const srvCard = card('Server rules', h('dl', { class: 'kv' },
      h('dt', null, 'Party size limit'), h('dd', null, s.maxPartySize > 0 ? String(s.maxPartySize) : 'Unlimited'),
      h('dt', null, 'Limit mode'), h('dd', null, s.partyLimitMode === 'pool' ? 'Team pool' : prettyId(s.partyLimitMode || '–')),
      h('dt', null, 'Players online'), h('dd', null, `${online.length} / ${players.length} known`)), { icon: 'server' });

    rc(view, hero, h('div', { class: 'grid grid-dash' }, teamCard, limCard, invCard, quick, srvCard,
      onlineCard(online)));
  };
  render();
  ctx.on('state', render);
  ctx.on('players', async () => { await getPlayers(true); render(); });
}
function onlineCard(online) {
  return card('Online now', online.length ? h('ul', { class: 'people' }, online.slice(0, 8).map(p => h('li', null, avatar(p.name, p.uuid, { online: true, size: 'sm' }),
    h('span', { class: 'grow ellipsis' }, p.name), p.teamName && p.teamName !== p.name ? h('span', { class: 'muted small ellipsis team-name' }, teamDot(p.teamColor), p.teamName) : null)),
    online.length > 8 ? h('li', { class: 'muted small' }, h('a', { href: '#/players' }, `and ${online.length - 8} more…`)) : null)
    : empty('players', 'Nobody online', 'The server is quiet right now.'), { icon: 'players', actions: h('a', { class: 'link small', href: '#/players' }, 'All players') });
}
function typeBadgeText(t) { return { party: 'Party', server: 'Server team', player: 'Solo' }[t] || t; }
function quickBtn(ic, label, fn, sub) {
  return h('button', { type: 'button', class: 'quick-btn', disabled: !fn, onclick: fn || null }, h('span', { class: 'quick-ico' }, icon(ic, 20)), h('span', null, h('strong', null, label), h('small', null, sub)));
}
function quickLink(ic, label, href, sub) { return h('a', { class: 'quick-btn', href }, h('span', { class: 'quick-ico' }, icon(ic, 20)), h('span', null, h('strong', null, label), h('small', null, sub))); }
function livesView(l) {
  const max = Math.max(0, l.max || 0), rem = Math.max(0, l.remaining || 0);
  return h('div', { class: 'lives' }, h('div', { class: 'meter-head' }, h('span', { class: 'meter-label' }, icon('heart', 15), 'Team lives'), h('span', { class: 'meter-val' }, h('strong', null, String(rem)), ' / ' + max)),
    max <= 20 ? h('div', { class: 'hearts' }, Array.from({ length: max }, (_, i) => h('span', { class: ['heart', i < rem && 'full'] }, icon('heart', 16)))) : null);
}
function prettyId(s) { return String(s).replace(/^.*:/, '').replace(/_/g, ' ').replace(/\b\w/g, c => c.toUpperCase()).replace(/\bPvp\b/, 'PvP').replace(/\bId\b/, 'ID'); }

/* ------------------------------------------------------------------ *
 * View: Team
 * ------------------------------------------------------------------ */
const PROP_INFO = {
  'penguteams:display_name': ['Display name', 'Name shown in chat, lists and on the map.'],
  'penguteams:description': ['Description', 'A short line about your team.'],
  'penguteams:color': ['Team colour', 'Used for claims on maps and for the team name in chat.'],
  'penguteams:free_to_join': ['Free to join', 'Anyone can join without an invitation.'],
  'penguteams:max_msg_history_size': ['Chat history size', 'How many team chat messages are kept.'],
  'penguteams:allow_fake_players': ['Allow fake players', 'Let automated machines (fake players) act inside your claims.'],
  'penguteams:allow_named_fake_players': ['Trusted fake player names', 'Fake players with these names are always allowed.'],
  'penguteams:allow_fake_players_by_id': ['Trust fake players by owner', 'Allow fake players that act on behalf of a trusted player.'],
  'penguteams:entity_interact_mode': ['Entity interaction', 'Who may interact with entities such as villagers or item frames.'],
  'penguteams:nonliving_entity_attack_mode': ['Attack non-living entities', 'Who may break armour stands, paintings, minecarts…'],
  'penguteams:allow_explosions': ['Allow explosions', 'Explosions may damage blocks in your claims.'],
  'penguteams:allow_mob_griefing': ['Allow mob griefing', 'Mobs such as endermen may change blocks in your claims.'],
  'penguteams:claim_visibility': ['Claim visibility', 'Who can see your claims on maps.'],
  'penguteams:location_mode': ['Location visibility', 'Who can see your members on maps.'],
  'penguteams:block_edit_mode': ['Block editing', 'Who may place and break blocks.'],
  'penguteams:block_interact_mode': ['Block interaction', 'Who may use doors, chests, buttons…']
};
const PRIVACY_LABEL = { allies: 'Team & allies', private: 'Team only', public: 'Everyone' };
const GROUP_LABEL = { team: 'Team', claims: 'Claims & protection' };
const TEAM_PROP_IDS = new Set(['penguteams:display_name', 'penguteams:description', 'penguteams:color', 'penguteams:free_to_join', 'penguteams:max_msg_history_size']);

async function viewTeam(view, ctx) {
  let team = null, propsForm = null;
  const ownView = !ctx.arg;
  async function load() {
    const id = ctx.arg || (myTeam() && myTeam().id);
    if (!id) { await refreshState(); }
    const tid = ctx.arg || (myTeam() && myTeam().id);
    if (!tid) throw new Error('Your team could not be determined.');
    return api.get('/api/teams/' + enc(tid));
  }
  async function refresh(first) {
    let t;
    try { t = await load(); } catch (e) {
      if (!ctx.alive) return;
      if (first) rc(view, errorBox(e.message, () => refresh(true))); else if (e.status !== 401) toast(e.message, 'error');
      return;
    }
    if (!ctx.alive) return;
    team = t;
    render(first);
  }
  function render(first) {
    if (ownView && team.type === 'player') { rc(view, noParty()); return; }
    $('#page-title').textContent = ownView ? 'My team' : team.name;
    const canOfficer = rankPower(team.myRank) >= RANK_POWER.officer;
    const canEditProps = canOfficer || isAdmin();
    const keepForm = !first && propsForm && propsForm.dirty();
    if (!keepForm) propsForm = propertiesForm(team, canEditProps);
    else propsForm.notifyRemote();
    rc(view, 
      teamHeader(team),
      h('div', { class: 'grid grid-team' },
        h('div', { class: 'col' }, membersCard(team), team.invited && team.invited.length ? invitedCard(team) : null),
        h('div', { class: 'col' },
          canOfficer && team.type === 'party' ? card('Invite players', [h('p', { class: 'muted small' }, 'Invited players can accept from their dashboard or in game.'),
            invitePicker(team)], { icon: 'userPlus' }) : null,
          isAdmin() && team.type === 'party' ? adminMembersCard(team) : null,
          alliesMini(team),
          team.lives && team.lives.enabled ? card('Lives', livesView(team.lives), { icon: 'heart' }) : null,
          dangerCard(team))),
      propsForm.el);
  }
  function noParty() {
    const st = S.state || {};
    const invites = st.invites || [];
    const f = { name: '', description: '', color: randomTeamColor() };
    const nameIn = h('input', { class: 'input', type: 'text', maxlength: 32, placeholder: 'e.g. Northern Outpost', oninput: e => { f.name = e.target.value; } });
    const descIn = h('textarea', { class: 'input', rows: 2, maxlength: 200, placeholder: 'Optional', oninput: e => { f.description = e.target.value; } });
    return h('div', { class: 'grid grid-2' },
      card('Create a party', h('form', { class: 'form', onsubmit: async e => {
        e.preventDefault();
        if (!f.name.trim()) { nameIn.classList.add('invalid'); nameIn.focus(); return; }
        if (await act('/api/party/create', { name: f.name.trim(), description: f.description.trim(), color: f.color }, `Party “${f.name.trim()}” created.`)) { await refreshState(); refresh(true); }
      } },
      h('p', { class: 'muted' }, 'You are playing solo. A party lets you share claims and force-loads, chat privately and ally with other parties.'),
      h('label', { class: 'field' }, h('span', { class: 'field-label' }, 'Party name'), nameIn),
      h('label', { class: 'field' }, h('span', { class: 'field-label' }, 'Description'), descIn),
      h('div', { class: 'field' }, h('span', { class: 'field-label' }, 'Colour'), colorInput(f.color, c => { f.color = c; })),
      h('div', { class: 'row' }, h('button', { type: 'submit', class: 'btn btn-primary' }, icon('plus', 16), 'Create party'))), { icon: 'team' }),
      card('Invitations', invites.length ? h('ul', { class: 'list' }, invites.map(t => h('li', { class: 'list-item' }, teamName(t), h('span', { class: 'grow' }),
        btn('Accept', { kind: 'primary', size: 'sm', onClick: () => respondInvite(t, true) }), btn('Decline', { size: 'sm', onClick: () => respondInvite(t, false) }))))
        : empty('mail', 'No invitations', 'Ask a party officer to invite you, or join a party that is free to join from the Players page.'), { icon: 'mail' }));
  }
  await refresh(true);
  const onTeam = d => { if (!team || !d || !d.teamId || d.teamId === team.id || (myTeam() && d.teamId === myTeam().id)) refresh(false); };
  ctx.on('team', onTeam);
  ctx.on('players', () => refresh(false));
}

function teamHeader(team) {
  const members = team.members || [];
  const c = team.claims || {};
  const actions = [];
  if (team.myRank === 'invited') actions.push(btn('Accept invite', { kind: 'primary', icon: 'check', onClick: () => respondInvite(team, true) }), btn('Decline', { onClick: () => respondInvite(team, false) }));
  else if (team.freeToJoin && team.type === 'party' && rankPower(team.myRank) < RANK_POWER.member && myTeam() && myTeam().type === 'player')
    actions.push(btn('Join party', { kind: 'primary', icon: 'plus', onClick: () => respondInvite(team, true) }));
  if (rankPower(team.myRank) >= RANK_POWER.member && team.type !== 'player') actions.push(h('a', { class: 'btn', href: '#/chat' }, icon('chat', 16), 'Chat'));
  return h('section', { class: 'card team-header', style: { '--team': validColor(team.color) } },
    h('div', { class: 'team-card-band' }),
    h('div', { class: 'card-body team-header-body' },
      h('div', { class: 'team-emblem lg' }, (team.name || '?').slice(0, 1).toUpperCase()),
      h('div', { class: 'grow' },
        h('h2', { class: 'team-title' }, team.name),
        h('div', { class: 'row gap-sm wrap' }, typeBadge(team.type), rankBadge(team.myRank), team.freeToJoin ? h('span', { class: 'badge accent' }, 'Free to join') : null,
          h('span', { class: 'muted small mono', title: 'Short name used in commands' }, team.shortName || '')),
        team.description ? h('p', { class: 'team-desc' }, team.description) : null),
      actions.length ? h('div', { class: 'row gap-sm wrap team-header-actions' }, actions) : null),
    h('div', { class: 'stats' },
      stat('Members', members.length, `${members.filter(m => m.online).length} online`),
      stat('Allies', (team.allies || []).length + ((team.alliances && team.alliances.allied) || []).length, `${((team.alliances && team.alliances.allied) || []).length} parties · ${(team.allies || []).length} players`),
      stat('Claimed', c.claimed, c.maxClaims != null ? `of ${fmtNum(c.maxClaims)} chunks` : 'chunks'),
      stat('Force-loaded', c.forceLoaded, c.maxForceLoads != null ? `of ${fmtNum(c.maxForceLoads)} chunks` : 'chunks')));
}
function stat(label, value, sub) { return h('div', { class: 'stat' }, h('span', { class: 'stat-label' }, label), h('strong', { class: 'stat-value' }, fmtNum(value)), h('span', { class: 'stat-sub' }, sub)); }

function memberActions(team, m) {
  const my = team.myRank; const self = m.uuid === me().uuid;
  const out = [];
  if (self || team.type === 'player') return out;
  const tid = enc(team.id);
  if (my === 'owner') {
    if (m.rank === 'member') out.push(btn('Promote', { size: 'sm', icon: 'up', title: 'Make officer', onClick: async () => {
      if (await confirmDialog({ title: `Promote ${m.name}?`, message: 'Officers can invite and kick members, manage allies and alliances, and change team settings.', confirm: 'Promote to officer' }))
        await act(`/api/teams/${tid}/promote`, { player: m.uuid }, `${m.name} is now an officer.`);
    } }));
    if (m.rank === 'officer') out.push(btn('Demote', { size: 'sm', icon: 'down', title: 'Make member', onClick: async () => {
      if (await confirmDialog({ title: `Demote ${m.name}?`, message: 'They will become a regular member.', confirm: 'Demote to member' }))
        await act(`/api/teams/${tid}/demote`, { player: m.uuid }, `${m.name} is now a member.`);
    } }));
    if (rankPower(m.rank) >= RANK_POWER.member) out.push(btn('Make owner', { size: 'sm', icon: 'crown', onClick: async () => {
      if (await confirmDialog({ title: `Transfer ownership to ${m.name}?`, message: `${m.name} becomes the owner of ${team.name} and you become an officer. Only the new owner can undo this.`, confirm: 'Transfer ownership', danger: true }))
        await act(`/api/teams/${tid}/transfer`, { player: m.uuid }, `${m.name} now owns ${team.name}.`);
    } }));
  }
  if (rankPower(my) >= RANK_POWER.officer && rankPower(my) > rankPower(m.rank) && rankPower(m.rank) >= RANK_POWER.member) {
    out.push(btn('Kick', { size: 'sm', kind: 'danger-ghost', icon: 'x', onClick: async () => {
      if (await confirmDialog({ title: `Kick ${m.name}?`, message: `${m.name} will be removed from ${team.name} and lose access to its claims.`, confirm: 'Kick', danger: true }))
        await act(`/api/teams/${tid}/kick`, { player: m.uuid }, `${m.name} was kicked.`);
    } }));
  }
  return out;
}
function membersCard(team) {
  const order = m => -rankPower(m.rank);
  const members = [...(team.members || [])].sort((a, b) => order(a) - order(b) || (b.online - a.online) || a.name.localeCompare(b.name));
  const rows = members.map(m => {
    const acts = memberActions(team, m);
    return h('tr', null,
      h('td', { 'data-label': 'Player' }, h('div', { class: 'who' }, avatar(m.name, m.uuid, { online: m.online, size: 'sm' }), h('span', null, m.name),
        m.uuid === me().uuid ? h('span', { class: 'badge you' }, 'You') : null)),
      h('td', { 'data-label': 'Rank' }, rankBadge(m.rank)),
      h('td', { 'data-label': 'Status' }, onlineBadge(m.online)),
      h('td', { class: 'actions', 'data-label': 'Actions' }, acts.length ? h('div', { class: 'row gap-sm wrap end' }, acts) : h('span', { class: 'muted small' }, '—')));
  });
  return card(`Members (${members.length})`, h('div', { class: 'table-wrap' }, h('table', { class: 'table responsive' },
    h('thead', null, h('tr', null, h('th', null, 'Player'), h('th', null, 'Rank'), h('th', null, 'Status'), h('th', { class: 'actions' }, ''))),
    h('tbody', null, rows))), { icon: 'team', flush: true });
}
function invitedCard(team) {
  return card(`Pending invites (${team.invited.length})`, h('ul', { class: 'people' }, team.invited.map(p => h('li', null,
    avatar(p.name, p.uuid, { online: p.online, size: 'sm' }), h('span', { class: 'grow' }, p.name), h('span', { class: 'badge rank-invited' }, 'Invited')))), { icon: 'mail' });
}
function adminMembersCard(team) {
  const ids = new Set((team.members || []).map(m => m.uuid));
  const post = (action, name, text) => act(`/api/admin/teams/${enc(team.id)}/members`, { action, player: name }, text);
  const addPk = playerPicker({ placeholder: 'Add a player…', buttonText: 'Add', buttonIcon: 'plus', filter: p => !ids.has(p.uuid),
    onSubmit: async name => {
      if (!name) return toast('Enter a player name first.', 'info');
      if (await confirmDialog({ title: `Add ${name} to ${team.name}?`, message: `${name} joins straight away, without an invite. If they are in another party they must leave it first.`, confirm: 'Add member' }))
        if (await post('add', name, `${name} was added to ${team.name}.`)) addPk.clear();
    } });
  const others = (team.members || []).filter(m => m.rank !== 'owner');
  const sel = h('select', { class: 'input auto', 'aria-label': 'Member' }, others.map(m => h('option', { value: m.name }, m.name)));
  return card('Admin: members', [
    h('p', { class: 'muted small' }, 'Only server admins see this. Changes apply at once, even if the player is offline.'),
    h('div', { class: 'field' }, h('span', { class: 'field-label' }, 'Add member'), addPk.wrap),
    others.length ? h('div', { class: 'field' }, h('span', { class: 'field-label' }, 'Member'),
      h('div', { class: 'row gap-sm wrap' }, sel,
        btn('Make owner', { size: 'sm', icon: 'crown', onClick: async () => {
          if (await confirmDialog({ title: `Make ${sel.value} the owner of ${team.name}?`, message: 'The current owner becomes an officer.', confirm: 'Make owner', danger: true })) post('owner', sel.value);
        } }),
        btn('Remove', { size: 'sm', kind: 'danger-ghost', icon: 'trash', onClick: async () => {
          if (await confirmDialog({ title: `Remove ${sel.value} from ${team.name}?`, message: `${sel.value} loses access to the party's claims.`, confirm: 'Remove', danger: true })) post('remove', sel.value);
        } }))) : null], { icon: 'admin' });
}
function invitePicker(team) {
  const ids = new Set([...(team.members || []), ...(team.invited || [])].map(m => m.uuid));
  const pk = playerPicker({ placeholder: 'Invite by name…', buttonText: 'Invite', buttonIcon: 'userPlus', filter: p => !ids.has(p.uuid),
    onSubmit: async name => { if (!name) return toast('Enter a player name first.', 'info'); if (await act(`/api/teams/${enc(team.id)}/invite`, { player: name }, `Invited ${name}.`)) pk.clear(); } });
  return pk.wrap;
}
function alliesMini(team) {
  const allies = team.allies || [];
  const canOfficer = rankPower(team.myRank) >= RANK_POWER.officer && team.type === 'party';
  return card(`Allies (${allies.length + ((team.alliances && team.alliances.allied) || []).length})`, [
    ((team.alliances && team.alliances.allied) || []).length ? h('ul', { class: 'people' }, team.alliances.allied.slice(0, 6).map(t => h('li', null, h('span', { class: 'team-avatar sm', style: { background: validColor(t.color) } }, (t.name || '?').slice(0, 1).toUpperCase()), h('span', { class: 'grow' }, t.name), h('span', { class: 'badge' }, 'Party')))) : null,
    allies.length ? h('ul', { class: 'people' }, allies.slice(0, 8).map(a => h('li', null, avatar(a.name, a.uuid, { online: a.online, size: 'sm' }), h('span', { class: 'grow' }, a.name), onlineBadge(a.online))))
      : ((team.alliances && team.alliances.allied) || []).length ? null : h('p', { class: 'muted small' }, 'No allies yet. Allies are trusted in your claims according to the protection settings below.'),
    allies.length > 8 ? h('p', { class: 'muted small' }, `and ${allies.length - 8} more…`) : null,
    rankPower(team.myRank) >= RANK_POWER.member ? h('a', { class: 'btn btn-block', href: '#/friends' }, icon('friends', 16), canOfficer ? 'Manage allies' : 'View allies') : null
  ], { icon: 'friends' });
}
function dangerCard(team) {
  if (rankPower(team.myRank) < RANK_POWER.member || team.type !== 'party') return null;
  const n = (team.members || []).length;
  if (team.myRank === 'owner' && n > 1) {
    return card('Leave party', [h('p', { class: 'muted small' }, 'You own this party. Transfer ownership to another member (“Make owner”) before you can leave.'),
      btn('Leave party', { kind: 'danger', icon: 'door', disabled: true, title: 'Transfer ownership first' })], { icon: 'door', class: 'danger-zone' });
  }
  const disband = team.myRank === 'owner';
  return card(disband ? 'Disband party' : 'Leave party', [h('p', { class: 'muted small' }, disband ? 'You are the only member. Disbanding deletes the party and releases its claims.' : 'Leave this party. You need a new invitation to rejoin.'),
    btn(disband ? 'Disband party' : 'Leave party', { kind: 'danger', icon: disband ? 'trash' : 'door', onClick: () => leaveFlow(team) })], { icon: 'door', class: 'danger-zone' });
}

/** Builds the settings form from team.properties. */
function propertiesForm(team, canEdit) {
  const props = team.properties || [];
  const values = new Map(props.map(p => [p.id, clone(p.value)]));
  const original = new Map(props.map(p => [p.id, JSON.stringify(p.value)]));
  const bar = h('div', { class: 'save-bar' });
  const remoteNote = h('div', { class: 'notice hidden' }, icon('info', 16), 'These settings were changed by someone else. Saving will overwrite their changes.');
  const el = card('Team settings', [], { icon: 'admin', class: 'props-card' });
  const body = el.querySelector('.card-body');
  function dirtyIds() { return props.filter(p => JSON.stringify(values.get(p.id)) !== original.get(p.id)).map(p => p.id); }
  function updateBar() {
    const d = dirtyIds();
    bar.classList.toggle('show', d.length > 0);
    rc(bar, h('span', null, h('strong', null, String(d.length)), ` unsaved change${d.length === 1 ? '' : 's'}`), h('span', { class: 'grow' }),
      btn('Revert', { kind: 'ghost', onClick: () => { for (const p of props) values.set(p.id, clone(p.value)); build(); } }),
      btn('Save changes', { kind: 'primary', icon: 'check', onClick: save }));
  }
  async function save() {
    const out = {};
    for (const id of dirtyIds()) out[id] = values.get(id);
    const r = await act(`/api/teams/${enc(team.id)}/properties`, { values: out }, 'Team settings saved.');
    if (r) { for (const id of Object.keys(out)) { original.set(id, JSON.stringify(out[id])); const p = props.find(x => x.id === id); if (p) p.value = clone(out[id]); } remoteNote.classList.add('hidden'); updateBar(); emit('team', { teamId: team.id }); }
  }
  function build() {
    if (!props.length) { rc(body, empty('admin', 'No settings', 'This team has no editable properties.')); return; }
    const groups = new Map();
    for (const p of props) { const ns = TEAM_PROP_IDS.has(p.id) ? 'team' : p.id.startsWith('penguteams:') ? 'claims' : (p.id.includes(':') ? p.id.split(':')[0] : 'other'); if (!groups.has(ns)) groups.set(ns, []); groups.get(ns).push(p); }
    rc(body, 
      !canEdit ? h('div', { class: 'notice' }, icon('info', 16), 'Only officers and the owner can change these settings.') : null,
      remoteNote,
      ...[...groups.entries()].map(([ns, list]) => h('div', { class: 'prop-group' },
        h('h3', { class: 'prop-group-title' }, GROUP_LABEL[ns] || prettyId(ns)),
        h('div', { class: 'props' }, list.map(p => propRow(p, canEdit && p.editable !== false))))),
      bar);
    updateBar();
  }
  function propRow(p, editable) {
    const [label, desc] = PROP_INFO[p.id] || [prettyId(p.id), ''];
    const set = v => { values.set(p.id, v); row.classList.toggle('changed', JSON.stringify(v) !== original.get(p.id)); updateBar(); resetBtn.hidden = !editable || JSON.stringify(v) === JSON.stringify(p.default); };
    const ctrl = propControl(p, values.get(p.id), set, !editable);
    const resetBtn = h('button', { type: 'button', class: 'icon-btn sm', title: 'Reset to default', 'aria-label': 'Reset to default', hidden: !editable || p.default === undefined || JSON.stringify(values.get(p.id)) === JSON.stringify(p.default),
      onclick: () => { set(clone(p.default)); const fresh = propControl(p, values.get(p.id), set, !editable); rc(ctrlBox, fresh); } }, icon('refresh', 14));
    const ctrlBox = h('div', { class: 'prop-ctrl' }, ctrl);
    const row = h('div', { class: ['prop', `prop-${p.type}`, !editable && 'readonly'] },
      h('div', { class: 'prop-text' }, h('div', { class: 'prop-label' }, label, resetBtn), desc ? h('div', { class: 'prop-desc' }, desc) : null, isAdmin() ? h('code', { class: 'prop-id' }, p.id) : null),
      ctrlBox);
    return row;
  }
  build();
  return { el, dirty: () => dirtyIds().length > 0, notifyRemote: () => remoteNote.classList.remove('hidden') };
}
function clone(v) { return v == null ? v : JSON.parse(JSON.stringify(v)); }
function propControl(p, value, set, disabled) {
  switch (p.type) {
    case 'boolean': {
      const cb = h('input', { type: 'checkbox', checked: !!value, disabled, onchange: e => set(e.target.checked) });
      return h('label', { class: 'switch' }, cb, h('span', { class: 'switch-track' }), h('span', { class: 'switch-text' }, ''));
    }
    case 'int': case 'double': {
      const step = p.type === 'int' ? 1 : 'any';
      const inp = h('input', { class: 'input num', type: 'number', value: value ?? '', step, min: p.min ?? null, max: p.max ?? null, disabled,
        oninput: e => {
          const raw = e.target.value; let n = p.type === 'int' ? parseInt(raw, 10) : parseFloat(raw);
          const bad = raw === '' || Number.isNaN(n) || (p.min != null && n < p.min) || (p.max != null && n > p.max);
          e.target.classList.toggle('invalid', bad);
          if (!bad) set(n);
        } });
      const range = p.min != null || p.max != null ? h('span', { class: 'field-hint' }, `${p.min ?? '−∞'} – ${p.max ?? '∞'}`) : null;
      return h('div', { class: 'num-wrap' }, inp, range);
    }
    case 'color': return colorInput(value, c => set(c));
    case 'enum': case 'privacy_mode': {
      const opts = p.options && p.options.length ? p.options : ['allies', 'private', 'public'];
      return h('select', { class: 'input', disabled, onchange: e => set(e.target.value) },
        opts.map(o => h('option', { value: o, selected: o === value }, p.type === 'privacy_mode' ? (PRIVACY_LABEL[o] || prettyId(o)) : prettyId(o))));
    }
    case 'string_list': case 'string_set': return listEditor(Array.isArray(value) ? value : [], set, disabled, p.type === 'string_set');
    default: {
      if (p.type === 'string' && p.options && p.options.length) return propControl({ ...p, type: 'enum' }, value, set, disabled);
      const long = p.id.endsWith('description');
      const inp = h(long ? 'textarea' : 'input', { class: 'input', type: 'text', value: value ?? '', rows: long ? 2 : null, disabled, oninput: e => set(e.target.value) });
      if (long) inp.value = value ?? '';
      return inp;
    }
  }
}
function listEditor(list, set, disabled, unique) {
  let items = [...list];
  const chips = h('div', { class: 'chips' });
  const inp = h('input', { class: 'input', type: 'text', placeholder: 'Add entry…', disabled, onkeydown: e => { if (e.key === 'Enter') { e.preventDefault(); add(); } } });
  function add() {
    const v = inp.value.trim(); if (!v) return;
    if (unique && items.includes(v)) { toast(`“${v}” is already in the list.`, 'info'); return; }
    items.push(v); inp.value = ''; draw(); set([...items]);
  }
  function draw() {
    rc(chips, ...(items.length ? items.map((it, i) => h('span', { class: 'chip-item' }, h('span', null, it),
      disabled ? null : h('button', { type: 'button', 'aria-label': 'Remove ' + it, onclick: () => { items.splice(i, 1); draw(); set([...items]); } }, icon('x', 12))))
      : [h('span', { class: 'muted small' }, 'Empty list')]));
  }
  draw();
  return h('div', { class: 'list-editor' }, chips, disabled ? null : h('div', { class: 'ac-row' }, inp, h('button', { type: 'button', class: 'btn', onclick: add }, icon('plus', 15), 'Add')));
}

/* ------------------------------------------------------------------ *
 * View: Allies (allied parties and allied players)
 * ------------------------------------------------------------------ */
async function viewFriends(view, ctx) {
  let filter = 'all';
  async function render() {
    const st = S.state; const t0 = myTeam();
    if (!t0) { rc(view, errorBox('Team information is not available.', render)); return; }
    if (t0.type === 'player') {
      rc(view, card(null, empty('friends', 'Allies belong to a party', 'Allies are shared by everyone in a party. Create one or accept an invitation, then ally with players or whole parties.',
        h('div', { class: 'row gap' }, btn('Create party', { kind: 'primary', icon: 'plus', onClick: createPartyFlow }), h('a', { class: 'btn', href: '#/dashboard' }, 'View invitations')))));
      return;
    }
    let team;
    try { team = await api.get('/api/teams/' + enc(t0.id)); } catch (e) { if (ctx.alive) rc(view, errorBox(e.message, render)); return; }
    const players = await getPlayers();
    if (!ctx.alive) return;
    const byId = new Map(players.map(p => [p.uuid, p]));
    const canManage = rankPower(team.myRank) >= RANK_POWER.officer;
    const allies = [...(team.allies || [])].sort((a, b) => (b.online - a.online) || a.name.localeCompare(b.name));
    const shown = allies.filter(a => filter === 'all' || (filter === 'online' ? a.online : !a.online));
    const memberIds = new Set((team.members || []).map(m => m.uuid));
    const allyIds = new Set(allies.map(a => a.uuid));
    const picker = canManage ? playerPicker({ placeholder: 'Add an allied player by name…', buttonText: 'Add ally', buttonIcon: 'userPlus',
      filter: p => !memberIds.has(p.uuid) && !allyIds.has(p.uuid),
      onSubmit: async name => { if (!name) return toast('Enter a player name first.', 'info'); if (await act(`/api/teams/${enc(team.id)}/allies/add`, { player: name }, `${name} is now an ally of ${team.name}.`)) { picker.clear(); render(); } } }) : null;
    const tabs = h('div', { class: 'seg', role: 'tablist' }, [['all', `All (${allies.length})`], ['online', `Online (${allies.filter(a => a.online).length})`], ['offline', 'Offline']].map(([k, l]) =>
      h('button', { type: 'button', role: 'tab', class: ['seg-btn', filter === k && 'active'], 'aria-selected': String(filter === k), onclick: () => { filter = k; render(); } }, l)));
    let allTeams = [];
    try { allTeams = (await api.get('/api/teams')) || []; } catch (e) { /* the alliance picker just stays empty */ }
    if (!ctx.alive) return;
    rc(view,
      alliancesCard(team, allTeams, render),
      warCard(team, allTeams, render),
      h('div', { class: 'friends-hero card' }, h('div', { class: 'card-body' },
        h('div', { class: 'row gap wrap' }, h('div', { class: 'grow' }, h('h2', { class: 'section-title' }, icon('friends', 18), ' Allied players'),
          h('p', { class: 'muted' }, 'Single players your party trusts, even if they are not in an allied party. Like allied parties, they may build, open containers and use machines in your claims (as your team settings allow) and see your claims and positions on maps.')),
        canManage ? null : h('div', { class: 'notice' }, icon('info', 16), 'Only officers and the owner can add or remove allies.')),
        picker ? picker.wrap : null)),
      h('div', { class: 'row between wrap gap toolbar-row' }, tabs, h('a', { class: 'link small', href: '#/players' }, 'Browse all players →')),
      shown.length ? h('div', { class: 'friend-grid' }, shown.map(a => {
        const p = byId.get(a.uuid);
        return h('div', { class: ['friend', a.online && 'online'] },
          avatar(a.name, a.uuid, { online: a.online, size: 'lg' }),
          h('div', { class: 'friend-info' }, h('strong', null, a.name), h('div', { class: 'row gap-sm wrap' }, onlineBadge(a.online),
            p && p.teamName && p.teamId !== team.id && p.teamId !== p.uuid && p.teamName !== p.name ? h('span', { class: 'muted small team-name' }, teamDot(p.teamColor), p.teamName) : null)),
          canManage ? h('button', { type: 'button', class: 'icon-btn danger', title: 'Remove ally', 'aria-label': 'Remove ' + a.name, onclick: async () => {
            if (await confirmDialog({ title: `Remove ${a.name} as an ally?`, message: `${a.name} will no longer be trusted in ${team.name}'s claims.`, confirm: 'Remove ally', danger: true })) {
              if (await act(`/api/teams/${enc(team.id)}/allies/remove`, { player: a.uuid }, `${a.name} is no longer an ally.`)) render();
            } } }, icon('trash', 16)) : null);
      })) : card(null, empty('friends', allies.length ? 'No allied players match this filter' : 'No allied players yet', allies.length ? null : (canManage ? 'Add someone you trust using the box above.' : 'Ask an officer to add allies.'))));
  }
  await render();
  ctx.on('team', () => render());
  ctx.on('players', async () => { await getPlayers(true); render(); });
}

/* ------------------------------------------------------------------ *
 * View: Trust (per-player trust in a team's claims, like /trust, /untrust, /trustlist)
 * ------------------------------------------------------------------ */
const TRUST_LEVELS = [
  { id: 'access', label: 'Access', cmd: '/accesstrust', desc: 'Use doors, trapdoors, gates, buttons, levers, pressure plates and beds.' },
  { id: 'container', label: 'Container', cmd: '/containertrust', desc: 'Also open chests, furnaces and other blocks with an inventory, and interact with animals, villagers, item frames and armour stands.' },
  { id: 'build', label: 'Build', cmd: '/trust', desc: 'Also place and break blocks, use buckets, edit signs and hit non-living entities.' },
  { id: 'manager', label: 'Permission', cmd: '/permissiontrust', desc: 'Also manage this trust list. Can grant up to Build; only the owner, officers and operators can grant or remove Permission.' }
];
const TRUST_BY_ID = Object.fromEntries(TRUST_LEVELS.map(l => [l.id, l]));
/** Allied parties: list, requests both ways, and (for officers) request / accept / decline / end. */
function alliancesCard(team, allTeams, refresh) {
  const al = team.alliances || { allied: [], outgoing: [], incoming: [], canManage: false };
  const can = al.canManage;
  const post = async (action, other, okText) => { if (await act(`/api/teams/${enc(team.id)}/alliance`, { action, team: other.id || other }, okText)) refresh(); };
  const row = (t, actions, note) => h('li', { class: 'list-item' },
    h('span', { class: 'team-avatar sm', style: { background: validColor(t.color) } }, (t.name || '?').slice(0, 1).toUpperCase()),
    h('div', { class: 'grow' }, h('strong', null, t.name), note ? h('div', { class: 'muted small' }, note) : null),
    can ? h('div', { class: 'row gap-sm' }, actions) : null);
  const known = new Set([team.id, ...al.allied.map(t => t.id), ...al.outgoing.map(t => t.id), ...al.incoming.map(t => t.id)]);
  const candidates = allTeams.filter(t => t.type === 'party' && !known.has(t.id)).sort((a, b) => a.name.localeCompare(b.name));
  let form = null;
  if (can) {
    const sel = h('select', { class: 'input', 'aria-label': 'Party to ally with' }, h('option', { value: '' }, candidates.length ? 'Choose a party…' : 'No other parties yet'),
      candidates.map(t => h('option', { value: t.id }, `${t.name} (${t.memberCount} member${t.memberCount === 1 ? '' : 's'})`)));
    form = h('form', { class: 'ac-row', onsubmit: async e => { e.preventDefault(); if (!sel.value) return toast('Choose a party first.', 'info'); await post('request', sel.value); } },
      sel, h('button', { type: 'submit', class: 'btn btn-primary', disabled: !candidates.length }, icon('plus', 16), 'Ask to ally'));
  }
  const items = [
    ...al.incoming.map(t => row(t, [btn('Accept', { kind: 'primary', size: 'sm', icon: 'check', onClick: () => post('accept', t) }),
      btn('Decline', { size: 'sm', icon: 'x', onClick: () => post('decline', t) })], 'Wants to be allies with your party')),
    ...al.allied.map(t => row(t, [btn('End alliance', { kind: 'danger-ghost', size: 'sm', icon: 'x', onClick: async () => {
      if (await confirmDialog({ title: `End the alliance with ${t.name}?`, message: `${t.name}'s members lose ally access to your claims, and yours to theirs.`, confirm: 'End alliance', danger: true })) await post('end', t);
    } })], 'Allied party')),
    ...al.outgoing.map(t => row(t, [btn('Withdraw', { size: 'sm', icon: 'x', onClick: () => post('decline', t) })], 'Waiting for their answer'))
  ];
  return card('Allied parties', [
    h('p', { class: 'muted small' }, 'Every member of an allied party counts as an ally of yours, and you of theirs: allies can use your claims as your team settings allow (', h('a', { href: '#/team' }, 'Team settings'), '). Talk to all allies on the ', h('a', { href: '#/chat', onclick: () => { S.chatMode = 'ally'; } }, 'Chat'), ' page (Allies tab) or in game with ', h('code', null, '/allychat <message>'), '.'),
    form,
    items.length ? h('ul', { class: 'list' }, items) : h('p', { class: 'muted small' }, can ? 'No allied parties yet. Choose one above to send a request.' : 'No allied parties yet. Officers can send alliance requests.'),
    al.max > 0 ? h('p', { class: 'muted small' }, `A party can have at most ${al.max} alliances.`) : null
  ], { icon: 'team', class: 'alliances-card' });
}

function countdown(end) {
  const el = h('span', { class: 'mono' });
  const upd = () => {
    const ms = Math.max(0, end - Date.now()), sec = Math.floor(ms / 1000);
    el.textContent = sec >= 3600 ? `${Math.floor(sec / 3600)}:${String(Math.floor(sec / 60) % 60).padStart(2, '0')}:${String(sec % 60).padStart(2, '0')}` : `${Math.floor(sec / 60)}:${String(sec % 60).padStart(2, '0')}`;
    if (ms <= 0 || (el.isConnected === false && el.dataset.started)) { clearInterval(timer); }
    el.dataset.started = '1';
  };
  const timer = setInterval(upd, 1000); upd();
  return el;
}

function warCard(team, allTeams, refresh) {
  const w = team.war;
  if (!w || !w.enabled) return null;
  const can = w.canManage;
  const post = async (action, other, extra, okText) => { if (await act(`/api/teams/${enc(team.id)}/war`, Object.assign({ action, team: other.id || other }, extra || {}), okText)) refresh(); };
  const allied = new Set(((team.alliances && team.alliances.allied) || []).map(t => t.id));
  const body = [h('p', { class: 'muted small' }, 'A war is agreed by both parties. While it lasts, members of the two parties can break, place and open things in each other’s claims (team claims and members’ personal claims). Everyone else stays protected, and claims are protected again when the time runs out.')];
  if (w.enemy) {
    body.unshift(h('div', { class: 'war-banner' }, icon('target', 22),
      h('div', { class: 'grow' }, h('strong', null, `At war with ${w.enemy.name}`), h('div', { class: 'small' }, 'Your parties may raid each other’s claims.')),
      h('div', { class: 'war-time' }, countdown(w.end), h('div', { class: 'small muted' }, 'left'))));
  }
  const rows = [
    ...w.incoming.map(t => h('li', { class: 'list-item' }, h('span', { class: 'team-avatar sm', style: { background: validColor(t.color) } }, (t.name || '?').slice(0, 1).toUpperCase()),
      h('div', { class: 'grow' }, h('strong', null, t.name), h('div', { class: 'muted small' }, `Declared war on you for ${t.minutes} minutes · answer within `, countdown(t.expires))),
      can ? h('div', { class: 'row gap-sm' },
        btn('Accept war', { kind: 'danger', size: 'sm', icon: 'target', onClick: async () => {
          if (await confirmDialog({ title: `Go to war with ${t.name}?`, message: `For ${t.minutes} minutes, ${t.name} can raid your party's claims, and you theirs.`, confirm: 'Accept war', danger: true })) await post('accept', t, null, 'War accepted.');
        } }),
        btn('Decline', { size: 'sm', icon: 'x', onClick: () => post('decline', t, null, 'Declined.') })) : null)),
    ...w.outgoing.map(t => h('li', { class: 'list-item' }, h('span', { class: 'team-avatar sm', style: { background: validColor(t.color) } }, (t.name || '?').slice(0, 1).toUpperCase()),
      h('div', { class: 'grow' }, h('strong', null, t.name), h('div', { class: 'muted small' }, `Waiting for them to accept (${t.minutes} min) · expires in `, countdown(t.expires))),
      can ? btn('Withdraw', { size: 'sm', icon: 'x', onClick: () => post('decline', t, null, 'Declaration withdrawn.') }) : null))
  ];
  if (rows.length) body.push(h('ul', { class: 'list' }, rows));
  if (can && !w.enemy) {
    const candidates = allTeams.filter(t => t.type === 'party' && t.id !== team.id && !allied.has(t.id)).sort((a, b) => a.name.localeCompare(b.name));
    const sel = h('select', { class: 'input', 'aria-label': 'Party to declare war on' }, h('option', { value: '' }, candidates.length ? 'Choose a party…' : 'No other parties'),
      candidates.map(t => h('option', { value: t.id }, t.name)));
    const steps = []; for (let m = w.minMinutes; m <= w.maxMinutes; m += m < 60 ? 15 : 30) steps.push(m);
    if (!steps.includes(w.maxMinutes)) steps.push(w.maxMinutes);
    const len = h('select', { class: 'input auto', 'aria-label': 'War length' }, steps.map(m => h('option', { value: m, selected: m === Math.min(60, w.maxMinutes) }, m >= 60 && m % 60 === 0 ? `${m / 60} hour${m === 60 ? '' : 's'}` : m >= 60 ? `${Math.floor(m / 60)} h ${m % 60} min` : `${m} min`)));
    body.push(h('form', { class: 'ac-row', onsubmit: async e => {
      e.preventDefault();
      if (!sel.value) return toast('Choose a party first.', 'info');
      const t = candidates.find(c => c.id === sel.value);
      if (await confirmDialog({ title: `Declare war on ${t.name}?`, message: `If an officer of ${t.name} accepts within 10 minutes, your parties can raid each other's claims for ${len.selectedOptions[0].textContent}.`, confirm: 'Declare war', danger: true }))
        await post('declare', sel.value, { minutes: Number(len.value) });
    } }, sel, len, h('button', { type: 'submit', class: 'btn btn-danger', disabled: !candidates.length }, icon('target', 16), 'Declare war')));
  } else if (!can && !w.enemy && !rows.length) body.push(h('p', { class: 'muted small' }, 'Only officers and the owner can declare or accept wars.'));
  return card('War', body, { icon: 'target', class: w.enemy ? 'war-card at-war' : 'war-card' });
}

function trustBadge(level) { const l = TRUST_BY_ID[level]; return h('span', { class: ['badge', 'trust-' + level] }, l ? l.label : prettyId(level || '?')); }

async function viewTrust(view, ctx) {
  let teams = [], teamId = ctx.arg || null, data = null, addBox = null, addKey = '';
  async function load(first) {
    try {
      if (first) teams = (await api.get('/api/trust/teams')) || [];
      if (!teamId) teamId = ((teams.find(t => t.own) || teams[0]) || {}).id || null;
      if (!teamId) { if (ctx.alive) rc(view, card(null, empty('key', 'No team', 'Join the server once so your team exists.'))); return; }
      const d = await api.get(`/api/teams/${enc(teamId)}/trust`);
      if (!ctx.alive) return;
      data = d;
    } catch (e) {
      if (!ctx.alive) return;
      if (first) rc(view, errorBox(e.message, () => load(true))); else if (e.status !== 401) toast(e.message, 'error');
      return;
    }
    render();
  }
  const use = r => { if (r && r.trust) { data = r.trust; render(); } };
  function addForm(team, levels) {
    const grantable = levels.filter(l => l.grantable);
    const key = team.id + '|' + grantable.map(l => l.id).join(',');
    if (addBox && addKey === key) return addBox;
    addKey = key;
    const sel = h('select', { class: 'input auto', 'aria-label': 'Trust level' },
      grantable.map(l => h('option', { value: l.id, selected: l.id === 'build' }, (TRUST_BY_ID[l.id] || l).label || l.name)));
    const pk = playerPicker({ placeholder: 'Player name (online or offline)…',
      filter: p => p.uuid !== me().uuid && p.teamId !== team.id && !(data.trusted || []).some(t => t.uuid === p.uuid) });
    const submit = async e => {
      e.preventDefault();
      const name = pk.input.value.trim();
      if (!name) { toast('Enter a player name first.', 'info'); pk.input.focus(); return; }
      const r = await act(`/api/teams/${enc(team.id)}/trust`, { player: name, level: sel.value }, `${name} is now trusted.`);
      if (r) { pk.clear(); use(r); }
    };
    addBox = card('Trust a player', h('form', { class: 'form trust-add', onsubmit: submit },
      h('p', { class: 'muted small' }, 'Trust here applies to every claim of this team, in all dimensions. Members never need it. To trust someone in one claim only, open it under ', h('a', { href: '#/myclaims' }, 'My claims'), '.'),
      h('div', { class: 'ac-row' }, pk.wrap, sel, h('button', { type: 'submit', class: 'btn btn-primary' }, icon('key', 16), 'Trust'))), { icon: 'userPlus' });
    return addBox;
  }
  function render() {
    if (!ctx.alive || !data) return;
    const team = data.team || {}; const levels = data.levels || TRUST_LEVELS.map(l => ({ id: l.id, grantable: false }));
    const list = data.trusted || [];
    const canManage = !!team.canManage;
    const grantable = new Set(levels.filter(l => l.grantable).map(l => l.id));
    const picker = teams.length > 1 ? h('select', { class: 'input auto', 'aria-label': 'Team', onchange: e => { location.hash = '#/trust/' + enc(e.target.value); } },
      teams.map(t => h('option', { value: t.id, selected: t.id === team.id }, t.own ? `${t.name} (my team)` : `${t.name}${t.myTrust ? ' · ' + (TRUST_BY_ID[t.myTrust] || {}).label + ' trust' : ''}`))) : null;
    const head = h('section', { class: 'card team-header', style: { '--team': validColor(team.color) } },
      h('div', { class: 'team-card-band' }),
      h('div', { class: 'card-body team-header-body' },
        h('div', { class: 'team-emblem lg' }, (team.name || '?').slice(0, 1).toUpperCase()),
        h('div', { class: 'grow' }, h('h2', { class: 'team-title' }, 'Trust in ', h('span', { style: { color: validColor(team.color) } }, team.name || '?'), '’s claims'),
          h('div', { class: 'row gap-sm wrap' }, typeBadge(team.type), team.myTrust ? h('span', null, 'You have ', trustBadge(team.myTrust), ' trust') : null,
            h('span', { class: 'muted small' }, `${list.length} trusted player${list.length === 1 ? '' : 's'}`))),
        picker ? h('div', { class: 'team-header-actions' }, picker) : null));
    const levelsCard = card('Trust levels', h('ul', { class: 'trust-levels' }, TRUST_LEVELS.map((l, i) => h('li', { class: ['trust-level', 'trust-' + l.id] },
      h('div', { class: 'row gap-sm' }, h('span', { class: 'trust-step' }, String(i + 1)), h('strong', null, l.label), h('code', { class: 'small muted' }, l.cmd)),
      h('p', { class: 'muted small' }, l.desc)))), { icon: 'info' });
    const rows = list.map(t => {
      const editable = canManage && t.editable;
      const lvl = editable ? h('select', { class: 'input auto sm', 'aria-label': `Trust level of ${t.name}`, onchange: async e => {
        const v = e.target.value; e.target.disabled = true;
        const r = await act(`/api/teams/${enc(team.id)}/trust`, { player: t.uuid, level: v }, `${t.name} now has ${TRUST_BY_ID[v].label} trust.`);
        if (r) use(r); else { e.target.value = t.level; e.target.disabled = false; }
      } }, TRUST_LEVELS.map(l => h('option', { value: l.id, selected: l.id === t.level, disabled: !grantable.has(l.id) && l.id !== t.level }, l.label))) : trustBadge(t.level);
      return h('tr', null,
        h('td', { 'data-label': 'Player' }, h('div', { class: 'who' }, avatar(t.name, t.uuid, { online: t.online, size: 'sm' }), h('span', null, t.name), t.uuid === me().uuid ? h('span', { class: 'badge you' }, 'You') : null)),
        h('td', { 'data-label': 'Level' }, lvl),
        h('td', { 'data-label': 'Status' }, onlineBadge(t.online)),
        h('td', { class: 'actions', 'data-label': 'Actions' }, editable ? btn('Remove', { size: 'sm', kind: 'danger-ghost', icon: 'x', onClick: async () => {
          if (!await confirmDialog({ title: `Remove ${t.name}'s trust?`, message: `${t.name} will be treated like any other visitor in ${team.name}'s claims.`, confirm: 'Remove trust', danger: true })) return;
          use(await act(`/api/teams/${enc(team.id)}/trust/remove`, { player: t.uuid }, `${t.name} is no longer trusted.`));
        } }) : h('span', { class: 'muted small' }, '—')));
    });
    const managers = list.filter(t => !t.editable).length;
    const removeAll = canManage && list.length ? btn('Remove all', { size: 'sm', kind: 'danger-ghost', icon: 'trash', onClick: async () => {
      const keep = managers && !grantable.has('manager');
      if (!await confirmDialog({ title: `Remove all trust in ${team.name}'s claims?`, danger: true, confirm: 'Remove all',
        message: `${list.length - (keep ? managers : 0)} player${list.length === 1 ? '' : 's'} will lose their trust in every claim of ${team.name}.` + (keep ? ` ${managers} player${managers === 1 ? '' : 's'} with Permission trust stay – only the owner, officers and operators can remove them.` : '') })) return;
      use(await act(`/api/teams/${enc(team.id)}/trust/clear`, {}, 'Trust list cleared.'));
    } }) : null;
    const listCard = card(`Trusted players (${list.length})`, list.length ? h('div', { class: 'table-wrap' }, h('table', { class: 'table responsive' },
      h('thead', null, h('tr', null, h('th', null, 'Player'), h('th', null, 'Level'), h('th', null, 'Status'), h('th', { class: 'actions' }, ''))),
      h('tbody', null, rows)))
      : h('div', { class: 'card-body' }, empty('key', 'Nobody is trusted yet', canManage ? 'Add a player above to let them use doors, containers or build in your claims.' : null)),
    { icon: 'key', flush: true, actions: removeAll });
    rc(view, head,
      h('div', { class: 'grid grid-team' },
        h('div', { class: 'col' },
          canManage ? addForm(team, levels) : card(null, h('div', { class: 'notice' }, icon('info', 16),
            'Only the owner, officers, operators and players with Permission trust can change this list.')),
          listCard),
        h('div', { class: 'col' }, levelsCard,
          card('Trust and allies', h('div', { class: 'prose' },
            h('p', null, 'Allies (allied players and members of allied parties) get the rights your team settings give allies. Trust is per player and only ever adds rights on top of those settings.'),
            h('p', null, 'The same list is managed in game with ', h('code', null, '/trust'), ', ', h('code', null, '/untrust'), ' and ', h('code', null, '/trustlist'), ' while standing in a claim of the team.')), { icon: 'friends' }))));
  }
  await load(true);
  const reload = debounce(() => load(false), 150);
  ctx.on('trust', d => { if (!d || !d.teamId || d.teamId === teamId) reload(); });
  ctx.on('team', d => { if (!d || !d.teamId || d.teamId === teamId) reload(); });
  ctx.on('players', reload);
  ctx.on('poll', reload);
}

/* ------------------------------------------------------------------ *
 * View: My claims (named claims, claim mode, allowance, team pool)
 * ------------------------------------------------------------------ */
const FLAG_INFO = [
  { id: 'explosions', label: 'Explosions', desc: 'Creepers, TNT and other explosions break blocks here.' },
  { id: 'mob_griefing', label: 'Mob griefing', desc: 'Endermen, ravagers and other mobs change blocks here.' },
  { id: 'messages', label: 'Entry messages', desc: 'Players see “Entering …” above the hotbar when they walk in or out.' }
];
const PUBLIC_INFO = [
  { id: 'none', label: 'Nobody', desc: 'Only your team, allies (by team settings) and trusted players.' },
  { id: 'access', label: 'Access', desc: 'Everyone can use doors, buttons, levers and beds.' },
  { id: 'container', label: 'Container', desc: 'Everyone can also open chests and other containers (shops, farms).' },
  { id: 'build', label: 'Build', desc: 'Everyone can also build and break blocks.' }
];
function chunksText(n) { return `${fmtNum(n)} ${n === 1 ? 'chunk' : 'chunks'}`; }
function claimDisplayName(r) { return r.name ? r.name : `Claim #${r.id}`; }
function showClaimOnMap(r) {
  const saved = store('pengu-map') || {};
  store('pengu-map', Object.assign(saved, { dim: r.dim, cx: r.x, cz: r.z, cpx: Math.max(saved.cpx || 12, 12) }));
  location.hash = '#/claims';
}
function flagSummary(r) {
  const out = [];
  for (const f of FLAG_INFO) {
    const v = r.flags && r.flags[f.id];
    if (v && v.value !== 'default') out.push(h('span', { class: ['badge', v.value === 'allow' ? 'flag-allow' : 'flag-deny'], title: f.desc }, `${f.label} ${v.value === 'allow' ? 'on' : 'off'}`));
  }
  if (r.public && r.public !== 'none') out.push(h('span', { class: 'badge flag-public', title: 'Everyone has this trust here' }, `Public ${(TRUST_BY_ID[r.public] || {}).label || r.public}`));
  if (r.trustedCount) out.push(h('span', { class: 'badge' }, icon('key', 11), `${r.trustedCount} trusted`));
  if (r.listing) out.push(h('span', { class: ['badge', r.listing.kind === 'sale' ? 'flag-allow' : 'flag-public'], title: listingText(r.listing) },
    r.listing.kind === 'sale' ? 'For sale' : r.listing.rented ? `Rented${r.listing.renter ? ' by ' + r.listing.renter : ''}` : 'For rent'));
  return out;
}

async function viewMyClaims(view, ctx) {
  let data = null;
  async function load(first) {
    try {
      const d = await api.get('/api/my/claims');
      if (!ctx.alive) return;
      data = d; render();
    } catch (e) {
      if (!ctx.alive) return;
      if (first) rc(view, errorBox(e.message, () => load(true))); else if (e.status !== 401) toast(e.message, 'error');
    }
  }
  function allowanceCard(a) {
    if (!a) return null;
    const parts = [];
    if (a.playtimeEnabled) {
      parts.push(h('dt', null, 'Starting chunks'), h('dd', null, fmtNum(a.start)));
      parts.push(h('dt', null, 'From playtime'), h('dd', null, `${fmtNum(a.playtime)} `, h('span', { class: 'muted small' }, `(${a.activeHours} h active · ${a.perHour} per hour${a.cap > 0 ? ' · max ' + fmtNum(a.cap) : ''})`)));
    } else {
      parts.push(h('dt', null, 'Base allowance'), h('dd', null, fmtNum(a.base)));
    }
    parts.push(h('dt', null, 'Bonus from admins'), h('dd', null, fmtNum(a.bonus)));
    const used = a.personalUsed;
    const next = a.nextMinutes > 0 ? h('p', { class: 'muted small' }, `Next chunk in about ${a.nextMinutes >= 90 ? Math.round(a.nextMinutes / 6) / 10 + ' hours' : a.nextMinutes + ' minutes'} of active play.`) : null;
    return card('My claim allowance', [
      h('div', { class: 'allow-total' }, h('strong', null, fmtNum(a.total)), h('span', { class: 'muted' }, ' chunks')),
      a.team
        ? [meter('Used for personal claims', used, a.total, { icon: 'flag' }),
           h('p', { class: 'muted small' }, 'Adding ', h('strong', null, fmtNum(a.contribution)), ' chunks to ', h('strong', null, a.team.name), '’s pool.')]
        : meter('Used', used, a.total, { icon: 'flag' }),
      h('dl', { class: 'kv' }, parts), next
    ], { icon: 'star' });
  }
  function modeCard() {
    if (data.mode == null) return null;
    const set = async mode => { const r = await act('/api/my/claim-mode', { mode }); if (r) load(false); };
    return card('Where new claims go', [
      h('div', { class: 'seg', role: 'group', 'aria-label': 'Claim mode' },
        h('button', { type: 'button', class: ['seg-btn', data.mode === 'team' && 'active'], 'aria-pressed': String(data.mode === 'team'), onclick: () => set('team') }, icon('team', 15), 'My party'),
        h('button', { type: 'button', class: ['seg-btn', data.mode === 'personal' && 'active'], 'aria-pressed': String(data.mode === 'personal'), onclick: () => set('personal') }, icon('flag', 15), 'Just me')),
      h('p', { class: 'muted small' }, data.mode === 'personal'
        ? 'Chunks you claim now (map, commands, JourneyMap) become your personal claims. Party members need trust to use them.'
        : 'Chunks you claim now belong to your party. Switch to “Just me” for a personal base.'),
      h('p', { class: 'muted small' }, 'In game: ', h('code', null, '/claimmode personal'), ' or ', h('code', null, '/claimmode team'), '.')
    ], { icon: 'flag' });
  }
  function colorCard() {
    const list = data.colors || [];
    if (!list.length) return null;
    const rows = list.map(c => {
      let pending = validColor(c.team.color);
      const save = btn('Save colour', { size: 'sm', kind: 'primary', icon: 'check', onClick: async () => {
        const r = await act(`/api/teams/${enc(c.team.id)}/color`, { color: pending });
        if (r) load(false);
      } });
      save.disabled = true;
      return h('div', { class: 'field' },
        h('span', { class: 'field-label' }, c.kind === 'personal' ? 'My personal claims' : `${c.team.name} (party)`),
        c.canColor ? [colorInput(c.team.color, v => { pending = v; save.disabled = v.toLowerCase() === validColor(c.team.color).toLowerCase(); }), h('div', { class: 'row' }, save)]
          : h('div', { class: 'row gap-sm' }, teamDot(c.team.color), h('span', { class: 'muted small' }, 'Only officers and the owner can change the party colour.')));
    });
    return card('Colour on the maps', [
      h('p', { class: 'muted small' }, 'This is the colour your claims have on every map: this website, the in-game map, JourneyMap and BlueMap.'),
      rows,
      h('p', { class: 'muted small' }, 'To give one claim its own colour, press Manage on that claim.'),
      h('p', { class: 'muted small' }, 'In game: ', h('code', null, '/claimcolor personal <colour>'), ', ', h('code', null, '/claimcolor team <colour>'), ' or ', h('code', null, '/claimcolor claim <colour>'), ' (the claim you stand in).')
    ], { icon: 'star' });
  }
  function poolCard(g) {
    const p = g.pool; if (!p) return null;
    const rows = (p.members || []).map(m => h('li', { class: 'list-item' },
      avatar(m.name, m.uuid, { online: m.online, size: 'sm' }),
      h('div', { class: 'grow' }, h('div', null, m.name, m.uuid === me().uuid ? h('span', { class: 'badge you' }, 'You') : null),
        h('div', { class: 'muted small' }, `${fmtNum(m.allowance)} allowance − ${fmtNum(m.personalUsed)} personal`)),
      h('strong', { title: 'Chunks this member adds to the team' }, '+' + fmtNum(m.contribution))));
    const modeText = { pool: 'Everyone’s unused chunks are added together.', sum: 'Everyone’s shares are added together.', largest: 'The pool is the biggest single share.', owner: 'Only the owner’s share counts.', average: 'The pool is the average share.' }[p.mode] || '';
    return card(`${g.team.name} claim pool`, [
      h('div', { class: 'card-body' }, meter('Team claims', p.used, p.limit, { icon: 'claims' }),
        h('p', { class: 'muted small' }, 'Each member’s allowance pays for their personal claims first; the rest is their share for the team. ', modeText,
          p.hardCap > 0 ? ` The team can never have more than ${fmtNum(p.hardCap)}.` : '')),
      rows.length ? h('div', { class: 'card-body' }, h('ul', { class: 'list' }, rows)) : null
    ], { icon: 'team', flush: true });
  }
  function groupCard(g) {
    const title = g.kind === 'personal' ? 'My personal claims' : `${g.team.name} claims`;
    const list = g.regions || [];
    const rows = list.map(r => h('tr', { class: 'clickable', onclick: () => openClaim(g.team.id, r.id, () => load(false)) },
      h('td', { 'data-label': 'Claim' }, h('div', { class: 'claim-name' }, teamDot(r.effectiveColor), ' ', h('strong', null, claimDisplayName(r)), r.name ? h('span', { class: 'muted small' }, ` #${r.id}`) : null),
        h('div', { class: 'row gap-sm wrap' }, flagSummary(r))),
      h('td', { 'data-label': 'Where' }, h('span', null, r.dimName), h('div', { class: 'mono small muted' }, `${r.x}, ${r.z}`)),
      h('td', { class: 'num', 'data-label': 'Chunks' }, fmtNum(r.chunks)),
      h('td', { class: 'actions', 'data-label': '' }, h('div', { class: 'row gap-sm end' },
        btn('Map', { size: 'sm', icon: 'claims', onClick: e => { e.stopPropagation(); showClaimOnMap(r); } }),
        btn(r.canEdit ? 'Manage' : 'View', { size: 'sm', kind: r.canEdit ? 'primary' : null, icon: r.canEdit ? 'admin' : 'info', onClick: e => { e.stopPropagation(); openClaim(g.team.id, r.id, () => load(false)); } })))));
    const usage = g.limit < 0 ? chunksText(g.claimed) : `${fmtNum(g.claimed)} / ${fmtNum(g.limit)} chunks`;
    return card(title, list.length ? h('div', { class: 'table-wrap' }, h('table', { class: 'table responsive claims-table' },
      h('thead', null, h('tr', null, h('th', null, 'Claim'), h('th', null, 'Where'), h('th', { class: 'num' }, 'Chunks'), h('th', { class: 'actions' }, ''))),
      h('tbody', null, rows)))
      : h('div', { class: 'card-body' }, empty('flag', 'No claims yet', g.kind === 'personal' ? 'Claim chunks on the map (with “Just me” selected if you are in a party).' : 'Claim chunks on the map to start.',
        h('a', { class: 'btn btn-primary', href: '#/claims' }, icon('claims', 16), 'Open claims map'))),
    { icon: g.kind === 'personal' ? 'flag' : 'team', flush: true, actions: h('span', { class: 'muted small' }, usage) });
  }
  function expiryNotice(groups, idleDays) {
    if (!idleDays) return null;
    const now = Date.now(), days = Math.ceil(idleDays);
    const lines = groups.filter(g => g.expiry && (g.regions || []).length).map(g => {
      const who = g.kind === 'personal' ? 'Your personal claims' : `${g.team.name}’s claims`;
      if (g.expiry.online || !g.expiry.releaseAt) return { soon: false, text: `${who} are safe while ${g.kind === 'personal' ? 'you are' : 'a member is'} online.` };
      const left = Math.max(0, Math.ceil((g.expiry.releaseAt - now) / 86400000));
      return { soon: left <= Math.max(2, days / 4), text: `${who} will be released in ${left} day${left === 1 ? '' : 's'} (${fmtDate(g.expiry.releaseAt)}) unless ${g.kind === 'personal' ? 'you log' : 'someone logs'} in to the game.` };
    });
    if (!lines.length) return null;
    const soon = lines.some(l => l.soon);
    return h('div', { class: ['notice', soon ? 'notice-danger' : 'notice-info'], role: soon ? 'alert' : null }, icon(soon ? 'warn' : 'info', 18),
      h('div', null, h('strong', null, soon ? 'Claims expiring soon' : 'Inactive claims expire'),
        h('div', { class: 'small' }, `Claims are released after ${days} day${days === 1 ? '' : 's'} with nobody from the team in game. `, lines.map(l => l.text).join(' '))));
  }
  function render() {
    if (!ctx.alive || !data) return;
    const groups = data.groups || [];
    const team = groups.find(g => g.kind === 'team');
    const personal = groups.find(g => g.kind === 'personal');
    const help = card('How claims work', h('div', { class: 'prose' },
      h('p', null, 'Chunks that touch side by side form one claim. Give it a name, choose who may use it and change its rules – each claim can be different.'),
      h('p', null, 'Trust given on the ', h('a', { href: '#/trust' }, 'Trust page'), ' counts in every claim; trust given here counts in one claim only.'),
      h('p', null, 'In game: ', h('code', null, '/claimname'), ', ', h('code', null, '/claiminfo'), ', ', h('code', null, '/trust <player>'), ' (this claim) or ', h('code', null, '/trust <player> all'), '.')), { icon: 'info' });
    rc(view, h('div', { class: 'grid grid-team' },
      h('div', { class: 'col' }, expiryNotice(groups, data.idleDays), personal ? groupCard(personal) : null, team ? groupCard(team) : null, help),
      h('div', { class: 'col' }, allowanceCard(data.allowance), modeCard(), colorCard(), team ? poolCard(team) : null)));
  }
  await load(true);
  const reload = debounce(() => load(false), 300);
  ctx.on('team', reload); ctx.on('trust', reload); ctx.on('claims', reload); ctx.on('state', reload);
}

/** Claim detail / management dialog. */
async function openClaim(teamId, claimId, onChange) {
  let c;
  try { c = await api.get(`/api/regions/${enc(teamId)}/${enc(claimId)}`); }
  catch (e) { toast(e.message, 'error'); return; }
  const base = `/api/regions/${enc(teamId)}/${enc(claimId)}`;
  modal(close => {
    const body = h('div', { class: 'modal-body claim-modal' });
    const changed = r => { if (r && r.claim) { c = r.claim; draw(); } if (onChange) onChange(); };
    function draw() {
      const canEdit = c.canEdit;
      const nameIn = h('input', { class: 'input', type: 'text', maxlength: 48, value: c.name || '', placeholder: `Claim #${c.id}`, disabled: !canEdit });
      const nameForm = h('form', { class: 'row gap-sm', onsubmit: async e => { e.preventDefault(); changed(await act(base + '/rename', { name: nameIn.value.trim() })); } },
        nameIn, canEdit ? h('button', { type: 'submit', class: 'btn btn-primary' }, icon('check', 16), 'Save name') : null);
      const flagRows = FLAG_INFO.map(f => {
        const v = (c.flags && c.flags[f.id]) || { value: 'default', teamDefault: false };
        const sel = h('select', { class: 'input auto sm', disabled: !canEdit, 'aria-label': f.label, onchange: async e => {
          const val = e.target.value; e.target.disabled = true;
          const r = await act(base + '/settings', { flags: { [f.id]: val } });
          if (r) changed(r); else { e.target.value = v.value; e.target.disabled = false; }
        } },
        h('option', { value: 'default', selected: v.value === 'default' }, `Team setting (${v.teamDefault ? 'on' : 'off'})`),
        h('option', { value: 'allow', selected: v.value === 'allow' }, 'On in this claim'),
        h('option', { value: 'deny', selected: v.value === 'deny' }, 'Off in this claim'));
        return h('div', { class: 'setting-row' }, h('div', null, h('strong', null, f.label), h('div', { class: 'muted small' }, f.desc)), sel);
      });
      const pubSel = h('select', { class: 'input auto sm', disabled: !canEdit, 'aria-label': 'Public access', onchange: async e => {
        const val = e.target.value; e.target.disabled = true;
        const r = await act(base + '/settings', { public: val });
        if (r) changed(r); else { e.target.value = c.public; e.target.disabled = false; }
      } }, PUBLIC_INFO.map(p => h('option', { value: p.id, selected: p.id === c.public }, p.label)));
      const pubDesc = (PUBLIC_INFO.find(p => p.id === c.public) || PUBLIC_INFO[0]).desc;
      let colorRow;
      if (canEdit) {
        let pending = validColor(c.effectiveColor);
        const save = btn('Save colour', { size: 'sm', kind: 'primary', icon: 'check', disabled: true, onClick: async () => changed(await act(base + '/settings', { color: pending })) });
        colorRow = h('div', { class: 'setting-row column' },
          h('div', null, h('strong', null, 'Colour on the maps'), h('div', { class: 'muted small' }, c.color ? 'This claim has its own colour.' : `Uses ${c.personal ? 'your' : 'the team'} colour. Pick one to give only this claim a different colour.`)),
          colorInput(c.effectiveColor, v => { pending = v; save.disabled = v.toLowerCase() === validColor(c.effectiveColor).toLowerCase(); }),
          h('div', { class: 'row gap-sm' }, save,
            c.color ? btn(`Use ${c.personal ? 'my' : 'team'} colour`, { size: 'sm', icon: 'refresh', onClick: async () => changed(await act(base + '/settings', { color: null })) }) : null));
      } else {
        colorRow = h('div', { class: 'setting-row' }, h('div', null, h('strong', null, 'Colour on the maps')), teamDot(c.effectiveColor));
      }

      let trustSection = null;
      if (c.canSeeTrust) {
        const levels = c.levels || [];
        const grantable = new Set(levels.filter(l => l.grantable).map(l => l.id));
        const rows = (c.trusted || []).map(t => {
          const editable = c.canManageTrust && t.editable;
          const lvl = editable ? h('select', { class: 'input auto sm', 'aria-label': `Trust level of ${t.name}`, onchange: async e => {
            const v = e.target.value; e.target.disabled = true;
            const r = await act(base + '/trust', { player: t.uuid, level: v });
            if (r) changed(r); else { e.target.value = t.level; e.target.disabled = false; }
          } }, TRUST_LEVELS.map(l => h('option', { value: l.id, selected: l.id === t.level, disabled: !grantable.has(l.id) && l.id !== t.level }, l.label))) : trustBadge(t.level);
          return h('li', { class: 'list-item' }, avatar(t.name, t.uuid, { online: t.online, size: 'sm' }), h('span', { class: 'grow' }, t.name), lvl,
            editable ? btn('', { size: 'sm', kind: 'danger-ghost', icon: 'x', title: `Remove ${t.name}`, onClick: async () => changed(await act(base + '/trust/remove', { player: t.uuid })) }) : null);
        });
        let add = null;
        if (c.canManageTrust) {
          const sel = h('select', { class: 'input auto', 'aria-label': 'Trust level' }, levels.filter(l => l.grantable).map(l => h('option', { value: l.id, selected: l.id === 'build' }, (TRUST_BY_ID[l.id] || l).label || l.name)));
          const pk = playerPicker({ placeholder: 'Player name…', filter: p => p.uuid !== me().uuid && p.teamId !== c.team.id && !(c.trusted || []).some(t => t.uuid === p.uuid) });
          add = h('form', { class: 'ac-row', onsubmit: async e => {
            e.preventDefault();
            const name = pk.input.value.trim();
            if (!name) { toast('Enter a player name first.', 'info'); pk.input.focus(); return; }
            const r = await act(base + '/trust', { player: name, level: sel.value });
            if (r) { pk.clear(); changed(r); }
          } }, pk.wrap, sel, h('button', { type: 'submit', class: 'btn btn-primary' }, icon('key', 16), 'Trust'));
        }
        const teamWide = c.teamTrusted || [];
        trustSection = h('section', { class: 'claim-section' },
          h('h3', null, icon('key', 16), 'Trusted in this claim'),
          add,
          rows.length ? h('ul', { class: 'list' }, rows) : h('p', { class: 'muted small' }, 'Nobody has trust in just this claim.'),
          teamWide.length ? h('p', { class: 'muted small' }, 'Also trusted in every claim of ', c.team.name, ': ', teamWide.map(t => `${t.name} (${(TRUST_BY_ID[t.level] || {}).label || t.level})`).join(', '), '. ', h('a', { href: '#/trust/' + enc(c.team.id), onclick: () => close() }, 'Manage on the Trust page')) : null);
      } else if (c.myTrust || c.myTeamTrust) {
        trustSection = h('p', { class: 'muted small' }, 'You have ', trustBadge(c.myTrust || c.myTeamTrust), ' trust here.');
      }

      const marketSection = claimMarketSection(c, base, changed, close);
      const danger = [];
      if (canEdit) danger.push(btn('Abandon whole claim', { kind: 'danger-ghost', icon: 'trash', onClick: async () => {
        if (!await confirmDialog({ title: `Abandon ${claimDisplayName(c)}?`, message: `All ${chunksText(c.chunks)} of this claim will be released, and anyone can claim them.`, confirm: 'Abandon claim', danger: true, typeToConfirm: c.name ? c.name : null })) return;
        const r = await act(base + '/abandon', {});
        if (r) { close(); if (onChange) onChange(); }
      } }));
      if (c.canTransfer) danger.push(btn('Move to another team…', { icon: 'team', onClick: async () => {
        const v = await formDialog({ title: `Move ${claimDisplayName(c)}`, intro: 'The claim keeps its name, trust and settings. Type a player name (for their personal claims) or a team name.', fields: [{ name: 'team', label: 'Player or team', required: true, placeholder: 'e.g. Steve or Spawn' }], submit: 'Move claim' });
        if (!v) return;
        const r = await act(base + '/transfer', { team: v.team });
        if (r) { close(); if (onChange) onChange(); }
      } }));

      rc(body,
        h('h2', { class: 'modal-title' }, h('span', { class: 'modal-ico' }, icon('flag', 18)), claimDisplayName(c)),
        h('div', { class: 'row gap-sm wrap claim-meta' }, teamName(c.team), h('span', { class: 'badge' }, c.personal ? 'Personal claim' : 'Team claim'),
          h('span', { class: 'muted small' }, `${chunksText(c.chunks)} · ${c.dimName} · ${c.x}, ${c.z}`),
          btn('Show on map', { size: 'sm', icon: 'claims', onClick: () => { close(); showClaimOnMap(c); } })),
        !canEdit ? h('div', { class: 'notice' }, icon('info', 16), c.personal ? 'Only the owner and operators can change this claim.' : 'Only the owner, officers and operators can rename this claim or change its settings.') : null,
        h('section', { class: 'claim-section' }, h('h3', null, icon('flag', 16), 'Name'), nameForm),
        h('section', { class: 'claim-section' }, h('h3', null, icon('admin', 16), 'Rules in this claim'), flagRows,
          h('div', { class: 'setting-row' }, h('div', null, h('strong', null, 'Open to everyone'), h('div', { class: 'muted small' }, pubDesc)), pubSel), colorRow),
        trustSection,
        marketSection,
        danger.length ? h('section', { class: 'claim-section row gap-sm wrap' }, danger) : null,
        h('div', { class: 'modal-actions' }, h('button', { type: 'button', class: 'btn', onclick: () => close() }, 'Close')));
    }
    draw();
    return body;
  }, { wide: true });
}

/* ------------------------------------------------------------------ *
 * Market: selling and renting claims for items
 * ------------------------------------------------------------------ */
const MARKET_ITEMS = ['minecraft:diamond', 'minecraft:emerald', 'minecraft:gold_ingot', 'minecraft:iron_ingot', 'minecraft:netherite_ingot', 'minecraft:diamond_block', 'minecraft:emerald_block', 'minecraft:gold_block', 'minecraft:iron_block', 'minecraft:copper_ingot', 'minecraft:lapis_lazuli', 'minecraft:redstone', 'minecraft:coal', 'minecraft:quartz', 'minecraft:amethyst_shard', 'minecraft:ender_pearl', 'minecraft:blaze_rod', 'minecraft:experience_bottle'];
function ensureItemList() {
  if (document.getElementById('market-items')) return;
  document.body.appendChild(h('datalist', { id: 'market-items' }, MARKET_ITEMS.map(i => h('option', { value: i }, prettyId(i.replace('minecraft:', ''))))));
}
function priceText(l, periods = 1) { return `${fmtNum(l.count * periods)} × ${l.itemName}`; }
function listingText(l) {
  if (!l) return '';
  if (l.kind === 'sale') return `For sale: ${priceText(l)}`;
  return `For rent: ${priceText(l)} per ${l.periodDays} day${l.periodDays === 1 ? '' : 's'}`;
}
async function listingDialog(c, kind, base) {
  ensureItemList();
  const l = c.listing && c.listing.kind === kind ? c.listing : null;
  const fields = [
    { name: 'item', label: 'Paid in (item id)', value: l ? l.item : 'minecraft:diamond', list: 'market-items', required: true, hint: 'Any item, e.g. minecraft:diamond or a modded item id. Only plain items count as payment: nothing damaged, renamed, enchanted or holding contents.' },
    { name: 'count', label: kind === 'sale' ? 'Price (number of items)' : 'Rent per period (number of items)', type: 'number', min: 1, max: 2304, value: l ? l.count : 16, required: true }
  ];
  if (kind === 'rent') fields.push(
    { name: 'days', label: 'Period length (days)', type: 'number', min: 1, max: 30, value: l ? l.periodDays : 7, required: true },
    { name: 'maxPeriods', label: 'Renters can pay ahead for up to … periods', type: 'number', min: 1, max: 12, value: l ? l.maxPeriods : 4, required: true });
  const v = await formDialog({ title: kind === 'sale' ? `Sell ${claimDisplayName(c)}` : `Rent out ${claimDisplayName(c)}`,
    intro: kind === 'sale' ? 'Players can buy it in game (/claimmarket) or accept the deal here on the web and confirm it in game. The buyer gets the land; the payment waits in your earnings until you collect it.'
      : 'Renters get build trust in this claim for the time they paid for. You can’t unclaim it while it is rented. Rent waits in your earnings until you collect it.',
    fields, submit: kind === 'sale' ? 'Put up for sale' : 'Rent out' });
  if (!v) return null;
  return act(base + '/listing', Object.assign({ kind }, v));
}
/* Accepting a deal on the web never pays: the server saves it, and the player confirms and pays in game
 * (right away when online, else at their next login). The terms we showed go along, so a price change in
 * between is refused instead of charged. */
async function buyFlow(c, base, onDone) {
  const l = c.listing; if (!l) return;
  if (l.held && !l.heldByMe) { toast('Another player is confirming a deal for this claim right now. Try again later.', 'error'); return; }
  let periods = 1;
  const how = 'Nothing is paid yet. Next time you are in the game (or right away if you are online) you’ll get a message to confirm the deal, and only then are the items taken from your inventory.';
  if (l.kind === 'rent') {
    const max = Math.max(0, l.periodsLeft != null ? l.periodsLeft : l.maxPeriods);
    if (!max) { toast('You have already paid as far ahead as this claim allows.', 'error'); return; }
    const v = await formDialog({ title: l.mine ? `Pay more rent for ${claimDisplayName(c)}` : `Rent ${claimDisplayName(c)}`,
      intro: `${priceText(l)} per ${l.periodDays} day${l.periodDays === 1 ? '' : 's'}. ${how}`,
      fields: [{ name: 'periods', label: 'How long', type: 'select', value: 1, options: Array.from({ length: max }, (_, i) => [i + 1, `${(i + 1) * l.periodDays} days – ${priceText(l, i + 1)}`]) }], submit: 'Accept deal' });
    if (!v) return; periods = Number(v.periods);
  } else if (!await confirmDialog({ title: `Buy ${claimDisplayName(c)}?`, message: `Price: ${priceText(l)}${c.chunks ? ` for ${chunksText(c.chunks)}` : ''}. ${how}`, confirm: 'Accept deal' })) return;
  const r = await act(base + '/buy', { periods, terms: l.terms });
  if (r && onDone) onDone(r);
}
function claimMarketSection(c, base, changed, close) {
  const l = c.listing;
  const now = Date.now();
  const rows = [];
  if (l) {
    rows.push(h('div', { class: 'market-status' }, h('span', { class: ['badge', l.kind === 'sale' ? 'flag-allow' : 'flag-public'] }, l.kind === 'sale' ? 'For sale' : 'For rent'),
      h('strong', null, l.kind === 'sale' ? priceText(l) : `${priceText(l)} / ${l.periodDays} d`),
      l.rented ? h('span', { class: 'muted small' }, `Rented by ${l.renter}${l.paidUntil ? ` until ${fmtDate(l.paidUntil)}` : ''}`) : null,
      l.heldFor ? h('span', { class: 'muted small' }, `Reserved for ${l.heldFor} until ${fmtDate(l.heldUntil)} (confirming in game)`) : null,
      !l.open ? h('span', { class: 'muted small' }, '(not rented out again after this)') : null));
  }
  const actions = [];
  if (c.canEdit) {
    if (!l || l.kind === 'rent') actions.push(btn(l && l.open ? 'Change rent…' : 'Rent out…', { size: 'sm', icon: 'key', onClick: async () => changed(await listingDialog(c, 'rent', base)) }));
    if (!l || (l.kind === 'sale')) actions.push(btn(l ? 'Change price…' : 'Sell…', { size: 'sm', icon: 'flag', onClick: async () => changed(await listingDialog(c, 'sale', base)) }));
    if (l && l.open) actions.push(btn(l.kind === 'sale' ? 'Stop selling' : 'Stop renting out', { size: 'sm', kind: 'danger-ghost', icon: 'x', onClick: async () => changed(await act(base + '/unlist', {})) }));
  } else if (l && l.open && (!l.rented || l.mine)) {
    if (l.held && !l.heldByMe) rows.push(h('p', { class: 'muted small' }, 'Reserved: another player is confirming a deal for it.'));
    else actions.push(btn(l.kind === 'sale' ? `Buy for ${priceText(l)}` : l.mine ? 'Pay more rent' : 'Rent…', { size: 'sm', kind: 'primary', icon: 'check', onClick: () => buyFlow(c, base, () => { close(); location.hash = '#/market'; }) }));
  }
  if (!rows.length && !actions.length) return null;
  return h('section', { class: 'claim-section' }, h('h3', null, icon('star', 16), 'Sell or rent'),
    rows, actions.length ? h('div', { class: 'row gap-sm wrap' }, actions) : null,
    c.canEdit && !l ? h('p', { class: 'muted small' }, 'Put this claim up for sale or rent it out for items you choose. See all offers on the ', h('a', { href: '#/market', onclick: () => close() }, 'Market'), ' page.') : null);
}

async function viewMarket(view, ctx) {
  let data = null;
  async function load(first) {
    try { data = await api.get('/api/market'); if (ctx.alive) render(); }
    catch (e) { if (first && ctx.alive) rc(view, errorBox(e.message, () => load(true))); }
  }
  function row(r, mine) {
    const l = r.listing, base = `/api/regions/${enc(r.team.id)}/${enc(r.id)}`;
    let status;
    if (l.kind === 'sale') status = h('span', null, h('span', { class: 'badge flag-allow' }, 'Sale'), ' ', h('strong', null, priceText(l)));
    else status = h('span', null, h('span', { class: 'badge flag-public' }, 'Rent'), ' ', h('strong', null, priceText(l)), h('span', { class: 'muted small' }, ` / ${l.periodDays} d`),
      l.rented ? h('div', { class: 'muted small' }, l.mine ? `Yours until ${fmtDate(l.paidUntil)}` : `Rented by ${l.renter}${l.paidUntil ? ` until ${fmtDate(l.paidUntil)}` : ''}`) : null);
    const reserved = l.held && !l.heldByMe;
    const waiting = (data.deals || []).some(d => d.team === r.team.id && d.region === r.id);
    const act2 = mine ? btn('Manage', { size: 'sm', icon: 'admin', onClick: () => openClaim(r.team.id, r.id, () => load(false)) })
      : waiting ? h('span', { class: 'badge sm' }, 'Waiting for you')
      : btn(reserved ? 'Reserved' : l.kind === 'sale' ? 'Buy' : l.mine ? 'Pay more' : 'Rent', { size: 'sm', kind: 'primary', icon: 'check', disabled: reserved || (l.kind === 'rent' && l.periodsLeft === 0),
        title: reserved ? 'Another player is confirming a deal for this claim' : null, onClick: () => buyFlow(r, base, () => load(false)) });
    if (mine && l.heldFor) status = h('span', null, status, h('div', { class: 'muted small' }, `Reserved for ${l.heldFor} until ${fmtDate(l.heldUntil)}`));
    return h('tr', null,
      h('td', { 'data-label': 'Claim' }, h('strong', null, claimDisplayName(r)), h('div', { class: 'muted small' }, teamName(r.team))),
      h('td', { 'data-label': 'Where' }, r.dimName, h('div', { class: 'mono small muted' }, `${r.x}, ${r.z}`)),
      h('td', { class: 'num', 'data-label': 'Chunks' }, fmtNum(r.chunks)),
      h('td', { 'data-label': 'Offer' }, status),
      h('td', { class: 'actions', 'data-label': '' }, h('div', { class: 'row gap-sm end' }, btn('Map', { size: 'sm', icon: 'claims', onClick: () => showClaimOnMap(r) }), act2)));
  }
  function table(list, mine) {
    return h('div', { class: 'table-wrap' }, h('table', { class: 'table responsive' },
      h('thead', null, h('tr', null, h('th', null, 'Claim'), h('th', null, 'Where'), h('th', { class: 'num' }, 'Chunks'), h('th', null, 'Offer'), h('th', { class: 'actions' }, ''))),
      h('tbody', null, list.map(r => row(r, mine && r.canEdit)))));
  }
  function render() {
    if (!data.enabled) { rc(view, card(null, empty('star', 'The market is turned off', 'The server owner has turned off selling and renting claims.'))); return; }
    const payouts = data.payouts || [], deals = data.deals || [], log = data.log || [];
    const hold = data.holdHours > 0 ? ` The claim is reserved for you for ${data.holdHours} hours while you do.` : '';
    rc(view, h('div', { class: 'stack' },
      h('div', { class: 'notice notice-info' }, icon('info', 16), `Accept a deal here any time, even while you are away. Next time you are in the game you confirm it, and only then are the items taken from your inventory.${hold}`),
      deals.length ? card(`Waiting for you to confirm in game (${deals.length})`, h('ul', { class: 'list' }, deals.map(d => h('li', { class: 'list-item' },
        h('div', { class: 'grow' }, h('strong', null, d.claim), h('div', { class: d.valid ? 'muted small' : 'small text-danger' },
          d.valid ? `${d.rent ? 'Rent' : 'Buy'} for ${d.price} · confirm before ${fmtDate(d.expires)}` : 'Fell through: sold, taken off the market, or its price or size changed. Nothing was paid.')),
        btn(d.valid ? 'Cancel' : 'Dismiss', { size: 'sm', kind: 'danger-ghost', icon: 'x', onClick: async () => { if (await act(`/api/market/deals/${enc(d.id)}/cancel`, {})) load(false); } })))),
        { icon: 'clock' }) : null,
      payouts.length ? card('Earnings waiting for you', [h('ul', { class: 'list' }, payouts.map(p => h('li', { class: 'list-item' }, h('span', { class: 'grow' }, p.itemName), h('strong', null, fmtNum(p.count))))),
        h('div', { class: 'row end gap-sm wrap' }, !data.online ? h('span', { class: 'muted small' }, 'Join the game to collect them into your inventory (or open /claimmarket there).') : null,
          btn('Collect to inventory', { kind: 'primary', icon: 'down', disabled: !data.online, onClick: async () => { if (await act('/api/market/collect', {})) load(false); } }))], { icon: 'star' }) : null,
      card('For sale and rent', (data.offers || []).length ? table(data.offers, false)
        : h('div', { class: 'card-body' }, empty('star', 'Nothing on offer yet', 'Owners can sell or rent out a claim from My claims → Manage, or in game with /claimsell and /claimrent.')), { icon: 'star', flush: true }),
      (data.mine || []).length ? card('Your offers and rentals', table(data.mine, true), { icon: 'flag', flush: true }) : null,
      log.length ? card('Recent activity', h('ul', { class: 'list' }, log.slice(0, 10).map(e => h('li', { class: 'list-item' }, h('span', { class: 'grow' }, e.text), h('span', { class: 'muted small nowrap' }, fmtRel(e.time))))), { icon: 'clock' }) : null,
      card('How it works', h('div', { class: 'prose' },
        h('p', null, 'Sellers choose the item and amount. Buyers pay with plain items from their inventory; the claim moves to them (or to their party when they claim for the party).'),
        h('p', null, 'On the web you accept a deal; in game you confirm it and pay. Deals you don’t confirm in time are dropped without paying anything.'),
        h('p', null, 'Renters pay per period and can build, use and open things in the claim until the paid time ends. Owners can’t unclaim rented land.'),
        h('p', null, 'In game, open ', h('code', null, '/claimmarket'), ' to buy, rent, sell and confirm deals with buttons. Owners can also use ', h('code', null, '/claimsell <price> [item]'), ' and ', h('code', null, '/claimrent <price> <days>'), ' while standing in the claim.')), { icon: 'info' })));
  }
  rc(view, loading());
  await load(true);
  const reload = debounce(() => load(false), 400);
  ctx.on('claims', reload); ctx.on('state', reload);
}

/* ------------------------------------------------------------------ *
 * Admin: claim allowance & playtime
 * ------------------------------------------------------------------ */
function adminAllowance(body) {
  let chosen = null, info = null, lastChunks = 10;
  const out = h('div');
  const pk = playerPicker({ placeholder: 'Find a player…', onPick: p => { chosen = p; load(); } });
  async function load() {
    if (!chosen) return;
    try { info = await api.get(`/api/admin/players/${enc(chosen.uuid)}/allowance`); draw(); }
    catch (e) { rc(out, errorBox(e.message, load)); }
  }
  const apply = async (path, payload) => { const r = await act(`/api/admin/players/${enc(chosen.uuid)}/${path}`, payload); if (r && r.allowance) { info = Object.assign(info, r.allowance); draw(); } };
  function draw() {
    if (!info) return;
    const a = info;
    const n = h('input', { class: 'input num', type: 'number', min: 0, step: 1, value: lastChunks, 'aria-label': 'Chunks', oninput: () => { lastChunks = n.value; } });
    const hrs = h('input', { class: 'input num', type: 'number', step: 0.5, value: a.activeHours, 'aria-label': 'Hours' });
    const num = () => { const v = parseInt(n.value, 10); if (Number.isNaN(v) || v < 0) { toast('Enter a whole number of chunks.', 'error'); return null; } return v; };
    rc(out, h('div', { class: 'grid grid-2' },
      card(`${chosen.name}’s allowance`, [
        h('div', { class: 'allow-total' }, h('strong', null, fmtNum(a.total)), h('span', { class: 'muted' }, ' chunks')),
        h('dl', { class: 'kv' },
          a.playtimeEnabled ? [h('dt', null, 'Starting'), h('dd', null, fmtNum(a.start)), h('dt', null, 'From playtime'), h('dd', null, `${fmtNum(a.playtime)} (${a.activeHours} h active)`)]
            : [h('dt', null, 'Base'), h('dd', null, fmtNum(a.base))],
          h('dt', null, 'Admin bonus'), h('dd', null, fmtNum(a.bonus)),
          h('dt', null, 'Personal claims'), h('dd', null, fmtNum(a.personalUsed)),
          a.team ? [h('dt', null, 'Gives to ' + a.team.name), h('dd', null, `${fmtNum(a.contribution)} (team uses ${fmtNum(a.teamUsed)} of ${fmtNum(a.teamLimit)})`)] : null)
      ], { icon: 'star' }),
      card('Give or take claim chunks', h('div', { class: 'form' },
        h('label', { class: 'field' }, h('span', { class: 'field-label' }, 'Chunks'), n),
        h('div', { class: 'row gap-sm wrap' },
          btn('Give', { kind: 'primary', icon: 'plus', onClick: () => { const v = num(); if (v != null) return apply('allowance', { action: 'give', chunks: v }); } }),
          btn('Take', { icon: 'x', onClick: () => { const v = num(); if (v != null) return apply('allowance', { action: 'take', chunks: v }); } }),
          btn('Set total to this', { icon: 'check', onClick: () => { const v = num(); if (v != null) return apply('allowance', { action: 'set', chunks: v }); } })),
        h('p', { class: 'muted small', style: { margin: '8px 0 16px' } }, 'Changes the admin bonus. Players never lose claims they already have; they just can’t claim more while over their allowance.'),
        h('label', { class: 'field' }, h('span', { class: 'field-label' }, 'Counted active playtime (hours)'), hrs),
        h('div', { class: 'row gap-sm' }, btn('Set playtime', { icon: 'check', onClick: () => {
          const v = parseFloat(hrs.value); if (Number.isNaN(v) || v < 0) { toast('Enter a number of hours.', 'error'); return; }
          return apply('playtime', { hours: v, mode: 'set' });
        } }))), { icon: 'admin' })));
  }
  rc(body, card('Claim allowance', [h('p', { class: 'muted small' }, 'Pick a player (online or offline) to see and change how many chunks they may claim.'), pk.wrap], { icon: 'players' }), out);
}

/* ------------------------------------------------------------------ *
 * View: Team chat
 * ------------------------------------------------------------------ */
async function viewChat(view, ctx) {
  const t = myTeam();
  if (!t || t.type === 'player') {
    rc(view, card(null, empty('chat', 'Team chat needs a party', 'Join or create a party to talk with your teammates – messages are shared with in-game team chat.',
      btn('Create party', { kind: 'primary', icon: 'plus', onClick: createPartyFlow }))));
    ctx.on('state', () => { if (myTeam() && myTeam().type !== 'player') route(); });
    return;
  }
  const teamId = t.id;
  const alliedParties = (t.alliances && t.alliances.allied) || [];
  const ally = S.chatMode === 'ally' && alliedParties.length > 0;
  const endpoint = `/api/teams/${enc(teamId)}/${ally ? 'allychat' : 'messages'}`;
  const tabs = alliedParties.length ? h('div', { class: 'seg chat-tabs', role: 'tablist' },
    h('button', { type: 'button', role: 'tab', class: ['seg-btn', !ally && 'active'], 'aria-selected': String(!ally), onclick: () => { S.chatMode = 'team'; route(); } }, 'Team'),
    h('button', { type: 'button', role: 'tab', class: ['seg-btn', ally && 'active'], 'aria-selected': String(ally), onclick: () => { S.chatMode = 'ally'; route(); } }, `Allies (${alliedParties.length})`)) : null;
  const seen = new Set(); let last = 0; let lastSender = null; let lastDate = 0; let lastDay = '';
  const list = h('div', { class: 'chat-list', role: 'log', 'aria-live': 'polite' });
  const input = h('textarea', { class: 'input chat-input', rows: 1, maxlength: 256, placeholder: ally ? `Message ${t.name} and allies…` : `Message ${t.name}…`, 'aria-label': 'Message' });
  const count = h('span', { class: 'chat-count muted small' }, '0/256');
  const sendBtn = h('button', { type: 'submit', class: 'btn btn-primary', 'aria-label': 'Send' }, icon('send', 16), h('span', { class: 'hide-sm' }, 'Send'));
  const online = (t.members || []).filter(m => m.online);
  const head = h('div', { class: 'chat-head' }, h('div', { class: 'team-emblem sm', style: { '--team': validColor(t.color) } }, (t.name || '?')[0].toUpperCase()),
    h('div', { class: 'grow' }, h('strong', null, ally ? `${t.name} + ${alliedParties.map(a => a.name).join(', ')}` : t.name),
      h('div', { class: 'muted small' }, ally ? 'Ally chat · shared with /allychat in game' : `${online.length} of ${(t.members || []).length} members online · messages are mirrored to in-game team chat`)),
    tabs,
    h('div', { class: 'stack-avatars sm hide-sm' }, online.slice(0, 6).map(m => avatar(m.name, m.uuid, { online: true, size: 'sm' }))));
  const form = h('form', { class: 'chat-compose', onsubmit: async e => {
    e.preventDefault();
    const text = input.value.trim(); if (!text) return;
    sendBtn.disabled = true;
    try {
      const r = await api.post(endpoint, { text });
      if (r && r.ok === false) toast(r.message || 'Message was not sent.', 'error');
      else { input.value = ''; autosize(); await fetchNew(); }
    } catch (err) { if (err.status !== 401) toast(err.message, 'error'); }
    finally { sendBtn.disabled = false; input.focus(); }
  } }, input, count, sendBtn);
  function autosize() { input.style.height = 'auto'; input.style.height = Math.min(input.scrollHeight, 140) + 'px'; count.textContent = `${input.value.length}/256`; }
  input.addEventListener('input', autosize);
  input.addEventListener('keydown', e => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); form.requestSubmit(); } });
  rc(view, h('section', { class: 'card chat' }, head, list, form));
  list.appendChild(loading('Loading messages…'));

  function addMessages(msgs) {
    const atBottom = list.scrollHeight - list.scrollTop - list.clientHeight < 80;
    let added = 0;
    for (const m of msgs.sort((a, b) => a.date - b.date)) {
      const key = `${m.date}|${m.sender}|${m.text}`;
      if (seen.has(key)) continue; seen.add(key); added++;
      last = Math.max(last, m.date);
      const day = new Date(m.date).toDateString();
      if (day !== lastDay) { list.appendChild(h('div', { class: 'chat-day' }, h('span', null, day === new Date().toDateString() ? 'Today' : new Date(m.date).toLocaleDateString([], { weekday: 'long', month: 'short', day: 'numeric' })))); lastDay = day; lastSender = null; }
      const mine = m.sender === me().uuid;
      const grouped = lastSender === m.sender && m.date - lastDate < 5 * 60000;
      const system = !m.sender || /^0{8}-0{4}-0{4}-0{4}-0{12}$/.test(m.sender);
      if (system) list.appendChild(h('div', { class: 'chat-system' }, m.text, ' · ', fmtTime(m.date)));
      else list.appendChild(h('div', { class: ['msg', mine && 'mine', grouped && 'grouped'] },
        grouped ? h('span', { class: 'avatar-space' }) : avatar(m.senderName, m.sender, { size: 'sm' }),
        h('div', { class: 'msg-body' }, grouped ? null : h('div', { class: 'msg-meta' }, h('strong', null, m.senderName || 'Unknown'), ally && m.partyName ? h('span', { class: 'badge sm' }, m.partyName) : null, h('time', { datetime: new Date(m.date).toISOString(), title: fmtDate(m.date) }, fmtTime(m.date))),
          h('div', { class: 'msg-text', title: grouped ? fmtDate(m.date) : null }, m.text))));
      lastSender = system ? null : m.sender; lastDate = m.date;
    }
    if (added && (atBottom || msgs.length === added)) list.scrollTop = list.scrollHeight;
  }
  async function fetchNew(initial) {
    try {
      const msgs = (await api.get(`${endpoint}?since=${last}`)) || [];
      if (!ctx.alive) return;
      if (initial) { rc(list, ); if (!msgs.length) list.appendChild(h('div', { class: 'chat-empty muted' }, icon('chat', 28), h('p', null, ally ? 'No ally messages yet – say hello to your allies!' : 'No messages yet – say hello!'))); }
      if (msgs.length) { const e = list.querySelector('.chat-empty'); if (e) e.remove(); }
      addMessages(msgs);
      if (initial) list.scrollTop = list.scrollHeight;
    } catch (e) { if (initial && ctx.alive) rc(list, errorBox(e.message, () => fetchNew(true))); else if (e.status !== 401) console.warn(e.message); }
  }
  await fetchNew(true);
  setTimeout(() => input.focus(), 50);
  if (ally) ctx.on('allychat', d => { if (!d || !d.parties || d.parties.includes(teamId)) fetchNew(); });
  else ctx.on('chat', d => { if (!d || !d.teamId || d.teamId === teamId) fetchNew(); });
  ctx.on('poll', () => fetchNew());
  ctx.on('state', () => { const nt = myTeam(); const n = (nt && nt.alliances && nt.alliances.allied || []).length; if (!nt || nt.id !== teamId || (n > 0) !== (alliedParties.length > 0)) route(); });
}

/* ------------------------------------------------------------------ *
 * View: Players
 * ------------------------------------------------------------------ */
async function viewPlayers(view, ctx) {
  let q = '', filter = 'all';
  const search = h('input', { class: 'input', type: 'search', placeholder: 'Search players or teams…', 'aria-label': 'Search players', oninput: e => { q = e.target.value.toLowerCase(); draw(); } });
  const tabs = h('div', { class: 'seg' });
  const body = h('div');
  rc(view, h('div', { class: 'row between wrap gap toolbar-row' }, h('div', { class: 'search' }, icon('search', 16), search), tabs), body);
  let teams = [];
  async function load(force) {
    await getPlayers(force);
    try { teams = (await api.get('/api/teams')) || []; } catch (e) { teams = []; }
    draw();
  }
  function draw() {
    if (!ctx.alive) return;
    const players = S.players || [];
    const t = myTeam(); const inParty = t && t.type === 'party';
    const canManage = inParty && rankPower(t.myRank) >= RANK_POWER.officer;
    const memberIds = new Set(((t && t.members) || []).map(m => m.uuid));
    const allyIds = new Set(((t && t.allies) || []).map(m => m.uuid));
    const invitedIds = new Set(((t && t.invited) || []).map(m => m.uuid));
    const typeOf = new Map(teams.map(x => [x.id, x.type]));
    const flt = { all: () => true, online: p => p.online, team: p => memberIds.has(p.uuid), friends: p => allyIds.has(p.uuid), solo: p => !p.teamId || typeOf.get(p.teamId) === 'player' || p.teamId === p.uuid };
    const counts = Object.fromEntries(Object.entries(flt).map(([k, f]) => [k, players.filter(f).length]));
    rc(tabs, ...[['all', 'All'], ['online', 'Online'], inParty ? ['team', 'My team'] : null, inParty ? ['friends', 'Allies'] : null, ['solo', 'No party']].filter(Boolean).map(([k, l]) =>
      h('button', { type: 'button', class: ['seg-btn', filter === k && 'active'], onclick: () => { filter = k; draw(); } }, l, h('span', { class: 'seg-count' }, String(counts[k])))));
    const list = players.filter(flt[filter] || flt.all).filter(p => !q || p.name.toLowerCase().includes(q) || (p.teamName || '').toLowerCase().includes(q))
      .sort((a, b) => (b.online - a.online) || a.name.localeCompare(b.name));
    if (!list.length) { rc(body, card(null, empty('players', 'No players found', q ? 'Try a different search.' : null))); return; }
    rc(body, card(null, h('div', { class: 'table-wrap' }, h('table', { class: 'table responsive' },
      h('thead', null, h('tr', null, h('th', null, 'Player'), h('th', null, 'Status'), h('th', null, 'Team'), h('th', { class: 'actions' }, ''))),
      h('tbody', null, list.map(p => {
        const party = p.teamId && typeOf.get(p.teamId) !== 'player' && p.teamId !== p.uuid;
        const acts = [];
        if (canManage && p.uuid !== me().uuid) {
          if (!memberIds.has(p.uuid) && !invitedIds.has(p.uuid)) acts.push(btn('Invite', { size: 'sm', icon: 'userPlus', onClick: () => act(`/api/teams/${enc(t.id)}/invite`, { player: p.uuid }, `Invited ${p.name}.`) }));
          if (invitedIds.has(p.uuid)) acts.push(h('span', { class: 'badge rank-invited' }, 'Invited'));
          if (!memberIds.has(p.uuid) && !allyIds.has(p.uuid)) acts.push(btn('Add friend', { size: 'sm', icon: 'friends', onClick: () => act(`/api/teams/${enc(t.id)}/allies/add`, { player: p.uuid }, `${p.name} is now a friend.`) }));
        }
        if (allyIds.has(p.uuid)) acts.push(h('span', { class: 'badge rank-ally' }, 'Ally'));
        return h('tr', null,
          h('td', { 'data-label': 'Player' }, h('div', { class: 'who' }, avatar(p.name, p.uuid, { online: p.online, size: 'sm' }), h('span', null, p.name), p.uuid === me().uuid ? h('span', { class: 'badge you' }, 'You') : null)),
          h('td', { 'data-label': 'Status' }, onlineBadge(p.online)),
          h('td', { 'data-label': 'Team' }, party ? h('a', { class: 'team-name link-plain', href: '#/team/' + enc(p.teamId) }, teamDot(p.teamColor), p.teamName) : h('span', { class: 'muted' }, 'No party')),
          h('td', { class: 'actions', 'data-label': 'Actions' }, acts.length ? h('div', { class: 'row gap-sm wrap end' }, acts) : null));
      })))), { flush: true }),
    h('p', { class: 'muted small center' }, `${list.length} of ${players.length} players`));
  }
  await load(true);
  ctx.on('players', () => load(true));
  ctx.on('state', draw);
}

/* ------------------------------------------------------------------ *
 * View: Live map (BlueMap)
 * ------------------------------------------------------------------ */
async function viewLiveMap(view, ctx) {
  const bm = S.session.bluemap || {};
  const base = (bm.url || '').replace(/\/+$/, '');
  if (!bm.enabled || !base) { rc(view, card(null, empty('livemap', 'Live map unavailable', 'BlueMap is not installed or not reachable on this server.'))); return; }
  const dims = (await getDims()).filter(d => d.bluemapMap);
  const frame = h('iframe', { class: 'live-frame', src: base + '/', title: 'BlueMap live map', loading: 'lazy', referrerpolicy: 'no-referrer' });
  const sel = dims.length > 1 ? h('select', { class: 'input', 'aria-label': 'Map', onchange: e => { frame.src = base + '/#' + e.target.value; } },
    dims.map(d => h('option', { value: d.bluemapMap }, d.name))) : null;
  rc(view, h('div', { class: 'live' },
    h('div', { class: 'row gap wrap live-bar' }, h('span', { class: 'muted small grow' }, 'BlueMap · ', h('span', { class: 'mono' }, base)), sel,
      btn('Reload', { size: 'sm', icon: 'refresh', onClick: () => { frame.src = frame.src; } }),
      h('a', { class: 'btn btn-sm', href: base + '/', target: '_blank', rel: 'noopener' }, icon('external', 14), 'Open in new tab')),
    frame));
}

/* ------------------------------------------------------------------ *
 * View: Admin
 * ------------------------------------------------------------------ */
async function viewAdmin(view, ctx) {
  let tab = ctx.arg || 'teams';
  const tabsEl = h('div', { class: 'tabs', role: 'tablist' });
  const body = h('div', { class: 'tab-body' });
  const TABS = [['teams', 'Teams', 'team'], ['server-team', 'Server team', 'server'], ['allowance', 'Claim allowance', 'star'], ['limits', 'Player limits', 'players'], ['world', 'Wars & world', 'flag'], ['config', 'Configuration', 'admin']];
  function drawTabs() {
    rc(tabsEl, ...TABS.map(([k, l, ic]) => h('a', { href: '#/admin/' + k, role: 'tab', class: ['tab', tab === k && 'active'], 'aria-selected': String(tab === k) }, icon(ic, 16), l)));
  }
  drawTabs();
  rc(view, tabsEl, body);
  body.appendChild(loading());
  if (tab === 'teams') await adminTeams(body, ctx);
  else if (tab === 'server-team') adminServerTeam(body);
  else if (tab === 'allowance') adminAllowance(body);
  else if (tab === 'limits') adminLimits(body);
  else if (tab === 'world') await adminWorld(body, ctx);
  else if (tab === 'config') await adminConfig(body);
  else { tab = 'teams'; drawTabs(); await adminTeams(body, ctx); }
}
async function adminTeams(body, ctx) {
  let teams = [], q = '', type = 'all', sort = 'claimed', dir = -1;
  const search = h('input', { class: 'input', type: 'search', placeholder: 'Filter teams…', 'aria-label': 'Filter teams', oninput: e => { q = e.target.value.toLowerCase(); draw(); } });
  const typeSel = h('select', { class: 'input auto', 'aria-label': 'Team type', onchange: e => { type = e.target.value; draw(); } },
    [['all', 'All types'], ['party', 'Parties'], ['server', 'Server teams'], ['player', 'Solo players']].map(([v, l]) => h('option', { value: v }, l)));
  const tableBox = h('div');
  rc(body, h('div', { class: 'row between wrap gap toolbar-row' }, h('div', { class: 'row gap wrap' }, h('div', { class: 'search' }, icon('search', 16), search), typeSel),
    btn('Refresh', { icon: 'refresh', onClick: () => load() })), tableBox);
  async function load() {
    try { teams = (await api.get('/api/admin/teams')) || []; await getPlayers(); draw(); }
    catch (e) { if (ctx.alive) rc(tableBox, errorBox(e.message, load)); }
  }
  function draw() {
    if (!ctx.alive) return;
    const names = new Map((S.players || []).map(p => [p.uuid, p.name]));
    const list = teams.filter(t => (type === 'all' || t.type === type) && (!q || t.name.toLowerCase().includes(q) || (names.get(t.owner) || '').toLowerCase().includes(q)))
      .sort((a, b) => { const va = a[sort], vb = b[sort]; return (typeof va === 'string' ? va.localeCompare(vb) : (va || 0) - (vb || 0)) * dir; });
    const th = (k, l) => h('th', { class: ['sortable', sort === k && 'sorted'], onclick: () => { if (sort === k) dir = -dir; else { sort = k; dir = k === 'name' ? 1 : -1; } draw(); } },
      l, sort === k ? icon(dir > 0 ? 'up' : 'down', 12) : null);
    const totals = teams.reduce((a, t) => ({ c: a.c + (t.claimed || 0), f: a.f + (t.forceLoaded || 0) }), { c: 0, f: 0 });
    rc(tableBox, 
      h('div', { class: 'stats stats-inline card' }, stat('Teams', teams.length, `${teams.filter(t => t.type === 'party').length} parties`), stat('Claimed chunks', totals.c, 'all dimensions'), stat('Force-loaded', totals.f, 'chunks')),
      card(null, list.length ? h('div', { class: 'table-wrap' }, h('table', { class: 'table responsive' },
        h('thead', null, h('tr', null, th('name', 'Team'), th('type', 'Type'), th('memberCount', 'Members'), h('th', null, 'Owner'), th('claimed', 'Claimed'), th('forceLoaded', 'Loaded'), th('lastActive', 'Last active'), h('th', { class: 'actions' }, ''))),
        h('tbody', null, list.map(t => h('tr', null,
          h('td', { 'data-label': 'Team' }, h('a', { class: 'team-name link-plain', href: '#/team/' + enc(t.id) }, teamDot(t.color), h('strong', null, t.name))),
          h('td', { 'data-label': 'Type' }, typeBadge(t.type)),
          h('td', { 'data-label': 'Members', class: 'num' }, fmtNum(t.memberCount)),
          h('td', { 'data-label': 'Owner' }, t.owner && !/^0{8}-/.test(t.owner) ? (names.get(t.owner) || h('span', { class: 'mono small' }, t.owner.slice(0, 8))) : h('span', { class: 'muted' }, '—')),
          h('td', { 'data-label': 'Claimed', class: 'num' }, fmtNum(t.claimed)),
          h('td', { 'data-label': 'Loaded', class: 'num' }, fmtNum(t.forceLoaded)),
          h('td', { 'data-label': 'Last active', title: fmtDate(t.lastActive) }, fmtRel(t.lastActive),
            t.releaseAt ? h('div', { class: ['small', t.releaseAt - Date.now() < 3 * 86400000 ? 'text-danger' : 'muted'], title: 'Claims are released then unless a member logs in' }, `Expires ${fmtDate(t.releaseAt)}`) : null),
          h('td', { class: 'actions', 'data-label': 'Actions' }, h('div', { class: 'row gap-sm end wrap' },
            btn('Unclaim all', { size: 'sm', icon: 'eraser', disabled: !t.claimed, onClick: async () => {
              if (await confirmDialog({ title: `Unclaim all chunks of ${t.name}?`, message: `${fmtNum(t.claimed)} claimed chunks in every dimension will be released.`, confirm: 'Unclaim all', danger: true }))
                if (await act(`/api/admin/teams/${enc(t.id)}/unclaim-all`, {}, `Released all claims of ${t.name}.`)) load();
            } }),
            btn('Unload all', { size: 'sm', icon: 'unbolt', disabled: !t.forceLoaded, onClick: async () => {
              if (await confirmDialog({ title: `Unload all chunks of ${t.name}?`, message: `${fmtNum(t.forceLoaded)} force-loaded chunks will stop being kept loaded.`, confirm: 'Unload all', danger: true }))
                if (await act(`/api/admin/teams/${enc(t.id)}/unload-all`, {}, `Unloaded all chunks of ${t.name}.`)) load();
            } }),
            t.type !== 'player' ? btn('Delete', { size: 'sm', kind: 'danger-ghost', icon: 'trash', onClick: async () => {
              if (await confirmDialog({ title: `Delete ${t.name}?`, message: 'The team is deleted for good: members become solo players and all its claims are released.', confirm: 'Delete team', danger: true, typeToConfirm: t.name }))
                if (await act(`/api/admin/teams/${enc(t.id)}/delete`, {}, `${t.name} was deleted.`)) load();
            } }) : null)))))))
        : empty('team', 'No teams match', null), { flush: true }));
  }
  await load();
  ctx.on('team', debounce(load, 500));
  ctx.on('claims', debounce(load, 1500));
}
async function adminWorld(body, ctx) {
  const warsBox = h('div');
  const dims = await getDims();
  const dimSel = h('select', { class: 'input auto', 'aria-label': 'Dimension' }, dims.map(d => h('option', { value: d.id }, d.name)));
  async function loadWars() {
    let wars;
    try { wars = (await api.get('/api/admin/wars')) || []; }
    catch (e) { if (ctx.alive) rc(warsBox, errorBox(e.message, loadWars)); return; }
    if (!ctx.alive) return;
    rc(warsBox, wars.length ? h('ul', { class: 'list' }, wars.map(w => h('li', { class: 'list-item' },
      h('div', { class: 'grow' },
        h('div', { class: 'row gap-sm wrap' }, teamDot(w.a.color), h('strong', null, w.a.name), h('span', { class: 'muted' }, 'vs'), teamDot(w.b.color), h('strong', null, w.b.name)),
        h('div', { class: 'small muted' }, `Started ${fmtRel(w.start)}, ends ${fmtRel(w.end)}`)),
      btn('End war', { size: 'sm', kind: 'danger-ghost', icon: 'x', onClick: async () => {
        if (await confirmDialog({ title: `End the war between ${w.a.name} and ${w.b.name}?`, message: 'Both parties are protected from each other again straight away.', confirm: 'End war', danger: true }))
          if (await act('/api/admin/wars/end', { team: w.a.id })) loadWars();
      } }))))
      : empty('flag', 'No wars right now', 'Wars that parties start show up here.'));
  }
  const world = (action, title, message, label, extra = {}) => async () => {
    if (await confirmDialog({ title, message, confirm: label, danger: true, typeToConfirm: 'CONFIRM' }))
      await act('/api/admin/world', Object.assign({ action }, extra));
  };
  rc(body, h('div', { class: 'grid grid-2' },
    card('Active wars', h('div', null, h('div', { class: 'row end' }, btn('Refresh', { size: 'sm', icon: 'refresh', onClick: loadWars })), warsBox), { icon: 'flag' }),
    card('Whole world', h('div', { class: 'form' },
      h('p', { class: 'muted small' }, 'These act on every team at once and cannot be undone. Use them for map resets.'),
      h('div', { class: 'field' }, h('span', { class: 'field-label' }, 'Unclaim one dimension'),
        h('div', { class: 'row gap wrap' }, dimSel, btn('Unclaim dimension', { kind: 'danger-ghost', icon: 'eraser', onClick: () => {
          const d = dims.find(x => x.id === dimSel.value) || { id: dimSel.value, name: dimSel.value };
          return world('unclaim_dimension', `Unclaim every chunk in ${d.name}?`, `Every claim of every team in ${d.name} is released.`, 'Unclaim dimension', { dimension: d.id })();
        } }))),
      h('div', { class: 'row gap wrap' },
        btn('Unclaim everything', { kind: 'danger-ghost', icon: 'eraser', onClick: world('unclaim_everything', 'Unclaim every chunk on the server?', 'Every claim of every team in every dimension is released.', 'Unclaim everything') }),
        btn('Unload everything', { kind: 'danger-ghost', icon: 'unbolt', onClick: world('unload_everything', 'Unload every force-loaded chunk?', 'No chunk on the server will be kept loaded any more. Claims stay.', 'Unload everything') }))), { icon: 'claims' })));
  await loadWars();
  ctx.on('team', debounce(loadWars, 800));
}
function adminServerTeam(body) {
  const f = { name: '', description: '', color: '#38b6e8' };
  const nameIn = h('input', { class: 'input', type: 'text', maxlength: 32, placeholder: 'e.g. Spawn', oninput: e => { f.name = e.target.value; nameIn.classList.remove('invalid'); } });
  rc(body, h('div', { class: 'grid grid-2' },
    card('Create server team', h('form', { class: 'form', onsubmit: async e => {
      e.preventDefault();
      if (!f.name.trim()) { nameIn.classList.add('invalid'); nameIn.focus(); return; }
      if (await act('/api/admin/server-team', { name: f.name.trim(), description: f.description.trim(), color: f.color }, `Server team “${f.name.trim()}” created.`)) { nameIn.value = ''; f.name = ''; }
    } },
    h('label', { class: 'field' }, h('span', { class: 'field-label' }, 'Name'), nameIn),
    h('label', { class: 'field' }, h('span', { class: 'field-label' }, 'Description'), h('textarea', { class: 'input', rows: 2, maxlength: 200, oninput: e => { f.description = e.target.value; } })),
    h('div', { class: 'field' }, h('span', { class: 'field-label' }, 'Colour'), colorInput(f.color, c => { f.color = c; })),
    h('div', { class: 'row' }, h('button', { type: 'submit', class: 'btn btn-primary' }, icon('plus', 16), 'Create server team'))), { icon: 'server' }),
    card('About server teams', h('div', { class: 'prose' },
      h('p', null, 'Server teams have no members. They are used to protect areas such as spawn, shops or event arenas.'),
      h('p', null, 'After creating one, open the claims map and choose it under “Act as” to claim chunks on its behalf. Server teams are not limited by claim limits.')), { icon: 'info' })));
}
function adminLimits(body) {
  let chosen = null;
  const extraC = h('input', { class: 'input num', type: 'number', value: 0, step: 1 });
  const extraF = h('input', { class: 'input num', type: 'number', value: 0, step: 1 });
  const who = h('div', { class: 'picked muted small' }, 'No player selected');
  const pk = playerPicker({ placeholder: 'Find a player…', onPick: p => { chosen = p; rc(who, avatar(p.name, p.uuid, { online: p.online, size: 'sm' }), h('strong', null, p.name), h('span', { class: 'mono small muted' }, p.uuid)); who.classList.remove('muted'); } });
  pk.input.addEventListener('input', () => { if (chosen && pk.input.value !== chosen.name) { chosen = null; rc(who, 'No player selected'); who.classList.add('muted'); } });
  rc(body, h('div', { class: 'grid grid-2' }, card('Per-player limit overrides', h('form', { class: 'form', onsubmit: async e => {
    e.preventDefault();
    if (!chosen) { toast('Pick a player from the list first.', 'info'); pk.input.focus(); return; }
    const c = parseInt(extraC.value, 10), f = parseInt(extraF.value, 10);
    if (Number.isNaN(c) || Number.isNaN(f)) { toast('Enter whole numbers.', 'error'); return; }
    await act(`/api/admin/players/${enc(chosen.uuid)}/limits`, { extraClaims: c, extraForceLoads: f }, `Limits for ${chosen.name} updated.`);
  } },
  h('p', { class: 'muted small' }, 'Extra chunks are added on top of the configured maximums (they may be negative). The value you save replaces the previous override.'),
  h('div', { class: 'field' }, h('span', { class: 'field-label' }, 'Player'), pk.wrap, who),
  h('div', { class: 'grid grid-2 tight' },
    h('label', { class: 'field' }, h('span', { class: 'field-label' }, 'Extra claims'), extraC),
    h('label', { class: 'field' }, h('span', { class: 'field-label' }, 'Extra force-loads'), extraF)),
  h('div', { class: 'row' }, h('button', { type: 'submit', class: 'btn btn-primary' }, icon('check', 16), 'Save limits'))), { icon: 'players' }),
  card('How limits work', h('div', { class: 'prose' },
    h('p', null, 'A team can claim as many chunks as the sum of its members’ allowances (or the owner’s, depending on the party limit mode in the configuration tab).'),
    h('p', null, 'Use overrides to reward builders or to restrict a player without changing the global config.')), { icon: 'info' })));
}
async function adminConfig(body) {
  let cfg;
  try { cfg = (await api.get('/api/admin/config')) || {}; } catch (e) { rc(body, errorBox(e.message, () => adminConfig(body))); return; }
  const fmt = v => typeof v === 'boolean' ? h('span', { class: ['bool', v ? 'yes' : 'no'] }, v ? 'true' : 'false') : Array.isArray(v) ? (v.length ? h('span', { class: 'mono small' }, v.join(', ')) : h('span', { class: 'muted' }, '[]'))
    : v && typeof v === 'object' ? h('span', { class: 'mono small' }, JSON.stringify(v)) : h('span', { class: 'mono' }, v === '' ? '""' : String(v));
  const files = { chunks: 'penguteams-claims.snbt', teams: 'penguteams-teams.snbt', web: 'penguteams-web.snbt' };
  rc(body, h('p', { class: 'muted small' }, 'Read-only snapshot. Edit the files in world/serverconfig/ and reload the server to change these values.'),
    h('div', { class: 'grid grid-config' }, Object.entries(cfg).map(([sec, vals]) => card(prettyId(sec), vals && typeof vals === 'object' && Object.keys(vals).length ? h('dl', { class: 'kv kv-config' },
      Object.entries(vals).map(([k, v]) => [h('dt', { class: 'mono' }, k), h('dd', null, fmt(v))])) : empty('admin', 'Empty', null), { icon: 'admin', actions: files[sec] ? h('code', { class: 'small muted' }, files[sec]) : null }))));
}

/* ------------------------------------------------------------------ *
 * View: Claims map
 * ------------------------------------------------------------------ */
const MODES = {
  pan: { label: 'Pan', icon: 'hand', key: '1', color: '#8b93a1' },
  claim: { label: 'Claim', icon: 'select', key: '2', color: '#4fd1a5' },
  unclaim: { label: 'Unclaim', icon: 'eraser', key: '3', color: '#ef5e6a' },
  load: { label: 'Force-load', icon: 'bolt', key: '4', color: '#f0b44c' },
  unload: { label: 'Unload', icon: 'unbolt', key: '5', color: '#b48cf2' }
};
const ACTION_PAST = { claim: 'Claimed', unclaim: 'Unclaimed', load: 'Force-loaded', unload: 'Unloaded' };
const PAGE = 64; // chunks per data page side (≤ 256 allowed by the API)
const dimPath = id => id.replace(':', '~');

async function viewClaims(view, ctx) {
  const dims = await getDims();
  if (!ctx.alive) return;
  const saved = store('pengu-map') || {};
  const coarse = window.matchMedia && matchMedia('(pointer: coarse)').matches;
  const m = new ClaimsMap(ctx, dims, saved, coarse ? 'pan' : 'claim');
  rc(view, m.root);
  m.start();
}

class ClaimsMap {
  constructor(ctx, dims, saved, defMode) {
    this.ctx = ctx; this.dims = dims;
    this.dim = dims.find(d => d.id === saved.dim) ? saved.dim : dims[0].id;
    this.cx = Number.isFinite(saved.cx) ? saved.cx : 0; this.cz = Number.isFinite(saved.cz) ? saved.cz : 0;
    this.cpx = Number.isFinite(saved.cpx) ? saved.cpx : 12; // pixels per chunk
    this.terrain = saved.terrain !== false; this.showPlayers = saved.players !== false; this.showGrid = saved.grid !== false;
    this.mode = defMode; this.actAs = '';
    this.pages = new Map(); this.teams = new Map(); this.gen = 1;
    this.tiles = new Map(); this.tileQueue = []; this.tileActive = 0; this.tileVer = Date.now() % 100000;
    this.positions = []; this.hover = null; this.focus = null; this.sel = null; this.drag = null; this.pointers = new Map();
    this.w = 0; this.h = 0; this.dpr = 1; this.raf = 0;
    this.hatch = null;
    this.persistSoon = debounce(() => this.persist(), 400);
    this.ensureSoon = debounce(() => this.ensure(), 120);
    this.ownListSoon = debounce(() => this.renderOwnList(), 250);
    this.summary = null;
    this.summarySoon = debounce(() => this.loadSummary(), 400);
    this.build();
  }
  /* ---------- DOM ---------- */
  build() {
    const dimSel = this.dimSel = h('select', { class: 'input', 'aria-label': 'Dimension', onchange: e => this.setDim(e.target.value) },
      this.dims.map(d => h('option', { value: d.id, selected: d.id === this.dim }, d.name || prettyId(d.id))));
    this.modeBtns = {};
    const modes = h('div', { class: 'seg modes', role: 'toolbar', 'aria-label': 'Map tool' }, Object.entries(MODES).map(([k, md]) => {
      const b = h('button', { type: 'button', class: ['seg-btn', 'mode-' + k], title: `${md.label} (${md.key})`, 'aria-pressed': 'false', onclick: () => this.setMode(k) }, icon(md.icon, 16), h('span', { class: 'mode-label' }, md.label));
      this.modeBtns[k] = b; return b;
    }));
    const jx = h('input', { class: 'input num sm', type: 'number', placeholder: 'X', 'aria-label': 'Block X' });
    const jz = h('input', { class: 'input num sm', type: 'number', placeholder: 'Z', 'aria-label': 'Block Z' });
    const jump = h('form', { class: 'jump', onsubmit: e => {
      e.preventDefault();
      const x = parseFloat(jx.value), z = parseFloat(jz.value);
      if (!Number.isFinite(x) || !Number.isFinite(z)) { toast('Enter block coordinates to jump to.', 'info'); return; }
      this.centerOn(x, z, Math.max(this.cpx, 16));
    } }, jx, jz, h('button', { type: 'submit', class: 'btn btn-sm', title: 'Jump to coordinates' }, icon('target', 14), h('span', { class: 'hide-sm' }, 'Go')));
    this.actAsSel = null;
    const tools = [];
    if (isAdmin()) {
      this.actAsSel = h('select', { class: 'input', 'aria-label': 'Act as team', title: 'Admin: claim on behalf of another team', onchange: e => { this.actAs = e.target.value; this.summary = null; this.renderLimits(); this.loadSummary(); this.draw(); } },
        h('option', { value: '' }, 'Act as: my team'));
      tools.push(h('label', { class: 'act-as' }, icon('admin', 15), this.actAsSel));
    }
    const toggle = (label, key, ic) => h('label', { class: 'check' }, h('input', { type: 'checkbox', checked: this[key], onchange: e => { this[key] = e.target.checked; this.persist(); this.draw(); } }), icon(ic, 14), label);
    this.canvas = h('canvas', { class: 'map-canvas', tabindex: '0', 'aria-label': 'Claims map. Drag to select chunks, right-drag to pan, wheel to zoom.' });
    this.tip = h('div', { class: 'map-tip', role: 'tooltip' });
    this.coords = h('div', { class: 'map-coords mono' });
    this.status = h('div', { class: 'map-status' });
    const zoomBox = h('div', { class: 'map-zoom' },
      h('button', { type: 'button', class: 'icon-btn', title: 'Zoom in (+)', 'aria-label': 'Zoom in', onclick: () => this.zoomAt(this.w / 2, this.h / 2, 1.5) }, icon('zoomIn', 18)),
      h('button', { type: 'button', class: 'icon-btn', title: 'Zoom out (−)', 'aria-label': 'Zoom out', onclick: () => this.zoomAt(this.w / 2, this.h / 2, 1 / 1.5) }, icon('zoomOut', 18)),
      h('button', { type: 'button', class: 'icon-btn', title: 'Center on me', 'aria-label': 'Center on me', onclick: () => this.centerOnMe(true) }, icon('target', 18)));
    this.wrap = h('div', { class: 'map-wrap' }, this.canvas, this.tip, this.coords, this.status, zoomBox);
    this.info = h('div');
    this.legend = h('div');
    this.ownList = h('div');
    this.limits = h('div');
    const toolbar = h('div', { class: 'map-toolbar' },
      h('div', { class: 'row gap-sm wrap' }, modes),
      h('div', { class: 'row gap-sm wrap' }, dimSel, ...tools, jump),
      h('div', { class: 'row gap-sm wrap map-toggles' }, toggle('Terrain', 'terrain', 'layers'), toggle('Grid', 'showGrid', 'dashboard'), toggle('Players', 'showPlayers', 'players'),
        h('button', { type: 'button', class: 'icon-btn sm', title: 'Reload claims and terrain', 'aria-label': 'Reload', onclick: () => { this.invalidate(); this.tiles.clear(); this.tileVer++; this.ensure(); } }, icon('refresh', 15))));
    this.root = h('div', { class: 'claims' },
      toolbar,
      h('div', { class: 'claims-layout' }, this.wrap,
        h('aside', { class: 'claims-side' },
          card('Chunk', this.info, { icon: 'info', class: 'chunk-card' }),
          card('Claims summary', this.limits, { icon: 'claims', class: 'summary-card' }),
          card('Legend', this.legend, { icon: 'layers' }),
          card('Your claims', this.ownList, { icon: 'team' }))));
    this.drawLegend();
  }
  start() {
    const ctx = this.ctx;
    this.ro = new ResizeObserver(() => this.resize());
    this.ro.observe(this.wrap);
    ctx.cleanups.push(() => { this.ro.disconnect(); cancelAnimationFrame(this.raf); });
    this.bindPointer();
    this.setMode(this.mode);
    this.renderLimits(); this.renderInfo(); this.loadSummary();
    ctx.on('state', () => { this.renderLimits(); this.draw(); });
    ctx.on('claims', d => { this.summarySoon(); if (!d || !d.dim || d.dim === this.dim) { this.invalidate(); this.ensure(); } });
    ctx.on('players', () => this.loadPositions());
    ctx.on('team', () => { this.invalidate(); this.ensure(); this.summarySoon(); });
    ctx.on('poll', () => { this.loadPositions(); if ((this.pollN = (this.pollN || 0) + 1) % 3 === 0) { this.invalidate(); this.ensure(); } });
    ctx.every(() => this.loadPositions(), 4000);
    if (isAdmin()) this.loadTeamsForAdmin();
    const first = !store('pengu-map');
    this.loadPositions().then(() => { if (first) this.centerOnMe(false); });
    this.resize();
  }
  async loadTeamsForAdmin() {
    try {
      const teams = (await api.get('/api/admin/teams')) || [];
      const mine = myTeam() && myTeam().id;
      const opts = teams.filter(t => t.id !== mine).sort((a, b) => (a.type === 'server' ? -1 : 0) - (b.type === 'server' ? -1 : 0) || a.name.localeCompare(b.name));
      rc(this.actAsSel, h('option', { value: '' }, 'Act as: my team'), ...opts.map(t => h('option', { value: t.id }, `${t.name} (${typeBadgeText(t.type)})`)));
    } catch (e) { /* keep default */ }
  }
  persist() { store('pengu-map', { dim: this.dim, cx: Math.round(this.cx), cz: Math.round(this.cz), cpx: this.cpx, terrain: this.terrain, players: this.showPlayers, grid: this.showGrid }); }
  setMode(k) {
    this.mode = k;
    for (const [kk, b] of Object.entries(this.modeBtns)) { b.classList.toggle('active', kk === k); b.setAttribute('aria-pressed', String(kk === k)); }
    this.wrap.dataset.mode = k;
    this.updateStatus();
  }
  updateStatus() {
    const hints = {
      pan: 'Drag to move · wheel to zoom · tap a chunk for details',
      claim: 'Drag a rectangle to claim · shift-drag or right-click to unclaim · right-drag to pan',
      unclaim: 'Click or drag to unclaim · right-drag to pan',
      load: 'Click or drag over your claims to force-load · right-drag to pan',
      unload: 'Click or drag to stop force-loading · right-drag to pan'
    };
    this.status.textContent = hints[this.mode];
  }
  setDim(id) {
    this.dim = id; this.hover = null; this.focus = null; this.positions = [];
    this.persist(); this.renderInfo(); this.loadPositions(); this.ensure(); this.draw();
  }
  resize() {
    const r = this.wrap.getBoundingClientRect();
    this.dpr = window.devicePixelRatio || 1;
    this.w = Math.max(1, r.width); this.h = Math.max(1, r.height);
    this.canvas.width = Math.round(this.w * this.dpr); this.canvas.height = Math.round(this.h * this.dpr);
    this.canvas.style.width = this.w + 'px'; this.canvas.style.height = this.h + 'px';
    this.ensure(); this.draw();
  }
  /* ---------- coordinates ---------- */
  get scale() { return this.cpx / 16; } // px per block
  toBlock(sx, sy) { return [this.cx + (sx - this.w / 2) / this.scale, this.cz + (sy - this.h / 2) / this.scale]; }
  toScreen(bx, bz) { return [(bx - this.cx) * this.scale + this.w / 2, (bz - this.cz) * this.scale + this.h / 2]; }
  chunkAt(sx, sy) { const [bx, bz] = this.toBlock(sx, sy); return [Math.floor(bx / 16), Math.floor(bz / 16)]; }
  visibleChunks() {
    const [x0, z0] = this.toBlock(0, 0); const [x1, z1] = this.toBlock(this.w, this.h);
    return [Math.floor(x0 / 16), Math.floor(z0 / 16), Math.floor(x1 / 16), Math.floor(z1 / 16)];
  }
  zoomAt(sx, sy, f) {
    const [bx, bz] = this.toBlock(sx, sy);
    this.cpx = Math.min(64, Math.max(1, this.cpx * f));
    this.cx = bx - (sx - this.w / 2) / this.scale; this.cz = bz - (sy - this.h / 2) / this.scale;
    this.afterMove();
  }
  centerOn(x, z, cpx) { this.cx = x; this.cz = z; if (cpx) this.cpx = Math.min(64, Math.max(1, cpx)); this.afterMove(); }
  centerOnMe(notify) {
    const p = this.positions.find(x => x.uuid === me().uuid);
    if (p) { this.centerOn(p.x, p.z); return; }
    const own = this.ownChunks();
    if (own.length) { const c = own[0]; this.centerOn(c.x * 16 + 8, c.z * 16 + 8); if (notify) toast('You are not in this dimension – showing your claims instead.', 'info'); return; }
    if (notify) toast('Your position is not visible in this dimension.', 'info');
  }
  afterMove() { this.persistSoon(); this.ensureSoon(); this.draw(); }
  /* ---------- data ---------- */
  invalidate() { this.gen++; }
  pageKey(px, pz) { return `${this.dim}|${px}|${pz}`; }
  ensure() {
    if (!this.ctx.alive || !this.w) return;
    const [x0, z0, x1, z1] = this.visibleChunks();
    const p0x = Math.floor(x0 / PAGE), p0z = Math.floor(z0 / PAGE), p1x = Math.floor(x1 / PAGE), p1z = Math.floor(z1 / PAGE);
    let n = 0;
    for (let pz = p0z; pz <= p1z; pz++) for (let px = p0x; px <= p1x; px++) {
      const key = this.pageKey(px, pz);
      const pg = this.pages.get(key);
      if (pg && (pg.loading || pg.gen === this.gen)) continue;
      if (++n > 80) break;
      this.loadPage(px, pz, key, pg);
    }
    if (this.terrain) this.ensureTiles(x0, z0, x1, z1);
  }
  async loadPage(px, pz, key, old) {
    const dim = this.dim;
    const pg = { gen: this.gen, loading: true, chunks: old ? old.chunks : new Map(), err: false };
    this.pages.set(key, pg);
    const x1 = px * PAGE, z1 = pz * PAGE;
    try {
      const r = await api.get(`/api/claims?dim=${enc(dim)}&x1=${x1}&z1=${z1}&x2=${x1 + PAGE - 1}&z2=${z1 + PAGE - 1}`);
      const map = new Map();
      for (const c of (r && r.chunks) || []) map.set(c.x + ',' + c.z, c);
      for (const [id, t] of Object.entries((r && r.teams) || {})) {
        // per-claim colours: keep those of claims outside this page, update the ones in it
        const prev = this.teams.get(id), cc = Object.assign({}, prev && prev.claimColors);
        for (const rid of Object.keys(t.claims || {})) { if (t.claimColors && t.claimColors[rid]) cc[rid] = t.claimColors[rid]; else delete cc[rid]; }
        t.claimColors = cc;
        this.teams.set(id, t);
      }
      pg.chunks = map;
    } catch (e) {
      pg.err = true; pg.gen = -1;
      if (e.status !== 401 && !this.errShown) { this.errShown = true; toast('Could not load claims: ' + e.message, 'error'); setTimeout(() => { this.errShown = false; }, 10000); }
    }
    pg.loading = false;
    if (dim === this.dim) { this.draw(); this.ownListSoon(); if (this.focus) this.renderInfo(); }
  }
  chunk(x, z) {
    const pg = this.pages.get(this.pageKey(Math.floor(x / PAGE), Math.floor(z / PAGE)));
    return pg ? pg.chunks.get(x + ',' + z) || null : null;
  }
  relation(c) {
    if (!c) return null;
    const t = this.teams.get(c.team);
    if (this.actAs) return c.team === this.actAs ? 'own' : (t && t.relation === 'own' ? 'other' : (t ? t.relation : 'other'));
    return t ? t.relation : 'other';
  }
  ownChunks() {
    const out = [];
    const prefix = this.dim + '|';
    for (const [k, pg] of this.pages) if (k.startsWith(prefix)) for (const c of pg.chunks.values()) { const t = this.teams.get(c.team); if (t && t.relation === 'own') out.push(c); }
    return out;
  }
  ensureTiles(x0, z0, x1, z1) {
    const rx0 = Math.floor(x0 / 32), rz0 = Math.floor(z0 / 32), rx1 = Math.floor(x1 / 32), rz1 = Math.floor(z1 / 32);
    if ((rx1 - rx0 + 1) * (rz1 - rz0 + 1) > 400) return;
    const want = new Set();
    const ccx = (rx0 + rx1) / 2, ccz = (rz0 + rz1) / 2;
    const list = [];
    for (let rz = rz0; rz <= rz1; rz++) for (let rx = rx0; rx <= rx1; rx++) {
      const key = `${this.dim}|${rx}|${rz}`; want.add(key);
      if (!this.tiles.has(key)) list.push([Math.hypot(rx - ccx, rz - ccz), key, rx, rz]);
    }
    list.sort((a, b) => a[0] - b[0]);
    this.tileQueue = this.tileQueue.filter(t => want.has(t.key));
    for (const [, key, rx, rz] of list) if (!this.tileQueue.some(t => t.key === key)) this.tileQueue.push({ key, rx, rz, dim: this.dim });
    this.pumpTiles();
  }
  pumpTiles() {
    while (this.tileActive < 4 && this.tileQueue.length) {
      const t = this.tileQueue.shift();
      if (this.tiles.has(t.key)) continue;
      const img = new Image();
      const rec = { img, ok: false };
      this.tiles.set(t.key, rec);
      this.tileActive++;
      img.decoding = 'async';
      img.onload = () => { rec.ok = true; this.tileActive--; this.pumpTiles(); this.draw(); };
      img.onerror = () => { rec.missing = true; this.tileActive--; this.pumpTiles(); };
      img.src = `/api/map/tile/${dimPath(t.dim)}/${t.rx}/${t.rz}.png?v=${this.tileVer}`;
    }
  }
  async loadPositions() {
    if (!this.ctx.alive || document.hidden) return;
    try {
      const pos = (await api.get('/api/positions?dim=' + enc(this.dim))) || [];
      if (!this.ctx.alive) return;
      this.positions = pos; this.draw();
    } catch (e) { /* positions are optional */ }
  }
  /* ---------- drawing ---------- */
  draw() { if (!this.raf) this.raf = requestAnimationFrame(() => { this.raf = 0; this.paint(); }); }
  colors() {
    const cs = getComputedStyle(document.documentElement);
    return { bg: cs.getPropertyValue('--map-bg').trim() || '#0e1116', grid: cs.getPropertyValue('--map-grid').trim() || 'rgba(255,255,255,.06)', region: cs.getPropertyValue('--map-region').trim() || 'rgba(255,255,255,.14)', text: cs.getPropertyValue('--text').trim() || '#fff' };
  }
  paint() {
    const g = this.canvas.getContext('2d');
    if (!g || !this.w) return;
    const col = this.colors();
    const s = this.scale, cpx = this.cpx;
    g.setTransform(this.dpr, 0, 0, this.dpr, 0, 0);
    g.fillStyle = col.bg; g.fillRect(0, 0, this.w, this.h);
    const [x0, z0, x1, z1] = this.visibleChunks();
    // terrain
    if (this.terrain) {
      g.imageSmoothingEnabled = cpx < 16;
      const rx0 = Math.floor(x0 / 32), rz0 = Math.floor(z0 / 32), rx1 = Math.floor(x1 / 32), rz1 = Math.floor(z1 / 32);
      for (let rz = rz0; rz <= rz1; rz++) for (let rx = rx0; rx <= rx1; rx++) {
        const t = this.tiles.get(`${this.dim}|${rx}|${rz}`);
        if (t && t.ok) { const [sx, sy] = this.toScreen(rx * 512, rz * 512); g.drawImage(t.img, Math.floor(sx), Math.floor(sy), Math.ceil(512 * s) + 1, Math.ceil(512 * s) + 1); }
      }
      g.fillStyle = 'rgba(0,0,0,0.12)'; g.fillRect(0, 0, this.w, this.h);
    }
    // claims
    if (!this.hatch) this.hatch = makeHatch(g);
    const rel = new Map();
    const borders = [];
    for (let z = z0; z <= z1; z++) for (let x = x0; x <= x1; x++) {
      const c = this.chunk(x, z); if (!c) continue;
      const t = this.teams.get(c.team) || { color: '#888888', name: '?' };
      const r = this.relation(c); rel.set(c.team, r);
      const [sx, sy] = this.toScreen(x * 16, z * 16);
      const color = validColor((t.claimColors && c.claim != null && t.claimColors[c.claim]) || t.color);
      g.fillStyle = rgba(color, r === 'own' ? 0.5 : r === 'ally' ? 0.4 : 0.3);
      g.fillRect(sx, sy, cpx + 0.5, cpx + 0.5);
      if (r === 'ally' && cpx >= 6) { g.fillStyle = this.hatch; g.fillRect(sx, sy, cpx, cpx); }
      if (cpx >= 3) {
        const same = (dx, dz) => { const o = this.chunk(x + dx, z + dz); return o && o.team === c.team; };
        if (!same(0, -1)) borders.push([sx, sy, sx + cpx, sy, color, r]);
        if (!same(0, 1)) borders.push([sx, sy + cpx, sx + cpx, sy + cpx, color, r]);
        if (!same(-1, 0)) borders.push([sx, sy, sx, sy + cpx, color, r]);
        if (!same(1, 0)) borders.push([sx + cpx, sy, sx + cpx, sy + cpx, color, r]);
      }
    }
    // grid
    if (this.showGrid) {
      if (cpx >= 6) this.gridLines(g, x0, z0, x1, z1, 1, col.grid, 1);
      if (cpx * 32 >= 24) this.gridLines(g, Math.floor(x0 / 32), Math.floor(z0 / 32), Math.floor(x1 / 32) + 1, Math.floor(z1 / 32) + 1, 32, col.region, 1);
    }
    // borders
    g.lineCap = 'square';
    for (const r of ['other', 'ally', 'own']) {
      for (const [ax, ay, bx, by, color, rr] of borders) {
        if (rr !== r) continue;
        g.strokeStyle = r === 'own' ? lighten(color, 0.35) : r === 'ally' ? lighten(color, 0.2) : rgba(color, 0.9);
        g.lineWidth = r === 'own' ? 2 : r === 'ally' ? 1.5 : 1;
        g.setLineDash(r === 'ally' ? [4, 3] : []);
        g.beginPath(); g.moveTo(ax, ay); g.lineTo(bx, by); g.stroke();
      }
    }
    g.setLineDash([]);
    // force loaded markers
    for (let z = z0; z <= z1; z++) for (let x = x0; x <= x1; x++) {
      const c = this.chunk(x, z); if (!c || !c.forceLoaded) continue;
      const [sx, sy] = this.toScreen(x * 16, z * 16);
      if (cpx >= 12) {
        const p = Math.max(2, cpx * 0.14);
        g.strokeStyle = '#f0b44c'; g.lineWidth = 1.5; g.setLineDash([3, 2]);
        g.strokeRect(sx + p, sy + p, cpx - 2 * p, cpx - 2 * p); g.setLineDash([]);
        drawBolt(g, sx + cpx / 2, sy + cpx / 2, Math.min(cpx * 0.4, 14));
      } else {
        const d = Math.max(2, cpx * 0.5);
        g.fillStyle = '#f0b44c'; g.fillRect(sx + (cpx - d) / 2, sy + (cpx - d) / 2, d, d);
      }
    }
    // selection
    if (this.sel) {
      const { ax, az, bx, bz, action } = this.sel;
      const [sx, sy] = this.toScreen(Math.min(ax, bx) * 16, Math.min(az, bz) * 16);
      const wpx = (Math.abs(bx - ax) + 1) * cpx, hpx = (Math.abs(bz - az) + 1) * cpx;
      const mc = MODES[action].color;
      g.fillStyle = rgba(mc, 0.22); g.fillRect(sx, sy, wpx, hpx);
      g.strokeStyle = mc; g.lineWidth = 2; g.setLineDash([6, 4]); g.strokeRect(sx + 1, sy + 1, wpx - 2, hpx - 2); g.setLineDash([]);
      const label = `${MODES[action].label} ${Math.abs(bx - ax) + 1} × ${Math.abs(bz - az) + 1}`;
      g.font = '600 12px system-ui, sans-serif';
      const tw = g.measureText(label).width + 12;
      const lx = Math.min(Math.max(4, sx), this.w - tw - 4), ly = Math.max(4, sy - 24);
      g.fillStyle = 'rgba(10,12,16,.85)'; roundRect(g, lx, ly, tw, 20, 5); g.fill();
      g.fillStyle = '#fff'; g.fillText(label, lx + 6, ly + 14);
    }
    // hover
    if (this.hover && !this.drag) {
      const [hx, hz] = this.hover;
      const [sx, sy] = this.toScreen(hx * 16, hz * 16);
      g.strokeStyle = this.mode === 'pan' ? 'rgba(255,255,255,.9)' : MODES[this.mode].color; g.lineWidth = 2;
      g.strokeRect(sx + 1, sy + 1, cpx - 2, cpx - 2);
    }
    // origin cross
    { const [ox, oz] = this.toScreen(0, 0); if (ox > -10 && ox < this.w + 10 && oz > -10 && oz < this.h + 10) { g.strokeStyle = 'rgba(255,255,255,.5)'; g.lineWidth = 1; g.beginPath(); g.moveTo(ox - 6, oz); g.lineTo(ox + 6, oz); g.moveTo(ox, oz - 6); g.lineTo(ox, oz + 6); g.stroke(); } }
    // players
    if (this.showPlayers) for (const p of this.positions) {
      const [sx, sy] = this.toScreen(p.x, p.z);
      if (sx < -40 || sy < -40 || sx > this.w + 40 || sy > this.h + 40) continue;
      const hue = hashStr(p.uuid || p.name) % 360; const self = p.uuid === me().uuid;
      g.beginPath(); g.arc(sx, sy, self ? 7 : 6, 0, Math.PI * 2);
      g.fillStyle = `hsl(${hue} 60% 55%)`; g.fill(); g.lineWidth = 2; g.strokeStyle = self ? '#fff' : 'rgba(10,12,16,.9)'; g.stroke();
      g.font = '600 11px system-ui, sans-serif';
      const tw = g.measureText(p.name).width + 10;
      g.fillStyle = 'rgba(10,12,16,.78)'; roundRect(g, sx - tw / 2, sy - 27, tw, 17, 4); g.fill();
      g.fillStyle = '#fff'; g.textAlign = 'center'; g.fillText(p.name, sx, sy - 15); g.textAlign = 'left';
    }
    // coords
    const [cx, cz] = [Math.round(this.cx), Math.round(this.cz)];
    this.coords.textContent = this.hover ? `Chunk ${this.hover[0]}, ${this.hover[1]} · Block ${this.hover[0] * 16}…${this.hover[0] * 16 + 15}, ${this.hover[1] * 16}…${this.hover[1] * 16 + 15}` : `Center ${cx}, ${cz} · ${this.cpx >= 10 ? Math.round(this.cpx) : this.cpx.toFixed(1)} px/chunk`;
  }
  gridLines(g, a0, b0, a1, b1, step, color, w) {
    g.strokeStyle = color; g.lineWidth = w; g.beginPath();
    for (let x = a0; x <= a1 + 1; x++) { const [sx] = this.toScreen(x * step * 16, 0); const px = Math.round(sx) + 0.5; g.moveTo(px, 0); g.lineTo(px, this.h); }
    for (let z = b0; z <= b1 + 1; z++) { const [, sy] = this.toScreen(0, z * step * 16); const py = Math.round(sy) + 0.5; g.moveTo(0, py); g.lineTo(this.w, py); }
    g.stroke();
  }
  /* ---------- side panels ---------- */
  drawLegend() {
    const sw = (cls, label, sub) => h('li', null, h('span', { class: ['legend-sw', cls] }), h('span', null, h('strong', null, label), sub ? h('small', null, sub) : null));
    rc(this.legend, h('ul', { class: 'legend' },
      sw('own', 'Your team', 'solid border'), sw('ally', 'Allied teams', 'striped, dashed border'), sw('other', 'Other teams', 'faint fill'),
      sw('loaded', 'Force-loaded', 'kept loaded while the server runs'), sw('player', 'Player', 'live position')),
      h('p', { class: 'muted small keys' }, h('kbd', null, '1'), '–', h('kbd', null, '5'), ' tools · ', h('kbd', null, 'B'), ' BlueMap · ', h('kbd', null, 'Esc'), ' cancel'));
  }
  /** Claims summary (like /claimslist): totals vs limits, per dimension, and "abandon all claims". */
  renderLimits() {
    const l = (S.state && S.state.limits) || {};
    const sm = this.summary;
    const useSum = !!(sm && sm.team && sm.team.id === this.summaryTeam());
    const cl = useSum ? { used: sm.claimed, max: sm.maxClaims } : (this.actAs ? {} : l.claims || {});
    const fl = useSum ? { used: sm.forceLoaded, max: sm.maxForceLoads } : (this.actAs ? {} : l.forceLoads || {});
    const dims = useSum ? sm.dimensions || [] : [];
    rc(this.limits,
      useSum && this.actAs ? h('div', { class: 'team-name small' }, teamDot(sm.team.color), h('strong', null, sm.team.name)) : null,
      meter('Claims', cl.used, cl.max, { icon: 'claims' }), meter('Force-loads', fl.used, fl.max, { icon: 'bolt' }),
      useSum ? (dims.length ? h('ul', { class: 'claim-list dim-list' }, dims.map(d => h('li', null,
        h('button', { type: 'button', class: ['claim-item', d.id === this.dim && 'active'], title: 'Show ' + d.name, onclick: () => { this.dimSel.value = d.id; this.setDim(d.id); this.renderLimits(); } },
          h('span', null, d.name), h('span', { class: 'muted small' }, `${fmtNum(d.claimed)} claimed`, d.forceLoaded ? h('span', { class: 'loaded-yes' }, '\u00a0·\u00a0', icon('bolt', 11), fmtNum(d.forceLoaded)) : null)))))
        : h('p', { class: 'muted small' }, 'No claims in any dimension yet.')) : null,
      useSum && sm.claimed > 0 && feature('claims') ? btn('Abandon all claims', { size: 'sm', kind: 'danger-ghost', icon: 'trash', onClick: () => this.abandonAll(sm) }) : null);
  }
  summaryTeam() { return this.actAs || (myTeam() && myTeam().id) || null; }
  async loadSummary() {
    const tid = this.summaryTeam();
    if (!tid || !this.ctx.alive) return;
    try {
      const sm = await api.get(`/api/teams/${enc(tid)}/claims/summary`);
      if (!this.ctx.alive || tid !== this.summaryTeam()) return;
      this.summary = sm;
    } catch (e) { /* the meters fall back to /api/state */ }
    this.renderLimits();
  }
  async abandonAll(sm) {
    const name = sm.team.name;
    const ok = await confirmDialog({ title: `Abandon all claims of ${name}?`, danger: true, confirm: 'Abandon all claims', typeToConfirm: name,
      message: `All ${fmtNum(sm.claimed)} claimed chunk${sm.claimed === 1 ? '' : 's'} in every dimension${sm.forceLoaded ? ` (${fmtNum(sm.forceLoaded)} force-loaded)` : ''} lose their protection and can be claimed by anyone. This cannot be undone.` });
    if (!ok) return;
    if (await act(`/api/teams/${enc(sm.team.id)}/claims/abandon-all`, {}, `Abandoned all claims of ${name}.`)) { this.invalidate(); this.ensure(); this.loadSummary(); }
  }
  renderInfo() {
    const f = this.focus;
    if (!f) { rc(this.info, h('p', { class: 'muted small' }, 'Hover or tap a chunk to see who owns it.')); return; }
    const [x, z] = f; const c = this.chunk(x, z); const t = c && this.teams.get(c.team); const r = this.relation(c);
    const bmUrl = this.blueMapUrl(x, z);
    const acts = [];
    const own = r === 'own' || (c && isAdmin());
    if (!c) acts.push(btn('Claim', { size: 'sm', icon: 'select', onClick: () => this.apply('claim', [[x, z]]) }));
    if (c && own) acts.push(btn('Unclaim', { size: 'sm', icon: 'eraser', onClick: () => this.apply('unclaim', [[x, z]]) }));
    if (c && own && !c.forceLoaded) acts.push(btn('Force-load', { size: 'sm', icon: 'bolt', onClick: () => this.apply('load', [[x, z]]) }));
    if (c && own && c.forceLoaded) acts.push(btn('Unload', { size: 'sm', icon: 'unbolt', onClick: () => this.apply('unload', [[x, z]]) }));
    rc(this.info, 
      h('div', { class: 'chunk-head' }, h('strong', { class: 'mono' }, `${x}, ${z}`), h('span', { class: 'muted small' }, `region ${Math.floor(x / 32)}, ${Math.floor(z / 32)}`)),
      h('dl', { class: 'kv' },
        h('dt', null, 'Blocks'), h('dd', { class: 'mono small' }, `${x * 16}…${x * 16 + 15}, ${z * 16}…${z * 16 + 15}`),
        h('dt', null, 'Owner'), h('dd', null, c ? h('span', { class: 'team-name' }, teamDot(t && t.color), t ? t.name : 'Unknown team', r ? h('span', { class: ['badge', 'rel-' + r] }, { own: 'yours', ally: 'ally', other: 'other' }[r]) : null) : h('span', { class: 'muted' }, 'Wilderness')),
        c ? [h('dt', null, 'Claimed'), h('dd', { title: fmtDate(c.claimedAt) }, fmtRel(c.claimedAt))] : null,
        c ? [h('dt', null, 'Force-loaded'), h('dd', null, c.forceLoaded ? h('span', { class: 'loaded-yes' }, icon('bolt', 13), c.forceLoadExpiry ? 'until ' + fmtDate(c.forceLoadExpiry) : 'yes') : 'no')] : null),
      acts.length && feature('claims') ? h('div', { class: 'row gap-sm wrap' }, acts) : null,
      bmUrl ? h('a', { class: 'btn btn-sm btn-block', href: bmUrl, target: '_blank', rel: 'noopener' }, icon('external', 14), 'Open in BlueMap') : null);
  }
  renderOwnList() {
    if (!this.ctx.alive) return;
    const own = this.ownChunks();
    if (!own.length) { rc(this.ownList, h('p', { class: 'muted small' }, 'No claims of yours or your team in the explored part of this dimension.')); return; }
    const set = new Map(own.map(c => [c.x + ',' + c.z, c]));
    const seen = new Set(); const clusters = [];
    for (const c of own) {
      const k0 = c.x + ',' + c.z; if (seen.has(k0)) continue;
      const stack = [c]; seen.add(k0); let n = 0, sx = 0, sz = 0, fl = 0;
      while (stack.length) {
        const q = stack.pop(); n++; sx += q.x; sz += q.z; if (q.forceLoaded) fl++;
        for (const [dx, dz] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) { const k = (q.x + dx) + ',' + (q.z + dz); if (set.has(k) && !seen.has(k) && set.get(k).team === q.team && set.get(k).claim === q.claim) { seen.add(k); stack.push(set.get(k)); } }
      }
      const t = this.teams.get(c.team);
      const name = c.claim != null && t && t.claims ? (t.claims[c.claim] || `Claim #${c.claim}`) : null;
      clusters.push({ n, x: Math.round(sx / n * 16 + 8), z: Math.round(sz / n * 16 + 8), fl, name, personal: t && t.type === 'player' });
    }
    clusters.sort((a, b) => b.n - a.n);
    rc(this.ownList, h('p', { class: 'muted small' }, `${own.length} chunk${own.length === 1 ? '' : 's'} in ${clusters.length} area${clusters.length === 1 ? '' : 's'} (explored part of the map)`),
      h('ul', { class: 'claim-list' }, clusters.slice(0, 12).map(cl => h('li', null, h('button', { type: 'button', class: 'claim-item', onclick: () => this.centerOn(cl.x, cl.z, Math.max(this.cpx, 14)) },
        cl.name ? h('span', { class: 'claim-item-name' }, h('strong', null, cl.name), h('span', { class: 'mono muted small' }, `${cl.x}, ${cl.z}${cl.personal ? ' · personal' : ''}`)) : h('span', { class: 'mono' }, `${cl.x}, ${cl.z}`), h('span', { class: 'muted small' }, `${cl.n} chunk${cl.n === 1 ? '' : 's'}`, cl.fl ? h('span', { class: 'loaded-yes' }, ' · ', icon('bolt', 11), cl.fl) : null), icon('target', 14))))));
  }
  blueMapUrl(x, z) {
    const bm = S.session && S.session.bluemap;
    const d = this.dims.find(dd => dd.id === this.dim);
    if (!bm || !bm.enabled || !bm.url || !d || !d.bluemapMap) return null;
    return `${bm.url.replace(/\/+$/, '')}/#${d.bluemapMap}:${x * 16 + 8}:64:${z * 16 + 8}:300:0:0:0:0:perspective`;
  }
  /* ---------- interaction ---------- */
  bindPointer() {
    const cv = this.canvas;
    cv.addEventListener('contextmenu', e => e.preventDefault());
    cv.addEventListener('wheel', e => {
      e.preventDefault();
      const r = cv.getBoundingClientRect();
      const d = e.deltaMode === 1 ? e.deltaY * 33 : e.deltaY;
      this.zoomAt(e.clientX - r.left, e.clientY - r.top, Math.pow(1.0018, -d));
    }, { passive: false });
    const pos = e => { const r = cv.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top]; };
    cv.addEventListener('pointerdown', e => {
      cv.focus({ preventScroll: true });
      const [sx, sy] = pos(e);
      this.pointers.set(e.pointerId, [sx, sy]);
      try { cv.setPointerCapture(e.pointerId); } catch (err) { /* ignore */ }
      if (this.pointers.size === 2) { // pinch
        const [a, b] = [...this.pointers.values()];
        this.sel = null;
        this.drag = { type: 'pinch', dist: Math.hypot(a[0] - b[0], a[1] - b[1]), mid: [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2] };
        return;
      }
      if (this.pointers.size > 2) return;
      const [cx, cz] = this.chunkAt(sx, sy);
      if (e.button === 1 || (e.button === 0 && this.mode === 'pan')) this.drag = { type: 'pan', sx, sy, moved: 0, chunk: [cx, cz] };
      else if (e.button === 2) this.drag = { type: 'right', sx, sy, moved: 0, chunk: [cx, cz] };
      else if (e.button === 0) {
        const action = e.shiftKey ? 'unclaim' : this.mode;
        this.drag = { type: 'select', sx, sy, moved: 0 };
        this.sel = { ax: cx, az: cz, bx: cx, bz: cz, action };
      }
      this.draw();
    });
    cv.addEventListener('pointermove', e => {
      const [sx, sy] = pos(e);
      const prev = this.pointers.get(e.pointerId);
      if (prev) this.pointers.set(e.pointerId, [sx, sy]);
      const d = this.drag;
      if (d && d.type === 'pinch' && this.pointers.size >= 2) {
        const [a, b] = [...this.pointers.values()];
        const dist = Math.hypot(a[0] - b[0], a[1] - b[1]); const mid = [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2];
        this.cx -= (mid[0] - d.mid[0]) / this.scale; this.cz -= (mid[1] - d.mid[1]) / this.scale;
        if (d.dist > 0) this.zoomAt(mid[0], mid[1], dist / d.dist);
        d.dist = dist; d.mid = mid; this.afterMove();
        return;
      }
      if (d && prev) {
        const dx = sx - prev[0], dy = sy - prev[1];
        d.moved += Math.abs(dx) + Math.abs(dy);
        if (d.type === 'pan' || (d.type === 'right' && d.moved > 4)) {
          d.type = 'pan';
          this.cx -= dx / this.scale; this.cz -= dy / this.scale; this.afterMove();
          this.wrap.classList.add('panning');
        } else if (d.type === 'select') {
          const [cx, cz] = this.chunkAt(sx, sy);
          if (cx !== this.sel.bx || cz !== this.sel.bz) { this.sel.bx = cx; this.sel.bz = cz; this.draw(); }
        }
      }
      const ch = this.chunkAt(sx, sy);
      if (!this.hover || ch[0] !== this.hover[0] || ch[1] !== this.hover[1]) {
        this.hover = ch;
        if (e.pointerType === 'mouse') { this.focus = ch; this.renderInfo(); }
        this.draw();
      }
      this.showTip(sx, sy, e.pointerType);
    });
    const end = e => {
      const d = this.drag;
      this.pointers.delete(e.pointerId);
      this.wrap.classList.remove('panning');
      if (!d) return;
      if (d.type === 'pinch') { if (this.pointers.size === 0) this.drag = null; return; }
      this.drag = null;
      if (e.type === 'pointercancel') { this.sel = null; this.draw(); return; }
      if (d.type === 'right') { this.commit('unclaim', d.chunk, d.chunk); return; }
      if (d.type === 'pan' && d.moved < 5) { this.focus = d.chunk; this.renderInfo(); this.draw(); return; }
      if (d.type === 'select' && this.sel) {
        const s = this.sel; this.sel = null;
        this.focus = [s.bx, s.bz]; this.renderInfo();
        if (s.action === 'pan') { this.draw(); return; }
        this.commit(s.action, [s.ax, s.az], [s.bx, s.bz]);
      }
      this.draw();
    };
    cv.addEventListener('pointerup', end);
    cv.addEventListener('pointercancel', end);
    cv.addEventListener('pointerleave', e => { if (!this.drag) { this.hover = null; this.tip.classList.remove('show'); this.draw(); } if (e.pointerType !== 'mouse') this.tip.classList.remove('show'); });
    cv.addEventListener('keydown', e => {
      const step = 64 / this.scale;
      const k = e.key;
      if (k === 'ArrowLeft') this.cx -= step; else if (k === 'ArrowRight') this.cx += step; else if (k === 'ArrowUp') this.cz -= step; else if (k === 'ArrowDown') this.cz += step;
      else if (k === '+' || k === '=') this.zoomAt(this.w / 2, this.h / 2, 1.5); else if (k === '-' || k === '_') this.zoomAt(this.w / 2, this.h / 2, 1 / 1.5);
      else if (k === 'Escape') { this.sel = null; this.drag = null; }
      else if (k === 'b' || k === 'B') { const f = this.hover || this.focus; const u = f && this.blueMapUrl(f[0], f[1]); if (u) window.open(u, '_blank', 'noopener'); else toast('BlueMap is not available for this dimension.', 'info'); }
      else { const md = Object.entries(MODES).find(([, v]) => v.key === k); if (md) this.setMode(md[0]); else return; }
      e.preventDefault(); this.afterMove();
    });
  }
  showTip(sx, sy, ptype) {
    if (ptype !== 'mouse' || !this.hover || (this.drag && this.drag.type !== 'select')) { this.tip.classList.remove('show'); return; }
    const [x, z] = this.hover; const c = this.chunk(x, z); const t = c && this.teams.get(c.team); const r = this.relation(c);
    rc(this.tip, 
      h('div', { class: 'tip-title' }, c ? teamDot(t && t.color) : null, h('strong', null, c ? (t ? t.name : 'Unknown team') : 'Wilderness'), r ? h('span', { class: ['badge', 'rel-' + r] }, { own: 'yours', ally: 'ally', other: 'other' }[r]) : null),
      c && c.claim != null && t && t.claims ? h('div', { class: 'small' }, icon('flag', 12), ' ', (t.claims[c.claim] || `Claim #${c.claim}`)) : null,
      h('div', { class: 'mono small' }, `Chunk ${x}, ${z} · block ${x * 16 + 8}, ${z * 16 + 8}`),
      c && c.forceLoaded ? h('div', { class: 'small loaded-yes' }, icon('bolt', 12), 'Force-loaded') : null,
      this.blueMapUrl(x, z) ? h('div', { class: 'small muted' }, 'Press B to open in BlueMap') : null);
    const tw = this.tip.offsetWidth || 200, th = this.tip.offsetHeight || 60;
    let lx = sx + 16, ly = sy + 16;
    if (lx + tw > this.w - 8) lx = sx - tw - 12; if (ly + th > this.h - 8) ly = sy - th - 12;
    this.tip.style.transform = `translate(${Math.max(4, lx)}px, ${Math.max(4, ly)}px)`;
    this.tip.classList.add('show');
  }
  /** Turn a rectangle into the chunk list for an action, filtering what obviously does not apply. */
  async commit(action, a, b) {
    if (!feature('claims')) return;
    if (action === 'load' && !feature('forceLoad')) { toast('Force-loading is disabled on this server.', 'info'); return; }
    const xa = Math.min(a[0], b[0]), xb = Math.max(a[0], b[0]), za = Math.min(a[1], b[1]), zb = Math.max(a[1], b[1]);
    const area = (xb - xa + 1) * (zb - za + 1);
    if (area > 4096) { toast(`That selection is ${area} chunks – select at most 4096 at once.`, 'error'); return; }
    const mine = c => this.relation(c) === 'own' || isAdmin();
    const pick = { claim: c => !c, unclaim: c => c && mine(c), load: c => c && mine(c) && !c.forceLoaded, unload: c => c && c.forceLoaded && mine(c) }[action];
    const list = [];
    for (let z = za; z <= zb; z++) for (let x = xa; x <= xb; x++) if (pick(this.chunk(x, z))) list.push([x, z]);
    if (!list.length) {
      const why = { claim: 'Every chunk in the selection is already claimed.', unclaim: 'There are no claims of yours in the selection.', load: 'Select your own claimed chunks that are not force-loaded yet.', unload: 'There are no force-loaded chunks of yours in the selection.' }[action];
      toast(why, 'info'); this.draw(); return;
    }
    if ((action === 'unclaim' || action === 'unload') && list.length > 1) {
      const ok = await confirmDialog({ title: `${MODES[action].label} ${list.length} chunks?`, message: action === 'unclaim' ? 'These chunks lose their protection and can be claimed by anyone.' : 'These chunks will no longer be kept loaded.', confirm: `${MODES[action].label} ${list.length} chunks`, danger: true });
      if (!ok) return;
    }
    this.apply(action, list);
  }
  async apply(action, chunks) {
    const body = { dim: this.dim, action, chunks };
    if (this.actAs && isAdmin()) body.team = this.actAs;
    let r;
    try { r = await api.post('/api/claims', body); } catch (e) { if (e.status !== 401) toast(e.message, 'error'); return; }
    if (!r || r.ok === false) { toast((r && r.message) || 'The server refused this action.', 'error'); return; }
    const sum = r.summary || { success: (r.results || []).filter(x => x.result === 'success').length, failed: (r.results || []).filter(x => x.result !== 'success').length };
    if (sum.success) toast(`${ACTION_PAST[action]} ${sum.success} chunk${sum.success === 1 ? '' : 's'}.`, 'success');
    if (sum.failed) {
      const why = new Map();
      for (const x of r.results || []) if (x.result !== 'success') { const m = x.message || x.result; why.set(m, (why.get(m) || 0) + 1); }
      const txt = [...why.entries()].slice(0, 3).map(([m, n]) => n > 1 ? `${m} (×${n})` : m).join(' · ');
      toast(`${sum.failed} chunk${sum.failed === 1 ? '' : 's'} failed: ${txt}`, 'error');
    }
    this.invalidate(); this.ensure(); refreshStateSoon(); this.summarySoon();
  }
}
function makeHatch(g) {
  const c = document.createElement('canvas'); c.width = 8; c.height = 8;
  const x = c.getContext('2d'); x.strokeStyle = 'rgba(255,255,255,0.22)'; x.lineWidth = 1.5;
  x.beginPath(); x.moveTo(0, 8); x.lineTo(8, 0); x.moveTo(-2, 2); x.lineTo(2, -2); x.moveTo(6, 10); x.lineTo(10, 6); x.stroke();
  return g.createPattern(c, 'repeat');
}
function drawBolt(g, cx, cy, s) {
  g.fillStyle = '#f0b44c'; g.strokeStyle = 'rgba(0,0,0,.55)'; g.lineWidth = 1;
  g.beginPath();
  g.moveTo(cx + s * 0.1, cy - s * 0.5); g.lineTo(cx - s * 0.35, cy + s * 0.08); g.lineTo(cx - s * 0.02, cy + s * 0.08);
  g.lineTo(cx - s * 0.1, cy + s * 0.5); g.lineTo(cx + s * 0.35, cy - s * 0.08); g.lineTo(cx + s * 0.02, cy - s * 0.08); g.closePath();
  g.fill(); g.stroke();
}
function roundRect(g, x, y, w, hh, r) { g.beginPath(); g.moveTo(x + r, y); g.arcTo(x + w, y, x + w, y + hh, r); g.arcTo(x + w, y + hh, x, y + hh, r); g.arcTo(x, y + hh, x, y, r); g.arcTo(x, y, x + w, y, r); g.closePath(); }

/* ------------------------------------------------------------------ *
 * Boot / login
 * ------------------------------------------------------------------ */
let booted = false;
function showLogin() {
  $('#boot').classList.add('hidden');
  $('#shell').classList.add('hidden');
  $('#login').classList.remove('hidden');
  if (es) { es.close(); es = null; }
  stopPolling(); clearTimeout(sseRetryTimer);
  booted = false;
}
function setTheme(t) {
  document.documentElement.dataset.theme = t;
  try { localStorage.setItem('pengu-theme', t); } catch (e) { /* ignore */ }
  const b = $('#theme-btn'); rc(b, icon(t === 'dark' ? 'sun' : 'moon', 19)); b.title = t === 'dark' ? 'Switch to light theme' : 'Switch to dark theme';
  emit('theme', t);
}
async function boot() {
  $('#login').classList.add('hidden');
  $('#boot').classList.remove('hidden');
  try {
    await loadSession();
    await refreshState();
  } catch (e) {
    if (e.status === 401) return;
    rc($('#boot'), h('img', { src: 'logo.svg', alt: '', width: 56, height: 56 }), h('p', null, 'Could not reach the control panel: ' + e.message),
      h('button', { class: 'btn btn-primary', type: 'button', onclick: () => location.reload() }, 'Retry'));
    return;
  }
  booted = true;
  $('#boot').classList.add('hidden');
  $('#shell').classList.remove('hidden');
  buildNav();
  updateChrome();
  startEvents();
  route();
}
function init() {
  $('#menu-btn').appendChild(icon('menu', 20));
  $('#logout-btn').appendChild(icon('logout', 19));
  setTheme(document.documentElement.dataset.theme === 'light' ? 'light' : 'dark');
  $('#theme-btn').addEventListener('click', () => setTheme(document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark'));
  $('#menu-btn').addEventListener('click', () => document.body.classList.toggle('nav-open'));
  $('#scrim').addEventListener('click', closeSidebar);
  $('#logout-btn').addEventListener('click', async () => {
    if (!await confirmDialog({ title: 'Log out?', message: 'You will need a new link from /penguteams web to sign in again.', confirm: 'Log out' })) return;
    try { await api.post('/api/logout', {}); } catch (e) { /* ignore */ }
    showLogin();
  });
  $('#login-retry').addEventListener('click', boot);
  $('#copy-cmd').addEventListener('click', async () => {
    try { await navigator.clipboard.writeText('/penguteams web'); toast('Command copied.', 'success'); } catch (e) { toast('Copy failed – type /penguteams web in chat.', 'info'); }
  });
  window.addEventListener('hashchange', () => { if (booted) route(); });
  document.addEventListener('visibilitychange', () => { if (!document.hidden && booted) refreshStateSoon(); });
  window.addEventListener('unhandledrejection', e => { const err = e.reason; if (err && err.status === 401) { e.preventDefault(); return; } });
  boot();
}
if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init); else init();
})();
