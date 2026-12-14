package dev.penguteams;

import com.mojang.logging.LogUtils;
import dev.penguteams.bluemap.BlueMapModule;
import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.core.CoreModule;
import dev.penguteams.migration.MigrationModule;
import dev.penguteams.teams.TeamsModule;
import dev.penguteams.web.WebModule;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/**
 * Entry point. Each feature area lives in its own module package and is wired up here,
 * in dependency order: core first, then teams, then claims, then the web panel and BlueMap.
 */
@Mod(PenguTeams.MOD_ID)
public final class PenguTeams {
    public static final String MOD_ID = "penguteams";
    public static final String MOD_NAME = "Pengu's Teams";
    public static final Logger LOGGER = LogUtils.getLogger();

    /** The commit the jar was built from (written by the build into META-INF/penguteams-build.properties). */
    private static String buildCommit() {
        try (java.io.InputStream in = PenguTeams.class.getResourceAsStream("/META-INF/penguteams-build.properties")) {
            if (in == null) {
                return "unknown";
            }
            java.util.Properties p = new java.util.Properties();
            p.load(in);
            return p.getProperty("commit", "unknown");
        } catch (java.io.IOException | RuntimeException ex) {
            return "unknown";
        }
    }

    public PenguTeams(IEventBus modBus, ModContainer container, Dist dist) {
        LOGGER.info("{} {} starting (build {})", MOD_NAME, container.getModInfo().getVersion(), buildCommit());
        JarIntegrity.check(container.getModInfo().getOwningFile().getFile().getFilePath(), LOGGER);
        // first: copies old data before anything loads it. Optional, so a failure here must not stop the game.
        try {
            MigrationModule.init(modBus, container, dist);
        } catch (Exception | LinkageError ex) {
            LOGGER.error("The FTB data migration could not start and is skipped for this run", ex);
        }
        CoreModule.init(modBus, container, dist);
        TeamsModule.init(modBus, container, dist);
        ClaimsModule.init(modBus, container, dist);
        WebModule.init(modBus, container, dist);
        if (ModList.get().isLoaded("bluemap")) {
            BlueMapModule.init(modBus, container, dist);
        }
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
