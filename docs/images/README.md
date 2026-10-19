# Images

Everything in this folder is rendered by the scripts in `tools/branding/` and is original artwork
made for Pengu's Teams.

```
python3 tools/branding/capture_web.py     # real web panel screenshots (starts tools/web_mock.py itself)
python3 tools/branding/build_branding.py  # everything else: logo, banner, cards, illustrations, demo GIF
python3 tools/branding/build_branding.py card_web mock_journeymap   # rebuild single pieces
```

Run `capture_web.py` first: `feature-web.png` is composed from its screenshots. The scripts need
Python 3 with Pillow, NumPy and Playwright plus a Chromium build (`PLAYWRIGHT_BROWSERS_PATH`, default
`/opt/pw-browsers`, or `PENGU_CHROMIUM`), and look best with the Inter and Unifont fonts installed.
A full `build_branding.py` run (or `build_logo`) also writes `src/main/resources/penguteams_logo.png`
(mod list icon, 256 px) and `src/main/resources/web/logo.svg` (web panel favicon).

| Piece | Function in `build_branding.py` |
|---|---|
| `logo.*`, `icon-128.png` | `build_logo` |
| `banner.png`, `social-card.png` | `build_banner` |
| `feature-*.png` | `card_teams`, `card_claims`, `card_trust`, `card_maps`, `card_waypoints`, `card_web`, `card_integrations`, `mock_journeymap` |
| `commands.png` | `build_commands` |
| `ingame-*.png` | `mock_minimap`, `mock_worldmap`, `mock_claims`, `mock_team` |
| `demo.gif` | `build_demo_gif` |

## Logo

| File | Size | Use |
|---|---|---|
| `logo.svg` | vector | source (a copy of `tools/branding/logo.svg`) |
| `logo.png` | 512 x 512 | store pages, avatars |
| `icon-128.png` | 128 x 128 | small icons |

## Banners and cards

| File | Size | Kind |
|---|---|---|
| `banner.png` | 1600 x 500 | README and store header |
| `social-card.png` | 1280 x 720 | gallery image, link previews |
| `feature-teams.png` | 960 x 540 | feature card (artwork) |
| `feature-claims.png` | 960 x 540 | feature card (artwork on procedural terrain) |
| `feature-trust.png` | 960 x 540 | feature card: trust levels and commands (artwork on procedural terrain) |
| `feature-maps.png` | 960 x 540 | feature card (artwork on procedural terrain) |
| `feature-waypoints.png` | 960 x 540 | feature card (artwork on procedural terrain) |
| `feature-web.png` | 960 x 540 | feature card built from real web panel screenshots |
| `feature-integrations.png` | 960 x 540 | feature card: BlueMap and JourneyMap (artwork) |
| `feature-journeymap.png` | 960 x 540 | **illustration** of Claim Mode on JourneyMap's full-screen map and its right-click menu |
| `commands.png` | 1440 wide | command reference card |
| `demo.gif` | 720 x 405 | animated **illustration** of claiming, force-loading and waypoints |

The command card mirrors the command trees in `TeamsCommands`, `ClaimsCommands`, `TrustCommands`
and `WebCommands`; rebuild it (`build_commands`) when a command changes.

## Web panel screenshots (real)

Taken from the actual panel (`src/main/resources/web`) running against `tools/web_mock.py`, which
serves demo data.

| File | Shows |
|---|---|
| `web-dashboard.png` | dashboard |
| `web-team.png` | My team |
| `web-friends.png` | Friends (allies) |
| `web-chat.png` | team chat |
| `web-claims.png` | claims map with the claims summary |
| `web-trust.png` | Trust page |
| `web-admin.png` | admin area |
| `web-light.png` | My team in the light theme |
| `web-phone.png` | dashboard at phone width (390 px, 2x) |
| `web-claims-drag.gif` | screen recording of claiming chunks by dragging on the claims map |

## In-game illustrations: replace with real screenshots

Minecraft could not be run where these were made, so the in-game views are **drawn mock-ups**. Each
carries an "ILLUSTRATION" label and is captioned as an illustration wherever it is used. Replace them
with real in-game screenshots (same file names, 16:9, ideally 1920 x 1080 or 960 x 540) when
possible, and drop the "Illustration" captions in `README.md` and `docs/MARKETPLACES.md`:

- `ingame-minimap.png`: the minimap in the corner of the screen, with claims and the info lines
- `ingame-worldmap.png`: the full-screen world map with claims, players and waypoints
- `ingame-claims.png`: the claim manager while dragging a selection
- `ingame-team.png`: the My Team screen of a party with a few members
- `feature-journeymap.png`: JourneyMap's full-screen map with Claim Mode on, during a drag
- `demo.gif`: a short recording of claiming chunks in the claim manager

The feature cards `feature-claims.png`, `feature-trust.png`, `feature-maps.png`,
`feature-waypoints.png` and `feature-integrations.png` are artwork (the terrain is procedural, not taken
from the game) and can stay.
