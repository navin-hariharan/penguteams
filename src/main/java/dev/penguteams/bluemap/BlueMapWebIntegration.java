package dev.penguteams.bluemap;

import de.bluecolored.bluemap.api.BlueMapAPI;
import dev.penguteams.web.api.WebMapIntegration;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tells the web panel which BlueMap map shows a dimension and where BlueMap's own web server listens. The
 * BlueMap API has no getter for the web server port, so it is read from {@code config/bluemap/webserver.conf}.
 * Called from HTTP threads.
 */
final class BlueMapWebIntegration implements WebMapIntegration {
    static final int DEFAULT_PORT = 8100;
    private static final Pattern PORT = Pattern.compile("(?m)^\\s*port\\s*[:=]\\s*(\\d{1,5})\\s*(?:#.*)?$");
    private static final Pattern ENABLED = Pattern.compile("(?m)^\\s*enabled\\s*[:=]\\s*(true|false)\\b");
    private static final long CACHE_MS = 60_000L;

    private volatile Optional<Integer> port = Optional.empty();
    private volatile long portReadAt = Long.MIN_VALUE;

    @Override
    public boolean isAvailable() {
        return BlueMapService.get() != null && BlueMapAPI.getInstance().isPresent();
    }

    @Override
    public Optional<String> getMapId(String dimensionId) {
        BlueMapService s = BlueMapService.get();
        return s == null ? Optional.empty() : s.mapId(dimensionId);
    }

    @Override
    public Optional<Integer> getWebPort() {
        long now = System.currentTimeMillis();
        if (now - portReadAt > CACHE_MS) {
            port = readPort(FMLPaths.CONFIGDIR.get().resolve("bluemap").resolve("webserver.conf"));
            portReadAt = now;
        }
        return port;
    }

    static Optional<Integer> readPort(Path file) {
        if (!Files.isRegularFile(file)) {
            return Optional.of(DEFAULT_PORT);
        }
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            Matcher en = ENABLED.matcher(text);
            if (en.find() && en.group(1).equals("false")) {
                return Optional.empty(); // BlueMap's integrated web server is switched off
            }
            Matcher m = PORT.matcher(text);
            if (m.find()) {
                int p = Integer.parseInt(m.group(1));
                return p > 0 && p <= 65535 ? Optional.of(p) : Optional.of(DEFAULT_PORT);
            }
            return Optional.of(DEFAULT_PORT);
        } catch (IOException | RuntimeException ex) {
            return Optional.of(DEFAULT_PORT);
        }
    }
}
