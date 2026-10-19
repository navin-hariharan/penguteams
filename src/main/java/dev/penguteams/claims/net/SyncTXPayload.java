package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.core.net.NetworkHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * C2S: one part of a map region the player shares with allies ("Share map with allies"). The server relays it
 * unchanged as {@link SyncRXPayload} to every other online player who is an ally of the sender's team.
 */
public record SyncTXPayload(RegionSyncKey key, int offset, int total, byte[] data) implements CustomPacketPayload {
    public static final Type<SyncTXPayload> TYPE = new Type<>(PenguTeams.id("claims/sync_tx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SyncTXPayload> STREAM_CODEC = StreamCodec.composite(
            RegionSyncKey.STREAM_CODEC, SyncTXPayload::key,
            ByteBufCodecs.VAR_INT, SyncTXPayload::offset,
            ByteBufCodecs.VAR_INT, SyncTXPayload::total,
            ByteBufCodecs.BYTE_ARRAY, SyncTXPayload::data,
            SyncTXPayload::new
    );

    @Override
    public Type<SyncTXPayload> type() {
        return TYPE;
    }

    public static void handle(SyncTXPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sender)) {
                return;
            }
            ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
            ChunkTeamDataImpl data = mgr == null ? null : mgr.getOrCreateData(sender);
            if (data == null) {
                return;
            }
            SyncRXPayload relay = new SyncRXPayload(msg.key, msg.offset, msg.total, msg.data);
            for (ServerPlayer p : mgr.getOnlinePlayers()) {
                if (p != sender && data.isAlly(p.getUUID())) {
                    NetworkHelper.sendTo(p, relay);
                }
            }
        });
    }
}
