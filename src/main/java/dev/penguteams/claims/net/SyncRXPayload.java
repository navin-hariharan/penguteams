package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.ClaimsModule;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C: one part of a map region shared by an ally (relayed {@link SyncTXPayload}); reassembled by {@link PartialPackets#REGION_RX}. */
public record SyncRXPayload(RegionSyncKey key, int offset, int total, byte[] data) implements CustomPacketPayload {
    public static final Type<SyncRXPayload> TYPE = new Type<>(PenguTeams.id("claims/sync_rx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SyncRXPayload> STREAM_CODEC = StreamCodec.composite(
            RegionSyncKey.STREAM_CODEC, SyncRXPayload::key,
            ByteBufCodecs.VAR_INT, SyncRXPayload::offset,
            ByteBufCodecs.VAR_INT, SyncRXPayload::total,
            ByteBufCodecs.BYTE_ARRAY, SyncRXPayload::data,
            SyncRXPayload::new
    );

    @Override
    public Type<SyncRXPayload> type() {
        return TYPE;
    }

    public static void handle(SyncRXPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            try {
                PartialPackets.REGION_RX.read(msg.key, msg.offset, msg.total, msg.data);
            } catch (RuntimeException ex) {
                ClaimsModule.LOGGER.warn("Dropping bad shared region data {}: {}", msg.key, ex.getMessage());
            }
        });
    }
}
