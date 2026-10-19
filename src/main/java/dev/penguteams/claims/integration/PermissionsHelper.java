package dev.penguteams.claims.integration;

import dev.penguteams.core.integration.permissions.PermissionHelper;
import net.minecraft.server.level.ServerPlayer;

/** Permission nodes of the claims module, resolved through the core module's permission provider (LuckPerms or fallback). */
public final class PermissionsHelper {
    public static final String MAX_CLAIMED_PERM = "penguteams.claims.max_claimed";
    public static final String MAX_FORCE_LOADED_PERM = "penguteams.claims.max_force_loaded";
    public static final String CHUNK_LOAD_OFFLINE_PERM = "penguteams.claims.chunk_load_offline";
    public static final String NO_WILDERNESS_PERM = "penguteams.claims.no_wilderness";

    private PermissionsHelper() {
    }

    public static int getMaxClaimedChunks(ServerPlayer player, int def) {
        return PermissionHelper.getInstance().getProvider().getIntegerPermission(player, MAX_CLAIMED_PERM, def);
    }

    public static int getMaxForceLoadedChunks(ServerPlayer player, int def) {
        return PermissionHelper.getInstance().getProvider().getIntegerPermission(player, MAX_FORCE_LOADED_PERM, def);
    }

    public static boolean getChunkLoadOffline(ServerPlayer player, boolean def) {
        return PermissionHelper.getInstance().getProvider().getBooleanPermission(player, CHUNK_LOAD_OFFLINE_PERM, def);
    }

    public static boolean getNoWilderness(ServerPlayer player, boolean def) {
        return PermissionHelper.getInstance().getProvider().getBooleanPermission(player, NO_WILDERNESS_PERM, def);
    }
}
