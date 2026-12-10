package dev.penguteams.migration;

import dev.penguteams.migration.client.MigrationClient;
import dev.penguteams.migration.core.FtbCleanup;
import dev.penguteams.migration.core.FtbMigrator;
import dev.penguteams.migration.core.MigrationReport;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Migration of FTB Teams / FTB Chunks / FTB Library / BlueMap-bridge data to Pengu's Teams. The only place in the
 * mod that knows the old names; the file work itself is in the Minecraft-free {@link FtbMigrator}.
 * <ul>
 * <li>Server: {@link ServerAboutToStartEvent} at {@link EventPriority#HIGHEST}, i.e. before the server configs
 * (CoreModule) and the team manager (TeamsModule, which also creates the claim manager) load in the same event at
 * normal priority.</li>
 * <li>Client: during mod construction, before the client configs load in {@code FMLClientSetupEvent} and long
 * before the map opens.</li>
 * </ul>
 * After a migration without errors, the FTB files are backed up into a zip and deleted ({@link FtbCleanup}), unless
 * {@code delete_ftb_files} is off or an FTB mod is still loaded. Worlds and instances migrated earlier are cleaned up
 * on a later start the same way.
 */
public final class MigrationModule {
    public static final Logger LOGGER = LoggerFactory.getLogger("Pengu's Teams/Migration");

    /** True on a dedicated server: there is no client part, so the server part also removes FTB client configs. */
    private static boolean serverOnly = false;

    private MigrationModule() {
    }

    public static void init(IEventBus modBus, ModContainer container, Dist dist) {
        serverOnly = !dist.isClient();
        MigrationConfig.load();
        if (dist.isClient()) {
            MigrationClient.runAtStartup();
        }
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, MigrationModule::serverAboutToStart);
    }

    /** The current cleanup settings; read again from the config each time. */
    public static FtbCleanup.Options cleanupOptions() {
        List<String> loaded = FtbCleanup.FTB_MOD_IDS.stream().filter(id -> ModList.get().isLoaded(id)).toList();
        return new FtbCleanup.Options(MigrationConfig.DELETE_FTB_FILES.get(), MigrationConfig.BACKUP_BEFORE_DELETE.get(), loaded, serverOnly);
    }

    static Path worldDir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
    }

    private static void serverAboutToStart(ServerAboutToStartEvent event) {
        try {
            Path world = worldDir(event.getServer());
            Path config = FMLPaths.CONFIGDIR.get();
            Path game = FMLPaths.GAMEDIR.get();
            // re-read: the one-shot options may have been set since the game started (singleplayer)
            MigrationConfig.load();
            FtbCleanup.Options cleanup = cleanupOptions();
            Optional<Boolean> pending = FtbMigrator.pending(world);
            boolean force = MigrationConfig.FORCE_ON_NEXT_START.get() || pending.orElse(false);
            if (force || MigrationConfig.RERUN_ON_NEXT_START.get() || pending.isPresent()) {
                LOGGER.info("Running the requested migration of FTB data{}", force ? " (forced: existing data is backed up and replaced)" : "");
                // cleared first, so a run that fails does not repeat on every start
                FtbMigrator.clearPending(world);
                boolean requested = MigrationConfig.FORCE_ON_NEXT_START.get() || MigrationConfig.RERUN_ON_NEXT_START.get();
                if (!MigrationConfig.clearRequests() && requested) {
                    // the request would stay switched on and replace the data again on every start
                    LOGGER.error("Skipping the requested migration because the one-shot option could not be switched off");
                    return;
                }
                log(FtbMigrator.migrateServer(world, config, game, force, cleanup));
                return;
            }
            if (MigrationConfig.autoMigrate() && !Files.exists(FtbMigrator.serverMarker(world))
                    && FtbMigrator.anySource(FtbMigrator.serverItems(world, config))) {
                LOGGER.info("Found FTB Teams / FTB Chunks data; copying it to Pengu's Teams");
                log(FtbMigrator.migrateServer(world, config, game, false, cleanup));
                return;
            }
            // migrated before (possibly by a version that kept the FTB files): remove what is left
            FtbMigrator.cleanUpAfterEarlierServerRun(world, config, cleanup).ifPresent(MigrationModule::log);
        } catch (Exception | LinkageError ex) {
            LOGGER.error("Migration of FTB data failed; the server starts without it", ex);
        }
    }

    public static void log(MigrationReport report) {
        for (MigrationReport.Entry e : report.entries()) {
            switch (e.kind()) {
                case COPIED, SKIPPED, DELETED -> LOGGER.info("{}", e);
                case NOTICE -> LOGGER.warn("{}", e);
                case ERROR -> LOGGER.error("{}", e);
            }
        }
        LOGGER.info("{}: {} copied, {} skipped, {} deleted, {} errors. {}", report.title(),
                report.count(MigrationReport.Kind.COPIED), report.count(MigrationReport.Kind.SKIPPED),
                report.count(MigrationReport.Kind.DELETED), report.count(MigrationReport.Kind.ERROR), report.filesLine());
    }
}
