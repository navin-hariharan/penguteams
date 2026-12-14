package dev.penguteams.web;

import com.mojang.authlib.GameProfile;
import dev.penguteams.claims.api.event.ClaimedChunkEvent;
import dev.penguteams.claims.api.event.TrustChangedEvent;
import dev.penguteams.core.config.manager.ConfigManager;
import dev.penguteams.teams.api.event.PlayerChangedTeamEvent;
import dev.penguteams.teams.api.event.TeamEvent;
import dev.penguteams.teams.api.event.TeamMessageEvent;
import dev.penguteams.teams.api.event.TeamPropertiesChangedEvent;
import dev.penguteams.web.map.TileStore;
import dev.penguteams.web.server.ApiException;
import dev.penguteams.web.server.EventHub;
import dev.penguteams.web.server.Json;
import dev.penguteams.web.server.RateLimiter;
import dev.penguteams.web.server.Session;
import dev.penguteams.web.server.SessionManager;
import dev.penguteams.web.server.StaticFiles;
import dev.penguteams.web.server.WebLog;
import dev.penguteams.web.server.WebServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.file.Path;
import java.util.Collections;
import java.util.UUID;

/**
 * The web control panel: an embedded HTTP server started with the Minecraft server. Players log in with a
 * one-time link from {@code /penguteams web}. See docs/WEB_API.md for the HTTP contract.
 */
public final class WebModule {
    public static final Logger LOGGER = LoggerFactory.getLogger("Pengu's Teams Web");
    public static final LevelResource DATA_DIR = new LevelResource("penguteams");

    private static final SessionManager SESSIONS = new SessionManager(24 * 3_600_000L);
    private static final EventHub EVENTS = new EventHub();
    private static final RateLimiter AUTH_LIMITER = new RateLimiter(10, 5 * 60_000L);
    /** Expired sessions and idle rate-limit buckets are pruned every five minutes. */
    private static final int PRUNE_INTERVAL_TICKS = 5 * 60 * 20;
    @Nullable
    private static WebServer webServer;
    @Nullable
    private static MapTileService mapService;
    private static int tickCounter;

    private WebModule() {
    }

    public static void init(IEventBus modBus, ModContainer container, Dist dist) {
        WebLog.setSink((level, msg) -> {
            switch (level) {
                case DEBUG -> LOGGER.debug(msg);
                case INFO -> LOGGER.info(msg);
                case WARN -> LOGGER.warn(msg);
                case ERROR -> LOGGER.error(msg);
            }
        });
        ConfigManager.getInstance().registerServerConfig(WebConfig.CONFIG, WebConfig.GROUP_PREFIX, false);

        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, e -> WebCommands.register(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> start(e.getServer()));
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, e -> stop());
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> tick(e.getServer()));

        NeoForge.EVENT_BUS.addListener(ChunkEvent.Load.class, e -> {
            MapTileService m = mapService;
            if (m != null && e.getLevel() instanceof ServerLevel level) {
                m.onChunkLoad(level, e.getChunk());
            }
        });
        NeoForge.EVENT_BUS.addListener(ChunkEvent.Unload.class, e -> {
            MapTileService m = mapService;
            if (m != null && e.getLevel() instanceof ServerLevel level) {
                m.onChunkUnload(level, e.getChunk());
            }
        });

        // live updates for the panel (clients refetch what changed)
        NeoForge.EVENT_BUS.addListener(TeamEvent.Updated.class, e -> publishTeam(e.getTeam().getId()));
        NeoForge.EVENT_BUS.addListener(TeamEvent.Deleted.class, e -> publishTeam(e.getTeam().getId()));
        NeoForge.EVENT_BUS.addListener(TeamPropertiesChangedEvent.class, e -> publishTeam(e.getTeam().getId()));
        NeoForge.EVENT_BUS.addListener(PlayerChangedTeamEvent.class, e -> publishPlayers());
        NeoForge.EVENT_BUS.addListener(TeamMessageEvent.class, e -> EVENTS.publish("chat", Json.obj("teamId", e.getTeam().getId())));
        NeoForge.EVENT_BUS.addListener(dev.penguteams.teams.api.event.AllyChatEvent.class, e -> {
            com.google.gson.JsonArray ids = new com.google.gson.JsonArray();
            e.getPartyIds().forEach(id -> ids.add(id.toString()));
            EVENTS.publish("allychat", Json.obj("teamId", e.getTeam().getId(), "parties", ids));
        });
        NeoForge.EVENT_BUS.addListener(ClaimedChunkEvent.AfterClaim.class, WebModule::claimChanged);
        NeoForge.EVENT_BUS.addListener(ClaimedChunkEvent.AfterUnclaim.class, WebModule::claimChanged);
        NeoForge.EVENT_BUS.addListener(ClaimedChunkEvent.AfterLoad.class, WebModule::claimChanged);
        NeoForge.EVENT_BUS.addListener(ClaimedChunkEvent.AfterUnload.class, WebModule::claimChanged);
        NeoForge.EVENT_BUS.addListener(TrustChangedEvent.class, e -> publishTrust(e.getTeamData().getTeam().getId()));
        NeoForge.EVENT_BUS.addListener(dev.penguteams.claims.api.event.ClaimRegionChangedEvent.class, e -> {
            if (e.getRegion() instanceof dev.penguteams.claims.data.ClaimRegion r) {
                publishTeam(r.ownerData().getTeam().getId());
                publishClaims(r.getDimension());
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> publishPlayers());
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> publishPlayers());
    }

    // ---------------------------------------------------------------- events → SSE

    public static void publishTeam(UUID teamId) {
        EVENTS.publish("team", Json.obj("teamId", teamId));
    }

    /** Trust list of a team's claims changed (commands, web panel or automatic). */
    public static void publishTrust(UUID teamId) {
        EVENTS.publish("trust", Json.obj("teamId", teamId));
    }

    public static void publishPlayers() {
        EVENTS.publish("players", Json.obj());
    }

    public static void publishClaims(ResourceKey<Level> dim) {
        EVENTS.publish("claims", Json.obj("dim", dim.location().toString()));
    }

    static void publishAllClaims(MinecraftServer server) {
        for (ResourceKey<Level> key : server.levelKeys()) {
            publishClaims(key);
        }
    }

    private static void claimChanged(ClaimedChunkEvent e) {
        publishClaims(e.getChunk().getPos().dimension());
        publishTeam(e.getChunk().getTeamData().getTeam().getId());
    }

    // ---------------------------------------------------------------- lifecycle

    public static boolean isRunning() {
        WebServer s = webServer;
        return s != null && s.isRunning();
    }

    static SessionManager sessions() {
        return SESSIONS;
    }

    static EventHub events() {
        return EVENTS;
    }

    private static synchronized void start(MinecraftServer server) {
        WebGame.setServer(server);
        if (!WebConfig.ENABLED.get()) {
            LOGGER.info("Web panel is disabled in {}.snbt", WebConfig.KEY);
            return;
        }
        Path dataDir = server.getWorldPath(DATA_DIR);
        SESSIONS.clear();
        SESSIONS.setSessionMillis(WebConfig.SESSION_HOURS.get() * 3_600_000L);
        SESSIONS.load(dataDir.resolve("web_sessions.json"));

        TileStore tiles = null;
        if (WebConfig.RENDER_MAP_TILES.get()) {
            tiles = new TileStore(dataDir.resolve("webmap"), 24, 15);
            mapService = new MapTileService(tiles);
        }

        WebServer ws = new WebServer(SESSIONS, EVENTS, StaticFiles.classpath(WebModule.class, "/web/"), AUTH_LIMITER);
        TeamsApi.register(ws.router());
        ClaimsApi.register(ws.router(), tiles);
        AdminApi.register(ws.router());
        TrustApi.register(ws.router());
        RegionsApi.register(ws.router());
        ws.setSecureCookies(WebConfig.publicUrl().startsWith("https://"));
        ws.setSessionRefresher(WebModule::refreshSession);

        String bind = WebConfig.BIND_ADDRESS.get().trim();
        if (!server.isDedicatedServer() && (bind.isEmpty() || bind.equals("0.0.0.0") || bind.equals("::"))) {
            bind = "127.0.0.1"; // a single player world is only exposed to the network when configured explicitly
        }
        int port = WebConfig.PORT.get();
        try {
            ws.start(bind, port);
            webServer = ws;
            LOGGER.info("Web panel listening on {}:{} ({})", bind.isEmpty() ? "*" : bind, port, baseUrl(server));
        } catch (IOException | RuntimeException ex) {
            LOGGER.error("Could not start the web panel on {}:{}: {}", bind, port, ex.toString());
            ws.stop();
        }
    }

    private static synchronized void stop() {
        WebServer ws = webServer;
        webServer = null;
        if (ws != null) {
            ws.stop();
        }
        MapTileService m = mapService;
        mapService = null;
        if (m != null) {
            m.clear();
            m.store().shutdown();
        }
        SESSIONS.save();
        SESSIONS.clear();
        WebGame.setServer(null);
    }

    private static void tick(MinecraftServer server) {
        MapTileService m = mapService;
        if (m != null) {
            m.onServerTick(server);
        }
        if (++tickCounter % PRUNE_INTERVAL_TICKS == 0) {
            SESSIONS.prune();
            AUTH_LIMITER.prune();
            TrustApi.prune();
            RegionsApi.prune();
        }
    }

    /** Re-checks admin rights, name and bans at most every 15 s per session. */
    private static void refreshSession(Session s) {
        long now = System.currentTimeMillis();
        if (now - s.lastRefresh() < 15_000L) {
            return;
        }
        s.setLastRefresh(now);
        boolean banned = WebGame.call(server -> {
            WebGame.actor(server, s);
            return server.getPlayerList().getBans().isBanned(new GameProfile(s.playerId(), s.playerName()));
        });
        if (banned) {
            EVENTS.closeSessions(SESSIONS.revokeAll(s.playerId()));
            throw new ApiException(401, "unauthorized");
        }
    }

    // ---------------------------------------------------------------- login links

    /** Base URL players should open: {@code public_url}, else {@code http://<server address>:<port>}. */
    static String baseUrl(MinecraftServer server) {
        String configured = WebConfig.publicUrl();
        if (!configured.isEmpty()) {
            return configured;
        }
        String host = server.getLocalIp();
        if (host == null || host.isBlank() || host.equals("0.0.0.0")) {
            String bind = WebConfig.BIND_ADDRESS.get().trim();
            host = !server.isDedicatedServer() ? "localhost"
                    : !bind.isEmpty() && !bind.equals("0.0.0.0") && !bind.equals("::") ? bind : guessLanAddress();
        }
        if (host.contains(":") && !host.startsWith("[")) {
            host = "[" + host + "]";
        }
        return "http://" + host + ":" + WebConfig.PORT.get();
    }

    private static String guessLanAddress() {
        try {
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback() || nif.isVirtual()) {
                    continue;
                }
                for (InetAddress a : Collections.list(nif.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLoopbackAddress() && !a.isLinkLocalAddress()) {
                        return a.getHostAddress();
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // fall through
        }
        return "localhost";
    }

    /** Creates a login link for the player, or null when the panel isn't running. */
    @Nullable
    static String createLoginLink(ServerPlayer player) {
        if (!isRunning()) {
            return null;
        }
        boolean admin = WebGame.isAdmin(player);
        String token = SESSIONS.issueToken(player.getUUID(), player.getGameProfile().getName(), admin,
                WebConfig.TOKEN_TTL_MINUTES.get() * 60_000L);
        return baseUrl(player.server) + "/auth?token=" + token;
    }

    /** Ends all web sessions of the player; returns how many there were. */
    static int logout(UUID playerId) {
        var removed = SESSIONS.revokeAll(playerId);
        EVENTS.closeSessions(removed);
        return removed.size();
    }
}
