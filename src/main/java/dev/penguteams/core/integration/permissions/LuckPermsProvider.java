package dev.penguteams.core.integration.permissions;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.cacheddata.CachedMetaData;
import net.luckperms.api.model.user.User;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Reads permissions from LuckPerms. Booleans come from permission checks, integers and strings from
 * meta values. Only constructed when the "luckperms" mod is loaded.
 */
public class LuckPermsProvider implements PermissionProvider {
    @Nullable
    private User user(ServerPlayer player) {
        try {
            LuckPerms lp = net.luckperms.api.LuckPermsProvider.get();
            return lp.getPlayerAdapter(ServerPlayer.class).getUser(player);
        } catch (Exception | LinkageError ex) {
            return null;
        }
    }

    @Nullable
    private String meta(ServerPlayer player, String node) {
        User u = user(player);
        if (u == null) {
            return null;
        }
        CachedMetaData meta = u.getCachedData().getMetaData();
        return meta.getMetaValue(node);
    }

    @Override
    public int getIntegerPermission(ServerPlayer player, String nodeName, int def) {
        String v = meta(player, nodeName);
        if (v != null) {
            try {
                return Integer.parseInt(v.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return def;
    }

    @Override
    public boolean getBooleanPermission(ServerPlayer player, String nodeName, boolean def) {
        User u = user(player);
        if (u == null) {
            return def;
        }
        net.luckperms.api.util.Tristate t = u.getCachedData().getPermissionData().checkPermission(nodeName);
        return t == net.luckperms.api.util.Tristate.UNDEFINED ? def : t.asBoolean();
    }

    @Override
    public String getStringPermission(ServerPlayer player, String nodeName, String def) {
        String v = meta(player, nodeName);
        return v == null ? def : v;
    }

    @Override
    public String getName() {
        return "LuckPerms";
    }
}
