package dev.penguteams.bluemap;

import com.flowpowered.math.vector.Vector2d;
import com.flowpowered.math.vector.Vector3d;
import de.bluecolored.bluemap.api.BlueMapAPI;
import de.bluecolored.bluemap.api.BlueMapMap;
import de.bluecolored.bluemap.api.BlueMapWorld;
import de.bluecolored.bluemap.api.markers.ExtrudeMarker;
import de.bluecolored.bluemap.api.markers.Marker;
import de.bluecolored.bluemap.api.markers.MarkerSet;
import de.bluecolored.bluemap.api.markers.ShapeMarker;
import de.bluecolored.bluemap.api.math.Color;
import de.bluecolored.bluemap.api.math.Shape;
import dev.penguteams.bluemap.core.MarkerSink;
import dev.penguteams.bluemap.core.Region;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Places claim regions on BlueMap: an extruded 3D marker (visible by default) and a flat 2D marker (hidden by
 * default) per region, on every map of the region's world. Runs on the module's worker thread.
 */
final class BlueMapMarkerSink implements MarkerSink {
    static final String SET_3D = "penguteams.claims.claims.3d";
    static final String SET_2D = "penguteams.claims.claims.2d";
    private static final String LABEL_3D = "Claimed Chunks (3D)";
    private static final String LABEL_2D = "Claimed Chunks (2D)";
    private static final float FILL_ALPHA = 0.2f;
    private static final float LINE_ALPHA = 0.6f;
    private static final float MIN_Y = -64f;
    private static final float MAX_Y = 320f;
    private static final float FLAT_Y = 65f;

    /** The world objects BlueMap is asked about (ServerLevel), by dimension id; filled from snapshots. */
    private final Map<String, Object> worlds = new ConcurrentHashMap<>();

    void setWorld(String dimensionId, Object level) {
        worlds.put(dimensionId, level);
    }

    Optional<BlueMapWorld> world(String dimensionId) {
        Object level = worlds.get(dimensionId);
        if (level == null) {
            return Optional.empty();
        }
        return BlueMapAPI.getInstance().flatMap(api -> api.getWorld(level));
    }

    @Override
    public boolean isAvailable(String dimensionId) {
        return world(dimensionId).map(w -> !w.getMaps().isEmpty()).orElse(false);
    }

    @Override
    public void create(String dimensionId, Region region) {
        world(dimensionId).ifPresent(w -> {
            Shape shape = shape(region.outline().outer());
            Shape[] holes = holes(region);
            Color fill = new Color(region.color(), FILL_ALPHA);
            Color line = new Color(region.color(), LINE_ALPHA);
            for (BlueMapMap map : w.getMaps()) {
                set(map, SET_3D, LABEL_3D, false).put(region.markerId(), ExtrudeMarker.builder()
                        .label(region.label())
                        .detail(region.detail())
                        .shape(shape, MIN_Y, MAX_Y)
                        .holes(holes)
                        .fillColor(fill)
                        .lineColor(line)
                        .build());
                set(map, SET_2D, LABEL_2D, true).put(region.markerId(), ShapeMarker.builder()
                        .label(region.label())
                        .detail(region.detail())
                        .shape(shape, FLAT_Y)
                        .holes(holes)
                        .fillColor(fill)
                        .lineColor(line)
                        .depthTestEnabled(false)
                        .build());
            }
        });
    }

    @Override
    public void update(String dimensionId, Region region) {
        world(dimensionId).ifPresent(w -> {
            Shape shape = shape(region.outline().outer());
            Color fill = new Color(region.color(), FILL_ALPHA);
            Color line = new Color(region.color(), LINE_ALPHA);
            int[] c = region.centre();
            boolean missing = false;
            for (BlueMapMap map : w.getMaps()) {
                MarkerSet s3 = map.getMarkerSets().get(SET_3D);
                Marker m3 = s3 == null ? null : s3.get(region.markerId());
                if (m3 instanceof ExtrudeMarker e) {
                    e.setLabel(region.label());
                    e.setDetail(region.detail());
                    e.setShape(shape, MIN_Y, MAX_Y);
                    e.setFillColor(fill);
                    e.setLineColor(line);
                    e.setPosition(new Vector3d(c[0], MIN_Y, c[1]));
                } else {
                    missing = true;
                }
                MarkerSet s2 = map.getMarkerSets().get(SET_2D);
                Marker m2 = s2 == null ? null : s2.get(region.markerId());
                if (m2 instanceof ShapeMarker s) {
                    s.setLabel(region.label());
                    s.setDetail(region.detail());
                    s.setShape(shape, FLAT_Y);
                    s.setFillColor(fill);
                    s.setLineColor(line);
                    s.setPosition(new Vector3d(c[0], FLAT_Y, c[1]));
                } else {
                    missing = true;
                }
            }
            if (missing) { // e.g. another plugin cleared the set: place it again
                create(dimensionId, region);
            }
        });
    }

    @Override
    public void remove(String dimensionId, Collection<String> markerIds) {
        world(dimensionId).ifPresent(w -> {
            for (BlueMapMap map : w.getMaps()) {
                for (String setId : List.of(SET_3D, SET_2D)) {
                    MarkerSet set = map.getMarkerSets().get(setId);
                    if (set != null) {
                        markerIds.forEach(set::remove);
                    }
                }
            }
        });
    }

    @Override
    public void removeAll(String dimensionId) {
        world(dimensionId).ifPresent(w -> {
            for (BlueMapMap map : w.getMaps()) {
                for (String setId : List.of(SET_3D, SET_2D)) {
                    MarkerSet set = map.getMarkerSets().get(setId);
                    if (set != null) {
                        new ArrayList<>(set.getMarkers().keySet()).forEach(set::remove);
                    }
                }
            }
        });
    }

    /** Map id per dimension for the web panel: the alphabetically first map of the dimension's world. */
    Optional<String> mapId(String dimensionId) {
        return world(dimensionId).flatMap(w -> w.getMaps().stream().map(BlueMapMap::getId).sorted().findFirst());
    }

    private static MarkerSet set(BlueMapMap map, String id, String label, boolean hidden) {
        return map.getMarkerSets().computeIfAbsent(id, k -> MarkerSet.builder()
                .label(label)
                .defaultHidden(hidden)
                .build());
    }

    private static Shape shape(int[] ring) {
        Vector2d[] pts = new Vector2d[ring.length / 2];
        for (int i = 0; i < pts.length; i++) {
            pts[i] = new Vector2d(ring[2 * i], ring[2 * i + 1]);
        }
        return new Shape(pts);
    }

    private static Shape[] holes(Region region) {
        List<int[]> h = region.outline().holes();
        Shape[] out = new Shape[h.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = shape(h.get(i));
        }
        return out;
    }
}
