package dev.penguteams.core.util;

import dev.penguteams.core.math.Bits;
import net.minecraft.util.StringRepresentable;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * String helpers: id normalisation, number formatting, formatting-code handling.
 */
public final class StringUtils {
    public static final String ALLOWED_TEXT_CHARS = " .-_!@#$%^&*()+=\\/,<>?'\"[]{}|;:`~";

    public static final int FLAG_ID_ALLOW_EMPTY = 1;
    public static final int FLAG_ID_FIX = 2;
    public static final int FLAG_ID_ONLY_LOWERCASE = 4;
    public static final int FLAG_ID_ONLY_UNDERLINE = 8;

    private static final ThreadLocal<DecimalFormat> FMT_00 = ThreadLocal.withInitial(() -> roundingDown("#0.00"));


    private StringUtils() {
    }

    private static DecimalFormat roundingDown(String pattern) {
        DecimalFormat f = new DecimalFormat(pattern);
        f.setRoundingMode(RoundingMode.DOWN);
        return f;
    }

    public static String getRawID(Object o) {
        if (o instanceof StringRepresentable s) {
            return s.getSerializedName();
        } else if (o instanceof Enum<?> e) {
            return e.name();
        }
        return String.valueOf(o);
    }

    /**
     * Derives an id string from an object (serialized name, enum name or toString), validated or fixed
     * according to the {@code FLAG_ID_*} flags.
     */
    public static String getID(Object o, int flags) {
        String id = getRawID(o);
        if (flags == 0) {
            return id;
        }
        boolean fix = Bits.getFlag(flags, FLAG_ID_FIX);
        if (id.isEmpty() && !fix && !Bits.getFlag(flags, FLAG_ID_ALLOW_EMPTY)) {
            throw new IllegalArgumentException("Empty id");
        }
        if (Bits.getFlag(flags, FLAG_ID_ONLY_LOWERCASE) || Bits.getFlag(flags, FLAG_ID_ONLY_UNDERLINE)) {
            String lower = id.toLowerCase(Locale.ROOT);
            if (!fix && !lower.equals(id)) {
                throw new IllegalArgumentException("Id must be lower case: " + id);
            }
            id = lower;
        }
        if (Bits.getFlag(flags, FLAG_ID_ONLY_UNDERLINE)) {
            boolean periodOk = Bits.getFlag(flags, 16);
            StringBuilder sb = new StringBuilder(id.length());
            for (char c : id.toCharArray()) {
                if ((periodOk && c == '.') || isTextChar(c, true)) {
                    sb.append(c);
                } else if (fix) {
                    sb.append('_');
                } else {
                    throw new IllegalArgumentException("Invalid id character '" + c + "' in " + id);
                }
            }
            id = sb.toString();
        }
        return id;
    }

    public static boolean isASCIIChar(char c) {
        return c > 0 && c < 256;
    }

    public static boolean isTextChar(char c, boolean onlyAZ09) {
        if (!isASCIIChar(c)) {
            return false;
        }
        boolean alnum = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
        return alnum || (!onlyAZ09 && ALLOWED_TEXT_CHARS.indexOf(c) >= 0);
    }

    public static void replace(List<String> lines, String from, String to) {
        lines.replaceAll(s -> s == null || s.isEmpty() ? s : s.replace(from, to));
    }

    public static String replace(String s, char c, char with) {
        return s.replace(c, with);
    }

    /** Whole numbers with thousands separators, otherwise two decimal places (rounded down). */
    public static String formatDouble00(double v) {
        return v == (long) v ? String.format("%,d", (long) v) : FMT_00.get().format(v);
    }

    public static String formatDouble(double v) {
        return formatDouble(v, false);
    }

    /** With {@code fancy}, large values use K (≥10,000), M and B suffixes. */
    public static String formatDouble(double v, boolean fancy) {
        if (Double.isNaN(v)) return "NaN";
        if (v == Double.POSITIVE_INFINITY) return "+Inf";
        if (v == Double.NEGATIVE_INFINITY) return "-Inf";
        if (v == Long.MAX_VALUE) return "2^63-1";
        if (v == Long.MIN_VALUE) return "-2^63";
        if (v == 0D) return "0";
        if (fancy) {
            if (v >= 1_000_000_000D) return formatDouble00(v / 1_000_000_000D) + "B";
            if (v >= 1_000_000D) return formatDouble00(v / 1_000_000D) + "M";
            if (v >= 10_000D) return formatDouble00(v / 1_000D) + "K";
        }
        return formatDouble00(v);
    }

    /** "a:1 b:hello%20there c" → {a=1, b="hello there", c=""}. */
    public static Map<String, String> splitProperties(String s) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String part : s.split(" ")) {
            if (!part.isEmpty()) {
                String[] kv = part.split(":", 2);
                map.put(kv[0], kv.length == 2 ? kv[1].replace("%20", " ") : "");
            }
        }
        return map;
    }
}
