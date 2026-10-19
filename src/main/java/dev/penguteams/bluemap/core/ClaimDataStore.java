package dev.penguteams.bluemap.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * A copy of the claims shown on the map, kept in {@code <world>/penguteams/bluemap/claim_data.json} so admins can inspect what the map shows and compare it after a restart. The live claim data always wins: {@link #sync}
 * replaces the copy with the current claims. Not thread-safe; used from the module's worker thread.
 */
public final class ClaimDataStore {
    public static final int VERSION = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public record Entry(String name, int color, Set<Long> chunks, boolean forceLoaded) {
    }

    private final Path file;
    private final Map<String, Map<UUID, Entry>> dimensions = new TreeMap<>();
    private long lastSaved;
    private boolean dirty;

    public ClaimDataStore(Path file) {
        this.file = file;
    }

    public Path file() {
        return file;
    }

    public long lastSaved() {
        return lastSaved;
    }

    public boolean isDirty() {
        return dirty;
    }

    public int chunkCount() {
        return dimensions.values().stream().flatMap(m -> m.values().stream()).mapToInt(e -> e.chunks().size()).sum();
    }

    public int teamCount() {
        Set<UUID> teams = new HashSet<>();
        dimensions.values().forEach(m -> teams.addAll(m.keySet()));
        return teams.size();
    }

    public int dimensionCount() {
        return dimensions.size();
    }

    public void clear() {
        dimensions.clear();
        lastSaved = 0;
        dirty = false;
    }

    /** Replaces the stored claims of the given dimensions with the snapshot; returns how many entries changed. */
    public int sync(Map<String, List<TeamSnapshot>> snapshot) {
        int changes = 0;
        for (Map.Entry<String, List<TeamSnapshot>> dim : snapshot.entrySet()) {
            Map<UUID, Entry> old = dimensions.getOrDefault(dim.getKey(), Map.of());
            Map<UUID, Entry> now = new HashMap<>();
            for (TeamSnapshot t : dim.getValue()) {
                if (t.cells().isEmpty()) {
                    continue;
                }
                Entry e = new Entry(t.name(), t.color() & 0xFFFFFF, new LinkedHashSet<>(t.cells()), !t.forceLoaded().isEmpty());
                now.put(t.teamId(), e);
                if (!e.equals(old.get(t.teamId()))) {
                    changes++;
                }
            }
            for (UUID id : old.keySet()) {
                if (!now.containsKey(id)) {
                    changes++;
                }
            }
            if (now.isEmpty()) {
                dimensions.remove(dim.getKey());
            } else {
                dimensions.put(dim.getKey(), now);
            }
        }
        if (changes > 0) {
            dirty = true;
        }
        return changes;
    }

    /**
     * Loads the file ({@code dimensions.<dim>.teams.<uuid>{teamName, teamColor, chunks: ["x,z"], hasForceLoaded}});
     * a missing file means empty. Throws on unreadable or malformed files.
     */
    public void load() throws IOException {
        Path source = file;
        dimensions.clear();
        lastSaved = 0;
        dirty = false;
        if (!Files.isRegularFile(source)) {
            return;
        }
        JsonElement root;
        try {
            root = JsonParser.parseString(Files.readString(source, StandardCharsets.UTF_8));
        } catch (RuntimeException ex) {
            throw new IOException("malformed " + source.getFileName() + ": " + ex.getMessage(), ex);
        }
        if (!root.isJsonObject()) {
            throw new IOException("malformed " + source.getFileName());
        }
        JsonObject o = root.getAsJsonObject();
        lastSaved = o.has("lastSaved") ? o.get("lastSaved").getAsLong() : 0;
        JsonObject dims = o.has("dimensions") && o.get("dimensions").isJsonObject() ? o.getAsJsonObject("dimensions") : new JsonObject();
        for (String dim : dims.keySet()) {
            if (!dims.get(dim).isJsonObject()) {
                continue;
            }
            JsonObject dimObj = dims.getAsJsonObject(dim);
            if (!dimObj.has("teams") || !dimObj.get("teams").isJsonObject()) {
                continue;
            }
            JsonObject to = dimObj.getAsJsonObject("teams");
            Map<UUID, Entry> teams = new HashMap<>();
            for (String id : to.keySet()) {
                try {
                    Entry e = readEntry(to.getAsJsonObject(id));
                    if (!e.chunks().isEmpty()) {
                        teams.put(UUID.fromString(id), e);
                    }
                } catch (RuntimeException ex) {
                    // skip a damaged entry, keep the rest
                }
            }
            if (!teams.isEmpty()) {
                dimensions.put(dim, teams);
            }
        }
    }

    private static Entry readEntry(JsonObject e) {
        Set<Long> chunks = new LinkedHashSet<>();
        for (JsonElement c : e.getAsJsonArray("chunks")) {
            String[] xz = c.getAsString().split(",");
            if (xz.length == 2) {
                chunks.add(Cells.pack(Integer.parseInt(xz[0].trim()), Integer.parseInt(xz[1].trim())));
            }
        }
        return new Entry(e.get("teamName").getAsString(), e.get("teamColor").getAsInt() & 0xFFFFFF, chunks,
                e.has("hasForceLoaded") && e.get("hasForceLoaded").getAsBoolean());
    }

    /** Writes the file atomically. */
    public void save() throws IOException {
        long now = System.currentTimeMillis();
        JsonObject root = new JsonObject();
        root.addProperty("version", VERSION);
        root.addProperty("lastSaved", now);
        JsonObject dims = new JsonObject();
        dimensions.forEach((dim, teams) -> {
            JsonObject to = new JsonObject();
            new TreeMap<>(teams).forEach((id, e) -> {
                JsonObject eo = new JsonObject();
                eo.addProperty("teamName", e.name());
                eo.addProperty("teamColor", e.color() & 0xFFFFFF);
                JsonArray chunks = new JsonArray();
                e.chunks().stream().sorted().forEach(c -> chunks.add(Cells.x(c) + "," + Cells.z(c)));
                eo.add("chunks", chunks);
                eo.addProperty("hasForceLoaded", e.forceLoaded());
                to.add(id.toString(), eo);
            });
            JsonObject dimObj = new JsonObject();
            dimObj.add("teams", to);
            dims.add(dim, dimObj);
        });
        root.add("dimensions", dims);
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
        lastSaved = now;
        dirty = false;
    }
}
