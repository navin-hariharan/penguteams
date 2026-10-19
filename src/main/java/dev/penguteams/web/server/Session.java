package dev.penguteams.web.server;

import java.util.UUID;

/**
 * A logged-in browser. The raw session id only ever lives in the cookie; the store keys sessions by a hash of it.
 * {@link #admin} can change at runtime (re-checked against the game while the player is online).
 */
public final class Session {
    private final String key;
    private final UUID playerId;
    private volatile String playerName;
    private volatile boolean admin;
    private final String csrf;
    private final long createdAt;
    private final long expiresAt;
    private volatile long lastRefresh;

    Session(String key, UUID playerId, String playerName, boolean admin, String csrf, long createdAt, long expiresAt) {
        this.key = key;
        this.playerId = playerId;
        this.playerName = playerName;
        this.admin = admin;
        this.csrf = csrf;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    /** Hashed session id (safe to log, never the cookie value). */
    public String key() {
        return key;
    }

    public UUID playerId() {
        return playerId;
    }

    public String playerName() {
        return playerName;
    }

    public void setPlayerName(String name) {
        this.playerName = name;
    }

    public boolean admin() {
        return admin;
    }

    public void setAdmin(boolean admin) {
        this.admin = admin;
    }

    public String csrf() {
        return csrf;
    }

    public long createdAt() {
        return createdAt;
    }

    public long expiresAt() {
        return expiresAt;
    }

    public boolean isExpired(long now) {
        return now >= expiresAt;
    }

    public long lastRefresh() {
        return lastRefresh;
    }

    public void setLastRefresh(long when) {
        this.lastRefresh = when;
    }
}
