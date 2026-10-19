package dev.penguteams.core.snbt;

import net.minecraft.nbt.Tag;

import java.util.function.BooleanSupplier;

/**
 * Small helpers shared by the SNBT reader and writer.
 */
public final class SNBTUtils {
    public static final BooleanSupplier ALWAYS_TRUE = () -> true;

    private static final char[] ESCAPE_OUT = new char[128];
    private static final char[] ESCAPE_IN = new char[128];

    static {
        put('"', '"');
        put('\\', '\\');
        put('\t', 't');
        put('\b', 'b');
        put('\n', 'n');
        put('\r', 'r');
        put('\f', 'f');
    }

    private static void put(char raw, char code) {
        ESCAPE_OUT[raw] = code;
        ESCAPE_IN[code] = raw;
    }

    private SNBTUtils() {
    }

    /**
     * Characters that may appear in an unquoted key or word value.
     */
    public static boolean isSimpleCharacter(char c) {
        return Character.isLetterOrDigit(c) || Character.isAlphabetic(c) || c == '.' || c == '_' || c == '-' || c == '+' || c == '∞';
    }

    public static boolean isSimpleString(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (!isSimpleCharacter(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /** Quote the string only if it contains characters that cannot be written bare. */
    public static String handleEscape(String s) {
        return isSimpleString(s) ? s : quoteAndEscape(s);
    }

    public static String quoteAndEscape(String s) {
        StringBuilder out = new StringBuilder(s.length() + 2).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 128 && ESCAPE_OUT[c] != 0) {
                out.append('\\').append(ESCAPE_OUT[c]);
            } else {
                out.append(c);
            }
        }
        return out.append('"').toString();
    }

    /** Returns the raw character for an escape code (the char after a backslash), or 0 if unknown. */
    static char unescape(char code) {
        return code < 128 ? ESCAPE_IN[code] : 0;
    }

    /**
     * Classifies a bare word: returns a {@link Tag} type id for numeric literals with a suffix,
     * {@link Tag#TAG_INT} for plain integers, {@code -Tag.TAG_DOUBLE} for plain decimals and
     * {@link Tag#TAG_STRING} for anything else.
     */
    public static int getNumberType(String s) {
        if (s.isEmpty()) {
            return Tag.TAG_STRING;
        }
        char last = Character.toLowerCase(s.charAt(s.length() - 1));
        if (Character.isDigit(last) && isInt(s)) {
            return Tag.TAG_INT;
        }
        String body = s.substring(0, s.length() - 1);
        switch (last) {
            case 'b':
                if (isInt(body)) return Tag.TAG_BYTE;
                break;
            case 's':
                if (isInt(body)) return Tag.TAG_SHORT;
                break;
            case 'l':
                if (isLong(body)) return Tag.TAG_LONG;
                break;
            case 'f':
                if (isDecimal(body)) return Tag.TAG_FLOAT;
                break;
            case 'd':
                if (isDecimal(body)) return Tag.TAG_DOUBLE;
                break;
            default:
                break;
        }
        return isDecimal(s) ? -Tag.TAG_DOUBLE : Tag.TAG_STRING;
    }

    private static boolean isInt(String s) {
        if (s.isEmpty()) return false;
        try {
            Integer.parseInt(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean isLong(String s) {
        if (s.isEmpty()) return false;
        try {
            Long.parseLong(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean isDecimal(String s) {
        if (s.isEmpty()) return false;
        // reject things Java accepts but SNBT shouldn't treat as numbers (hex floats, "Infinity", trailing type letters)
        char c0 = s.charAt(0);
        if (!(Character.isDigit(c0) || c0 == '-' || c0 == '+' || c0 == '.')) return false;
        char cl = Character.toLowerCase(s.charAt(s.length() - 1));
        if (!(Character.isDigit(cl) || cl == '.')) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = Character.toLowerCase(s.charAt(i));
            if (!(Character.isDigit(c) || c == '-' || c == '+' || c == '.' || c == 'e')) return false;
        }
        try {
            Double.parseDouble(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
