package dev.penguteams.claims.client.map;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.client.waypoint.Waypoint;
import dev.penguteams.claims.api.client.waypoint.WaypointManager;
import dev.penguteams.claims.client.gui.WaypointEditorScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/** Waypoints of one dimension, stored in {@code <dimension folder>/waypoints.json}. */
public final class WaypointManagerImpl implements WaypointManager {
    private static final String FILE = "waypoints.json";

    private final MapDimension mapDimension;
    private final Set<WaypointImpl> waypoints = Collections.synchronizedSet(new LinkedHashSet<>());

    private WaypointManagerImpl(MapDimension mapDimension) {
        this.mapDimension = mapDimension;
    }

    static WaypointManagerImpl load(MapDimension dim) {
        WaypointManagerImpl m = new WaypointManagerImpl(dim);
        Path file = dim.directory.resolve(FILE);
        if (!Files.isReadable(file)) {
            return m;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (root.isJsonObject() && root.getAsJsonObject().has("waypoints")) {
                for (JsonElement e : root.getAsJsonObject().getAsJsonArray("waypoints")) {
                    if (!e.isJsonObject()) {
                        continue;
                    }
                    JsonObject o = e.getAsJsonObject();
                    WaypointType type = o.has("type") ? WaypointType.forId(o.get("type").getAsString()) : WaypointType.DEFAULT;
                    BlockPos pos = new BlockPos(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt());
                    WaypointImpl w = new WaypointImpl(type, dim, pos);
                    w.setHidden(o.has("hidden") && o.get("hidden").getAsBoolean());
                    w.setName(o.has("name") ? o.get("name").getAsString() : "");
                    int color = 0xFFFFFF;
                    if (o.has("color")) {
                        try {
                            color = Integer.decode(o.get("color").getAsString());
                        } catch (RuntimeException ignored) {
                        }
                    }
                    w.setColor(color);
                    m.waypoints.add(w);
                }
            }
        } catch (Exception ex) {
            ClaimsModule.LOGGER.error("Could not read waypoints from {}", file, ex);
        }
        return m;
    }

    static void writeJson(MapDimension dim, List<WaypointImpl> list) throws IOException {
        JsonArray array = new JsonArray();
        for (WaypointImpl w : list) {
            if (w.isTransient()) {
                continue;
            }
            JsonObject o = new JsonObject();
            o.addProperty("hidden", w.isHidden());
            o.addProperty("name", w.getName());
            o.addProperty("x", w.getPos().getX());
            o.addProperty("y", w.getPos().getY());
            o.addProperty("z", w.getPos().getZ());
            o.addProperty("color", String.format("#%06X", w.getColor() & 0xFFFFFF));
            o.addProperty("type", w.getType().getId());
            array.add(o);
        }
        JsonObject root = new JsonObject();
        root.add("waypoints", array);
        Files.createDirectories(dim.directory);
        try (Writer writer = Files.newBufferedWriter(dim.directory.resolve(FILE), StandardCharsets.UTF_8)) {
            new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root, writer);
        }
    }

    public List<WaypointImpl> getWaypointList() {
        synchronized (waypoints) {
            return new ArrayList<>(waypoints);
        }
    }

    private void changed() {
        mapDimension.markDirty();
        ClaimsAPI.clientApi().requestMinimapIconRefresh();
        WaypointEditorScreen.refreshIfOpen();
    }

    public void add(WaypointImpl w) {
        if (waypoints.add(w)) {
            changed();
        }
    }

    public void remove(WaypointImpl w) {
        if (waypoints.remove(w)) {
            changed();
        }
    }

    public boolean removeIf(Predicate<WaypointImpl> filter) {
        boolean removed;
        synchronized (waypoints) {
            removed = waypoints.removeIf(filter);
        }
        if (removed) {
            changed();
        }
        return removed;
    }

    public boolean isEmpty() {
        return waypoints.isEmpty();
    }

    public boolean hasDeathpoint() {
        return getWaypointList().stream().anyMatch(WaypointImpl::isDeathpoint);
    }

    public List<WaypointImpl> getDeathpoints() {
        return getWaypointList().stream().filter(WaypointImpl::isDeathpoint).toList();
    }

    @Override
    public Waypoint addWaypointAt(BlockPos pos, String name) {
        WaypointImpl w = new WaypointImpl(WaypointType.DEFAULT, mapDimension, pos).setName(name);
        add(w);
        return w;
    }

    @Override
    public Waypoint addTransientWaypointAt(BlockPos pos, String name) {
        WaypointImpl w = new WaypointImpl(WaypointType.DEFAULT, mapDimension, pos).setName(name).setTransient(true);
        add(w);
        return w;
    }

    @Override
    public boolean removeWaypointAt(BlockPos pos) {
        return removeIf(w -> w.getPos().equals(pos));
    }

    @Override
    public boolean removeWaypoint(Waypoint waypoint) {
        return waypoint.getDimension().equals(mapDimension.dimension) && removeWaypointAt(waypoint.getPos());
    }

    @Override
    public Collection<Waypoint> getAllWaypoints() {
        return Collections.unmodifiableList(getWaypointList());
    }

    @Override
    public Optional<WaypointImpl> getNearestDeathpoint(Player player) {
        return getDeathpoints().stream().min(Comparator.comparingDouble(w -> w.getDistanceSq(player)));
    }
}
