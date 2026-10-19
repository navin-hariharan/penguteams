package dev.penguteams.bluemap.core;

import java.util.Collection;

/** Where {@link ClaimRenderer} sends its marker changes (BlueMap in game, a recorder in tests). */
public interface MarkerSink {
    /** Whether markers can be placed for this dimension right now (map mod enabled and the world has maps). */
    boolean isAvailable(String dimensionId);

    /** Creates the markers of a region, replacing any marker with the same id. */
    void create(String dimensionId, Region region);

    /** Changes label, detail, colours and outer shape of existing markers (holes unchanged). */
    void update(String dimensionId, Region region);

    void remove(String dimensionId, Collection<String> markerIds);

    /** Removes every marker this mod placed in the dimension, including ones it no longer tracks. */
    void removeAll(String dimensionId);
}
