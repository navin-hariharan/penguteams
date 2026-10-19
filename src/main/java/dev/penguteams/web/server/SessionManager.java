package dev.penguteams.web.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * One-time login tokens and browser sessions.
 * <ul>
 * <li>Tokens and session ids are 256-bit random values (URL-safe base64). Only SHA-256 hashes are stored,
 * in memory and on disk, so neither the log nor the session file can be replayed.</li>
 * <li>A token is single use and expires after the configured TTL; issuing a new token for a player replaces
 * the previous unused one.</li>
 * <li>Sessions survive restarts when a save file is configured (hashes only).</li>
 * </ul>
 */
public final class SessionManager {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Map<String, PendingLogin> tokens = new ConcurrentHashMap<>();
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final LongSupplier clock;
    private volatile long sessionMillis;
    @Nullable
    private volatile Path saveFile;

    public SessionManager(long sessionMillis, LongSupplier clock) {
        this.sessionMillis = sessionMillis;
        this.clock = clock;
    }

    public SessionManager(long sessionMillis) {
        this(sessionMillis, System::currentTimeMillis);
    }

    public void setSessionMillis(long millis) {
        this.sessionMillis = millis;
    }

    public long sessionMillis() {
        return sessionMillis;
    }

    record PendingLogin(UUID playerId, String playerName, boolean admin, long expiresAt) {
    }

    // ---------------------------------------------------------------- tokens

    /** Creates a single-use login token; any earlier unused token of the same player is invalidated. */
    public String issueToken(UUID playerId, String playerName, boolean admin, long ttlMillis) {
        tokens.values().removeIf(p -> p.playerId.equals(playerId));
        String token = randomId();
        tokens.put(hash(token), new PendingLogin(playerId, playerName, admin, clock.getAsLong() + ttlMillis));
        return token;
    }

    /**
     * Redeems a token. Returns the new session and its raw cookie value, or empty when the token is unknown,
     * already used or expired.
     */
    public Optional<NewSession> redeem(@Nullable String token) {
        if (token == null || token.isEmpty() || token.length() > 200) {
            return Optional.empty();
        }
        PendingLogin p = tokens.remove(hash(token));
        long now = clock.getAsLong();
        if (p == null || now >= p.expiresAt) {
            return Optional.empty();
        }
        String raw = randomId();
        Session s = new Session(hash(raw), p.playerId, p.playerName, p.admin, randomId(), now, now + sessionMillis);
        sessions.put(s.key(), s);
        save();
        return Optional.of(new NewSession(raw, s));
    }

    public record NewSession(String cookieValue, Session session) {
    }

    // ---------------------------------------------------------------- sessions

    @Nullable
    public Session find(@Nullable String cookieValue) {
        if (cookieValue == null || cookieValue.isEmpty() || cookieValue.length() > 200) {
            return null;
        }
        String key = hash(cookieValue);
        Session s = sessions.get(key);
        if (s == null) {
            return null;
        }
        if (s.isExpired(clock.getAsLong())) {
            sessions.remove(key);
            save();
            return null;
        }
        return s;
    }

    public boolean revoke(Session s) {
        boolean removed = sessions.remove(s.key()) != null;
        if (removed) {
            save();
        }
        return removed;
    }

    /** Ends every session and pending token of the player; returns the hashed keys of the removed sessions. */
    public List<String> revokeAll(UUID playerId) {
        List<String> removed = new ArrayList<>();
        sessions.values().removeIf(s -> {
            if (s.playerId().equals(playerId)) {
                removed.add(s.key());
                return true;
            }
            return false;
        });
        tokens.values().removeIf(p -> p.playerId.equals(playerId));
        if (!removed.isEmpty()) {
            save();
        }
        return removed;
    }

    /** Drops expired tokens and sessions. */
    public void prune() {
        long now = clock.getAsLong();
        tokens.values().removeIf(p -> now >= p.expiresAt);
        if (sessions.values().removeIf(s -> s.isExpired(now))) {
            save();
        }
    }

    public void clear() {
        tokens.clear();
        sessions.clear();
    }

    // ---------------------------------------------------------------- persistence

    /** Loads sessions saved by an earlier run (if the file exists) and remembers the file for later saves. */
    public void load(Path file) {
        this.saveFile = file;
        sessions.clear();
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            long now = clock.getAsLong();
            for (JsonElement e : root.getAsJsonObject().getAsJsonArray("sessions")) {
                JsonObject o = e.getAsJsonObject();
                long exp = o.get("expires").getAsLong();
                if (now >= exp) {
                    continue;
                }
                Session s = new Session(o.get("key").getAsString(), UUID.fromString(o.get("player").getAsString()),
                        o.get("name").getAsString(), o.get("admin").getAsBoolean(), o.get("csrf").getAsString(),
                        o.get("created").getAsLong(), exp);
                sessions.put(s.key(), s);
            }
        } catch (Exception ex) {
            WebLog.warn("Could not read web sessions from " + file + ": " + ex);
        }
    }

    public synchronized void save() {
        Path file = saveFile;
        if (file == null) {
            return;
        }
        JsonArray arr = new JsonArray();
        for (Session s : sessions.values()) {
            arr.add(Json.obj("key", s.key(), "player", s.playerId(), "name", s.playerName(), "admin", s.admin(),
                    "csrf", s.csrf(), "created", s.createdAt(), "expires", s.expiresAt()));
        }
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, Json.string(Json.obj("version", 1, "sessions", arr)), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            WebLog.warn("Could not save web sessions to " + file + ": " + ex);
        }
    }

    // ---------------------------------------------------------------- helpers

    public static String randomId() {
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    public static String hash(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Constant-time comparison for secrets such as the CSRF token. */
    public static boolean secretEquals(@Nullable String a, @Nullable String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
