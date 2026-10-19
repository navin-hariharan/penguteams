package dev.penguteams.web.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Small JSON helpers on top of Gson (bundled with Minecraft). Values are converted with {@link #of(Object)}:
 * strings, numbers, booleans, UUIDs, enums, maps, collections, arrays and existing Gson elements.
 */
public final class Json {
    public static final Gson GSON = new GsonBuilder().disableHtmlEscaping().serializeNulls().create();

    private Json() {
    }

    /** Builds an object from alternating keys and values: {@code obj("a", 1, "b", "x")}. */
    public static JsonObject obj(Object... keysAndValues) {
        if (keysAndValues.length % 2 != 0) {
            throw new IllegalArgumentException("odd number of arguments");
        }
        JsonObject o = new JsonObject();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            o.add(String.valueOf(keysAndValues[i]), of(keysAndValues[i + 1]));
        }
        return o;
    }

    public static JsonArray arr(Collection<?> values) {
        JsonArray a = new JsonArray(values.size());
        for (Object v : values) {
            a.add(of(v));
        }
        return a;
    }

    public static JsonElement of(Object value) {
        if (value == null) {
            return JsonNull.INSTANCE;
        }
        if (value instanceof JsonElement e) {
            return e;
        }
        if (value instanceof String s) {
            return new JsonPrimitive(s);
        }
        if (value instanceof Boolean b) {
            return new JsonPrimitive(b);
        }
        if (value instanceof Number n) {
            return new JsonPrimitive(n);
        }
        if (value instanceof Character c) {
            return new JsonPrimitive(c);
        }
        if (value instanceof UUID u) {
            return new JsonPrimitive(u.toString());
        }
        if (value instanceof Enum<?> en) {
            return new JsonPrimitive(en.name().toLowerCase(Locale.ROOT));
        }
        if (value instanceof Map<?, ?> m) {
            JsonObject o = new JsonObject();
            m.forEach((k, v) -> o.add(String.valueOf(k), of(v)));
            return o;
        }
        if (value instanceof Collection<?> c) {
            return arr(c);
        }
        if (value instanceof int[] ints) {
            JsonArray a = new JsonArray(ints.length);
            for (int i : ints) {
                a.add(i);
            }
            return a;
        }
        if (value instanceof Object[] objs) {
            return arr(Arrays.asList(objs));
        }
        return new JsonPrimitive(String.valueOf(value));
    }

    public static byte[] bytes(JsonElement e) {
        return GSON.toJson(e).getBytes(StandardCharsets.UTF_8);
    }

    public static String string(JsonElement e) {
        return GSON.toJson(e);
    }

    /** Parses a request body; an empty body is an empty object. Throws {@link ApiException} 400 on bad input. */
    public static JsonObject parseObject(byte[] body) {
        String s = new String(body, StandardCharsets.UTF_8).trim();
        if (s.isEmpty()) {
            return new JsonObject();
        }
        JsonElement e;
        try {
            e = JsonParser.parseString(s);
        } catch (JsonParseException | IllegalStateException ex) {
            throw new ApiException(400, "invalid json");
        }
        if (!e.isJsonObject()) {
            throw new ApiException(400, "body must be an object");
        }
        return e.getAsJsonObject();
    }

    public static JsonObject ok() {
        return obj("ok", true);
    }

    public static JsonObject refused(String message) {
        return obj("ok", false, "message", message);
    }
}
