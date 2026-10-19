package dev.penguteams.core.snbt;

import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.EndTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.Arrays;
import java.util.List;

/**
 * Recursive-descent reader for SNBT. Lenient about separators: entries may be separated
 * by commas, newlines or nothing, keys may use ':' or '=', and lines starting with '#' or '//' are comments.
 */
final class SNBTParser {
    /** Literal booleans are tracked so the compound remembers to write them back as true/false. */
    private static final Object TRUE_MARK = new Object();
    private static final Object FALSE_MARK = new Object();

    private final String text;
    private int pos;

    private SNBTParser(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            String trimmed = line.trim();
            if (!(trimmed.startsWith("#") || trimmed.startsWith("//"))) {
                sb.append(line);
            }
            sb.append('\n');
        }
        text = sb.toString();
        if (text.length() < 2) {
            throw new SNBTSyntaxException("Input is too short to contain an SNBT compound");
        }
    }

    static SNBTCompoundTag read(List<String> lines) {
        SNBTParser p = new SNBTParser(lines);
        char first = p.nextNonSpace();
        if (first != '{') {
            throw new SNBTSyntaxException("Expected '{' at the start of the document, found '" + first + "' @ " + p.where(p.pos - 1));
        }
        return p.readCompound();
    }

    private String where(int at) {
        if (at >= text.length()) {
            return "EOF";
        }
        int row = 1;
        int col = 1;
        for (int i = 0; i < at; i++) {
            if (text.charAt(i) == '\n') {
                row++;
                col = 1;
            } else {
                col++;
            }
        }
        return row + ":" + col;
    }

    private char next() {
        if (pos >= text.length()) {
            throw new SNBTEOFException();
        }
        return text.charAt(pos++);
    }

    private char nextNonSpace() {
        char c;
        do {
            c = next();
        } while (c <= ' ');
        return c;
    }

    private Object readValue(char first) {
        switch (first) {
            case '{':
                return readCompound();
            case '[':
                return readCollection();
            case '"':
            case '\'':
                return StringTag.valueOf(readQuoted(first));
            default:
                break;
        }
        String word = readWord(first);
        switch (word) {
            case "true":
                return TRUE_MARK;
            case "false":
                return FALSE_MARK;
            case "null":
            case "end":
            case "END":
                return EndTag.INSTANCE;
            default:
                break;
        }
        Tag special = specialNumber(word);
        if (special != null) {
            return special;
        }
        return switch (SNBTUtils.getNumberType(word)) {
            case Tag.TAG_BYTE -> ByteTag.valueOf(Byte.parseByte(trimLast(word)));
            case Tag.TAG_SHORT -> ShortTag.valueOf(Short.parseShort(trimLast(word)));
            case Tag.TAG_INT -> IntTag.valueOf(Integer.parseInt(word));
            case Tag.TAG_LONG -> LongTag.valueOf(Long.parseLong(trimLast(word)));
            case Tag.TAG_FLOAT -> FloatTag.valueOf(Float.parseFloat(trimLast(word)));
            case Tag.TAG_DOUBLE -> DoubleTag.valueOf(Double.parseDouble(trimLast(word)));
            case -Tag.TAG_DOUBLE -> DoubleTag.valueOf(Double.parseDouble(word));
            default -> StringTag.valueOf(word);
        };
    }

    private static String trimLast(String s) {
        return s.substring(0, s.length() - 1);
    }

    private static Tag specialNumber(String w) {
        boolean isFloat = w.endsWith("f");
        String core = (w.endsWith("f") || w.endsWith("d")) ? trimLast(w) : w;
        if (core.startsWith("+")) {
            core = core.substring(1);
            if (core.startsWith("-") || core.equals("NaN")) {
                return null;
            }
        }
        double v;
        switch (core) {
            case "Infinity", "∞" -> v = Double.POSITIVE_INFINITY;
            case "-Infinity", "-∞" -> v = Double.NEGATIVE_INFINITY;
            case "NaN" -> v = Double.NaN;
            default -> {
                return null;
            }
        }
        return isFloat ? FloatTag.valueOf((float) v) : DoubleTag.valueOf(v);
    }

    private static Tag toTag(Object value) {
        if (value == TRUE_MARK) {
            return ByteTag.valueOf(true);
        } else if (value == FALSE_MARK) {
            return ByteTag.valueOf(false);
        }
        return (Tag) value;
    }

    private SNBTCompoundTag readCompound() {
        SNBTCompoundTag tag = new SNBTCompoundTag();
        while (true) {
            char c = nextNonSpace();
            if (c == '}') {
                return tag;
            }
            if (c == ',') {
                continue;
            }
            String key = (c == '"' || c == '\'') ? readQuoted(c) : readWord(c);
            char sep = nextNonSpace();
            if (sep != ':' && sep != '=') {
                throw new SNBTSyntaxException("Expected ':' after key '" + key + "', found '" + sep + "' @ " + where(pos - 1));
            }
            Object value = readValue(nextNonSpace());
            if (value == TRUE_MARK) {
                tag.getOrCreateProperties(key).valueType = SNBTTagProperties.BOOL_TRUE;
            } else if (value == FALSE_MARK) {
                tag.getOrCreateProperties(key).valueType = SNBTTagProperties.BOOL_FALSE;
            }
            tag.put(key, toTag(value));
        }
    }

    private CollectionTag<?> readCollection() {
        int start = pos;
        char a = nextNonSpace();
        char b = nextNonSpace();
        if (b == ';') {
            char t = Character.toLowerCase(a);
            if (t == 'i' || t == 'l' || t == 'b') {
                return readArray(t, start);
            }
        }
        pos = start;
        return readList();
    }

    private ListTag readList() {
        ListTag list = new ListTag();
        while (true) {
            int at = pos;
            char c = nextNonSpace();
            if (c == ']') {
                return list;
            }
            if (c == ',') {
                continue;
            }
            Tag t = toTag(readValue(c));
            if (!list.addTag(list.size(), t)) {
                throw new SNBTSyntaxException("List element '" + t + "' @ " + where(at) + " does not match the type of the earlier elements");
            }
        }
    }

    private CollectionTag<?> readArray(char type, int start) {
        long[] values = new long[16];
        int n = 0;
        while (true) {
            char c = nextNonSpace();
            if (c == ']') {
                break;
            }
            if (c == ',') {
                continue;
            }
            Tag t = toTag(readValue(c));
            if (!(t instanceof NumericTag num)) {
                throw new SNBTSyntaxException("Array element '" + t + "' @ " + where(pos - 1) + " is not a number");
            }
            if (n == values.length) {
                values = Arrays.copyOf(values, n * 2);
            }
            values[n++] = type == 'l' ? num.getAsLong() : num.getAsInt();
        }
        switch (type) {
            case 'i': {
                int[] out = new int[n];
                for (int i = 0; i < n; i++) out[i] = (int) values[i];
                return new IntArrayTag(out);
            }
            case 'l':
                return new LongArrayTag(Arrays.copyOf(values, n));
            case 'b': {
                byte[] out = new byte[n];
                for (int i = 0; i < n; i++) out[i] = (byte) values[i];
                return new ByteArrayTag(out);
            }
            default:
                throw new SNBTSyntaxException("Unknown array type '" + type + "' @ " + where(start));
        }
    }

    private String readWord(char first) {
        StringBuilder sb = new StringBuilder().append(first);
        while (pos < text.length() && SNBTUtils.isSimpleCharacter(text.charAt(pos))) {
            sb.append(text.charAt(pos++));
        }
        if (pos >= text.length()) {
            throw new SNBTEOFException();
        }
        return sb.toString();
    }

    private String readQuoted(char quote) {
        StringBuilder sb = new StringBuilder();
        while (true) {
            char c = next();
            if (c == '\n') {
                throw new SNBTSyntaxException("String opened with " + quote + " is not closed before the end of the line @ " + where(pos - 1));
            }
            if (c == '\\') {
                char code = next();
                char raw = SNBTUtils.unescape(code);
                if (raw != 0) {
                    sb.append(raw);
                } else if (code == '\'') {
                    sb.append('\'');
                }
            } else if (c == quote) {
                return sb.toString();
            } else {
                sb.append(c);
            }
        }
    }
}
