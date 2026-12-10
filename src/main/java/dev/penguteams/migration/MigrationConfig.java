package dev.penguteams.migration;

import dev.penguteams.core.snbt.config.BooleanValue;
import dev.penguteams.core.snbt.config.SNBTConfig;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Path;

/**
 * {@code config/penguteams-migration.snbt}: its own small file, read directly during mod construction, because the
 * automatic migration runs before the regular client and server configs are loaded (client: mod construction;
 * server: before the server configs are read in {@code ServerAboutToStartEvent}), so neither of those could hold
 * the switch. Not registered with the config manager, so it is not editable in game. The JVM flag {@code -Dpenguteams.migration.auto=false} switches it off too,
 * e.g. for a pack that ships the config folder read-only.
 * <p>
 * {@link #DELETE_FTB_FILES} and {@link #BACKUP_BEFORE_DELETE} control what happens to the FTB files after a
 * migration without errors.
 * <p>
 * {@link #RERUN_ON_NEXT_START} and {@link #FORCE_ON_NEXT_START} are one-shot requests: the server reads the file
 * again right before a world starts, runs the migration once and switches them back off in the file.
 */
public final class MigrationConfig {
    public static final String KEY = "penguteams-migration";
    public static final String SYSTEM_PROPERTY = "penguteams.migration.auto";

    public static final SNBTConfig CONFIG = SNBTConfig.create(KEY)
            .comment("Pengu's Teams: copying data over from FTB Teams, FTB Chunks, FTB Library and the BlueMap bridge for FTB Chunks.",
                    "See docs/MIGRATION.md. After a migration without errors the FTB files are deleted (a backup zip is made first).");

    public static final BooleanValue AUTO_MIGRATE = CONFIG.addBoolean("auto_migrate_from_ftb", true)
            .comment("Copy FTB data automatically when it exists and Pengu's Teams has none yet:",
                    "on the server/world start (teams, claims, server configs, BlueMap data) and on game start",
                    "(client configs, map and waypoints). Runs once per world; the summary is written to",
                    "<world>/penguteams/migrated_from_ftb.txt.");

    public static final BooleanValue DELETE_FTB_FILES = CONFIG.addBoolean("delete_ftb_files", true)
            .comment("Delete the FTB files once their data was migrated without errors: the world folders ftbteams, ftbchunks",
                    "and blueftbchunks, the FTB configs in <world>/serverconfig/ and config/, and on clients local/ftbchunks and",
                    "the FTB client configs. If anything failed they are kept and the summary says why. Nothing is deleted while",
                    "FTB Teams, FTB Chunks or FTB Library is still installed. Worlds migrated by an earlier version that kept the",
                    "files are cleaned up on their next start.");

    public static final BooleanValue BACKUP_BEFORE_DELETE = CONFIG.addBoolean("backup_before_delete", true)
            .comment("Before deleting, pack the FTB files into a zip and check it: <world>/penguteams/ftb-backup-<date>-<time>.zip,",
                    "config/penguteams-ftb-backup-<date>-<time>.zip and local/penguteams/ftb-backup-<date>-<time>.zip.",
                    "If a zip cannot be written, nothing is deleted.");

    public static final BooleanValue RERUN_ON_NEXT_START = CONFIG.addBoolean("rerun_on_next_start", false)
            .comment("One-shot: on the next server/world start, copy whatever FTB data is still missing, even if this",
                    "world was migrated before. Existing Pengu's Teams files are kept. Switches itself back to false.",
                    "If the FTB files were already deleted, unpack the ftb-backup zips first.");

    public static final BooleanValue FORCE_ON_NEXT_START = CONFIG.addBoolean("force_on_next_start", false)
            .comment("One-shot: on the next server/world start, copy all FTB data again and replace the existing",
                    "Pengu's Teams files (each one is first renamed to <name>.before-migration-<date>-<time>).",
                    "Changes made since the last migration are replaced. Switches itself back to false.",
                    "If the FTB files were already deleted, unpack the ftb-backup zips first.");

    private MigrationConfig() {
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve(KEY + ".snbt");
    }

    /** Reads the file (and writes it back with any new keys); called at mod construction and before each world start. */
    static void load() {
        try {
            CONFIG.load(file());
        } catch (RuntimeException | LinkageError ex) {
            MigrationModule.LOGGER.error("Could not load {}.snbt; using the values read before: {}", KEY, ex.toString());
        }
    }

    /** Switches the one-shot requests off again and saves the file, so the requested run happens only once. */
    static boolean clearRequests() {
        RERUN_ON_NEXT_START.set(false);
        FORCE_ON_NEXT_START.set(false);
        if (!CONFIG.save(file())) {
            MigrationModule.LOGGER.error("Could not reset the one-shot options in {}.snbt; set them to false by hand, "
                    + "or the migration runs again on every start", KEY);
            return false;
        }
        return true;
    }

    public static boolean autoMigrate() {
        if ("false".equalsIgnoreCase(System.getProperty(SYSTEM_PROPERTY))) {
            return false;
        }
        return AUTO_MIGRATE.get();
    }
}
