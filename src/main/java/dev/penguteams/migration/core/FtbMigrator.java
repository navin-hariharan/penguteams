package dev.penguteams.migration.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Copies the saves and configs of FTB Library, FTB Teams, FTB Chunks and the BlueMap bridge for FTB Chunks
 * into the Pengu's Teams locations, renaming ids on the way. Never changes the original files and never
 * overwrites Pengu's Teams files unless forced (a forced run first renames the existing file or folder to
 * {@code <name>.before-migration-<time>}).
 * <p>
 * After a run without errors, and once every FTB source has its Pengu's Teams counterpart, the FTB files of that
 * part (server: world folders, world and pack configs; client: {@code local/} data and client configs) are packed
 * into a backup zip and deleted by {@link FtbCleanup}, as far as {@link FtbCleanup.Options} allow. Worlds and
 * instances migrated before that existed are cleaned up by {@link #cleanUpAfterEarlierServerRun} /
 * {@link #cleanUpAfterEarlierClientRun}, which read the result of the earlier run from the marker.
 * <p>
 * Plain Java (no Minecraft classes) so it can be tested on its own; see {@code tools/migrationtest}.
 */
public final class FtbMigrator {
    /** Marker in {@code <world>/penguteams/} (server) and {@code local/penguteams/} (client). */
    public static final String MARKER = "migrated_from_ftb.txt";
    /** Per-world request for a migration on the next server start ({@code run} or {@code force}); see {@link #schedule}. */
    public static final String PENDING = "migrate_from_ftb.pending";

    private static final DateTimeFormatter BACKUP_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    /** Pack-default configs in {@code config/} read by the server part. */
    private static final String TEAMS_CONFIG = "ftbteams-server.snbt";
    private static final String CLAIMS_CONFIG = "ftbchunks-world.snbt";
    private static final String BLUEMAP_CONFIG = "blueftbchunks-common.toml";
    private static final List<String> SERVER_CONFIG_SOURCES = List.of(TEAMS_CONFIG, CLAIMS_CONFIG, BLUEMAP_CONFIG);

    /** Folders of the replaced mods in a world and in {@code local/}. */
    private static final List<String> WORLD_FOLDERS = List.of("ftbteams", "ftbchunks", "blueftbchunks");
    private static final List<String> LOCAL_FOLDERS = List.of("ftbchunks", "ftbteams", "ftblibrary");

    private static final String SERVER_RETRY = "Fix the cause, set rerun_on_next_start: true in config/penguteams-migration.snbt and restart; "
            + "the FTB files are deleted after a run without errors.";
    private static final String CLIENT_RETRY = "Fix the cause, delete local/penguteams/" + MARKER + " and restart the game; "
            + "the FTB files are deleted after a run without errors.";

    private FtbMigrator() {
    }

    /** How a source is turned into the target. */
    public enum Conversion {
        /** {@code ftbteams/} folder: {@code ftbteams.snbt} becomes {@code teams.snbt}, ids in every file renamed. */
        TEAMS_DIR,
        /** {@code ftbchunks/} folder of per-team claim files, ids renamed. */
        CLAIMS_DIR,
        /** A file copied byte for byte. */
        RAW_FILE,
        /** An SNBT config whose namespaced ids (keys and values) are renamed. */
        SNBT_IDS,
        /** The library client config: sidebar button ids renamed. */
        SIDEBAR_CONFIG,
        /** The BlueMap bridge's TOML config, rewritten as an SNBT config. */
        BLUEMAP_TOML,
        /** {@code local/ftbchunks/data/}: one folder per server, each copied unless already present. */
        MAP_DATA_DIR
    }

    /** One thing that can be migrated. */
    public record Item(String label, Path source, Path target, Conversion conversion) {
        public boolean sourceExists() {
            return conversion == Conversion.TEAMS_DIR || conversion == Conversion.CLAIMS_DIR || conversion == Conversion.MAP_DATA_DIR
                    ? nonEmptyDir(source) : Files.isRegularFile(source);
        }

        public boolean targetExists() {
            return Files.isDirectory(target) ? nonEmptyDir(target) : Files.exists(target);
        }
    }

    // ---------------------------------------------------------------- layouts

    /**
     * Server side items.
     *
     * @param world     the world folder ({@code <instance>/world})
     * @param configDir the instance's {@code config/} folder
     */
    public static List<Item> serverItems(Path world, Path configDir) {
        Path ours = world.resolve("penguteams");
        Path serverConfig = world.resolve("serverconfig");
        List<Item> items = new ArrayList<>();
        items.add(new Item("Teams data", world.resolve("ftbteams"), ours.resolve("teams"), Conversion.TEAMS_DIR));
        items.add(new Item("Claims data", world.resolve("ftbchunks"), ours.resolve("claims"), Conversion.CLAIMS_DIR));
        items.add(new Item("BlueMap claim data", world.resolve("blueftbchunks").resolve("claim_data.json"),
                ours.resolve("bluemap").resolve("claim_data.json"), Conversion.RAW_FILE));
        items.add(new Item("Teams config (world)", serverConfig.resolve("ftbteams-server.snbt"), serverConfig.resolve("penguteams-teams.snbt"), Conversion.SNBT_IDS));
        items.add(new Item("Claims config (world)", serverConfig.resolve("ftbchunks-world.snbt"), serverConfig.resolve("penguteams-claims.snbt"), Conversion.SNBT_IDS));
        items.add(new Item("Teams config (pack defaults)", configDir.resolve(TEAMS_CONFIG), configDir.resolve("penguteams-teams.snbt"), Conversion.SNBT_IDS));
        items.add(new Item("Claims config (pack defaults)", configDir.resolve(CLAIMS_CONFIG), configDir.resolve("penguteams-claims.snbt"), Conversion.SNBT_IDS));
        items.add(new Item("BlueMap config", configDir.resolve(BLUEMAP_CONFIG), configDir.resolve("penguteams-bluemap.snbt"), Conversion.BLUEMAP_TOML));
        return items;
    }

    /**
     * Client side items.
     *
     * @param gameDir   the instance folder (contains {@code local/})
     * @param configDir the instance's {@code config/} folder
     */
    public static List<Item> clientItems(Path gameDir, Path configDir) {
        Path local = gameDir.resolve("local");
        List<Item> items = new ArrayList<>();
        items.add(new Item("Client settings", configDir.resolve("ftblibrary-client.snbt"), configDir.resolve("penguteams-client.snbt"), Conversion.SIDEBAR_CONFIG));
        items.add(new Item("Client settings (personal override)", local.resolve("ftblibrary-client.snbt"), local.resolve("penguteams-client.snbt"), Conversion.SIDEBAR_CONFIG));
        items.add(new Item("Map client config", configDir.resolve("ftbchunks-client.snbt"), configDir.resolve("penguteams-map-client.snbt"), Conversion.SNBT_IDS));
        items.add(new Item("Map client config (personal override)", local.resolve("ftbchunks-client.snbt"), local.resolve("penguteams-map-client.snbt"), Conversion.SNBT_IDS));
        items.add(new Item("Map and waypoint data", local.resolve("ftbchunks").resolve("data"), local.resolve("penguteams").resolve("data"), Conversion.MAP_DATA_DIR));
        return items;
    }

    /**
     * FTB files the server part removes: the world's FTB folders and {@code serverconfig/} files, and the pack
     * defaults in {@code config/} it reads. With {@code serverOnly} (no client part in this game) every FTB config
     * in {@code config/}, client ones included.
     */
    public static List<FtbCleanup.Candidate> serverCandidates(Path world, Path configDir, boolean serverOnly) {
        Path w = abs(world);
        Path c = abs(configDir);
        List<FtbCleanup.Candidate> out = new ArrayList<>();
        for (String dir : WORLD_FOLDERS) {
            FtbCleanup.addIfExists(out, w, w.resolve(dir));
        }
        for (Path p : FtbCleanup.configFiles(w.resolve("serverconfig"))) {
            out.add(new FtbCleanup.Candidate(w, p));
        }
        for (Path p : FtbCleanup.configFiles(c)) {
            if (serverOnly || SERVER_CONFIG_SOURCES.contains(p.getFileName().toString())) {
                out.add(new FtbCleanup.Candidate(c, p));
            }
        }
        return out;
    }

    /**
     * FTB files the client part removes: the FTB folders and configs in {@code local/} (map, waypoints, personal
     * overrides) and every FTB config in {@code config/} except the pack defaults the server part reads.
     */
    public static List<FtbCleanup.Candidate> clientCandidates(Path gameDir, Path configDir) {
        Path local = abs(gameDir).resolve("local");
        Path c = abs(configDir);
        List<FtbCleanup.Candidate> out = new ArrayList<>();
        for (String dir : LOCAL_FOLDERS) {
            FtbCleanup.addIfExists(out, local, local.resolve(dir));
        }
        for (Path p : FtbCleanup.configFiles(local)) {
            out.add(new FtbCleanup.Candidate(local, p));
        }
        for (Path p : FtbCleanup.configFiles(c)) {
            if (!SERVER_CONFIG_SOURCES.contains(p.getFileName().toString())) {
                out.add(new FtbCleanup.Candidate(c, p));
            }
        }
        return out;
    }

    private static Map<Path, Path> serverZips(Path world, Path configDir) {
        String time = LocalDateTime.now().format(BACKUP_TIME);
        Map<Path, Path> zips = new LinkedHashMap<>();
        zips.put(abs(world), abs(world).resolve("penguteams").resolve("ftb-backup-" + time + ".zip"));
        zips.put(abs(configDir), abs(configDir).resolve("penguteams-ftb-backup-" + time + ".zip"));
        return zips;
    }

    private static Map<Path, Path> clientZips(Path gameDir, Path configDir) {
        String time = LocalDateTime.now().format(BACKUP_TIME);
        Path local = abs(gameDir).resolve("local");
        Map<Path, Path> zips = new LinkedHashMap<>();
        zips.put(local, local.resolve("penguteams").resolve("ftb-backup-" + time + ".zip"));
        zips.put(abs(configDir), abs(configDir).resolve("penguteams-ftb-backup-" + time + ".zip"));
        return zips;
    }

    public static Path serverMarker(Path world) {
        return world.resolve("penguteams").resolve(MARKER);
    }

    public static Path clientMarker(Path gameDir) {
        return gameDir.resolve("local").resolve("penguteams").resolve(MARKER);
    }

    public static Path pendingFile(Path world) {
        return world.resolve("penguteams").resolve(PENDING);
    }

    public static boolean anySource(List<Item> items) {
        return items.stream().anyMatch(Item::sourceExists);
    }

    // ---------------------------------------------------------------- pending requests

    /** Asks for a migration on the next server start. */
    public static void schedule(Path world, boolean force) throws IOException {
        Path p = pendingFile(world);
        Files.createDirectories(p.getParent());
        Files.writeString(p, force ? "force\n" : "run\n", StandardCharsets.UTF_8);
    }

    /** {@code Optional.of(force)} when a migration was requested for this start. */
    public static Optional<Boolean> pending(Path world) {
        Path p = pendingFile(world);
        if (!Files.isRegularFile(p)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readString(p, StandardCharsets.UTF_8).trim().equalsIgnoreCase("force"));
        } catch (IOException ex) {
            return Optional.of(false);
        }
    }

    public static void clearPending(Path world) throws IOException {
        Files.deleteIfExists(pendingFile(world));
    }

    // ---------------------------------------------------------------- running

    /** Runs the server items, adds the admin notices and writes the marker; keeps the FTB files. */
    public static MigrationReport migrateServer(Path world, Path configDir, Path gameDir, boolean force) {
        return migrateServer(world, configDir, gameDir, force, FtbCleanup.Options.KEEP);
    }

    /** Runs the server items, adds the admin notices, writes the marker and then removes the FTB files if allowed. */
    public static MigrationReport migrateServer(Path world, Path configDir, Path gameDir, boolean force, FtbCleanup.Options cleanup) {
        MigrationReport report = new MigrationReport("Pengu's Teams: migration of FTB Teams / FTB Chunks / BlueMap bridge data (server)",
                "To migrate again, overwriting (existing files are backed up first), set force_on_next_start: true in config/penguteams-migration.snbt "
                        + "and restart. If the FTB files were deleted, first unpack the ftb-backup zips back into the folder each one is in "
                        + "(<world>/penguteams/ zip into <world>/, config/ zip into config/).");
        List<Item> items = serverItems(world, configDir);
        for (Item item : items) {
            run(item, force, report);
        }
        serverNotices(world, gameDir, items, report);
        Path marker = serverMarker(world);
        // written first, so a marker that cannot be written (an error) keeps the FTB files
        writeMarker(marker, report);
        cleanUp(items, serverCandidates(world, configDir, cleanup.serverOnly()), serverZips(world, configDir),
                errorsOf(report), SERVER_RETRY, cleanup, report);
        writeMarker(marker, report);
        return report;
    }

    /** Runs the client items and writes the marker; keeps the FTB files. */
    public static MigrationReport migrateClient(Path gameDir, Path configDir, boolean force) {
        return migrateClient(gameDir, configDir, force, FtbCleanup.Options.KEEP);
    }

    /** Runs the client items, writes the marker and then removes the FTB client files if allowed. */
    public static MigrationReport migrateClient(Path gameDir, Path configDir, boolean force, FtbCleanup.Options cleanup) {
        MigrationReport report = new MigrationReport("Pengu's Teams: migration of FTB Library / FTB Chunks client data",
                "Delete this file and restart the game to migrate again (existing Pengu's Teams files are never overwritten). "
                        + "If the FTB files were deleted, first unpack the ftb-backup zips back into the folder each one is in "
                        + "(local/penguteams/ zip into local/, config/ zip into config/).");
        List<Item> items = clientItems(gameDir, configDir);
        for (Item item : items) {
            run(item, force, report);
        }
        Path marker = clientMarker(gameDir);
        writeMarker(marker, report);
        cleanUp(items, clientCandidates(gameDir, configDir), clientZips(gameDir, configDir), errorsOf(report), CLIENT_RETRY, cleanup, report);
        writeMarker(marker, report);
        return report;
    }

    // ---------------------------------------------------------------- removing the FTB files

    /**
     * For a world migrated earlier (marker present, possibly by a version that kept the FTB files): removes the
     * FTB files that are still there if the marker shows a run without errors. Empty when there is nothing to do.
     */
    public static Optional<MigrationReport> cleanUpAfterEarlierServerRun(Path world, Path configDir, FtbCleanup.Options cleanup) {
        Path marker = serverMarker(world);
        if (!cleanup.delete() || !Files.isRegularFile(marker)) {
            return Optional.empty();
        }
        return cleanUpAfterEarlierRun(marker, "server", serverItems(world, configDir),
                serverCandidates(world, configDir, cleanup.serverOnly()), serverZips(world, configDir), SERVER_RETRY, cleanup);
    }

    /** Client counterpart of {@link #cleanUpAfterEarlierServerRun}. */
    public static Optional<MigrationReport> cleanUpAfterEarlierClientRun(Path gameDir, Path configDir, FtbCleanup.Options cleanup) {
        Path marker = clientMarker(gameDir);
        if (!cleanup.delete() || !Files.isRegularFile(marker)) {
            return Optional.empty();
        }
        return cleanUpAfterEarlierRun(marker, "client", clientItems(gameDir, configDir),
                clientCandidates(gameDir, configDir), clientZips(gameDir, configDir), CLIENT_RETRY, cleanup);
    }

    private static Optional<MigrationReport> cleanUpAfterEarlierRun(Path marker, String side, List<Item> items, List<FtbCleanup.Candidate> candidates,
                                                                    Map<Path, Path> zips, String retry, FtbCleanup.Options cleanup) {
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        MigrationReport report = new MigrationReport("Removal of the FTB files left after the migration (" + side + ")", "");
        long errors = markerErrors(marker);
        String failure = errors < 0 ? "the result of the earlier migration could not be read from " + marker
                : errors > 0 ? "the earlier migration reported " + errors + " error(s) (see " + marker + ")" : null;
        if (cleanUp(items, candidates, zips, failure, retry, cleanup, report)) {
            try {
                Files.writeString(marker, report.toSectionText(), StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            } catch (IOException ex) {
                report.notice("Could not add this to " + marker + ": " + ex);
            }
        }
        return Optional.of(report);
    }

    private static String errorsOf(MigrationReport report) {
        long errors = report.count(MigrationReport.Kind.ERROR);
        return errors > 0 ? "the migration reported " + errors + " error(s)" : null;
    }

    /**
     * Decides whether the FTB files may go and, if so, has {@link FtbCleanup} back them up and delete them.
     * Returns true when deletion was attempted.
     *
     * @param failure why the migration of this part did not succeed, or null when it did
     */
    private static boolean cleanUp(List<Item> items, List<FtbCleanup.Candidate> candidates, Map<Path, Path> zips, String failure,
                                   String retry, FtbCleanup.Options cleanup, MigrationReport report) {
        if (candidates.isEmpty()) {
            report.setFilesLine("No FTB files are left to remove.");
            return false;
        }
        if (!cleanup.delete()) {
            report.setFilesLine("The FTB files were kept (delete_ftb_files: false in config/penguteams-migration.snbt).");
            return false;
        }
        String why = null;
        if (!cleanup.loadedFtbMods().isEmpty()) {
            why = String.join(", ", cleanup.loadedFtbMods()) + " is still installed and uses them; they are deleted on the first start without it.";
        } else if (failure != null) {
            why = failure + ". " + retry;
        } else {
            List<String> missing = notMigrated(items);
            if (!missing.isEmpty()) {
                why = "these have no Pengu's Teams copy yet: " + String.join(", ", missing) + ". " + retry;
            }
        }
        if (why != null) {
            String msg = "The FTB files were kept: " + why;
            report.notice(msg);
            report.setFilesLine(msg);
            return false;
        }
        FtbCleanup.execute(candidates, zips, cleanup.backup(), report);
        return true;
    }

    /** Items whose FTB source exists without a Pengu's Teams counterpart (per server folder for the map data). */
    static List<String> notMigrated(List<Item> items) {
        List<String> out = new ArrayList<>();
        for (Item item : items) {
            if (!item.sourceExists()) {
                continue;
            }
            if (item.conversion() != Conversion.MAP_DATA_DIR) {
                if (!item.targetExists()) {
                    out.add(item.label());
                }
                continue;
            }
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(item.source())) {
                for (Path server : ds) {
                    if (nonEmptyDir(server) && !nonEmptyDir(item.target().resolve(server.getFileName().toString()))) {
                        out.add(item.label() + " (" + server.getFileName() + ")");
                    }
                }
            } catch (IOException | UncheckedIOException ex) {
                out.add(item.label());
            }
        }
        return out;
    }

    private static final Pattern MARKER_COUNTS = Pattern.compile("^Copied: .*\\berrors: (\\d+)");

    /** Error count of the first run recorded in a marker, or -1 when it cannot be read. */
    static long markerErrors(Path marker) {
        try {
            for (String line : Files.readAllLines(marker, StandardCharsets.UTF_8)) {
                Matcher m = MARKER_COUNTS.matcher(line);
                if (m.find()) {
                    return Long.parseLong(m.group(1));
                }
            }
        } catch (IOException | UncheckedIOException | NumberFormatException ex) {
            return -1;
        }
        return -1;
    }

    static void run(Item item, boolean force, MigrationReport report) {
        String what = item.label() + ": " + item.source() + " -> " + item.target();
        if (!item.sourceExists()) {
            return;
        }
        try {
            if (item.conversion() == Conversion.MAP_DATA_DIR) {
                copyMapData(item, force, report);
                return;
            }
            if (item.targetExists()) {
                if (!force) {
                    report.skipped(what + " (target already exists)");
                    return;
                }
                Path backup = backup(item.target());
                report.notice("Backed up " + item.target() + " to " + backup);
            }
            String detail = switch (item.conversion()) {
                case TEAMS_DIR -> copyDataDir(item.source(), item.target(), name -> name.equals("ftbteams.snbt") ? "teams.snbt" : name);
                case CLAIMS_DIR -> copyDataDir(item.source(), item.target(), UnaryOperator.identity());
                case RAW_FILE -> {
                    Files.createDirectories(item.target().getParent());
                    Files.copy(item.source(), item.target());
                    yield "copied";
                }
                case SNBT_IDS -> rewriteFile(item.source(), item.target(), FtbIds::namespacedId, FtbIds::namespacedId);
                case SIDEBAR_CONFIG -> rewriteFile(item.source(), item.target(), FtbIds::sidebarButtonId, UnaryOperator.identity());
                case BLUEMAP_TOML -> convertBlueMapToml(item.source(), item.target());
                case MAP_DATA_DIR -> throw new IllegalStateException();
            };
            report.copied(what + " (" + detail + ")");
        } catch (IOException | UncheckedIOException ex) {
            report.error(what + ": " + ex);
        }
    }

    // ---------------------------------------------------------------- conversions

    /** Copies a folder tree; {@code .snbt} files get their data keys renamed. Root file names go through {@code rootRename}. */
    private static String copyDataDir(Path source, Path target, UnaryOperator<String> rootRename) throws IOException {
        int[] files = {0};
        int[] renamed = {0};
        List<Path> all;
        try (Stream<Path> walk = Files.walk(source)) {
            all = walk.filter(Files::isRegularFile).toList();
        }
        for (Path file : all) {
            Path rel = source.relativize(file);
            Path out = rel.getNameCount() == 1 ? target.resolve(rootRename.apply(rel.toString())) : target.resolve(rel.toString());
            Files.createDirectories(out.getParent());
            if (file.getFileName().toString().endsWith(".snbt")) {
                renamed[0] += rewriteSnbt(file, out, FtbIds::dataKey, UnaryOperator.identity());
            } else {
                Files.copy(file, out);
            }
            files[0]++;
        }
        Files.createDirectories(target);
        return files[0] + " files, " + renamed[0] + " ids renamed";
    }

    private static String rewriteFile(Path source, Path target, UnaryOperator<String> keys, UnaryOperator<String> values) throws IOException {
        Files.createDirectories(target.getParent());
        int n = rewriteSnbt(source, target, keys, values);
        return n + " ids renamed";
    }

    /** Returns the number of renamed keys / values; files that are not valid UTF-8 are copied unchanged. */
    private static int rewriteSnbt(Path source, Path target, UnaryOperator<String> keys, UnaryOperator<String> values) throws IOException {
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(Files.readAllBytes(source))).toString();
        } catch (CharacterCodingException ex) {
            Files.copy(source, target);
            return 0;
        }
        SnbtRewriter.Result r = SnbtRewriter.rewrite(text, keys, values);
        Files.writeString(target, r.text(), StandardCharsets.UTF_8);
        return r.changes();
    }

    private static final Pattern TOML_LINE = Pattern.compile("^\\s*([A-Za-z0-9_.-]+)\\s*=\\s*(.+?)\\s*$");

    /** Bridge key -> Pengu's Teams key in {@code penguteams-bluemap.snbt}. */
    static final Map<String, String> BLUEMAP_KEYS = new LinkedHashMap<>();

    static {
        BLUEMAP_KEYS.put("ftbChunksEnabled", "showClaims");
        BLUEMAP_KEYS.put("claimUpdateIntervalMs", "claimUpdateIntervalMs");
        BLUEMAP_KEYS.put("startupDelayMs", "startupDelayMs");
        BLUEMAP_KEYS.put("enableLogs", "enableLogs");
    }

    private static String convertBlueMapToml(Path source, Path target) throws IOException {
        Map<String, String> values = new LinkedHashMap<>();
        for (String line : Files.readAllLines(source, StandardCharsets.UTF_8)) {
            String l = line.strip();
            if (l.isEmpty() || l.startsWith("#") || l.startsWith("[")) {
                continue;
            }
            int hash = l.indexOf('#');
            if (hash > 0) {
                l = l.substring(0, hash).strip();
            }
            Matcher m = TOML_LINE.matcher(l);
            if (!m.matches()) {
                continue;
            }
            String newKey = BLUEMAP_KEYS.get(m.group(1));
            String value = m.group(2).replace("_", "");
            if (newKey != null && (value.equals("true") || value.equals("false") || value.matches("-?\\d+"))) {
                values.put(newKey, value);
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("# Converted from ").append(source.getFileName()).append(" by the Pengu's Teams migration.\n");
        sb.append("# Missing settings get their default values and comments on the next start.\n");
        sb.append("{\n");
        values.forEach((k, v) -> sb.append('\t').append(k).append(": ").append(v).append('\n'));
        sb.append("}\n");
        Files.createDirectories(target.getParent());
        Files.writeString(target, sb.toString(), StandardCharsets.UTF_8);
        return values.size() + " settings";
    }

    private static void copyMapData(Item item, boolean force, MigrationReport report) throws IOException {
        List<Path> servers = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(item.source())) {
            for (Path p : ds) {
                if (Files.isDirectory(p)) {
                    servers.add(p);
                }
            }
        }
        for (Path server : servers) {
            Path out = item.target().resolve(server.getFileName().toString());
            String what = item.label() + ": " + server + " -> " + out;
            if (nonEmptyDir(out)) {
                if (!force) {
                    report.skipped(what + " (target already exists)");
                    continue;
                }
                report.notice("Backed up " + out + " to " + backup(out));
            }
            int files = 0;
            List<Path> all;
            try (Stream<Path> walk = Files.walk(server)) {
                all = walk.filter(Files::isRegularFile).toList();
            }
            for (Path f : all) {
                Path dst = out.resolve(server.relativize(f).toString());
                Files.createDirectories(dst.getParent());
                Files.copy(f, dst);
                files++;
            }
            Files.createDirectories(out);
            report.copied(what + " (" + files + " files)");
        }
    }

    // ---------------------------------------------------------------- notices

    private static void serverNotices(Path world, Path gameDir, List<Item> items, MigrationReport report) {
        boolean claims = items.stream().anyMatch(i -> i.label().startsWith("Claims") && i.sourceExists());
        if (!claims) {
            return;
        }
        StringBuilder perms = new StringBuilder("Permission nodes were renamed; update LuckPerms (or your permission mod):");
        FtbIds.PERMISSION_NODES.forEach((o, n) -> perms.append(' ').append(o).append(" -> ").append(n).append(';'));
        report.notice(perms.substring(0, perms.length() - 1));
        report.notice("The game stage required for the map (require_game_stage) is now '" + FtbIds.NEW_MAPPING_STAGE
                + "' instead of '" + FtbIds.OLD_MAPPING_STAGE + "'; update KubeJS / Game Stages scripts that grant it.");
        report.notice("Force-load tickets of the old controller '" + FtbIds.OLD_TICKET_CONTROLLER + "' are dropped by NeoForge; "
                + "force-loaded claims are re-ticketed as '" + FtbIds.NEW_TICKET_CONTROLLER + "' from the migrated claim data when each level loads.");
        List<String> packs = findOldTagPacks(world, gameDir);
        if (!packs.isEmpty()) {
            report.notice("These data packs / scripts define tags under data/ftbchunks/tags, which Pengu's Teams no longer reads; "
                    + "move them to data/penguteams/tags: " + String.join(", ", packs));
        }
    }

    /** Data packs in {@code <world>/datapacks} (folders and zips) and KubeJS data with tags in the old namespace. */
    static List<String> findOldTagPacks(Path world, Path gameDir) {
        List<String> found = new ArrayList<>();
        Path packs = world.resolve("datapacks");
        if (Files.isDirectory(packs)) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(packs)) {
                for (Path p : ds) {
                    if (Files.isDirectory(p) && Files.isDirectory(p.resolve("data/ftbchunks/tags"))) {
                        found.add(p.toString());
                    } else if (Files.isRegularFile(p) && p.getFileName().toString().endsWith(".zip") && zipHasOldTags(p)) {
                        found.add(p.toString());
                    }
                }
            } catch (IOException ignored) {
                // best effort only
            }
        }
        Path kube = gameDir.resolve("kubejs").resolve("data").resolve("ftbchunks").resolve("tags");
        if (Files.isDirectory(kube)) {
            found.add(kube.toString());
        }
        return found;
    }

    private static boolean zipHasOldTags(Path zip) {
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            return zf.stream().map(ZipEntry::getName).anyMatch(n -> n.startsWith("data/ftbchunks/tags/"));
        } catch (IOException ex) {
            return false;
        }
    }

    // ---------------------------------------------------------------- helpers

    private static Path backup(Path target) throws IOException {
        Path backup = target.resolveSibling(target.getFileName() + ".before-migration-" + LocalDateTime.now().format(BACKUP_TIME));
        Files.move(target, backup);
        return backup;
    }

    private static void writeMarker(Path marker, MigrationReport report) {
        try {
            Files.createDirectories(marker.getParent());
            Files.writeString(marker, report.toText(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            report.error("Could not write " + marker + ": " + ex);
        }
    }

    private static Path abs(Path p) {
        return p.toAbsolutePath().normalize();
    }

    static boolean nonEmptyDir(Path dir) {
        if (!Files.isDirectory(dir)) {
            return false;
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.findAny().isPresent();
        } catch (IOException ex) {
            return false;
        }
    }
}
