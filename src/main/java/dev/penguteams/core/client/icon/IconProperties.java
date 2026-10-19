package dev.penguteams.core.client.icon;

import dev.penguteams.core.icon.Color4I;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/** Key/value options parsed from an icon string, e.g. {@code "minecraft:item/apple; padding=2; tint=#FF0000"}. */
public class IconProperties {
    private final Map<String, String> values = new LinkedHashMap<>();

    public void set(String key, String value) {
        values.put(key, value);
    }

    public boolean has(String key) {
        return values.containsKey(key);
    }

    public String getString(String key, String def) {
        return values.getOrDefault(key, def);
    }

    public int getInt(String key, int def, int min, int max) {
        String s = values.get(key);
        if (s == null) {
            return def;
        }
        try {
            return Mth.clamp(Integer.parseInt(s.trim()), min, max);
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    public int getInt(String key, int def) {
        return getInt(key, def, Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    public double getDouble(String key, double def, double min, double max) {
        String s = values.get(key);
        if (s == null) {
            return def;
        }
        try {
            return Mth.clamp(Double.parseDouble(s.trim()), min, max);
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    public double getDouble(String key, double def) {
        return getDouble(key, def, -Double.MAX_VALUE, Double.MAX_VALUE);
    }

    /** "1" and "true" are true; anything else present is false. */
    public boolean getBoolean(String key, boolean def) {
        String s = values.get(key);
        return s == null ? def : s.equals("1") || s.equalsIgnoreCase("true");
    }

    @Nullable
    public Color4I getColor(String key) {
        String s = values.get(key);
        return s == null ? null : Color4I.fromString(s);
    }
}
