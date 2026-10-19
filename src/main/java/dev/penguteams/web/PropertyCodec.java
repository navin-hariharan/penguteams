package dev.penguteams.web;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.teams.api.property.BooleanProperty;
import dev.penguteams.teams.api.property.ColorProperty;
import dev.penguteams.teams.api.property.DoubleProperty;
import dev.penguteams.teams.api.property.EnumProperty;
import dev.penguteams.teams.api.property.IntProperty;
import dev.penguteams.teams.api.property.PrivacyMode;
import dev.penguteams.teams.api.property.PrivacyProperty;
import dev.penguteams.teams.api.property.StringListProperty;
import dev.penguteams.teams.api.property.StringProperty;
import dev.penguteams.teams.api.property.StringSetProperty;
import dev.penguteams.teams.api.property.TeamProperty;
import dev.penguteams.web.server.Json;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Converts team property values to and from JSON. Incoming values are type-checked, range-checked and then
 * parsed with the property's own {@code fromString}, i.e. the same validation the {@code /penguteams team settings}
 * command applies (patterns such as the 3-character minimum of display names included).
 */
final class PropertyCodec {
    private PropertyCodec() {
    }

    /** The panel's type name, or null for property types the panel can't edit (shown read-only as text). */
    static String typeOf(TeamProperty<?> p) {
        if (p instanceof BooleanProperty) {
            return "boolean";
        } else if (p instanceof IntProperty) {
            return "int";
        } else if (p instanceof DoubleProperty) {
            return "double";
        } else if (p instanceof ColorProperty) {
            return "color";
        } else if (p instanceof PrivacyProperty) {
            return "privacy_mode";
        } else if (p instanceof EnumProperty) {
            return "enum";
        } else if (p instanceof StringListProperty) {
            return "string_list";
        } else if (p instanceof StringSetProperty) {
            return "string_set";
        } else if (p instanceof StringProperty) {
            return "string";
        }
        return null;
    }

    static <T> JsonObject describe(TeamProperty<T> p, T value, boolean canEdit) {
        String type = typeOf(p);
        JsonObject o = Json.obj("id", p.getId().toString(), "type", type == null ? "string" : type,
                "value", toJson(p, value), "default", toJson(p, p.getDefaultValue()),
                "editable", canEdit && type != null && p.isPlayerEditable());
        if (p instanceof IntProperty ip) {
            if (ip.minValue != Integer.MIN_VALUE) {
                o.addProperty("min", ip.minValue);
            }
            if (ip.maxValue != Integer.MAX_VALUE) {
                o.addProperty("max", ip.maxValue);
            }
        } else if (p instanceof DoubleProperty dp) {
            if (Double.isFinite(dp.minValue) && dp.minValue > -Double.MAX_VALUE) {
                o.addProperty("min", dp.minValue);
            }
            if (Double.isFinite(dp.maxValue) && dp.maxValue < Double.MAX_VALUE) {
                o.addProperty("max", dp.maxValue);
            }
        } else if (p instanceof EnumProperty ep) {
            o.add("options", Json.arr(ep.getValues()));
        } else if (p instanceof PrivacyProperty) {
            List<String> names = new ArrayList<>();
            for (PrivacyMode m : PrivacyMode.VALUES) {
                names.add(m.getSerializedName());
            }
            o.add("options", Json.arr(names));
        }
        return o;
    }

    static <T> JsonElement toJson(TeamProperty<T> p, T value) {
        if (value instanceof Boolean || value instanceof Number) {
            return Json.of(value);
        }
        if (value instanceof Color4I c) {
            return new JsonPrimitive(hex(c));
        }
        if (value instanceof PrivacyMode m) {
            return new JsonPrimitive(m.getSerializedName());
        }
        if (value instanceof Collection<?> coll) {
            return Json.arr(coll);
        }
        if (value instanceof String s) {
            return new JsonPrimitive(s);
        }
        return new JsonPrimitive(p.toString(value));
    }

    static String hex(Color4I c) {
        return String.format("#%06x", c.rgb() & 0xFFFFFF);
    }

    /** Parses a JSON value for the property; empty when the value is invalid. */
    @SuppressWarnings("unchecked")
    static <T> Optional<T> parse(TeamProperty<T> p, JsonElement e) {
        if (e == null || e.isJsonNull()) {
            return Optional.empty();
        }
        if (p instanceof BooleanProperty) {
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) {
                return Optional.empty();
            }
            return Optional.of((T) (Object) e.getAsBoolean());
        }
        if (p instanceof IntProperty ip) {
            if (!isNumber(e)) {
                return Optional.empty();
            }
            double d = e.getAsDouble();
            if (d != Math.rint(d) || d < ip.minValue || d > ip.maxValue) {
                return Optional.empty();
            }
            return (Optional<T>) (Optional<?>) ip.fromString(Integer.toString((int) d));
        }
        if (p instanceof DoubleProperty dp) {
            if (!isNumber(e)) {
                return Optional.empty();
            }
            double d = e.getAsDouble();
            if (!Double.isFinite(d) || d < dp.minValue || d > dp.maxValue) {
                return Optional.empty();
            }
            return (Optional<T>) (Optional<?>) dp.fromString(Double.toString(d));
        }
        if (p instanceof StringListProperty || p instanceof StringSetProperty) {
            if (!e.isJsonArray()) {
                return Optional.empty();
            }
            List<String> parts = new ArrayList<>();
            for (JsonElement x : e.getAsJsonArray()) {
                if (!x.isJsonPrimitive() || !x.getAsJsonPrimitive().isString()) {
                    return Optional.empty();
                }
                String s = x.getAsString().trim();
                if (s.indexOf('\t') >= 0 || s.indexOf('\n') >= 0) {
                    return Optional.empty();
                }
                if (!s.isEmpty()) {
                    parts.add(s);
                }
            }
            return p.fromString("[" + String.join("\t", parts) + "]");
        }
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) {
            return Optional.empty();
        }
        String s = e.getAsString();
        if (p instanceof ColorProperty && !s.matches("#[0-9a-fA-F]{6}")) {
            return Optional.empty();
        }
        if (p instanceof EnumProperty ep && !ep.getValues().contains(s)) {
            return Optional.empty();
        }
        if (p instanceof StringProperty) {
            s = s.strip();
            if (s.length() > 1000 || s.indexOf('\n') >= 0 && p.getId().getPath().equals("display_name")) {
                return Optional.empty();
            }
        }
        return p.fromString(s);
    }

    private static boolean isNumber(JsonElement e) {
        return e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber();
    }
}
