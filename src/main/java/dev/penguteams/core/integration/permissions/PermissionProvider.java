package dev.penguteams.core.integration.permissions;

import net.minecraft.server.level.ServerPlayer;

/**
 * Source of per-player permission values (integers, booleans, strings) keyed by node name.
 */
public interface PermissionProvider {
    int getIntegerPermission(ServerPlayer player, String nodeName, int def);

    boolean getBooleanPermission(ServerPlayer player, String nodeName, boolean def);

    String getStringPermission(ServerPlayer player, String nodeName, String def);

    /** The explicit value of a permission node for this player: true or false when set, null when not set at all. */
    @org.jetbrains.annotations.Nullable
    default Boolean getPermissionValue(ServerPlayer player, String nodeName) {
        return null;
    }

    String getName();
}
