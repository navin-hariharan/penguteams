package dev.penguteams.web.api;

import java.util.Optional;

/**
 * Bridge from an optional live-map mod (BlueMap) to the web panel. Implemented by the BlueMap module and
 * registered with {@link WebIntegrations#setMapIntegration}; the web module only ever sees this interface, so no
 * BlueMap class is loaded when BlueMap is absent. Methods may be called from HTTP threads.
 */
public interface WebMapIntegration {
    /** True while the map mod is loaded and its API is enabled. */
    boolean isAvailable();

    /** The map id that shows the given dimension (e.g. {@code "world"} for {@code minecraft:overworld}). */
    Optional<String> getMapId(String dimensionId);

    /** The port the map's own web server listens on, if it runs one (BlueMap default 8100). */
    Optional<Integer> getWebPort();
}
