package dev.penguteams.migration.client;

import dev.penguteams.migration.MigrationConfig;
import dev.penguteams.migration.MigrationModule;
import dev.penguteams.migration.core.FtbCleanup;
import dev.penguteams.migration.core.FtbMigrator;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Client half of the migration: FTB Library / FTB Chunks client configs and the map + waypoint cache
 * ({@code local/ftbchunks/data/<server id>/}). Runs once during mod construction, before Pengu's Teams loads its
 * client configs ({@code FMLClientSetupEvent}); the marker is {@code local/penguteams/migrated_from_ftb.txt}.
 * After a run without errors the FTB client files are backed up to {@code local/penguteams/ftb-backup-<time>.zip}
 * (configs: {@code config/penguteams-ftb-backup-<time>.zip}) and deleted; see {@link FtbMigrator#migrateClient}.
 * Uses no client-only classes, so calling it is safe on any side.
 */
public final class MigrationClient {
    private MigrationClient() {
    }

    public static void runAtStartup() {
        try {
            Path game = FMLPaths.GAMEDIR.get();
            Path config = FMLPaths.CONFIGDIR.get();
            FtbCleanup.Options cleanup = MigrationModule.cleanupOptions();
            if (MigrationConfig.autoMigrate() && !Files.exists(FtbMigrator.clientMarker(game))
                    && FtbMigrator.anySource(FtbMigrator.clientItems(game, config))) {
                MigrationModule.LOGGER.info("Found FTB Library / FTB Chunks client data; copying it to Pengu's Teams");
                MigrationModule.log(FtbMigrator.migrateClient(game, config, false, cleanup));
                return;
            }
            // migrated before (possibly by a version that kept the FTB files): remove what is left
            FtbMigrator.cleanUpAfterEarlierClientRun(game, config, cleanup).ifPresent(MigrationModule::log);
        } catch (Exception ex) {
            MigrationModule.LOGGER.error("Migration of FTB client data failed", ex);
        }
    }
}
