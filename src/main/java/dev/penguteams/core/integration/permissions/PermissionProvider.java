package dev.penguteams.core.integration.permissions;

import net.minecraft.server.level.ServerPlayer;

/**
 * Source of per-player permission values (integers, booleans, strings) keyed by node name.
 */
public interface PermissionProvider {
    int getIntegerPermission(ServerPlayer player, String nodeName, int def);

    boolean getBooleanPermission(ServerPlayer player, String nodeName, boolean def);

    String getStringPermission(ServerPlayer player, String nodeName, String def);

    String getName();
}
