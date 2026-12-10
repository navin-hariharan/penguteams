package dev.penguteams;

import org.slf4j.Logger;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Checks the mod's own jar against the class checksums written into it at build time
 * ({@value #CHECKSUM_FILE}). A jar that was damaged or changed after the build (a bad copy or upload, a sync tool,
 * an edit with a bytecode tool) otherwise fails with confusing errors such as {@code NoSuchMethodError} deep inside
 * the mod; this names the problem in the log before anything else is loaded.
 * <p>
 * Uses only the JDK, so it still runs when other classes of the jar are broken.
 */
final class JarIntegrity {
    static final String CHECKSUM_FILE = "META-INF/penguteams-classes.sha256";

    private JarIntegrity() {
    }

    /** Logs the jar's fingerprint and any class that does not match its build checksum. Never throws. */
    static void check(Path jar, Logger log) {
        try {
            if (!Files.isRegularFile(jar)) {
                return; // development run from class folders
            }
            List<String> bad = new ArrayList<>();
            int checked;
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                ZipEntry listEntry = zip.getEntry(CHECKSUM_FILE);
                if (listEntry == null) {
                    log.warn("{} has no {}; cannot check it for damage", jar.getFileName(), CHECKSUM_FILE);
                    return;
                }
                Map<String, String> expected = readList(zip.getInputStream(listEntry));
                checked = expected.size();
                for (Map.Entry<String, String> e : expected.entrySet()) {
                    ZipEntry entry = zip.getEntry(e.getKey());
                    if (entry == null) {
                        bad.add(e.getKey() + " (missing)");
                    } else if (!e.getValue().equals(sha256(zip.getInputStream(entry)))) {
                        bad.add(e.getKey());
                    }
                }
            }
            String fingerprint;
            try (InputStream in = Files.newInputStream(jar)) {
                fingerprint = sha256(in).substring(0, 16);
            }
            if (bad.isEmpty()) {
                log.info("{} checked: {} classes match the build (jar sha256 {}...)", jar.getFileName(), checked, fingerprint);
            } else {
                log.error("{} IS DAMAGED: {} of {} classes differ from the build, so the mod will misbehave or crash. "
                                + "Replace the jar with a fresh copy of the release (jar sha256 {}...). Changed: {}",
                        jar.getFileName(), bad.size(), checked, fingerprint, bad.size() > 20 ? bad.subList(0, 20) + " ..." : bad);
            }
        } catch (Exception | LinkageError ex) {
            log.warn("Could not check {} for damage: {}", jar.getFileName(), ex.toString());
        }
    }

    private static Map<String, String> readList(InputStream in) throws IOException {
        Map<String, String> map = new LinkedHashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                int sp = line.indexOf("  ");
                if (sp == 64) {
                    map.put(line.substring(sp + 2).trim(), line.substring(0, sp));
                }
            }
        }
        return map;
    }

    private static String sha256(InputStream in) throws IOException, NoSuchAlgorithmException {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (in) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
        }
        return HexFormat.of().formatHex(md.digest());
    }
}
