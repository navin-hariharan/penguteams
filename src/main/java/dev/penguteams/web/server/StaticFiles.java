package dev.penguteams.web.server;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Serves the single page app. Files come from a loader (the classpath folder {@code /web/} in the mod, a
 * directory in tests). Paths are normalised and anything containing {@code ..}, backslashes or hidden
 * segments is refused, so nothing outside the web root can be read.
 */
public final class StaticFiles {
    private static final Map<String, String> TYPES = Map.ofEntries(
            Map.entry("html", "text/html; charset=utf-8"),
            Map.entry("js", "text/javascript; charset=utf-8"),
            Map.entry("mjs", "text/javascript; charset=utf-8"),
            Map.entry("css", "text/css; charset=utf-8"),
            Map.entry("json", "application/json; charset=utf-8"),
            Map.entry("svg", "image/svg+xml"),
            Map.entry("png", "image/png"),
            Map.entry("ico", "image/x-icon"),
            Map.entry("webp", "image/webp"),
            Map.entry("woff2", "font/woff2"),
            Map.entry("txt", "text/plain; charset=utf-8"),
            Map.entry("webmanifest", "application/manifest+json")
    );

    public record File(String contentType, byte[] data) {
    }

    private final Function<String, byte[]> loader;
    private final boolean cache;
    private final Map<String, Optional<File>> cached = new ConcurrentHashMap<>();

    public StaticFiles(Function<String, byte[]> loader, boolean cache) {
        this.loader = loader;
        this.cache = cache;
    }

    /** Loads from a classpath folder such as {@code /web/}, using the given class's loader. */
    public static StaticFiles classpath(Class<?> anchor, String folder) {
        String base = folder.endsWith("/") ? folder : folder + "/";
        return new StaticFiles(rel -> {
            try (InputStream in = anchor.getResourceAsStream(base + rel)) {
                return in == null ? null : in.readAllBytes();
            } catch (IOException ex) {
                return null;
            }
        }, true);
    }

    /** Loads from a directory on disk (no caching, handy while editing the frontend). */
    public static StaticFiles directory(Path root) {
        Path normRoot = root.toAbsolutePath().normalize();
        return new StaticFiles(rel -> {
            Path p = normRoot.resolve(rel).normalize();
            if (!p.startsWith(normRoot) || !Files.isRegularFile(p)) {
                return null;
            }
            try {
                return Files.readAllBytes(p);
            } catch (IOException ex) {
                return null;
            }
        }, false);
    }

    /** Returns the file for a request path such as {@code /} or {@code /app.js}, or null. */
    @Nullable
    public File get(String requestPath) {
        String rel = normalise(requestPath);
        if (rel == null) {
            return null;
        }
        if (!cache) {
            return load(rel);
        }
        return cached.computeIfAbsent(rel, r -> Optional.ofNullable(load(r))).orElse(null);
    }

    @Nullable
    private File load(String rel) {
        byte[] data = loader.apply(rel);
        return data == null ? null : new File(typeOf(rel), data);
    }

    @Nullable
    static String normalise(String requestPath) {
        String p = requestPath;
        if (p.isEmpty() || p.equals("/")) {
            return "index.html";
        }
        if (p.indexOf('\\') >= 0 || p.indexOf('\0') >= 0 || p.indexOf(':') >= 0) {
            return null;
        }
        if (p.startsWith("/")) {
            p = p.substring(1);
        }
        if (p.endsWith("/")) {
            p = p + "index.html";
        }
        for (String seg : p.split("/")) {
            if (seg.isEmpty() || seg.equals(".") || seg.equals("..") || seg.startsWith(".")) {
                return null;
            }
        }
        return p.length() > 200 ? null : p;
    }

    static String typeOf(String rel) {
        int dot = rel.lastIndexOf('.');
        String ext = dot < 0 ? "" : rel.substring(dot + 1).toLowerCase(Locale.ROOT);
        return TYPES.getOrDefault(ext, "application/octet-stream");
    }
}
