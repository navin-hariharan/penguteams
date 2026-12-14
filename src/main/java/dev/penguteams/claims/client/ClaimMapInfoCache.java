package dev.penguteams.claims.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.penguteams.PenguTeams;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Client copy of claim names and team relations sent by the server, for map integrations (JourneyMap). */
public final class ClaimMapInfoCache {
    public enum Relation { OWN, ALLY, OTHER }

    /** Names of a team's claims: dimension id -> (first chunk of the claim, packed) -> name (may be empty). */
    public record TeamInfo(Relation relation, Map<String, Map<Long, String>> names, Map<String, Map<Long, Integer>> colors) {
        /** The claim colour of a chunk (0xRRGGBB) if its claim has its own colour, else -1. */
        public int colorAt(String dim, long chunk) {
            Map<Long, Integer> m = colors.get(dim);
            Integer v = m == null ? null : m.get(chunk);
            return v == null ? -1 : v;
        }
    }

    /** Own colour of the claim at a chunk of the team, or -1 for the team's colour. */
    public static int colorAt(UUID teamId, String dim, long chunk) {
        TeamInfo i = TEAMS.get(teamId);
        return i == null ? -1 : i.colorAt(dim, chunk);
    }

    private static final Map<UUID, TeamInfo> TEAMS = new HashMap<>();
    private static final List<Consumer<UUID>> LISTENERS = new ArrayList<>();
    private static final List<Runnable> COLOR_LISTENERS = new ArrayList<>();

    /** Called when a claim's own colour changes (the map redraws). */
    public static void addColorListener(Runnable r) {
        COLOR_LISTENERS.add(r);
    }

    private ClaimMapInfoCache() {
    }

    public static void addListener(Consumer<UUID> onTeamChanged) {
        LISTENERS.add(onTeamChanged);
    }

    public static TeamInfo get(UUID teamId) {
        return TEAMS.get(teamId);
    }

    public static void clear() {
        TEAMS.clear();
    }

    static void receive(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            UUID team = UUID.fromString(o.get("team").getAsString());
            Relation rel = switch (o.has("relation") ? o.get("relation").getAsString() : "other") {
                case "own" -> Relation.OWN;
                case "ally" -> Relation.ALLY;
                default -> Relation.OTHER;
            };
            Map<String, Map<Long, String>> names = new HashMap<>();
            Map<String, Map<Long, Integer>> colors = new HashMap<>();
            for (JsonElement e : o.getAsJsonArray("claims")) {
                JsonObject c = e.getAsJsonObject();
                String dim = c.get("dim").getAsString();
                names.computeIfAbsent(dim, k -> new HashMap<>())
                        .put(ChunkPos.asLong(c.get("x").getAsInt(), c.get("z").getAsInt()), c.get("name").getAsString());
                if (c.has("color") && c.has("chunks")) {
                    int rgb = c.get("color").getAsInt() & 0xFFFFFF;
                    com.google.gson.JsonArray cells = c.getAsJsonArray("chunks");
                    Map<Long, Integer> m = colors.computeIfAbsent(dim, k -> new HashMap<>());
                    for (int i = 0; i + 1 < cells.size(); i += 2) {
                        m.put(ChunkPos.asLong(cells.get(i).getAsInt(), cells.get(i + 1).getAsInt()), rgb);
                    }
                }
            }
            TeamInfo old = TEAMS.put(team, new TeamInfo(rel, names, colors));
            if (!colors.equals(old == null ? Map.of() : old.colors())) {
                COLOR_LISTENERS.forEach(Runnable::run);
            }
            for (Consumer<UUID> l : LISTENERS) {
                l.accept(team);
            }
        } catch (RuntimeException ex) {
            PenguTeams.LOGGER.warn("Ignoring bad claim map info from the server", ex);
        }
    }
}
