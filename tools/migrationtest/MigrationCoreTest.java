import dev.penguteams.migration.core.FtbCleanup;
import dev.penguteams.migration.core.FtbIds;
import dev.penguteams.migration.core.FtbMigrator;
import dev.penguteams.migration.core.MigrationReport;
import dev.penguteams.migration.core.SnbtRewriter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Plain-Java tests of the data migration core: builds fake old-mod folders and checks the converted copies. */
public final class MigrationCoreTest {
    private static int failures = 0;
    private static int checks = 0;

    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("migrationtest");
        try {
            rewriterTests();
            idTests();
            serverTests(tmp.resolve("server"));
            clientTests(tmp.resolve("client"));
            cleanupSuccessTests(tmp.resolve("cleanup-ok"));
            cleanupClientTests(tmp.resolve("cleanup-client"));
            cleanupFailureTests(tmp.resolve("cleanup-fail"));
            cleanupDisabledTests(tmp.resolve("cleanup-off"));
            cleanupModLoadedTests(tmp.resolve("cleanup-mod"));
            cleanupEarlierVersionTests(tmp.resolve("cleanup-earlier"));
            cleanupNoBackupServerOnlyTests(tmp.resolve("cleanup-nobackup"));
            cleanupSymlinkTests(tmp.resolve("cleanup-links"));
        } finally {
            deleteTree(tmp);
        }
        System.out.println(checks + " checks, " + failures + " failures");
        if (failures > 0) {
            System.exit(1);
        }
    }

    // ------------------------------------------------------------------ unit tests

    private static void rewriterTests() {
        String in = """
                # comment "ftbteams:x": keep
                {
                \tproperties: {
                \t\t"ftbteams:display_name": "ftbteams:display_name"
                \t\t'ftbchunks:allow_pvp' = true
                \t\t"other:thing": 1
                \t}
                \textra: { BypassFTBChunksProtection: 1b, "q\\"x": "a" }
                \tlist: ["ftbchunks:biome", "ftbchunks:fps"]
                \tarr: [I; 1, 2]
                }
                """;
        String out = SnbtRewriter.rewrite(in, FtbIds::dataKey, UnaryOperator.identity()).text();
        check(out.contains("# comment \"ftbteams:x\": keep"), "comment untouched");
        check(out.contains("\"penguteams:display_name\": \"ftbteams:display_name\""), "key renamed, value kept: " + out);
        check(out.contains("'penguteams:allow_pvp' = true"), "single-quoted key renamed with = separator");
        check(out.contains("\"other:thing\": 1"), "foreign key kept");
        check(out.contains("BypassClaimProtection: 1b"), "bare bypass key renamed");
        check(out.contains("\"q\\\"x\": \"a\""), "escaped key kept");
        check(out.contains("[\"ftbchunks:biome\", \"ftbchunks:fps\"]"), "values kept when only keys are mapped");
        check(out.contains("arr: [I; 1, 2]"), "typed array kept");
        String out2 = SnbtRewriter.rewrite(in, FtbIds::namespacedId, FtbIds::namespacedId).text();
        check(out2.contains("[\"penguteams:biome\", \"penguteams:fps\"]"), "list values renamed");
        check(out2.contains("\"penguteams:display_name\": \"penguteams:display_name\""), "key and value renamed");
        check(SnbtRewriter.rewrite("{a: 1}", FtbIds::dataKey, UnaryOperator.identity()).text().equals("{a: 1}"), "no-op stays identical");
        check(SnbtRewriter.rewrite("{\"x\": \"unterminated}\n", FtbIds::dataKey, FtbIds::dataKey).text().equals("{\"x\": \"unterminated}\n"), "unterminated string tolerated");
    }

    private static void idTests() {
        check(FtbIds.sidebarButtonId("ftbchunks:chunks").equals("penguteams:claims/chunks"), "sidebar chunks");
        check(FtbIds.sidebarButtonId("ftbchunks:claim_chunks").equals("penguteams:claims/claim_chunks"), "sidebar claim_chunks");
        check(FtbIds.sidebarButtonId("ftbteams:my_team").equals("penguteams:teams/my_team"), "sidebar my_team");
        check(FtbIds.sidebarButtonId("ftbteams:team_lives").equals("penguteams:teams/team_lives"), "sidebar team_lives");
        check(FtbIds.sidebarButtonId("ftblibrary:toggle/day").equals("penguteams:toggle/day"), "sidebar toggle");
        check(FtbIds.sidebarButtonId("ftblibrary:config").equals("penguteams:config"), "sidebar config");
        check(FtbIds.sidebarButtonId("ftbquests:quests").equals("ftbquests:quests"), "other mod's button kept");
        check(FtbIds.namespacedId("ftbchunks:zone").equals("penguteams:zone"), "minimap component id");
        check(FtbIds.namespacedId("ftbchunks").equals("ftbchunks"), "bare word kept");
    }

    // ------------------------------------------------------------------ server

    private static final String TEAM_UUID = "11111111-2222-3333-4444-555555555555";
    private static final String PARTY_UUID = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee";
    private static final String MANAGER_UUID = "99999999-8888-7777-6666-555555555555";

    private static void serverTests(Path root) throws IOException {
        Path world = root.resolve("world");
        Path config = root.resolve("config");
        write(world.resolve("ftbteams/ftbteams.snbt"), "{\n\tid: \"" + MANAGER_UUID + "\"\n\textra: { }\n\tchat_redirected: [ ]\n}\n");
        write(world.resolve("ftbteams/player/" + TEAM_UUID + ".snbt"), """
                {
                \tid: "%s"
                \ttype: "player"
                \tranks: { "%s": "owner" }
                \tproperties: {
                \t\t"ftbteams:display_name": "Pengu"
                \t\t"ftbteams:description": "ftbteams:display_name is my favourite id"
                \t\t"ftbchunks:allow_pvp": true
                \t\t"ftbchunks:block_edit_mode": "allies"
                \t\t"ftbquests:something": 3
                \t}
                \tmessage_history: [ ]
                \textra: { BypassFTBChunksProtection: true }
                \tplayer_name: "Pengu"
                }
                """.formatted(TEAM_UUID, TEAM_UUID));
        write(world.resolve("ftbteams/party/" + PARTY_UUID + ".snbt"), "{\n\tid: \"" + PARTY_UUID + "\"\n\ttype: \"party\"\n\tproperties: { \"ftbteams:free_to_join\": false }\n\towner: \"" + TEAM_UUID + "\"\n}\n");
        write(world.resolve("ftbteams/deleted/" + PARTY_UUID + "-old.snbt"), "{ properties: { \"ftbteams:color\": \"#FF0000\" } }\n");
        write(world.resolve("ftbchunks/" + TEAM_UUID + ".snbt"), "{\n\tmax_claim_chunks: 500\n\tchunks: {\n\t\t\"minecraft:overworld\": [ { x: 1, z: 2, time: 5L, force_loaded: 6L } ]\n\t}\n\tmember_data: { }\n}\n");
        write(world.resolve("blueftbchunks/claim_data.json"), "{\"version\":1,\"lastSaved\":1,\"dimensions\":{}}");
        write(world.resolve("serverconfig/ftbchunks-world.snbt"), "# Claims\n{\n\tclaiming: {\n\t\tmax_claimed_chunks: 900\n\t}\n\tdev: { commands: false }\n}\n");
        write(config.resolve("ftbteams-server.snbt"), "{\n\tlimited_lives: 3\n\tmax_party_size: 4\n}\n");
        write(config.resolve("blueftbchunks-common.toml"), """
                #Enable/disable
                ftbChunksEnabled = false
                #interval
                claimUpdateIntervalMs = 120_000
                startupDelayMs = 5000 # trailing comment
                enableLogs = true
                unknown = 1
                """);
        write(world.resolve("datapacks/mytags/data/ftbchunks/tags/block/edit_whitelist.json"), "{\"values\":[]}");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(Files.createDirectories(world.resolve("datapacks")).resolve("zipped.zip")))) {
            zip.putNextEntry(new ZipEntry("data/ftbchunks/tags/item/right_click_blacklist.json"));
            zip.write("{}".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        // an empty claims folder (as created by the claim manager on a previous start) must not block the migration
        Files.createDirectories(world.resolve("penguteams/claims"));
        // an existing pack default must not be overwritten
        write(config.resolve("penguteams-claims.snbt"), "{ existing: true }\n");

        check(FtbMigrator.anySource(FtbMigrator.serverItems(world, config)), "server sources detected");
        MigrationReport r = FtbMigrator.migrateServer(world, config, root, false);
        r.entries().forEach(e -> System.out.println("  " + e));
        check(r.count(MigrationReport.Kind.ERROR) == 0, "no errors");

        Path teams = world.resolve("penguteams/teams");
        check(Files.isRegularFile(teams.resolve("teams.snbt")), "teams.snbt renamed");
        check(read(teams.resolve("teams.snbt")).contains(MANAGER_UUID), "manager id kept (keeps the client map folder)");
        check(Files.notExists(teams.resolve("ftbteams.snbt")), "old main file name not copied");
        String player = read(teams.resolve("player/" + TEAM_UUID + ".snbt"));
        check(player.contains("\"penguteams:display_name\": \"Pengu\""), "team property renamed");
        check(player.contains("\"penguteams:allow_pvp\": true"), "claim property renamed");
        check(player.contains("\"penguteams:block_edit_mode\": \"allies\""), "privacy property renamed");
        check(player.contains("\"ftbquests:something\": 3"), "other mod's property kept");
        check(player.contains("\"ftbteams:display_name is my favourite id\""), "text values untouched");
        check(player.contains("BypassClaimProtection: true"), "bypass flag renamed");
        check(!player.contains("BypassFTB"), "old bypass flag gone");
        check(read(teams.resolve("party/" + PARTY_UUID + ".snbt")).contains("\"penguteams:free_to_join\": false"), "party copied");
        check(read(teams.resolve("deleted/" + PARTY_UUID + "-old.snbt")).contains("\"penguteams:color\""), "deleted teams copied");
        check(read(world.resolve("penguteams/claims/" + TEAM_UUID + ".snbt")).contains("max_claim_chunks: 500"), "claims copied");
        check(read(world.resolve("penguteams/claims/" + TEAM_UUID + ".snbt")).contains("\"minecraft:overworld\""), "dimension ids kept");
        check(read(world.resolve("penguteams/bluemap/claim_data.json")).contains("\"version\":1"), "bluemap data copied");
        check(read(world.resolve("serverconfig/penguteams-claims.snbt")).contains("max_claimed_chunks: 900"), "world claims config copied");
        check(read(config.resolve("penguteams-teams.snbt")).contains("limited_lives: 3"), "teams pack config copied");
        check(read(config.resolve("penguteams-claims.snbt")).contains("existing: true"), "existing config not overwritten");
        String bm = read(config.resolve("penguteams-bluemap.snbt"));
        check(bm.contains("showClaims: false"), "bluemap enabled key renamed");
        check(bm.contains("claimUpdateIntervalMs: 120000"), "toml underscores removed");
        check(bm.contains("startupDelayMs: 5000"), "trailing comment stripped");
        check(bm.contains("enableLogs: true") && !bm.contains("unknown"), "known keys only");
        check(Files.isRegularFile(FtbMigrator.serverMarker(world)), "server marker written");
        String marker = read(FtbMigrator.serverMarker(world));
        check(marker.contains("ftbchunks.max_claimed -> penguteams.claims.max_claimed"), "permission notice");
        check(marker.contains("penguteams_mapping"), "stage notice");
        check(marker.contains("mytags") && marker.contains("zipped.zip"), "datapack notice lists both packs");
        check(Files.isRegularFile(world.resolve("ftbteams/ftbteams.snbt")) && Files.isRegularFile(world.resolve("ftbchunks/" + TEAM_UUID + ".snbt")), "originals kept");

        // second run: everything exists already
        MigrationReport again = FtbMigrator.migrateServer(world, config, root, false);
        check(again.count(MigrationReport.Kind.COPIED) == 0, "second run copies nothing");
        check(again.count(MigrationReport.Kind.SKIPPED) >= 6, "second run skips");

        // forced run backs up and overwrites
        write(teams.resolve("player/" + TEAM_UUID + ".snbt"), "{ changed: true }\n");
        MigrationReport forced = FtbMigrator.migrateServer(world, config, root, true);
        check(forced.count(MigrationReport.Kind.ERROR) == 0, "forced run without errors");
        check(read(teams.resolve("player/" + TEAM_UUID + ".snbt")).contains("penguteams:display_name"), "forced run overwrites");
        long backups;
        try (Stream<Path> s = Files.list(world.resolve("penguteams"))) {
            backups = s.filter(p -> p.getFileName().toString().startsWith("teams.before-migration-")).count();
        }
        check(backups == 1, "teams folder backed up once");
        check(read(config.resolve("penguteams-claims.snbt")).contains("existing: true"), "config without old source untouched by force");

        // pending requests
        check(FtbMigrator.pending(world).isEmpty(), "no pending request");
        FtbMigrator.schedule(world, true);
        check(FtbMigrator.pending(world).orElse(false), "forced request read back");
        FtbMigrator.schedule(world, false);
        check(!FtbMigrator.pending(world).orElse(true), "plain request read back");
        FtbMigrator.clearPending(world);
        check(FtbMigrator.pending(world).isEmpty(), "request cleared");

        Path empty = root.resolve("emptyworld");
        Files.createDirectories(empty);
        check(!FtbMigrator.anySource(FtbMigrator.serverItems(empty, root.resolve("noconfig"))), "no sources in a fresh world");
    }

    // ------------------------------------------------------------------ client

    private static void clientTests(Path game) throws IOException {
        Path config = game.resolve("config");
        write(config.resolve("ftblibrary-client.snbt"), """
                {
                \tsidebar: {
                \t\tenabled: true
                \t\tposition: "top_left"
                \t\tbuttons: {
                \t\t\t"ftbchunks:chunks": { enabled: true, x: 0, y: 0 }
                \t\t\t"ftbteams:my_team": { enabled: true, x: 1, y: 0 }
                \t\t\t"ftblibrary:toggle/day": { enabled: false, x: 2, y: 0 }
                \t\t\t"ftbquests:quests": { enabled: true, x: 3, y: 0 }
                \t\t}
                \t}
                }
                """);
        write(config.resolve("ftbchunks-client.snbt"), """
                {
                \tminimap: {
                \t\tinfo_order: ["ftbchunks:player_pos", "ftbchunks:biome"]
                \t\tinfo_settings: { "ftbchunks:zone": "x" }
                \t}
                }
                """);
        write(game.resolve("local/ftbchunks-client.snbt"), "{ minimap: { info_hidden: [\"ftbchunks:fps\"] } }\n");
        Path server = game.resolve("local/ftbchunks/data/" + MANAGER_UUID);
        write(server.resolve("dimensions.txt"), "minecraft:overworld\n");
        write(server.resolve("minecraft_overworld/waypoints.json"), "{\"waypoints\":[{\"name\":\"Home\",\"x\":1,\"y\":2,\"z\":3,\"hidden\":false,\"type\":\"default\"}]}");
        Files.write(server.resolve("minecraft_overworld/0000_0000.zip"), new byte[]{1, 2, 3, 0, (byte) 0xFF});
        Path other = game.resolve("local/ftbchunks/data/00000000-0000-0000-0000-000000000001");
        write(other.resolve("dimensions.txt"), "old\n");
        write(game.resolve("local/penguteams/data/00000000-0000-0000-0000-000000000001/dimensions.txt"), "mine\n");

        check(FtbMigrator.anySource(FtbMigrator.clientItems(game, config)), "client sources detected");
        MigrationReport r = FtbMigrator.migrateClient(game, config, false);
        r.entries().forEach(e -> System.out.println("  " + e));
        check(r.count(MigrationReport.Kind.ERROR) == 0, "no client errors");
        String lib = read(config.resolve("penguteams-client.snbt"));
        check(lib.contains("\"penguteams:claims/chunks\""), "sidebar chunks id");
        check(lib.contains("\"penguteams:teams/my_team\""), "sidebar team id");
        check(lib.contains("\"penguteams:toggle/day\""), "sidebar toggle id");
        check(lib.contains("\"ftbquests:quests\""), "other sidebar ids kept");
        check(lib.contains("position: \"top_left\""), "other settings kept");
        String map = read(config.resolve("penguteams-map-client.snbt"));
        check(map.contains("[\"penguteams:player_pos\", \"penguteams:biome\"]"), "minimap order ids");
        check(map.contains("\"penguteams:zone\": \"x\""), "minimap settings key");
        check(read(game.resolve("local/penguteams-map-client.snbt")).contains("penguteams:fps"), "local override converted");
        Path ours = game.resolve("local/penguteams/data/" + MANAGER_UUID);
        check(read(ours.resolve("minecraft_overworld/waypoints.json")).contains("Home"), "waypoints copied");
        check(Files.mismatch(server.resolve("minecraft_overworld/0000_0000.zip"), ours.resolve("minecraft_overworld/0000_0000.zip")) == -1L, "region copied byte for byte");
        check(read(game.resolve("local/penguteams/data/00000000-0000-0000-0000-000000000001/dimensions.txt")).equals("mine\n"), "existing server map kept");
        check(Files.isRegularFile(FtbMigrator.clientMarker(game)), "client marker written");
        check(Files.isRegularFile(config.resolve("ftblibrary-client.snbt")), "client originals kept");
    }

    // ------------------------------------------------------------------ removing the FTB files

    private static final FtbCleanup.Options DELETE = new FtbCleanup.Options(true, true, List.of(), false);
    private static final String TEAMS_MAIN = "{\n\tid: \"" + MANAGER_UUID + "\"\n}\n";

    /** A small FTB world plus pack configs; returns nothing, paths are fixed below the root. */
    private static void ftbServer(Path world, Path config) throws IOException {
        write(world.resolve("ftbteams/ftbteams.snbt"), TEAMS_MAIN);
        write(world.resolve("ftbteams/player/" + TEAM_UUID + ".snbt"), "{ properties: { \"ftbteams:display_name\": \"Pengu\" } }\n");
        write(world.resolve("ftbchunks/" + TEAM_UUID + ".snbt"), "{ max_claim_chunks: 500 }\n");
        write(world.resolve("blueftbchunks/claim_data.json"), "{\"version\":1}");
        write(world.resolve("serverconfig/ftbchunks-world.snbt"), "{ claiming: { max_claimed_chunks: 900 } }\n");
        write(world.resolve("serverconfig/ftblibrary-server.snbt"), "{ }\n");
        write(config.resolve("ftbteams-server.snbt"), "{ max_party_size: 4 }\n");
        write(config.resolve("blueftbchunks-common.toml"), "ftbChunksEnabled = true\n");
        write(config.resolve("ftbchunks-client.snbt"), "{ minimap: { } }\n");
        write(config.resolve("ftbquests-client.snbt"), "{ other: 1 }\n");
        write(config.resolve("othermod.snbt"), "{ other: 1 }\n");
    }

    private static List<Path> zips(Path dir, String prefix) throws IOException {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().startsWith(prefix) && p.getFileName().toString().endsWith(".zip")).toList();
        }
    }

    private static List<String> zipNames(Path zip) throws IOException {
        List<String> out = new ArrayList<>();
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            zf.stream().forEach(e -> out.add(e.getName()));
        }
        return out;
    }

    private static String zipText(Path zip, String name) throws IOException {
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            ZipEntry e = zf.getEntry(name);
            return e == null ? "<missing " + name + ">" : new String(zf.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static boolean ftbServerFilesKept(Path world, Path config) {
        return Files.isRegularFile(world.resolve("ftbteams/ftbteams.snbt")) && Files.isRegularFile(world.resolve("ftbchunks/" + TEAM_UUID + ".snbt"))
                && Files.isRegularFile(world.resolve("blueftbchunks/claim_data.json")) && Files.isRegularFile(world.resolve("serverconfig/ftbchunks-world.snbt"))
                && Files.isRegularFile(config.resolve("ftbteams-server.snbt")) && Files.isRegularFile(config.resolve("blueftbchunks-common.toml"));
    }

    private static void cleanupSuccessTests(Path root) throws IOException {
        Path world = root.resolve("world");
        Path config = root.resolve("config");
        ftbServer(world, config);
        MigrationReport r = FtbMigrator.migrateServer(world, config, root, false, DELETE);
        r.entries().forEach(e -> System.out.println("  " + e));
        check(r.count(MigrationReport.Kind.ERROR) == 0, "cleanup: no errors");
        check(read(world.resolve("penguteams/teams/teams.snbt")).equals(TEAMS_MAIN), "cleanup: teams migrated");
        check(read(world.resolve("penguteams/claims/" + TEAM_UUID + ".snbt")).contains("max_claim_chunks: 500"), "cleanup: claims migrated");
        check(read(config.resolve("penguteams-teams.snbt")).contains("max_party_size: 4"), "cleanup: pack config migrated");
        check(Files.notExists(world.resolve("ftbteams")) && Files.notExists(world.resolve("ftbchunks")) && Files.notExists(world.resolve("blueftbchunks")),
                "cleanup: world FTB folders deleted");
        check(Files.notExists(world.resolve("serverconfig/ftbchunks-world.snbt")) && Files.notExists(world.resolve("serverconfig/ftblibrary-server.snbt")),
                "cleanup: world FTB configs deleted");
        check(Files.isRegularFile(world.resolve("serverconfig/penguteams-claims.snbt")), "cleanup: Pengu world config kept");
        check(Files.notExists(config.resolve("ftbteams-server.snbt")) && Files.notExists(config.resolve("blueftbchunks-common.toml")),
                "cleanup: pack FTB configs read by the server deleted");
        check(Files.isRegularFile(config.resolve("ftbchunks-client.snbt")), "cleanup: FTB client config left for the client part");
        check(Files.isRegularFile(config.resolve("ftbquests-client.snbt")) && Files.isRegularFile(config.resolve("othermod.snbt")),
                "cleanup: other mods' configs kept");
        check(r.count(MigrationReport.Kind.DELETED) == 7, "cleanup: 7 deleted entries, got " + r.count(MigrationReport.Kind.DELETED));

        List<Path> worldZips = zips(world.resolve("penguteams"), "ftb-backup-");
        check(worldZips.size() == 1, "cleanup: one world backup zip");
        if (worldZips.size() == 1) {
            Path zip = worldZips.get(0);
            check(zip.getFileName().toString().matches("ftb-backup-\\d{8}-\\d{6}\\.zip"), "cleanup: zip name has the time: " + zip.getFileName());
            List<String> names = zipNames(zip);
            check(names.size() == 6, "cleanup: world zip has 6 entries: " + names);
            check(names.containsAll(List.of("ftbteams/ftbteams.snbt", "ftbteams/player/" + TEAM_UUID + ".snbt", "ftbchunks/" + TEAM_UUID + ".snbt",
                    "blueftbchunks/claim_data.json", "serverconfig/ftbchunks-world.snbt", "serverconfig/ftblibrary-server.snbt")), "cleanup: world zip entries");
            check(zipText(zip, "ftbteams/ftbteams.snbt").equals(TEAMS_MAIN), "cleanup: zip content intact");
            String marker = read(FtbMigrator.serverMarker(world));
            check(marker.contains(zip.toString()), "cleanup: marker names the zip");
            check(marker.contains("[DELETED] " + world.toAbsolutePath().normalize().resolve("ftbteams")), "cleanup: marker lists deleted folders");
            check(marker.contains("deleted: 7, errors: 0"), "cleanup: marker counts");
        }
        List<Path> configZips = zips(config, "penguteams-ftb-backup-");
        check(configZips.size() == 1, "cleanup: one config backup zip");
        if (configZips.size() == 1) {
            List<String> names = zipNames(configZips.get(0));
            check(names.size() == 2 && names.containsAll(List.of("ftbteams-server.snbt", "blueftbchunks-common.toml")), "cleanup: config zip entries " + names);
        }
        check(FtbMigrator.cleanUpAfterEarlierServerRun(world, config, DELETE).isEmpty(), "cleanup: nothing left on the next start");
    }

    private static void cleanupClientTests(Path game) throws IOException {
        Path config = game.resolve("config");
        write(config.resolve("ftblibrary-client.snbt"), "{ sidebar: { buttons: { \"ftbchunks:chunks\": { x: 0 } } } }\n");
        write(config.resolve("ftbchunks-client.snbt"), "{ minimap: { } }\n");
        write(config.resolve("ftbteams-server.snbt"), "{ max_party_size: 4 }\n");
        write(game.resolve("local/ftbchunks-client.snbt"), "{ }\n");
        Path server = game.resolve("local/ftbchunks/data/" + MANAGER_UUID);
        write(server.resolve("minecraft_overworld/waypoints.json"), "{\"waypoints\":[]}");
        Files.write(server.resolve("minecraft_overworld/0000_0000.zip"), new byte[]{1, 2, 3});
        MigrationReport r = FtbMigrator.migrateClient(game, config, false, DELETE);
        r.entries().forEach(e -> System.out.println("  " + e));
        check(r.count(MigrationReport.Kind.ERROR) == 0, "client cleanup: no errors");
        check(Files.isRegularFile(game.resolve("local/penguteams/data/" + MANAGER_UUID + "/minecraft_overworld/waypoints.json")), "client cleanup: map migrated");
        check(Files.notExists(game.resolve("local/ftbchunks")), "client cleanup: local/ftbchunks deleted");
        check(Files.notExists(game.resolve("local/ftbchunks-client.snbt")), "client cleanup: local override deleted");
        check(Files.notExists(config.resolve("ftblibrary-client.snbt")) && Files.notExists(config.resolve("ftbchunks-client.snbt")),
                "client cleanup: client configs deleted");
        check(Files.isRegularFile(config.resolve("ftbteams-server.snbt")), "client cleanup: server pack default left for the server part");
        List<Path> localZips = zips(game.resolve("local/penguteams"), "ftb-backup-");
        check(localZips.size() == 1, "client cleanup: one local backup zip");
        if (localZips.size() == 1) {
            List<String> names = zipNames(localZips.get(0));
            check(names.size() == 3 && names.contains("ftbchunks/data/" + MANAGER_UUID + "/minecraft_overworld/0000_0000.zip")
                    && names.contains("ftbchunks-client.snbt"), "client cleanup: local zip entries " + names);
        }
        List<Path> configZips = zips(config, "penguteams-ftb-backup-");
        check(configZips.size() == 1 && zipNames(configZips.get(0)).size() == 2, "client cleanup: config zip with 2 entries");
        check(read(FtbMigrator.clientMarker(game)).contains("[DELETED]"), "client cleanup: marker lists deletions");
    }

    private static void cleanupFailureTests(Path root) throws IOException {
        Path world = root.resolve("world");
        Path config = root.resolve("config");
        ftbServer(world, config);
        // a file where the BlueMap folder has to go: that item fails
        write(world.resolve("penguteams/bluemap"), "in the way");
        MigrationReport r = FtbMigrator.migrateServer(world, config, root, false, DELETE);
        check(r.count(MigrationReport.Kind.ERROR) > 0, "failure: error reported");
        check(r.count(MigrationReport.Kind.DELETED) == 0, "failure: nothing deleted");
        check(ftbServerFilesKept(world, config), "failure: all FTB files kept");
        check(zips(world.resolve("penguteams"), "ftb-backup-").isEmpty() && zips(config, "penguteams-ftb-backup-").isEmpty(), "failure: no backup zip");
        String marker = read(FtbMigrator.serverMarker(world));
        check(marker.contains("The FTB files were kept") && marker.contains("error"), "failure: marker says why");
        Optional<MigrationReport> later = FtbMigrator.cleanUpAfterEarlierServerRun(world, config, DELETE);
        check(later.isPresent() && later.get().count(MigrationReport.Kind.DELETED) == 0, "failure: next start keeps them too");
        check(ftbServerFilesKept(world, config), "failure: still kept after the next start");
    }

    private static void cleanupDisabledTests(Path root) throws IOException {
        Path world = root.resolve("world");
        Path config = root.resolve("config");
        ftbServer(world, config);
        FtbCleanup.Options off = new FtbCleanup.Options(false, true, List.of(), false);
        MigrationReport r = FtbMigrator.migrateServer(world, config, root, false, off);
        check(r.count(MigrationReport.Kind.ERROR) == 0 && r.count(MigrationReport.Kind.DELETED) == 0, "disabled: migrated, nothing deleted");
        check(ftbServerFilesKept(world, config), "disabled: FTB files kept");
        check(zips(world.resolve("penguteams"), "ftb-backup-").isEmpty(), "disabled: no zip");
        check(read(FtbMigrator.serverMarker(world)).contains("delete_ftb_files: false"), "disabled: marker says why");
        check(FtbMigrator.cleanUpAfterEarlierServerRun(world, config, off).isEmpty(), "disabled: next start does nothing");
        check(ftbServerFilesKept(world, config), "disabled: still kept");
        // switched on later: the next start removes them
        Optional<MigrationReport> later = FtbMigrator.cleanUpAfterEarlierServerRun(world, config, DELETE);
        check(later.isPresent() && later.get().count(MigrationReport.Kind.DELETED) == 7, "disabled then enabled: deleted on the next start");
        check(Files.notExists(world.resolve("ftbteams")) && zips(world.resolve("penguteams"), "ftb-backup-").size() == 1, "disabled then enabled: backup made");
    }

    private static void cleanupModLoadedTests(Path root) throws IOException {
        Path world = root.resolve("world");
        Path config = root.resolve("config");
        ftbServer(world, config);
        FtbCleanup.Options loaded = new FtbCleanup.Options(true, true, List.of("ftbchunks"), false);
        MigrationReport r = FtbMigrator.migrateServer(world, config, root, false, loaded);
        check(r.count(MigrationReport.Kind.ERROR) == 0 && r.count(MigrationReport.Kind.DELETED) == 0, "mod loaded: migrated, nothing deleted");
        check(r.entries().stream().anyMatch(e -> e.kind() == MigrationReport.Kind.NOTICE && e.text().contains("ftbchunks is still installed")), "mod loaded: warning");
        check(ftbServerFilesKept(world, config), "mod loaded: FTB files kept");
        check(zips(world.resolve("penguteams"), "ftb-backup-").isEmpty(), "mod loaded: no zip");
        Optional<MigrationReport> later = FtbMigrator.cleanUpAfterEarlierServerRun(world, config, loaded);
        check(later.isPresent() && later.get().count(MigrationReport.Kind.DELETED) == 0 && ftbServerFilesKept(world, config), "mod loaded: next start keeps them");
    }

    private static void cleanupEarlierVersionTests(Path root) throws IOException {
        Path world = root.resolve("world");
        Path config = root.resolve("config");
        ftbServer(world, config);
        FtbMigrator.migrateServer(world, config, root, false);
        check(ftbServerFilesKept(world, config), "earlier: copy-only run keeps files");
        // marker as written by a version that never deleted anything
        write(FtbMigrator.serverMarker(world), "Pengu's Teams: migration (server)\nDate: x\nCopied: 7, skipped: 0, errors: 0\nThe original files were left untouched.\n");
        Optional<MigrationReport> later = FtbMigrator.cleanUpAfterEarlierServerRun(world, config, DELETE);
        check(later.isPresent() && later.get().count(MigrationReport.Kind.DELETED) == 7, "earlier: leftovers deleted");
        check(Files.notExists(world.resolve("ftbchunks")) && Files.notExists(config.resolve("ftbteams-server.snbt")), "earlier: files gone");
        check(read(world.resolve("penguteams/teams/teams.snbt")).equals(TEAMS_MAIN), "earlier: Pengu data untouched");
        String marker = read(FtbMigrator.serverMarker(world));
        check(marker.startsWith("Pengu's Teams: migration (server)") && marker.contains("[DELETED]"), "earlier: marker extended");
        check(zips(world.resolve("penguteams"), "ftb-backup-").size() == 1, "earlier: backup zip");

        // an earlier run with errors keeps them
        Path w2 = root.resolve("world2");
        ftbServer(w2, root.resolve("config2"));
        FtbMigrator.migrateServer(w2, root.resolve("config2"), root, false);
        write(FtbMigrator.serverMarker(w2), "x\nCopied: 5, skipped: 0, errors: 2\n");
        Optional<MigrationReport> kept = FtbMigrator.cleanUpAfterEarlierServerRun(w2, root.resolve("config2"), DELETE);
        check(kept.isPresent() && kept.get().count(MigrationReport.Kind.DELETED) == 0 && ftbServerFilesKept(w2, root.resolve("config2")),
                "earlier with errors: kept");
        // FTB data without a Pengu copy (e.g. added after the migration) keeps them
        Path w3 = root.resolve("world3");
        ftbServer(w3, root.resolve("config3"));
        write(FtbMigrator.serverMarker(w3), "x\nCopied: 5, skipped: 0, errors: 0\n");
        Optional<MigrationReport> missing = FtbMigrator.cleanUpAfterEarlierServerRun(w3, root.resolve("config3"), DELETE);
        check(missing.isPresent() && missing.get().filesLine().contains("no Pengu's Teams copy") && ftbServerFilesKept(w3, root.resolve("config3")),
                "earlier without Pengu data: kept");
    }

    private static void cleanupNoBackupServerOnlyTests(Path root) throws IOException {
        Path world = root.resolve("world");
        Path config = root.resolve("config");
        ftbServer(world, config);
        MigrationReport r = FtbMigrator.migrateServer(world, config, root, false, new FtbCleanup.Options(true, false, List.of(), true));
        check(r.count(MigrationReport.Kind.ERROR) == 0, "no backup: no errors");
        check(Files.notExists(world.resolve("ftbteams")), "no backup: deleted");
        check(zips(world.resolve("penguteams"), "ftb-backup-").isEmpty() && zips(config, "penguteams-ftb-backup-").isEmpty(), "no backup: no zip");
        check(Files.notExists(config.resolve("ftbchunks-client.snbt")), "dedicated server: FTB client config deleted too");
        check(Files.isRegularFile(config.resolve("ftbquests-client.snbt")), "dedicated server: other FTB add-on config kept");
    }

    private static void cleanupSymlinkTests(Path root) throws IOException {
        Path world = root.resolve("world");
        Path config = root.resolve("config");
        Path outside = root.resolve("outside");
        write(outside.resolve("precious.txt"), "keep me");
        ftbServer(world, config);
        try {
            Files.createSymbolicLink(world.resolve("ftbchunks/linked"), outside);
            deleteTree(world.resolve("blueftbchunks"));
            Files.createSymbolicLink(world.resolve("blueftbchunks"), outside);
        } catch (IOException | UnsupportedOperationException ex) {
            System.out.println("  (symbolic links not supported here; link test skipped)");
            return;
        }
        MigrationReport r = FtbMigrator.migrateServer(world, config, root, false, DELETE);
        r.entries().forEach(e -> System.out.println("  " + e));
        check(read(outside.resolve("precious.txt")).equals("keep me"), "links: target outside untouched");
        check(Files.isSymbolicLink(world.resolve("blueftbchunks")), "links: linked folder left alone");
        check(Files.isDirectory(world.resolve("ftbchunks")), "links: folder containing a link left alone");
        check(Files.notExists(world.resolve("ftbteams")), "links: other folders still deleted");
        List<Path> worldZips = zips(world.resolve("penguteams"), "ftb-backup-");
        check(worldZips.size() == 1 && zipNames(worldZips.get(0)).stream().noneMatch(n -> n.contains("precious")), "links: nothing from outside in the zip");
    }

    // ------------------------------------------------------------------ helpers

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + what);
        }
    }

    private static void write(Path p, String s) throws IOException {
        Files.createDirectories(p.getParent());
        Files.writeString(p, s, StandardCharsets.UTF_8);
    }

    private static String read(Path p) throws IOException {
        return Files.exists(p) ? Files.readString(p, StandardCharsets.UTF_8) : "<missing " + p + ">";
    }

    private static void deleteTree(Path root) throws IOException {
        if (Files.notExists(root)) {
            return;
        }
        if (Files.isSymbolicLink(root)) {
            Files.delete(root);
            return;
        }
        try (Stream<Path> s = Files.walk(root)) {
            for (Path p : s.sorted((a, b) -> b.getNameCount() - a.getNameCount()).toList()) {
                Files.delete(p);
            }
        }
    }
}
