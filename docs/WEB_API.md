# Web control panel: HTTP contract

The web panel is a single page app served by an embedded HTTP server inside the Minecraft server
(`com.sun.net.httpserver.HttpServer`, no external libraries).
Backend: `dev.penguteams.web` (Java). Frontend: static files in `src/main/resources/web/`
(`index.html`, `app.js`, `styles.css`, plus any icons) served from the classpath at `/`.
No CDNs or external fonts – the panel must work on LAN servers without internet.

## Access flow

1. In game a player runs `/penguteams web` → server replies with a clickable link
   `<public_url>/auth?token=<one-time token>` (token valid `token_ttl_minutes`, single use).
   Players at op level `admin_permission_level` (2) or above, or with the node `penguteams.web.admin`,
   get admin rights.
   `/penguteams web logout` revokes all of that player's sessions.
2. `GET /auth?token=…` → sets cookie `pengu_session` (HttpOnly, SameSite=Lax, Path=/) and
   302-redirects to `/`. Invalid/expired token → small HTML error page.
3. Every `/api/*` call needs the cookie. Missing/expired → `401 {"error":"unauthorized"}`; the
   SPA then shows a "Run /penguteams web in game to get a login link" screen.
4. All mutating calls are `POST` with JSON body and require header `X-Pengu-CSRF: <csrf>` where
   `csrf` comes from `GET /api/session`.

Config `<world>/serverconfig/penguteams-web.snbt`: `enabled` (true), `bind_address` ("0.0.0.0"),
`port` (8095), `public_url` ("" → `http://<server-ip>:<port>`), `token_ttl_minutes` (10),
`session_hours` (24), `bluemap_url` ("" → auto-detect `http://<host>:8100` when BlueMap is
loaded), `allow_non_op_claim_editing` (true), `admin_permission_level` (2), `render_map_tiles` (true).

## JSON conventions

UUIDs as strings, colors as `"#rrggbb"`, timestamps as epoch millis, dimensions as resource ids
(`"minecraft:overworld"`). Errors: HTTP 4xx/5xx with `{"error": "<message>"}`; actions that the
game refuses return 200 with `{"ok": false, "message": "<translated reason>"}`; success
`{"ok": true, ...}`. All game-state access happens on the server thread.

## Endpoints

### Session & overview
- `GET /api/session` → `{ "player": {"uuid","name"}, "admin": bool, "csrf": "…",
  "server": {"name": "…", "motd": "…", "version": "1.21.1"},
  "bluemap": {"enabled": bool, "url": "…"}, "features": {"claims": bool, "forceLoad": bool, "teams": bool} }`
- `POST /api/logout` → `{ok:true}` (clears cookie)
- `GET /api/state` → `{ "self": PlayerDTO, "team": TeamDTO, "invites": [TeamRefDTO],
  "limits": {"claims": {"used": n, "max": n}, "forceLoads": {"used": n, "max": n}},
  "settings": {"partyLimitMode": "…", "maxPartySize": n} }`
- `GET /api/players` → `[PlayerDTO]` (every known player)
- `GET /api/events` → `text/event-stream`; events `team`, `claims`, `chat`, `players`, `trust` each with
  data `{"teamId": "…"}`/`{"dim": "…"}`; the client simply refetches what changed. `trust` fires whenever a
  team's trust list changes, whoever changed it (commands, the panel, the API, a trusted player joining the team). If the stream
  fails the SPA falls back to polling `/api/state` every 5 s.

`PlayerDTO = {"uuid","name","online":bool,"teamId","teamName","teamColor"}`
`TeamRefDTO = {"id","name","color","type":"player|party|server","memberCount":n}`

### Teams
- `GET /api/teams` → `[TeamRefDTO]` (party + server teams; admins also get player teams)
- `GET /api/teams/{id}` → `TeamDTO`:
```json
{ "id": "…", "shortName": "Foo#1a2b3c4d", "type": "party", "name": "Foo", "description": "…",
  "color": "#ff8800", "freeToJoin": false, "owner": "uuid",
  "myRank": "owner|officer|member|ally|invited|none|enemy",
  "members":  [{"uuid","name","rank","online":bool}],
  "allies":   [{"uuid","name","online":bool}],
  "invited":  [{"uuid","name","online":bool}],
  "properties": [{"id":"penguteams:allow_explosions","type":"boolean|int|double|string|color|enum|privacy_mode|string_list|string_set",
                  "value": <json>, "default": <json>, "editable": bool, "options": ["…"]?, "min": n?, "max": n?}],
  "claims": {"claimed": n, "forceLoaded": n, "maxClaims": n, "maxForceLoads": n},
  "lives": {"enabled": bool, "remaining": n, "max": n} }
```
- `POST /api/party/create` `{name, description, color}`
- `POST /api/teams/{id}/properties` `{"values": {"<property id>": <json value>}}` (officer+ or admin; only editable props)
- `POST /api/teams/{id}/invite` `{player}` · `/kick` `{player}` · `/promote` `{player}` · `/demote` `{player}`
  · `/transfer` `{player}` · `/allies/add` `{player}` · `/allies/remove` `{player}`
  · `/join` `{}` · `/decline` `{}` · `/leave` `{}` (owner of a 1-member party = disband)
  (`player` is a name or UUID string.)
- `POST /api/teams/{id}/alliance` `{action: request|accept|decline|end, team: <party id or name>}` (officers of party {id}).
  `GET /api/teams/{id}` of a party includes `alliances: {allied, outgoing, incoming: [TeamRefDTO], canManage, max}`.
- `GET /api/teams/{id}/allychat?since=<ms>`: ally chat lines of party {id} `[{sender, senderName, party, partyName, date, text}]`;
  `POST /api/teams/{id}/allychat` `{text}` sends one (members; the party needs at least one alliance). SSE event `allychat`
  `{teamId, parties: [ids]}`.
- `POST /api/teams/{id}/war` `{action: declare|accept|decline, team: <party id or name>, minutes}` (officers).
  `GET /api/teams/{id}` of a party includes `war: {enabled, enemy: TeamRefDTO|null, start, end, incoming, outgoing:
  [TeamRefDTO + minutes, expires], canManage, minMinutes, maxMinutes}`.
- Claims (`RegionDTO`) carry `listing: {kind: sale|rent, item, itemName, count, periodDays, maxPeriods, open, seller,
  rented, renter, mine, paidUntil, terms, periodsLeft, held, heldByMe, heldFor, heldUntil}` or null (`heldFor` only for
  owners); `flags` also has `messages` (entry messages).
- `POST /api/regions/{team}/{claim}/listing` `{kind, item, count, days, maxPeriods}`, `POST …/unlist`,
  `POST …/buy` `{periods, terms}` accepts a deal: nothing is paid; the player confirms and pays in game. Refused when
  `terms` (from the listing) no longer match. Answers `{ok, pending: true, online, message}`.
- `GET /api/market` → `{enabled, online, offers: [RegionDTO], mine: [RegionDTO], payouts: [{item, itemName, count}],
  deals: [{id, claim, price, rent, periods, created, expires, valid, team, region}], log: [{time, text}], holdHours,
  maxPrice, maxPeriodDays, maxPeriods}`; `POST /api/market/collect` (online only);
  `POST /api/market/deals/{id}/cancel`.
- `GET /api/my/claims` adds `idleDays` and, per group, `expiry: {releaseAt, lastActive, online}` when claims expire;
  `GET /api/admin/teams` adds `releaseAt`.
- `GET /api/teams/{id}/messages?since=<millis>` → `[{"sender","senderName","date","text"}]` (`text` is plain text)
- `POST /api/teams/{id}/messages` `{text}` (members only; behaves exactly like in-game team chat)

### Claims & map
- `GET /api/dimensions` → `[{"id","name","bluemapMap": "world" | null}]`
- `GET /api/claims?dim=…&x1=…&z1=…&x2=…&z2=…` (chunk coords, inclusive, max 256×256 area) →
```json
{ "chunks": [{"x":0,"z":0,"team":"<teamId>","forceLoaded":false,"claimedAt":1700000000000,"forceLoadExpiry":0}],
  "teams": {"<teamId>": {"name":"…","color":"#rrggbb","relation":"own|ally|other","type":"party"}} }
```
  Claims of teams whose `claim_visibility` privacy hides them from the viewer are omitted (admins see all).
- `POST /api/claims` `{"dim":"…","action":"claim|unclaim|load|unload","chunks":[[x,z],…],"team":"<id>"?}` →
  `{"ok":true,"results":[{"x":0,"z":0,"result":"success|<translation key>","message":"…"}],"summary":{"success":n,"failed":n}}`
  Same rules as the in-game claim screen; `team` override is admin-only.
- `GET /api/map/tile/{dim}/{rx}/{rz}.png` → 512×512 PNG for region (rx,rz) (32×32 chunks, 1 px per block),
  rendered server-side from loaded chunks; transparent where nothing is known; 404 if no data at all.
  `{dim}` uses `namespace~path` (e.g. `minecraft~overworld`).
- `GET /api/positions?dim=…` → `[{"uuid","name","x","y","z"}]` – players visible to the viewer (respects `location_mode`).

### Trust & claim lists (same rules as `/trust`, `/untrust`, `/trustlist`, `/claimslist`, `/abandonallclaims`)
Rules and messages come from `dev.penguteams.claims.ClaimActions`, the code the commands use. "Operator" below
means op level ≥ 2 or a panel admin. Levels (ids): `access` < `container` < `build` < `manager` (shown as "Permission").
- `GET /api/trust/teams` → `[TrustTeamDTO]`: the viewer's own team (`own: true`) first, then teams that trust the
  viewer (admins: every team). `TrustTeamDTO = TeamRefDTO + {"myTrust": "<level>"|null, "canManage": bool, "canGrantManager": bool, "own": bool}`
- `GET /api/teams/{id}/trust` → `{"team": TrustTeamDTO, "trusted": [{"uuid","name","online","level","editable"}],
  "levels": [{"id","name","grantable"}]}`; sorted by level (highest first), then name. Members, trusted players and
  operators only (else 403). `editable` = the viewer may change/remove that entry.
- `POST /api/teams/{id}/trust` `{player, level}` – add, or change the level of, a trusted player (name or UUID of any
  player the server knows). Manage rights: owner, officers, operators and `manager`-trusted players; only owner,
  officers and operators may grant `manager` or change/remove a `manager` entry. Refused (`ok:false`): no rights,
  self, team members, same level, unknown player. An unknown `level` is a 400.
- `POST /api/teams/{id}/trust/remove` `{player}` – name or UUID; also matches the stored name of players the server
  has never seen.
- `POST /api/teams/{id}/trust/clear` `{}` – removes everyone the viewer may remove (a `manager` keeps the other managers;
  the `message` says how many were kept).
  The three trust POSTs answer `{ok:true, message, count, trust: <the GET shape>}`, notify the affected players in game,
  log the change and save the team data, exactly like the commands.
- `GET /api/teams/{id}/claims/summary` → `{"claimed","forceLoaded","maxClaims","maxForceLoads", "team": TeamRefDTO,
  "dimensions": [{"id","name","claimed","forceLoaded"}]}` (max `-1` = unlimited). Members and operators only.
- `POST /api/teams/{id}/claims/abandon-all` `{}` → `{ok:true, message, count}` – releases every claim of the team.
  Members and admins (like `/abandonallclaims` for your own team); refused when `allow_non_op_claim_editing` is off
  for non-admins. Single chunks are abandoned with `POST /api/claims` `action: "unclaim"`.
- Rate limit: the trust POSTs and abandon-all allow 30 requests per session and minute, then `429 {"error": "too many requests, slow down"}`.
- `/ignoreclaims` has no endpoint on purpose: it toggles a bypass for the player's character in game, which nothing
  in the panel needs (admin actions in the panel already override claim ownership).

### Named claims, claim mode and allowance
- `GET /api/my/claims` → `{"groups": [{"kind": "personal"|"team", "team", "regions": [RegionDTO], "claimed", "limit", "pool"?}],
  "colors": [{"kind": "personal"|"team", "team": TeamRefDTO, "canColor"}], "mode": "personal"|"team"|null, "personalClaimsEnabled", "allowance"}`. `pool` (parties only):
  `{"mode": "pool"|"largest"|…, "used", "limit", "hardCap", "members": [{"uuid","name","online","allowance","personalUsed","contribution"}]}`.
- `POST /api/my/claim-mode` `{"mode": "personal"|"team"}`
- `POST /api/teams/{id}/color` `{"color": "#RRGGBB"|dye name|"random"}` → `{ok, color, message}`: claim colour on every map. Your own personal team, your party (officers and owner) or any team (admins).
- `GET /api/teams/{id}/regions` → `[RegionDTO]`
- `GET /api/regions/{team}/{claim}` → RegionDTO + `{"canSeeTrust","canManageTrust","canTransfer","trusted","teamTrusted","myTrust","myTeamTrust","member","levels"}`
- `POST /api/regions/{team}/{claim}/rename` `{name}` (empty clears) · `/settings` `{"flags": {"explosions": "allow|deny|default"}, "public": "none|access|container|build", "color": "#RRGGBB"|name|null}` (null resets to the owner's colour)
  · `/trust` `{player, level}` · `/trust/remove` `{player}` · `/trust/clear` · `/abandon` · `/transfer` `{team}` (admin; team id, team name or player name)
- RegionDTO: `{id, name, displayName, team, personal, color (own colour or null), effectiveColor, dim, dimName, chunks, forceLoaded, x, z, chunkX, chunkZ, created, public, flags: {id: {value, teamDefault}}, trustedCount, canEdit}`
- `GET /api/claims` chunks carry `claim` (claim id) and `teams[id].claims` maps ids to names; `teams[id].claimColors` maps ids of claims with their own colour to `#rrggbb`.
- Rate limit: 40 POSTs per session and minute.

### Admin (admin sessions only)
- `GET /api/admin/teams` → `[TeamRefDTO + {"claimed","forceLoaded","owner","lastActive"}]` (all teams)
- `POST /api/admin/teams/{id}/delete` · `/unclaim-all` · `/unload-all`
- `POST /api/admin/server-team` `{name, description, color}`
- `POST /api/admin/players/{uuid}/limits` `{"extraClaims": n, "extraForceLoads": n}`
- `GET /api/admin/players/{uuid}/allowance` · `POST …/allowance` `{"action": "give|take|set|set_bonus", "chunks": n}` · `POST …/playtime` `{"hours": h, "mode": "set|add"}`
- `GET /api/admin/wars` → `[{"a": TeamRefDTO, "b": TeamRefDTO, "start", "end"}]` · `POST /api/admin/wars/end` `{team}`
- `POST /api/admin/world` `{"action": "unclaim_everything"|"unload_everything"|"unclaim_dimension", "dimension"?}`
- `POST /api/admin/teams/{id}/members` `{"action": "add"|"remove"|"owner", "player"}` (parties; adds without an invitation)
- `GET /api/admin/config` → `{"chunks": {key: value…}, "teams": {…}, "web": {…}}` (read-only snapshot)

## Frontend requirements

- Dark theme by default (light theme toggle), left navigation, cards, tables, toasts, confirm dialogs
  for destructive actions, responsive down to phone width.
- Views: **Dashboard** (my team card, limits meters, invites with accept/decline, quick actions);
  **Team** (settings form generated from `properties`, members table with rank actions, invite box with
  player autocomplete, allies list = "Friends" with add/remove, leave/disband, lives); **Friends**
  (allies management front and centre, online status, add by name with autocomplete); **Team chat**;
  **Claims map** (canvas chunk grid over optional terrain tiles, pan/zoom, dimension picker, claim/unclaim/
  force-load/unload by click or drag-rectangle, legend, hover tooltip with team + coords, "open in BlueMap"
  link when available, own claims list); **Live map** (BlueMap iframe, only when `bluemap.enabled`);
  **Admin** (all teams table with delete/unclaim-all/unload-all, server-team creation, per-player limit
  overrides, read-only config); **Players** (directory with team + online status); **Trust** (team picker, the
  four levels explained, add by name with autocomplete + level, level dropdown per player, remove, remove all with
  confirm); the claims map's side panel has a claims summary per dimension and "Abandon all claims" (typed confirm).
- Everything must degrade gracefully: missing endpoints/400s show a toast, never a blank page.

## Frontend decisions the backend must honour
1. Claims are fetched as aligned 64×64-chunk pages (`x2 = x1+63`).
2. Tile URLs carry `?v=<n>` – ignore query strings when routing.
3. `messages?since=` is exclusive (`date > since`).
4. A 403 whose `error` contains "csrf" makes the client refetch `/api/session` and retry once – use that wording for CSRF failures.
5. `player` in POST bodies may be a UUID or a typed name – accept both.
6. A player with no party gets a TeamDTO with `type:"player"` whose `members` includes the player.
7. Server teams without an owner: `owner` is null or the nil UUID.
8. Admin claims for another team send `team` on `POST /api/claims`.
9. Only `{ok:false}` is an error; an optional `message` on `{ok:true}` is shown as the success notice.
10. Properties POST sends only changed keys; `privacy_mode` options default to `allies/private/public`.
11. Chat messages with empty or nil `sender` are system lines.
A stdlib mock implementing all of this lives in `tools/web_mock.py` (reference for shapes).

## Server implementation notes (web + bluemap modules)

- Commands: `/penguteams web` sends the player a clickable one-time login link (only to that player,
  never to the console or log); `/penguteams web logout` ends all of the player's browser sessions.
  The BlueMap module has no commands: it places its markers when BlueMap enables (again after a BlueMap
  reload), refreshes them as claims change, and saves its data file every few minutes and on shutdown.
- Config: `penguteams-web.snbt` (enabled, bind_address, port 8095, public_url, token_ttl_minutes,
  session_hours, bluemap_url, allow_non_op_claim_editing, admin_permission_level, render_map_tiles) and
  `penguteams-bluemap.snbt` (showClaims, claimUpdateIntervalMs, startupDelayMs, enableLogs), both
  server configs (`config/` defaults, `world/serverconfig/` override wins).
- Data: `world/penguteams/web_sessions.json` (hashed session ids only), `world/penguteams/webmap/<dim>/<rx>,<rz>.png`
  (+ `.dat` with raw columns so tiles can be updated after a restart; `<dim>` uses `~` for `:` and `/`),
  `world/penguteams/bluemap/claim_data.json` (a copy of what BlueMap shows, for inspection; the live claim data always wins).
- On an integrated (single-player/LAN) server a wildcard bind address is narrowed to 127.0.0.1.
- Admin: op level ≥ `admin_permission_level` or permission node `penguteams.web.admin`. The flag is re-checked
  (with bans and the player name) at most every 15 s per session while the player is online.
- BlueMap markers: sets `penguteams.claims.claims.3d` (ExtrudeMarker y −64…320, shown) and `penguteams.claims.claims.2d`
  (ShapeMarker y 65, no depth test, hidden by default), marker id `region_<team>_<dim>_<n>`.
- Tests without Minecraft: `tools/webtest/run.sh` (HTTP server, auth, SSE, tiles; then `tools/webtest/mock_test.py`:
  trust/claim-list endpoints and permission rules against the mock, plus the Trust page and claims summary in headless
  Chromium when Playwright is installed) and
  `tools/bluemaptest/run.sh` (outline tracer, region numbering, marker diffing, data file).
