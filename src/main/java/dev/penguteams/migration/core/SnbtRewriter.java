package dev.penguteams.migration.core;

import java.util.function.UnaryOperator;

/**
 * Renames compound keys and string values inside an SNBT document without parsing it into tags, so
 * comments, layout and every untouched value survive byte for byte. Plain Java (no Minecraft classes).
 * <p>
 * Understands the dialect the FTB mods and Pengu's Teams both write: one entry per line or comma separated,
 * {@code :} or {@code =} after a key, {@code "..."} / {@code '...'} strings that never span lines, and
 * whole-line {@code #} / {@code //} comments.
 */
public final class SnbtRewriter {
    private SnbtRewriter() {
    }

    /** Result of a rewrite: the new text and how many keys / values were changed. */
    public record Result(String text, int changes) {
    }

    /**
     * @param keys   maps a compound key (unquoted content); return the argument unchanged to keep it
     * @param values maps a quoted string value that is not a key; return the argument unchanged to keep it
     */
    public static Result rewrite(String text, UnaryOperator<String> keys, UnaryOperator<String> values) {
        StringBuilder out = new StringBuilder(text.length() + 64);
        int changes = 0;
        int lineStart = 0;
        while (lineStart <= text.length()) {
            int nl = text.indexOf('\n', lineStart);
            int lineEnd = nl < 0 ? text.length() : nl;
            String line = text.substring(lineStart, lineEnd);
            String trimmed = line.trim();
            if (trimmed.startsWith("#") || trimmed.startsWith("//")) {
                out.append(line);
            } else {
                changes += rewriteLine(line, keys, values, out);
            }
            if (nl < 0) {
                break;
            }
            out.append('\n');
            lineStart = nl + 1;
        }
        return new Result(out.toString(), changes);
    }

    private static int rewriteLine(String line, UnaryOperator<String> keys, UnaryOperator<String> values, StringBuilder out) {
        int changes = 0;
        int i = 0;
        int n = line.length();
        while (i < n) {
            char c = line.charAt(i);
            if (c == '"' || c == '\'') {
                int end = findStringEnd(line, i);
                if (end < 0) {
                    // unterminated string: leave the rest of the line alone
                    out.append(line, i, n);
                    return changes;
                }
                String raw = line.substring(i, end + 1);
                String content = unescape(line.substring(i + 1, end));
                boolean isKey = followedBySeparator(line, end + 1);
                String mapped = isKey ? keys.apply(content) : values.apply(content);
                if (mapped.equals(content)) {
                    out.append(raw);
                } else {
                    out.append(quote(mapped, c));
                    changes++;
                }
                i = end + 1;
            } else if (isSimpleCharacter(c)) {
                int end = i;
                while (end < n && isSimpleCharacter(line.charAt(end))) {
                    end++;
                }
                String word = line.substring(i, end);
                if (followedBySeparator(line, end)) {
                    String mapped = keys.apply(word);
                    if (mapped.equals(word)) {
                        out.append(word);
                    } else {
                        out.append(isSimpleString(mapped) ? mapped : quote(mapped, '"'));
                        changes++;
                    }
                } else {
                    out.append(word);
                }
                i = end;
            } else {
                out.append(c);
                i++;
            }
        }
        return changes;
    }

    /** Index of the closing quote of the string starting at {@code start}, or -1. */
    private static int findStringEnd(String line, int start) {
        char q = line.charAt(start);
        for (int i = start + 1; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\') {
                i++;
            } else if (c == q) {
                return i;
            }
        }
        return -1;
    }

    private static boolean followedBySeparator(String line, int from) {
        for (int i = from; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == ' ' || c == '\t') {
                continue;
            }
            return c == ':' || c == '=';
        }
        return false;
    }

    private static String unescape(String s) {
        if (s.indexOf('\\') < 0) {
            return s;
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char e = s.charAt(++i);
                switch (e) {
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case 'r' -> sb.append('\r');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case '0' -> sb.append('\0');
                    default -> sb.append(e);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    static String quote(String s, char q) {
        StringBuilder sb = new StringBuilder(s.length() + 2).append(q);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\t' -> sb.append("\\t");
                case '\r' -> sb.append("\\r");
                default -> {
                    if (c == q) {
                        sb.append('\\');
                    }
                    sb.append(c);
                }
            }
        }
        return sb.append(q).toString();
    }

    /** Same character class the SNBT reader accepts in bare keys and words. */
    static boolean isSimpleCharacter(char c) {
        return Character.isLetterOrDigit(c) || Character.isAlphabetic(c) || c == '.' || c == '_' || c == '-' || c == '+' || c == '∞';
    }

    static boolean isSimpleString(String s) {
        if (s.isEmpty()) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (!isSimpleCharacter(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
