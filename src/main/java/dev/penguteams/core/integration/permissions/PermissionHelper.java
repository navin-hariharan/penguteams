package dev.penguteams.core.integration.permissions;

import dev.penguteams.PenguTeams;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/**
 * Global access point for the active {@link PermissionProvider}. At common setup the core module picks
 * LuckPerms (if loaded), else a fallback that returns defaults. Other
 * mods may install their own provider with {@link #setProviderImpl}.
 */
public enum PermissionHelper {
    INSTANCE;

    private static final PermissionProvider FALLBACK = new FallbackPermissionProvider();
    @Nullable
    private PermissionProvider active = null;

    public static PermissionHelper getInstance() {
        return INSTANCE;
    }

    public void setProviderImpl(PermissionProvider provider) {
        if (active != null) {
            PenguTeams.LOGGER.warn("Replacing permission provider {} with {}", active.getName(), provider.getName());
        } else {
            PenguTeams.LOGGER.info("Using permission provider: {}", provider.getName());
        }
        active = provider;
    }

    public PermissionProvider getProvider() {
        return active == null ? FALLBACK : active;
    }

    /** Called by the core module at setup; does nothing if a provider was already installed. */
    public void autoDetect() {
        if (active != null) {
            return;
        }
        if (ModList.get().isLoaded("luckperms")) {
            setProviderImpl(new LuckPermsProvider());
        }
    }
}
