package dev.penguteams.core.integration.stages;

import dev.penguteams.PenguTeams;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/**
 * Global access point for the active {@link StageProvider}: Game Stages when loaded, otherwise
 * vanilla entity tags.
 */
public enum StageHelper {
    INSTANCE;

    private static final StageProvider FALLBACK = new EntityTagStageProvider();
    @Nullable
    private StageProvider active = null;

    public static StageHelper getInstance() {
        return INSTANCE;
    }

    public void setProviderImpl(StageProvider provider) {
        if (active != null) {
            PenguTeams.LOGGER.warn("Replacing stage provider {} with {}", active.getName(), provider.getName());
        } else {
            PenguTeams.LOGGER.info("Using stage provider: {}", provider.getName());
        }
        active = provider;
    }

    public StageProvider getProvider() {
        return active == null ? FALLBACK : active;
    }

    public void autoDetect() {
        if (active == null && ModList.get().isLoaded("gamestages")) {
            GameStagesProvider p = new GameStagesProvider();
            if (p.isUsable()) {
                setProviderImpl(p);
            }
        }
    }
}
