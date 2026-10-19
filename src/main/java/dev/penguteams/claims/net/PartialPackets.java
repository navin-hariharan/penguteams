package dev.penguteams.claims.net;

import dev.penguteams.claims.client.ClaimsClientHooks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Splits large byte arrays into chunks of at most {@link #MAX_PART} bytes and reassembles them on the other side.
 * Used for sharing map regions with allies ({@link SyncTXPayload} client to server, relayed as {@link SyncRXPayload}).
 */
public final class PartialPackets<K, P> {
    public static final int MAX_PART = 30000;

    /** Client-side reassembly of shared regions; completed data goes to {@link ClaimsClientHooks#onRegionDataReceived}. */
    public static final PartialPackets<RegionSyncKey, SyncRXPayload> REGION_RX =
            new PartialPackets<>(SyncRXPayload::new, ClaimsClientHooks::onRegionDataReceived);

    /** Client-side splitting of a region to send to the server. */
    public static final PartialPackets<RegionSyncKey, SyncTXPayload> REGION_TX =
            new PartialPackets<>(SyncTXPayload::new, (key, data) -> {
            });

    @FunctionalInterface
    public interface PacketFactory<K, P> {
        P create(K key, int offset, int total, byte[] data);
    }

    @FunctionalInterface
    public interface Callback<K> {
        void accept(K key, byte[] data);
    }

    private static final class Partial {
        private int remaining;
        private final byte[] data;

        private Partial(int size) {
            remaining = size;
            data = new byte[size];
        }
    }

    private final Map<K, Partial> pending = new HashMap<>();
    private final PacketFactory<K, P> factory;
    private final Callback<K> callback;

    public PartialPackets(PacketFactory<K, P> factory, Callback<K> callback) {
        this.factory = factory;
        this.callback = callback;
    }

    public List<P> write(K key, byte[] data) {
        List<P> out = new ArrayList<>();
        if (data.length <= MAX_PART) {
            out.add(factory.create(key, 0, data.length, data));
            return out;
        }
        for (int offset = 0; offset < data.length; offset += MAX_PART) {
            int len = Math.min(MAX_PART, data.length - offset);
            byte[] part = new byte[len];
            System.arraycopy(data, offset, part, 0, len);
            out.add(factory.create(key, offset, data.length, part));
        }
        return out;
    }

    public synchronized void read(K key, int offset, int total, byte[] data) {
        if (total < 0 || offset < 0 || offset + data.length > total) {
            pending.remove(key);
            throw new IllegalArgumentException("Partial packet out of bounds");
        }
        Partial p = pending.computeIfAbsent(key, k -> new Partial(total));
        if (p.data.length != total) {
            pending.remove(key);
            throw new IllegalArgumentException("Partial packet size mismatch");
        }
        System.arraycopy(data, 0, p.data, offset, data.length);
        p.remaining -= data.length;
        if (p.remaining == 0) {
            pending.remove(key);
            callback.accept(key, p.data);
        } else if (p.remaining < 0) {
            pending.remove(key);
            throw new IllegalStateException("Received more data than announced");
        }
    }

    public synchronized void clear() {
        pending.clear();
    }
}
