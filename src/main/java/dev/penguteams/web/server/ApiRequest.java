package dev.penguteams.web.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/** One routed API call: path parameters, query string, JSON body and the caller's session. */
public final class ApiRequest {
    private final String method;
    private final String path;
    private final Map<String, String> query;
    private final Map<String, String> params;
    private final JsonObject body;
    @Nullable
    private final Session session;
    private final String host;
    private final String remoteAddress;

    public ApiRequest(String method, String path, Map<String, String> query, Map<String, String> params, JsonObject body,
                      @Nullable Session session, String host, String remoteAddress) {
        this.method = method;
        this.path = path;
        this.query = query;
        this.params = params;
        this.body = body;
        this.session = session;
        this.host = host;
        this.remoteAddress = remoteAddress;
    }

    public String method() {
        return method;
    }

    public String path() {
        return path;
    }

    /** The session; never null for routes that require one. */
    public Session session() {
        if (session == null) {
            throw new ApiException(401, "unauthorized");
        }
        return session;
    }

    /** Value of the {@code Host} header (may be empty). */
    public String host() {
        return host;
    }

    public String remoteAddress() {
        return remoteAddress;
    }

    public JsonObject body() {
        return body;
    }

    public String param(String name) {
        String v = params.get(name);
        if (v == null) {
            throw ApiException.badRequest("missing path parameter " + name);
        }
        return v;
    }

    @Nullable
    public String query(String name) {
        return query.get(name);
    }

    public String requireQuery(String name) {
        String v = query.get(name);
        if (v == null || v.isEmpty()) {
            throw ApiException.badRequest("missing query parameter " + name);
        }
        return v;
    }

    public int queryInt(String name) {
        try {
            return Integer.parseInt(requireQuery(name).trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest(name + " must be an integer");
        }
    }

    public long queryLong(String name, long def) {
        String v = query.get(name);
        if (v == null || v.isEmpty()) {
            return def;
        }
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest(name + " must be a number");
        }
    }

    /** A string member of the body, trimmed; empty string if absent or not a primitive. */
    public String bodyString(String key) {
        JsonElement e = body.get(key);
        if (e == null || e.isJsonNull() || !e.isJsonPrimitive()) {
            return "";
        }
        return e.getAsString().trim();
    }

    @Nullable
    public String bodyStringOrNull(String key) {
        JsonElement e = body.get(key);
        if (e == null || e.isJsonNull() || !e.isJsonPrimitive()) {
            return null;
        }
        return e.getAsString().trim();
    }

    public int bodyInt(String key, int def) {
        JsonElement e = body.get(key);
        if (e == null || e.isJsonNull()) {
            return def;
        }
        try {
            if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
                double d = e.getAsDouble();
                if (d != Math.rint(d) || d > Integer.MAX_VALUE || d < Integer.MIN_VALUE) {
                    throw ApiException.badRequest(key + " must be an integer");
                }
                return (int) d;
            }
            return Integer.parseInt(e.getAsString().trim());
        } catch (NumberFormatException | UnsupportedOperationException | IllegalStateException ex) {
            throw ApiException.badRequest(key + " must be an integer");
        }
    }

    @Nullable
    public JsonArray bodyArray(String key) {
        JsonElement e = body.get(key);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : null;
    }

    @Nullable
    public JsonObject bodyObject(String key) {
        JsonElement e = body.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }
}
