package dev.penguteams.claims.client.map;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/** Small helpers for the deflate-compressed binary files of the map cache. */
public final class MapIOUtils {
    @FunctionalInterface
    public interface Reader {
        void read(DataInputStream in) throws IOException;
    }

    @FunctionalInterface
    public interface Writer {
        void write(DataOutputStream out) throws IOException;
    }

    private MapIOUtils() {
    }

    /** Reads a deflate (or, for very old files, gzip) stream. Returns false if missing or unreadable. */
    public static boolean read(Path path, Reader reader) {
        if (!Files.isReadable(path)) {
            return false;
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new InflaterInputStream(Files.newInputStream(path))))) {
            reader.read(in);
            return true;
        } catch (Exception ignored) {
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(path))))) {
            reader.read(in);
        } catch (Exception ignored) {
        }
        // gzip files are converted to the current format on the next save
        return false;
    }

    public static byte[] deflate(Writer writer) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new DeflaterOutputStream(bytes)))) {
            writer.write(out);
        }
        return bytes.toByteArray();
    }

    public static DataInputStream inflate(InputStream in) {
        return new DataInputStream(new BufferedInputStream(new InflaterInputStream(in)));
    }

    /** Writes via a temporary file and an atomic move, so a crash never leaves half a file behind. */
    public static void writeAtomically(Path path, byte[] data) throws IOException {
        Files.createDirectories(path.getParent());
        Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.write(tmp, data);
        try {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
