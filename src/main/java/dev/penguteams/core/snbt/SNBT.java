package dev.penguteams.core.snbt;

import dev.penguteams.PenguTeams;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.EndTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Entry point for reading and writing SNBT text.
 * <p>
 * Output format: tab-indented, one {@code key: value} per line with no commas between entries,
 * comments as {@code # ...} lines above their key (blank line before all but the first),
 * {@code { }} / {@code [ ]} for empty containers and compact {@code [x]} for single-element lists.
 */
public final class SNBT {
    private static boolean sortKeys = false;

    private SNBT() {
    }

    public static SNBTCompoundTag readLines(List<String> lines) {
        return SNBTParser.read(lines);
    }

    /** Reads a file, propagating I/O and syntax errors. */
    public static SNBTCompoundTag tryRead(Path path) throws IOException {
        return readLines(Files.readAllLines(path, StandardCharsets.UTF_8));
    }

    /** Writes a file (creating parent folders), propagating I/O errors. */
    public static void tryWrite(Path path, CompoundTag tag) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null && Files.notExists(parent)) {
            Files.createDirectories(parent);
        }
        Files.write(path, writeLines(tag), StandardCharsets.UTF_8);
    }

    /**
     * Reads a file, returning null (and logging) when it is missing, unreadable or malformed.
     */
    @Nullable
    public static SNBTCompoundTag read(Path path) {
        if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
            return null;
        }
        try {
            return tryRead(path);
        } catch (SNBTSyntaxException ex) {
            PenguTeams.LOGGER.error("Could not parse SNBT file {}: {}", path, ex.getMessage());
        } catch (Exception ex) {
            PenguTeams.LOGGER.error("Could not read SNBT file {}", path, ex);
        }
        keepBrokenCopy(path);
        return null;
    }

    /**
     * Callers treat an unreadable file like a missing one and write a fresh file over it later, which would lose
     * whatever was in it (claims, team members, settings). Keep a copy next to it so it can be fixed by hand.
     */
    public static void keepBrokenCopy(Path path) {
        try {
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Path copy = path.resolveSibling(path.getFileName() + ".broken-" + stamp);
            Files.copy(path, copy, StandardCopyOption.REPLACE_EXISTING);
            PenguTeams.LOGGER.error("Kept a copy of the unreadable file {} as {}; it will be replaced with fresh data", path, copy.getFileName());
        } catch (Exception ex) {
            PenguTeams.LOGGER.error("Could not keep a copy of the unreadable file {}: {}", path, ex.toString());
        }
    }

    /**
     * Writes a file atomically (temp file + move). Returns false on failure instead of throwing.
     */
    public static boolean write(Path path, CompoundTag tag) {
        try {
            Path abs = path.toAbsolutePath();
            Path parent = abs.getParent();
            if (Files.notExists(parent)) {
                Files.createDirectories(parent);
            }
            Path tmp = parent.resolve(abs.getFileName() + ".tmp");
            Files.write(tmp, writeLines(tag), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, abs, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, abs, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (Exception ex) {
            PenguTeams.LOGGER.error("Could not write SNBT file {}", path, ex);
            return false;
        }
    }

    public static List<String> writeLines(CompoundTag tag) {
        Out out = new Out();
        if (tag instanceof SNBTCompoundTag s) {
            String rootComment = s.getProperties("").comment;
            if (!rootComment.isEmpty()) {
                for (String line : rootComment.split("\n")) {
                    out.text("# ").text(line).newline();
                }
                out.newline();
            }
        }
        writeTag(out, tag);
        out.newline();
        return out.lines;
    }

    /** Single-string convenience (lines joined with '\n'). */
    public static String writeToString(CompoundTag tag) {
        return String.join("\n", writeLines(tag));
    }

    private static void writeTag(Out out, @Nullable Tag tag) {
        if (tag == null || tag instanceof EndTag) {
            out.text("null");
        } else if (tag instanceof CompoundTag compound) {
            writeCompound(out, compound);
        } else if (tag instanceof ByteArrayTag arr) {
            writeCollection(out, arr, "B;");
        } else if (tag instanceof IntArrayTag arr) {
            writeCollection(out, arr, "I;");
        } else if (tag instanceof LongArrayTag arr) {
            writeCollection(out, arr, "L;");
        } else if (tag instanceof CollectionTag<?> coll) {
            writeCollection(out, coll, "");
        } else if (tag instanceof StringTag) {
            out.text(SNBTUtils.quoteAndEscape(tag.getAsString()));
        } else {
            out.text(tag.toString());
        }
    }

    private static void writeCompound(Out out, CompoundTag compound) {
        if (compound.isEmpty()) {
            out.text("{ }");
            return;
        }
        SNBTCompoundTag snbt = compound instanceof SNBTCompoundTag s ? s : null;
        boolean selfSingle = snbt != null && snbt.singleLine;
        if (selfSingle) {
            out.singleLineDepth++;
        }
        boolean inline = out.singleLineDepth > 0;
        out.text("{");
        if (inline) {
            out.text(" ");
        } else {
            out.newline();
            out.indent++;
        }
        Collection<String> keys = sortKeys ? compound.getAllKeys().stream().sorted().toList() : new ArrayList<>(compound.getAllKeys());
        int i = 0;
        int count = keys.size();
        for (String key : keys) {
            i++;
            SNBTTagProperties props = snbt == null ? SNBTTagProperties.DEFAULT : snbt.getProperties(key);
            if (!props.comment.isEmpty()) {
                if (inline) {
                    throw new IllegalStateException("Comments cannot be written inside a single-line compound (key '" + key + "')");
                }
                if (i > 1) {
                    out.newline();
                }
                for (String line : props.comment.split("\n")) {
                    out.text("# ").text(line).newline();
                }
            }
            out.text(key.isEmpty() ? "\"\"" : SNBTUtils.handleEscape(key)).text(": ");
            if (props.valueType == SNBTTagProperties.BOOL_TRUE) {
                out.text("true");
            } else if (props.valueType == SNBTTagProperties.BOOL_FALSE) {
                out.text("false");
            } else {
                if (props.singleLine) out.singleLineDepth++;
                writeTag(out, compound.get(key));
                if (props.singleLine) out.singleLineDepth--;
            }
            if (inline) {
                out.text(i < count ? ", " : " ");
            } else {
                out.newline();
            }
        }
        if (!inline) {
            out.indent--;
        }
        out.text("}");
        if (selfSingle) {
            out.singleLineDepth--;
        }
    }

    private static void writeCollection(Out out, CollectionTag<?> coll, String prefix) {
        int size = coll.size();
        if (size == 0) {
            out.text("[").text(prefix).text(" ]");
            return;
        }
        if (size == 1) {
            out.text("[").text(prefix);
            writeTag(out, coll.get(0));
            out.text("]");
            return;
        }
        boolean inline = out.singleLineDepth > 0;
        out.text("[").text(prefix);
        if (inline) {
            out.text(" ");
        } else {
            out.newline();
            out.indent++;
        }
        for (int i = 0; i < size; i++) {
            writeTag(out, coll.get(i));
            if (inline) {
                out.text(i < size - 1 ? ", " : " ");
            } else {
                out.newline();
            }
        }
        if (!inline) {
            out.indent--;
        }
        out.text("]");
    }

    /** Line accumulator with tab indentation applied when a line is finished. */
    private static final class Out {
        final List<String> lines = new ArrayList<>();
        final StringBuilder current = new StringBuilder();
        int indent = 0;
        int singleLineDepth = 0;

        Out text(String s) {
            current.append(s);
            return this;
        }

        void newline() {
            lines.add("\t".repeat(indent) + current);
            current.setLength(0);
        }
    }
}
