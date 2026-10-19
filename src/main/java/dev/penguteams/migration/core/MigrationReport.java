package dev.penguteams.migration.core;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What one migration run did, line by line. Plain Java. */
public final class MigrationReport {
    public enum Kind {
        COPIED, SKIPPED, DELETED, NOTICE, ERROR
    }

    public record Entry(Kind kind, String text) {
        @Override
        public String toString() {
            return "[" + kind + "] " + text;
        }
    }

    private final String title;
    private final String hint;
    private final List<Entry> entries = new ArrayList<>();
    private String filesLine = "The FTB files were kept.";

    /** @param hint how to run the migration again, written into the marker file */
    public MigrationReport(String title, String hint) {
        this.title = title;
        this.hint = hint;
    }

    public void copied(String text) {
        entries.add(new Entry(Kind.COPIED, text));
    }

    public void skipped(String text) {
        entries.add(new Entry(Kind.SKIPPED, text));
    }

    /** An FTB file or folder removed after the migration. */
    public void deleted(String text) {
        entries.add(new Entry(Kind.DELETED, text));
    }

    public void notice(String text) {
        entries.add(new Entry(Kind.NOTICE, text));
    }

    public void error(String text) {
        entries.add(new Entry(Kind.ERROR, text));
    }

    /** One sentence on what happened to the FTB files (kept, deleted, where the backup is). */
    public String filesLine() {
        return filesLine;
    }

    public void setFilesLine(String filesLine) {
        this.filesLine = filesLine;
    }

    public String title() {
        return title;
    }

    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    public long count(Kind kind) {
        return entries.stream().filter(e -> e.kind() == kind).count();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** Text of the marker file. */
    public String toText() {
        StringBuilder sb = new StringBuilder();
        sb.append(title).append('\n');
        sb.append("Date: ").append(ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)).append('\n');
        sb.append("Copied: ").append(count(Kind.COPIED)).append(", skipped: ").append(count(Kind.SKIPPED))
                .append(", deleted: ").append(count(Kind.DELETED)).append(", errors: ").append(count(Kind.ERROR)).append('\n');
        sb.append(filesLine).append('\n').append(hint).append("\n\n");
        for (Entry e : entries) {
            sb.append(e).append('\n');
        }
        return sb.toString();
    }

    /** Text appended to an existing marker by a later run that only removed FTB files. */
    public String toSectionText() {
        StringBuilder sb = new StringBuilder();
        sb.append("\n--- ").append(title).append(", ")
                .append(ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)).append(" ---\n");
        sb.append(filesLine).append('\n');
        for (Entry e : entries) {
            sb.append(e).append('\n');
        }
        return sb.toString();
    }
}
