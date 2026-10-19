# Migrating from FTB Teams / FTB Chunks / FTB Library

Pengu's Teams can take over a world and a game instance that used **FTB Library**, **FTB Teams**,
**FTB Chunks** and the **BlueMap for FTB Chunks** bridge (`blueftbchunks`). Teams, parties, claims,
force-loaded chunks, settings, the client map and waypoints come along.

The migration copies the data into Pengu's Teams files and never overwrites existing Pengu's Teams files
unless you force it. When a part of the migration finishes **without errors**, its FTB files are packed into a
backup zip and then **deleted** (see [Removing the FTB files](#removing-the-ftb-files)). If anything goes wrong,
the FTB files of that part are kept.

## How it runs

- **Server / world (automatic).** When a server or singleplayer world starts, Pengu's Teams checks for FTB data
  before it loads its own teams, claims and server configs. It copies everything whose Pengu's Teams
  counterpart does not exist yet, then writes `<world>/penguteams/migrated_from_ftb.txt`, a summary of what was
  copied, skipped and deleted, and anything you need to do. This happens once per world.
- **Client (automatic).** When the game starts, client settings and the map/waypoint cache are copied once.
  The summary is in `local/penguteams/migrated_from_ftb.txt`.
- Everything is also written to the log (`Pengu's Teams/Migration`).

To turn off automatic migration, set `auto_migrate_from_ftb: false` in `config/penguteams-migration.snbt`, or
start Java with `-Dpenguteams.migration.auto=false`. This is a separate file because the migration runs before
the normal Pengu's Teams configs are loaded.

## What goes where

| FTB file | Pengu's Teams file | Changes |
|---|---|---|
| `<world>/ftbteams/ftbteams.snbt` | `<world>/penguteams/teams/teams.snbt` | renamed |
| `<world>/ftbteams/{player,party,server,deleted}/*.snbt` | `<world>/penguteams/teams/{player,party,server,deleted}/*.snbt` | team property ids `ftbteams:*` / `ftbchunks:*` become `penguteams:*`; the admin flag `BypassFTBChunksProtection` becomes `BypassClaimProtection` |
| `<world>/ftbchunks/<team>.snbt` | `<world>/penguteams/claims/<team>.snbt` | copied as is (same format) |
| `<world>/blueftbchunks/claim_data.json` | `<world>/penguteams/bluemap/claim_data.json` | copied as is |
| `<world>/serverconfig/ftbteams-server.snbt` | `<world>/serverconfig/penguteams-teams.snbt` | same keys |
| `<world>/serverconfig/ftbchunks-world.snbt` | `<world>/serverconfig/penguteams-claims.snbt` | same keys (the unused `dev` section is ignored) |
| `config/ftbteams-server.snbt` | `config/penguteams-teams.snbt` | same keys |
| `config/ftbchunks-world.snbt` | `config/penguteams-claims.snbt` | same keys |
| `config/blueftbchunks-common.toml` | `config/penguteams-bluemap.snbt` | converted to SNBT; `ftbChunksEnabled` becomes `showClaims`, the other keys keep their names |
| `config/ftblibrary-client.snbt` | `config/penguteams-client.snbt` | sidebar button ids, see below |
| `local/ftblibrary-client.snbt` | `local/penguteams-client.snbt` | sidebar button ids |
| `config/ftbchunks-client.snbt` | `config/penguteams-map-client.snbt` | minimap info ids `ftbchunks:*` become `penguteams:*` |
| `local/ftbchunks-client.snbt` | `local/penguteams-map-client.snbt` | as above |
| `local/ftbchunks/data/<server>/**` | `local/penguteams/data/<server>/**` | map regions and `waypoints.json` copied as is, one folder per server |

Sidebar buttons: `ftbteams:my_team` becomes `penguteams:teams/my_team`, `ftbteams:team_lives` becomes
`penguteams:teams/team_lives`, `ftbchunks:chunks` becomes `penguteams:claims/chunks`, `ftbchunks:claim_chunks`
becomes `penguteams:claims/claim_chunks`, and `ftblibrary:config` becomes `penguteams:config`. FTB Library's
`toggle/*` buttons (game mode, day, night, rain) have no Pengu's Teams counterpart; their saved entries are
renamed but ignored. Buttons from other mods keep their ids.

The team manager id in `teams.snbt` is kept. Players' clients use it to name their map folder, so their
copied map and waypoints are picked up when they join.

`ftblibrary-server.snbt` only holds FTB Library's test values and has no Pengu's Teams equivalent.

**Force-loaded chunks** don't need any action. NeoForge drops the old `ftbchunks:default` chunk tickets from the
world save. Pengu's Teams then adds its own `penguteams:default` tickets for every force-loaded claim when each
dimension loads.

## Removing the FTB files

After the migration, the FTB files are removed so that nothing of the old mods is left. This happens in two
parts:

| Part | Deleted | Backup zip |
|---|---|---|
| Server (each world) | `<world>/ftbteams/`, `<world>/ftbchunks/`, `<world>/blueftbchunks/`, the FTB configs in `<world>/serverconfig/` (`ftbteams-*`, `ftbchunks-*`, `ftblibrary-*`, `blueftbchunks-*`) | `<world>/penguteams/ftb-backup-<yyyyMMdd-HHmmss>.zip` |
| Server (pack defaults) | `config/ftbteams-server.snbt`, `config/ftbchunks-world.snbt`, `config/blueftbchunks-common.toml`; on a dedicated server every other FTB config in `config/` as well | `config/penguteams-ftb-backup-<yyyyMMdd-HHmmss>.zip` |
| Client | `local/ftbchunks/` (map and waypoints), `local/ftbteams/`, `local/ftblibrary/`, the FTB configs in `local/`, and the other FTB configs in `config/` (`ftblibrary-client.snbt` with the sidebar layout, `ftbchunks-client.snbt`, ...) | `local/penguteams/ftb-backup-<yyyyMMdd-HHmmss>.zip` and `config/penguteams-ftb-backup-<yyyyMMdd-HHmmss>.zip` |

Configs of other FTB mods (FTB Quests, FTB Essentials, ...) are not touched.

The rules:

- A part's files are deleted only when its migration reported **no errors** and every FTB file or folder of it
  has its Pengu's Teams counterpart (files that were skipped because the Pengu's Teams file already existed
  count as migrated, and are deleted too). Otherwise all FTB files of that part are kept, and the summary and
  the log say why.
- **Backup first.** The files are packed into the zip listed above, which is then read back and checked
  (every file, with its size). If the zip can't be written or checked, nothing is deleted. Each zip holds the
  paths relative to its folder, so unpacking it into that folder (`<world>/`, `config/` or `local/`) puts the
  files back.
- **Not while an FTB mod is installed.** If FTB Teams, FTB Chunks, FTB Library or the BlueMap bridge is loaded,
  nothing is deleted (they still use the files) and a warning is logged. The files are removed on the first
  start without them.
- Only files inside the world, `config/` and `local/` folders are deleted. Symbolic links (and Windows
  junctions) are never followed: a linked FTB folder, or a folder that contains a link, is left alone and
  listed in the summary.
- Files that can't be deleted (for example locked by another program on Windows) are listed in the summary
  and log. They are tried again on the next start.
- **Worlds migrated by an earlier version**, which kept the FTB files: on the next start the summary is
  checked. If it shows a migration without errors and the Pengu's Teams data is there, the leftover FTB files
  are backed up and deleted the same way, and the result is added to the end of the summary.

Two options in `config/penguteams-migration.snbt` control this:

- `delete_ftb_files` (default `true`): set it to `false` to keep the FTB files. If you switch it back on later,
  the files are removed on the next start.
- `backup_before_delete` (default `true`): set it to `false` to delete without making the backup zips.

## Things you have to update yourself

**Permission nodes** (LuckPerms or another permission mod):

| Old node | New node |
|---|---|
| `ftbchunks.max_claimed` | `penguteams.claims.max_claimed` |
| `ftbchunks.max_force_loaded` | `penguteams.claims.max_force_loaded` |
| `ftbchunks.chunk_load_offline` | `penguteams.claims.chunk_load_offline` |
| `ftbchunks.no_wilderness` | `penguteams.claims.no_wilderness` |

For example: `/lp group default meta set penguteams.claims.max_claimed 100`, after copying the old value.

**Game stage.** If `require_game_stage` is on, players need the stage `penguteams_mapping` (it was
`ftbchunks_mapping`) to use the map and minimap. Update the KubeJS / Game Stages scripts that grant it.

**Data pack tags.** Pengu's Teams reads its protection tags from `data/penguteams/tags/...`:
`block/edit_whitelist`, `block/interact_whitelist`, `item/right_click_blacklist`, `item/right_click_whitelist`,
`entity_type/entity_interact_whitelist`, `entity_type/nonliving_entity_attack_whitelist` and
`entity_type/entity_mob_griefing_blacklist`. Move or copy any data pack or KubeJS files under
`data/ftbchunks/tags/` to `data/penguteams/tags/`. The migration lists the packs in `<world>/datapacks` and
`kubejs/data` that still use the old folder.

**Commands** in scripts, command blocks or quest rewards: everything now lives under `/penguteams`
(`/penguteams team ...`, `/penguteams claims ...`, `/penguteams web`).

## Status and re-running

Each world's summary is in `<world>/penguteams/migrated_from_ftb.txt`; while that file exists, the automatic
migration skips the world. To run it again, set one of these one-shot options in
`config/penguteams-migration.snbt` and **restart the server** (in single player: open the world):

- `rerun_on_next_start: true`: copies whatever is still missing. Existing Pengu's Teams files are kept.
- `force_on_next_start: true`: copies everything again and replaces the existing Pengu's Teams files. Each
  replaced file or folder is first renamed to `<name>.before-migration-<date>-<time>`, so nothing is lost.
  Changes made since the last migration are replaced.

The migration runs before teams and claims load, then the option switches itself back to `false`, so it
happens only once (on the first world that starts). It can't run while a world is running, because the loaded
teams and claims would be saved over the copied files. A requested run happens even when
`auto_migrate_from_ftb` is `false`.

If the FTB files were already deleted, unpack the `ftb-backup` zips back into their folders first (the world
zip into `<world>/`, the config zip into `config/`), otherwise there is nothing to copy.

On a client, delete `local/penguteams/migrated_from_ftb.txt` and restart the game to copy the client data
again (after unpacking the client backup zips into `local/` and `config/` if the files were deleted). Files that
already exist are kept. Delete them as well to replace them.
