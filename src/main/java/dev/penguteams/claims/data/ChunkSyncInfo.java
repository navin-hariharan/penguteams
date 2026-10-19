package dev.penguteams.claims.data;

import com.google.common.primitives.Ints;
import dev.penguteams.claims.api.ClaimedChunk;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.Nullable;

import java.util.Date;

/**
 * Network form of one chunk's claim state. Times are relative to "now" on the sending side, in seconds:
 * {@code relativeTimeClaimed} / {@code relativeTimeForceLoaded} are how long ago, {@code relativeForceLoadExpiryTime}
 * is how long until expiry. Wire format: x, z (int), claimed flag, then (if claimed) claim age (int), a flag byte
 * (bit0 force-loaded, bit1 expires) and the optional force-load age / expiry ints.
 */
public record ChunkSyncInfo(int x, int z, boolean claimed, int relativeTimeClaimed, boolean forceLoaded,
                            int relativeTimeForceLoaded, boolean expires, int relativeForceLoadExpiryTime) {
    public static final StreamCodec<FriendlyByteBuf, ChunkSyncInfo> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public ChunkSyncInfo decode(FriendlyByteBuf buf) {
            int x = buf.readInt();
            int z = buf.readInt();
            if (!buf.readBoolean()) {
                return unclaimed(x, z);
            }
            int claimedAgo = buf.readInt();
            byte flags = buf.readByte();
            boolean fl = (flags & 1) != 0;
            boolean exp = (flags & 2) != 0;
            int flAgo = fl ? buf.readInt() : 0;
            int expIn = exp ? buf.readInt() : 0;
            return new ChunkSyncInfo(x, z, true, claimedAgo, fl, flAgo, exp, expIn);
        }

        @Override
        public void encode(FriendlyByteBuf buf, ChunkSyncInfo info) {
            buf.writeInt(info.x);
            buf.writeInt(info.z);
            buf.writeBoolean(info.claimed);
            if (info.claimed) {
                buf.writeInt(info.relativeTimeClaimed);
                buf.writeByte((info.forceLoaded ? 1 : 0) | (info.expires ? 2 : 0));
                if (info.forceLoaded) {
                    buf.writeInt(info.relativeTimeForceLoaded);
                }
                if (info.expires) {
                    buf.writeInt(info.relativeForceLoadExpiryTime);
                }
            }
        }
    };

    private static ChunkSyncInfo unclaimed(int x, int z) {
        return new ChunkSyncInfo(x, z, false, 0, false, 0, false, 0);
    }

    public static ChunkSyncInfo create(long now, int x, int z, @Nullable ClaimedChunk chunk) {
        if (chunk == null) {
            return unclaimed(x, z);
        }
        boolean fl = chunk.isForceLoaded();
        boolean exp = chunk.getForceLoadExpiryTime() > 0L;
        return new ChunkSyncInfo(x, z, true,
                toSeconds(now - chunk.getTimeClaimed()),
                fl, fl ? toSeconds(now - chunk.getForceLoadedTime()) : 0,
                exp, exp ? toSeconds(chunk.getForceLoadExpiryTime() - now) : 0);
    }

    /** Same position, shown as unclaimed (sent to players who may not see the owner's claims). */
    public ChunkSyncInfo hidden() {
        return unclaimed(x, z);
    }

    private static int toSeconds(long ms) {
        return Ints.saturatedCast(ms / 1000L);
    }

    /** Converts the relative times back to absolute dates using the receiver's clock. */
    public DateInfo getDateInfo(boolean isClaimed, long now) {
        if (!isClaimed) {
            return DateInfo.NONE;
        }
        Date claimedAt = new Date(now - relativeTimeClaimed * 1000L);
        Date flAt = forceLoaded ? new Date(now - relativeTimeForceLoaded * 1000L) : null;
        Date expiry = forceLoaded && expires ? new Date(now + relativeForceLoadExpiryTime * 1000L) : null;
        return new DateInfo(claimedAt, flAt, expiry);
    }

    /** Absolute claim / force-load / expiry dates of a chunk; null where not applicable. */
    public record DateInfo(@Nullable Date claimed, @Nullable Date forceLoaded, @Nullable Date expiry) {
        public static final DateInfo NONE = new DateInfo(null, null, null);
    }
}
