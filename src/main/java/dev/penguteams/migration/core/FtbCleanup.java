package dev.penguteams.migration.core;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Removes the FTB files after a successful migration: packs them into a backup zip next to the data (checked
 * by reading it back), then deletes them. Only paths inside the given root folders are touched; symbolic links
 * (and Windows junctions) are never followed or deleted. Files that cannot be deleted (e.g. locked on Windows) are
 * reported and left for the next start.
 * <p>
 * Plain Java (no Minecraft classes); see {@code tools/migrationtest}.
 */
public final class FtbCleanup {
    /** Mod ids that still use the FTB files while they are installed. */
    public static final List<String> FTB_MOD_IDS = List.of("ftbteams", "ftbchunks", "ftblibrary", "blueftbchunks");

    /** Config files of the replaced mods, in {@code config/}, {@code <world>/serverconfig/} and {@code local/}. */
    private static final Pattern CONFIG_FILE = Pattern.compile(
            "^(?:(?:ftbteams|ftbchunks|ftblibrary)-[A-Za-z0-9_.-]+\\.(?:snbt|toml)|blueftbchunks-[A-Za-z0-9_.-]+\\.(?:toml|snbt))$");

    /**
     * @param delete         {@code delete_ftb_files}
     * @param backup         {@code backup_before_delete}
     * @param loadedFtbMods  FTB mods installed in this game; nothing is deleted while one is
     * @param serverOnly     no client part runs in this game (dedicated server): the server part then also removes the
     *                       FTB client configs in {@code config/}
     */
    public record Options(boolean delete, boolean backup, List<String> loadedFtbMods, boolean serverOnly) {
        /** Copies only, as before; used by callers that do not want any deletion. */
        public static final Options KEEP = new Options(false, true, List.of(), false);

        public Options {
            loadedFtbMods = List.copyOf(loadedFtbMods);
        }
    }

    /** One FTB file or folder to remove; {@code root} is the folder it must stay inside (and whose zip gets it). */
    public record Candidate(Path root, Path path) {
    }

    private record Tree(Candidate candidate, List<Path> files, List<Path> dirs) {
    }

    private FtbCleanup() {
    }

    // ---------------------------------------------------------------- what belongs to the FTB mods

    /** FTB config files directly in {@code dir}, sorted by name. */
    static List<Path> configFiles(Path dir) {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return out;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path p : ds) {
                if (CONFIG_FILE.matcher(p.getFileName().toString()).matches() && !Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) {
                    out.add(p);
                }
            }
        } catch (IOException | UncheckedIOException ignored) {
            // nothing listed: nothing deleted
        }
        out.sort(Comparator.comparing(p -> p.getFileName().toString()));
        return out;
    }

    static void addIfExists(List<Candidate> out, Path root, Path path) {
        if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            out.add(new Candidate(root, path));
        }
    }

    // ---------------------------------------------------------------- removing

    /**
     * Backs up (if asked) and deletes the candidates. Nothing is deleted when a backup zip could not be written or
     * did not read back complete. Adds DELETED entries, notices and the files line to the report.
     *
     * @param zips root folder -> backup zip for the files under it
     */
    static void execute(List<Candidate> candidates, Map<Path, Path> zips, boolean backup, MigrationReport report) {
        List<Tree> trees = new ArrayList<>();
        for (Candidate c : candidates) {
            Tree t = scan(c, report);
            if (t != null) {
                trees.add(t);
            }
        }
        if (trees.isEmpty()) {
            return;
        }
        List<String> written = new ArrayList<>();
        if (backup) {
            Map<Path, List<Tree>> byRoot = new LinkedHashMap<>();
            for (Tree t : trees) {
                byRoot.computeIfAbsent(t.candidate().root(), k -> new ArrayList<>()).add(t);
            }
            List<Path> made = new ArrayList<>();
            for (Map.Entry<Path, List<Tree>> e : byRoot.entrySet()) {
                Path zip = unique(zips.get(e.getKey()));
                try {
                    int n = writeZip(zip, e.getKey(), e.getValue());
                    made.add(zip);
                    written.add(zip.toString());
                    report.notice("Backup of the FTB files deleted below: " + zip + " (" + n + (n == 1 ? " file)" : " files)"));
                } catch (IOException | UncheckedIOException ex) {
                    try {
                        Files.deleteIfExists(zip);
                    } catch (IOException ignored) {
                        // a broken zip stays behind; harmless
                    }
                    String msg = "The FTB files were kept: the backup " + zip + " could not be written or checked (" + ex
                            + "). Nothing was deleted; this is tried again on the next start.";
                    report.notice(msg);
                    report.setFilesLine(msg);
                    // the zips already made are complete and harmless, but describe nothing that was deleted
                    for (Path z : made) {
                        try {
                            Files.deleteIfExists(z);
                        } catch (IOException ignored) {
                            // left behind
                        }
                    }
                    return;
                }
            }
        }
        int failedTotal = 0;
        for (Tree t : trees) {
            List<String> errors = new ArrayList<>();
            int failed = deleteTree(t, errors);
            failedTotal += failed;
            Path p = t.candidate().path();
            int n = t.files().size();
            String size = n == 1 && t.dirs().isEmpty() ? "" : " (" + n + (n == 1 ? " file)" : " files)");
            if (failed == 0) {
                report.deleted(p + size);
            } else {
                report.notice("Could not delete " + failed + " of the files in " + p + " (in use?); they are deleted on the next start. First problem: "
                        + errors.get(0));
            }
        }
        StringBuilder line = new StringBuilder("The FTB files listed as DELETED were removed after the migration");
        if (backup) {
            line.append("; a copy is in ").append(String.join(" and ", written)).append('.');
        } else {
            line.append(" without a backup (backup_before_delete: false).");
        }
        if (failedTotal > 0) {
            line.append(" Some files could not be deleted; they are tried again on the next start.");
        }
        report.setFilesLine(line.toString());
    }

    /** Lists a candidate's files, or reports why it is left alone (link, outside its root, unreadable). */
    private static Tree scan(Candidate c, MigrationReport report) {
        Path root = c.root();
        Path p = c.path();
        try {
            if (!p.startsWith(root) || p.equals(root)) {
                report.notice("Left alone: " + p + " is not inside " + root);
                return null;
            }
            BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (a.isSymbolicLink() || a.isOther()) {
                report.notice("Left alone: " + p + " is a link; delete it yourself if it is no longer needed");
                return null;
            }
            if (!p.getParent().toRealPath().startsWith(root.toRealPath())) {
                report.notice("Left alone: " + p + " leads outside " + root + " through a link");
                return null;
            }
            if (!a.isDirectory()) {
                return new Tree(c, List.of(p), List.of());
            }
            List<Path> files = new ArrayList<>();
            List<Path> dirs = new ArrayList<>();
            try (Stream<Path> walk = Files.walk(p)) {
                for (Path e : (Iterable<Path>) walk::iterator) {
                    BasicFileAttributes ea = Files.readAttributes(e, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                    if (ea.isSymbolicLink() || ea.isOther()) {
                        report.notice("Left alone: " + p + " contains a link (" + e + "); delete the folder yourself if it is no longer needed");
                        return null;
                    }
                    if (ea.isDirectory()) {
                        dirs.add(e);
                    } else {
                        files.add(e);
                    }
                }
            }
            dirs.sort(Comparator.comparingInt(Path::getNameCount).reversed());
            return new Tree(c, files, dirs);
        } catch (NoSuchFileException ex) {
            return null;
        } catch (IOException | UncheckedIOException ex) {
            report.notice("Left alone: could not read " + p + ": " + ex);
            return null;
        }
    }

    /** Writes the zip, reads it back and compares every entry; returns the number of files. */
    private static int writeZip(Path zip, Path root, List<Tree> trees) throws IOException {
        Files.createDirectories(zip.getParent());
        Map<String, Long> expected = new LinkedHashMap<>();
        try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(zip, StandardOpenOption.CREATE_NEW));
             ZipOutputStream zos = new ZipOutputStream(out)) {
            zos.setLevel(Deflater.BEST_SPEED);
            for (Tree t : trees) {
                for (Path f : t.files()) {
                    String name = entryName(root, f);
                    if (expected.containsKey(name)) {
                        continue;
                    }
                    ZipEntry entry = new ZipEntry(name);
                    entry.setLastModifiedTime(Files.getLastModifiedTime(f, LinkOption.NOFOLLOW_LINKS));
                    zos.putNextEntry(entry);
                    long n = Files.copy(f, zos);
                    zos.closeEntry();
                    expected.put(name, n);
                }
            }
        }
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            if (zf.size() != expected.size()) {
                throw new IOException("the zip holds " + zf.size() + " entries instead of " + expected.size());
            }
            for (Map.Entry<String, Long> e : expected.entrySet()) {
                ZipEntry entry = zf.getEntry(e.getKey());
                if (entry == null || entry.getSize() != e.getValue()) {
                    throw new IOException("entry " + e.getKey() + " is missing or incomplete");
                }
            }
        }
        return expected.size();
    }

    private static String entryName(Path root, Path file) {
        StringBuilder sb = new StringBuilder();
        for (Path part : root.relativize(file)) {
            if (!sb.isEmpty()) {
                sb.append('/');
            }
            sb.append(part);
        }
        return sb.toString();
    }

    private static Path unique(Path zip) {
        if (Files.notExists(zip, LinkOption.NOFOLLOW_LINKS)) {
            return zip;
        }
        String name = zip.getFileName().toString();
        String base = name.endsWith(".zip") ? name.substring(0, name.length() - 4) : name;
        for (int i = 2; ; i++) {
            Path p = zip.resolveSibling(base + "-" + i + ".zip");
            if (Files.notExists(p, LinkOption.NOFOLLOW_LINKS)) {
                return p;
            }
        }
    }

    /** Deletes files, then folders deepest first; returns how many could not be deleted. */
    private static int deleteTree(Tree t, List<String> errors) {
        int failed = 0;
        for (Path f : t.files()) {
            if (!delete(f, errors)) {
                failed++;
            }
        }
        for (Path d : t.dirs()) {
            try {
                Files.deleteIfExists(d);
            } catch (DirectoryNotEmptyException ex) {
                if (failed == 0) {
                    // something new appeared in the folder since it was listed: keep it
                    errors.add(d + " is not empty");
                    failed++;
                }
            } catch (IOException ex) {
                errors.add(ex.toString());
                failed++;
            }
        }
        return failed;
    }

    private static boolean delete(Path p, List<String> errors) {
        try {
            Files.deleteIfExists(p);
            return true;
        } catch (AccessDeniedException ex) {
            // Windows refuses to delete read-only files; clear the flag and try once more
            try {
                Files.setAttribute(p, "dos:readonly", false, LinkOption.NOFOLLOW_LINKS);
                Files.deleteIfExists(p);
                return true;
            } catch (IOException | UnsupportedOperationException | IllegalArgumentException | SecurityException ex2) {
                errors.add(ex.toString());
                return false;
            }
        } catch (IOException | SecurityException ex) {
            errors.add(ex.toString());
            return false;
        }
    }
}
