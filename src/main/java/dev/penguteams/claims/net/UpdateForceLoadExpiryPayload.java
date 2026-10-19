package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.data.ChunkSyncInfo;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.core.net.NetworkHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.Date;

/**
 * C2S: a team member changes when force-loading of a chunk (in their current dimension) expires.
 * {@code relativeExpiryTime} is milliseconds from now, 0 = never expires. The server answers with a {@link SendChunkPayload}.
 */
public record UpdateForceLoadExpiryPayload(ChunkDimPos pos, long relativeExpiryTime) implements CustomPacketPayload {
    public static final Type<UpdateForceLoadExpiryPayload> TYPE = new Type<>(PenguTeams.id("claims/update_force_load_expiry"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UpdateForceLoadExpiryPayload> STREAM_CODEC = StreamCodec.composite(
            ChunkDimPos.STREAM_CODEC, UpdateForceLoadExpiryPayload::pos,
            ByteBufCodecs.VAR_LONG, UpdateForceLoadExpiryPayload::relativeExpiryTime,
            UpdateForceLoadExpiryPayload::new
    );

    /** Client convenience: expiry as an absolute date (null = never). */
    public static UpdateForceLoadExpiryPayload of(ChunkDimPos pos, @Nullable Date expiry) {
        return new UpdateForceLoadExpiryPayload(pos, expiry == null ? 0L : Math.max(0L, expiry.getTime() - System.currentTimeMillis()));
    }

    @Override
    public Type<UpdateForceLoadExpiryPayload> type() {
        return TYPE;
    }

    public static void handle(UpdateForceLoadExpiryPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
            if (mgr == null || !(ctx.player() instanceof ServerPlayer sp) || !sp.level().dimension().equals(msg.pos.dimension())) {
                return;
            }
            ClaimedChunkImpl chunk = mgr.getChunk(msg.pos);
            if (chunk == null || !chunk.isForceLoaded() || !chunk.getTeamData().getTeam().getRankForPlayer(sp.getUUID()).isMemberOrBetter()) {
                return;
            }
            long now = System.currentTimeMillis();
            chunk.setForceLoadExpiryTime(msg.relativeExpiryTime <= 0L ? 0L : now + msg.relativeExpiryTime);
            NetworkHelper.sendTo(sp, new SendChunkPayload(msg.pos.dimension(), chunk.getTeamData().getTeamId(),
                    ChunkSyncInfo.create(now, msg.pos.x(), msg.pos.z(), chunk)));
        });
    }
}
