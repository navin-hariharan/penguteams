package dev.penguteams.web;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.core.integration.permissions.PermissionHelper;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.data.TeamManagerImpl;
import dev.penguteams.web.server.ApiException;
import dev.penguteams.web.server.Session;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Server-thread access for HTTP handlers, plus lookups shared by the API classes. */
public final class WebGame {
    public static final String ADMIN_NODE = "penguteams.web.admin";
    private static final long TIMEOUT_SECONDS = 10;

    @FunctionalInterface
    public interface ServerTask<T> {
        T run(MinecraftServer server) throws Exception;
    }

    @Nullable
    private static volatile MinecraftServer server;

    private WebGame() {
    }

    static void setServer(@Nullable MinecraftServer s) {
        server = s;
    }

    @Nullable
    public static MinecraftServer server() {
        return server;
    }

    /** Runs the task on the server thread and waits for it (max 10 s). Exceptions are rethrown as-is. */
    public static <T> T call(ServerTask<T> task) {
        MinecraftServer s = server;
        if (s == null || !s.isRunning()) {
            throw new ApiException(503, "server is not running");
        }
        try {
            if (s.isSameThread()) {
                return task.run(s);
            }
            CompletableFuture<T> f = s.submit(() -> {
                try {
                    return task.run(s);
                } catch (RuntimeException ex) {
                    throw ex;
                } catch (Exception ex) {
                    throw new WrappedException(ex);
                }
            });
            return f.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException ex) {
            throw new ApiException(503, "the server is busy, try again");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(503, "interrupted");
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof WrappedException w) {
                cause = w.getCause();
            }
            if (cause instanceof RuntimeException re) {
                throw re;
            }
            throw new IllegalStateException(cause);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static final class WrappedException extends RuntimeException {
        WrappedException(Exception cause) {
            super(cause);
        }
    }

    // ---------------------------------------------------------------- lookups

    public static TeamManagerImpl teams() {
        if (!TeamsAPI.api().isManagerLoaded()) {
            throw new ApiException(503, "teams are not loaded");
        }
        return TeamManagerImpl.INSTANCE;
    }

    @Nullable
    public static ClaimedChunkManagerImpl claims() {
        return ClaimedChunkManagerImpl.getInstance();
    }

    public static ClaimedChunkManagerImpl requireClaims() {
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        if (m == null) {
            throw new ApiException(503, "claims are not loaded");
        }
        return m;
    }

    /** Admin rights of an online player: op level from the config or the permission node. */
    public static boolean isAdmin(ServerPlayer player) {
        if (player.hasPermissions(WebConfig.ADMIN_PERMISSION_LEVEL.get())) {
            return true;
        }
        try {
            return PermissionHelper.getInstance().getProvider().getBooleanPermission(player, ADMIN_NODE, false)
                    || Boolean.TRUE.equals(PermissionHelper.getInstance().getProvider().getPermissionValue(player,
                    dev.penguteams.core.integration.permissions.CommandPerms.ADMIN_NODE));
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** The actor for a session; refreshes the session's admin flag and name while the player is online. */
    public static WebActor actor(MinecraftServer s, Session session) {
        ServerPlayer p = s.getPlayerList().getPlayer(session.playerId());
        if (p != null) {
            session.setAdmin(isAdmin(p));
            session.setPlayerName(p.getGameProfile().getName());
        }
        return new WebActor(s, session.playerId(), session.playerName(), session.admin());
    }

    public static Team team(String id) {
        UUID uuid = parseUuid(id);
        if (uuid == null) {
            throw ApiException.notFound("team not found");
        }
        return teams().getTeamByID(uuid).orElseThrow(() -> ApiException.notFound("team not found"));
    }

    @Nullable
    public static UUID parseUuid(@Nullable String s) {
        if (s == null) {
            return null;
        }
        try {
            String t = s.trim();
            if (t.length() == 32 && t.indexOf('-') < 0) {
                t = t.substring(0, 8) + "-" + t.substring(8, 12) + "-" + t.substring(12, 16) + "-" + t.substring(16, 20) + "-" + t.substring(20);
            }
            return t.length() == 36 ? UUID.fromString(t) : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** Resolves a typed name or a UUID string to a known player's profile (anyone who ever joined). */
    public static Optional<GameProfile> findPlayer(MinecraftServer s, @Nullable String nameOrId) {
        if (nameOrId == null || nameOrId.isBlank()) {
            return Optional.empty();
        }
        TeamManagerImpl tm = teams();
        Map<UUID, ? extends Team> known = tm.getKnownPlayerTeams();
        UUID id = parseUuid(nameOrId);
        if (id != null) {
            return known.containsKey(id) ? Optional.of(new GameProfile(id, tm.getPlayerNameString(id).orElse(""))) : Optional.empty();
        }
        String wanted = nameOrId.trim().toLowerCase(Locale.ROOT);
        for (UUID pid : known.keySet()) {
            String n = tm.getPlayerNameString(pid).orElse("");
            if (n.toLowerCase(Locale.ROOT).equals(wanted)) {
                return Optional.of(new GameProfile(pid, n));
            }
        }
        GameProfileCache cache = s.getProfileCache();
        if (cache != null) {
            Optional<GameProfile> p = cache.get(nameOrId.trim());
            if (p.isPresent() && known.containsKey(p.get().getId())) {
                return p;
            }
        }
        return Optional.empty();
    }

    public static String playerName(UUID id) {
        if (id.equals(Util.NIL_UUID)) {
            return "";
        }
        return teams().getPlayerNameString(id).orElse(id.toString().substring(0, 8));
    }

    /** Text of a brigadier error (translated where the server has the language loaded). */
    public static String text(CommandSyntaxException ex) {
        return ex.getRawMessage() instanceof Component c ? c.getString() : ex.getRawMessage().getString();
    }

    /** A translated message of this module ({@code penguteams.web.*}) as plain text. */
    public static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }
}
