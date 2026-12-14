package dev.penguteams.claims.client.integration.journeymap;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.api.client.event.ClaimsUpdatedFromServerEvent;
import dev.penguteams.claims.client.ClaimMapInfoCache;
import dev.penguteams.claims.client.ClaimsClientConfig;
import dev.penguteams.claims.client.ClientTeams;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.event.ClientTeamPropertiesChangedEvent;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.display.Context;
import journeymap.api.v2.client.display.DisplayType;
import journeymap.api.v2.client.display.PolygonOverlay;
import journeymap.api.v2.client.event.MappingEvent;
import journeymap.api.v2.client.model.MapPolygonWithHoles;
import journeymap.api.v2.client.model.ShapeProperties;
import journeymap.api.v2.client.model.TextProperties;
import journeymap.api.v2.client.util.PolygonHelper;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Mirrors the claims the client has been told about (via {@link ClaimsUpdatedFromServerEvent}) and keeps one set of
 * JourneyMap polygons per (dimension, team): the team's claimed area merged into region polygons, plus a darker
 * layer on top for its force-loaded chunks. Rebuilds are batched to once per client tick.
 * <p>
 * All methods run on the client main thread.
 */
final class ClaimOverlayManager {
    private static final String GROUP = "Pengu's Teams claims";
    private static final int POLYGON_Y = 64;
    private static final int CLAIM_ORDER = 100;
    private static final int FORCE_ORDER = 101;
    /** Outline of claims owned by allied parties / players. */
    private static final int ALLY_STROKE = 0x4FC3F7;

    private record Claim(UUID teamId, boolean forceLoaded) {
    }

    private record Key(ResourceKey<Level> dimension, UUID teamId) {
    }

    private final IClientAPI api;
    private final String modId;
    private final Map<ResourceKey<Level>, Long2ObjectMap<Claim>> claims = new HashMap<>();
    private final Map<Key, List<PolygonOverlay>> shown = new HashMap<>();
    private final Set<Key> dirty = new LinkedHashSet<>();
    /** Keys whose team the client team mirror did not know yet; retried every second. */
    private final Set<Key> unresolved = new HashSet<>();
    private int tick;
    private boolean loggedShowFailure;

    ClaimOverlayManager(IClientAPI api, String modId) {
        this.api = api;
        this.modId = modId;
        ClaimMapInfoCache.addListener(teamId -> {
            for (ResourceKey<Level> dim : claims.keySet()) {
                dirty.add(new Key(dim, teamId));
            }
        });
    }

    void onChunksUpdated(ClaimsUpdatedFromServerEvent event) {
        UUID newTeam = event.getTeam().map(Team::getId).orElse(null);
        boolean forced = newTeam != null && event.getForceloadedTime().isPresent();
        for (ChunkDimPos pos : event.getChunks()) {
            Long2ObjectMap<Claim> dimClaims = claims.computeIfAbsent(pos.dimension(), d -> new Long2ObjectOpenHashMap<>());
            long packed = pos.chunkPos().toLong();
            Claim old = newTeam == null ? dimClaims.remove(packed) : dimClaims.put(packed, new Claim(newTeam, forced));
            if (old != null) {
                dirty.add(new Key(pos.dimension(), old.teamId()));
            }
            if (newTeam != null) {
                dirty.add(new Key(pos.dimension(), newTeam));
            }
        }
    }

    /** Team colour or name changed: redraw that team everywhere. */
    void onTeamPropertiesChanged(ClientTeamPropertiesChangedEvent event) {
        UUID id = event.getTeam().getId();
        for (ResourceKey<Level> dim : claims.keySet()) {
            dirty.add(new Key(dim, id));
        }
    }

    void onClientTick(ClientTickEvent.Post event) {
        if (++tick % 20 == 0 && !unresolved.isEmpty()) {
            dirty.addAll(unresolved);
            unresolved.clear();
        }
        if (dirty.isEmpty()) {
            return;
        }
        List<Key> keys = new ArrayList<>(dirty);
        dirty.clear();
        keys.forEach(this::rebuild);
    }

    void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        claims.clear();
        dirty.clear();
        unresolved.clear();
        shown.clear();
        ClaimMapInfoCache.clear();
        api.removeAll(modId, DisplayType.Polygon);
    }

    /** JourneyMap (re)started mapping a world: make sure our overlays are present again. */
    void onMappingEvent(MappingEvent event) {
        if (event.getStage() == MappingEvent.Stage.MAPPING_STARTED) {
            shown.clear();
            api.removeAll(modId, DisplayType.Polygon);
            claims.forEach((dim, dimClaims) -> dimClaims.values().forEach(c -> dirty.add(new Key(dim, c.teamId()))));
        }
    }

    private void rebuild(Key key) {
        List<PolygonOverlay> old = shown.remove(key);
        if (old != null) {
            old.forEach(api::remove);
        }
        if (!ClaimsClientConfig.CLAIMED_CHUNKS_ON_MAP.get() || !api.playerAccepts(modId, DisplayType.Polygon)) {
            return;
        }
        Team team = ClientTeams.team(key.teamId()).orElse(null);
        Long2ObjectMap<Claim> dimClaims = claims.get(key.dimension());
        if (dimClaims == null) {
            return;
        }
        Set<ChunkPos> claimed = new HashSet<>();
        Set<ChunkPos> forced = new HashSet<>();
        for (Long2ObjectMap.Entry<Claim> e : dimClaims.long2ObjectEntrySet()) {
            if (e.getValue().teamId().equals(key.teamId())) {
                ChunkPos cp = new ChunkPos(e.getLongKey());
                claimed.add(cp);
                if (e.getValue().forceLoaded()) {
                    forced.add(cp);
                }
            }
        }
        if (claimed.isEmpty()) {
            return;
        }
        if (team == null) {
            unresolved.add(key);
            return;
        }

        Color4I color = team.getColor();
        String name = team.getName().getString();
        ClaimMapInfoCache.TeamInfo info = ClaimMapInfoCache.get(key.teamId());
        boolean ally = info != null && info.relation() == ClaimMapInfoCache.Relation.ALLY;
        Map<Long, String> names = info == null ? Map.of() : info.names().getOrDefault(key.dimension().location().toString(), Map.of());
        String owner = ally ? name + " · " + I18n.get("penguteams.claims.journeymap.ally") : name;
        List<PolygonOverlay> overlays = new ArrayList<>();

        ShapeProperties claimShape = new ShapeProperties()
                .setFillColor(color.rgb()).setFillOpacity(0.25F)
                .setStrokeColor(ally ? ALLY_STROKE : color.rgb()).setStrokeOpacity(0.9F).setStrokeWidth(ally ? 3F : 2F);
        // one polygon set per claim (connected area), titled with the claim's name and owner
        String dimId = key.dimension().location().toString();
        for (Set<ChunkPos> area : connectedAreas(claimed)) {
            String claimName = "";
            int own = -1;
            for (ChunkPos cp : area) {
                String n = names.get(cp.toLong());
                if (n != null && claimName.isEmpty()) {
                    claimName = n;
                }
                if (own < 0 && info != null) {
                    own = info.colorAt(dimId, cp.toLong());
                }
            }
            ShapeProperties shape = own < 0 ? claimShape : new ShapeProperties()
                    .setFillColor(own).setFillOpacity(0.25F)
                    .setStrokeColor(ally ? ALLY_STROKE : own).setStrokeOpacity(0.9F).setStrokeWidth(ally ? 3F : 2F);
            addOverlays(overlays, key.dimension(), area, shape, claimName.isEmpty() ? owner : claimName + " – " + owner, CLAIM_ORDER);
        }

        if (!forced.isEmpty()) {
            int dark = color.addBrightness(-0.35F).rgb();
            ShapeProperties forceShape = new ShapeProperties()
                    .setFillColor(dark).setFillOpacity(0.55F)
                    .setStrokeColor(dark).setStrokeOpacity(0.6F).setStrokeWidth(1F);
            addOverlays(overlays, key.dimension(), forced, forceShape,
                    owner + " (" + I18n.get("penguteams.claims.gui.force_loaded") + ")", FORCE_ORDER);
        }
        shown.put(key, overlays);
    }

    /** Splits chunks into areas connected through their sides (the same way the server groups claims). */
    private static List<Set<ChunkPos>> connectedAreas(Set<ChunkPos> chunks) {
        List<Set<ChunkPos>> out = new ArrayList<>();
        Set<ChunkPos> left = new HashSet<>(chunks);
        while (!left.isEmpty()) {
            ChunkPos start = left.iterator().next();
            left.remove(start);
            Set<ChunkPos> area = new HashSet<>();
            Deque<ChunkPos> todo = new ArrayDeque<>();
            todo.add(start);
            while (!todo.isEmpty()) {
                ChunkPos c = todo.poll();
                area.add(c);
                for (ChunkPos n : new ChunkPos[]{new ChunkPos(c.x + 1, c.z), new ChunkPos(c.x - 1, c.z), new ChunkPos(c.x, c.z + 1), new ChunkPos(c.x, c.z - 1)}) {
                    if (left.remove(n)) {
                        todo.add(n);
                    }
                }
            }
            out.add(area);
        }
        return out;
    }

    private void addOverlays(List<PolygonOverlay> out, ResourceKey<Level> dim, Set<ChunkPos> chunks, ShapeProperties shape, String title, int order) {
        for (MapPolygonWithHoles polygon : PolygonHelper.createChunksPolygon(chunks, POLYGON_Y)) {
            PolygonOverlay overlay = new PolygonOverlay(modId, dim, shape, polygon);
            overlay.setOverlayGroupName(GROUP)
                    .setTitle(title)
                    .setTextProperties(new TextProperties())
                    .setDisplayOrder(order)
                    .setActiveUIs(Context.UI.Fullscreen, Context.UI.Minimap);
            try {
                api.show(overlay);
                out.add(overlay);
            } catch (Exception ex) {
                if (!loggedShowFailure) {
                    loggedShowFailure = true;
                    PenguTeams.LOGGER.warn("JourneyMap refused a claim overlay", ex);
                }
            }
        }
    }
}
