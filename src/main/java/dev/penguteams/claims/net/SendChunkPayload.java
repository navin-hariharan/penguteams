package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.api.ChunkTeamData;
import dev.penguteams.claims.client.ClaimsClientHooks;
import dev.penguteams.claims.data.ChunkSyncInfo;
import dev.penguteams.core.net.NetworkHelper;
import net.minecraft.Util;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.UUID;

/** S2C: claim state of one chunk. {@code teamId} is the owner, or the nil UUID for unclaimed / hidden. */
public record SendChunkPayload(ResourceKey<Level> dimension, UUID teamId, ChunkSyncInfo chunk) implements CustomPacketPayload {
    public static final Type<SendChunkPayload> TYPE = new Type<>(PenguTeams.id("claims/send_chunk"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SendChunkPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION), SendChunkPayload::dimension,
            UUIDUtil.STREAM_CODEC, SendChunkPayload::teamId,
            ChunkSyncInfo.STREAM_CODEC, SendChunkPayload::chunk,
            SendChunkPayload::new
    );

    /** Sends to everyone; players who may not see the team's claims get an anonymised (unclaimed) copy. */
    public void sendToAll(MinecraftServer server, ChunkTeamData teamData) {
        if (teamData.shouldHideClaims()) {
            SendChunkPayload hidden = new SendChunkPayload(dimension, Util.NIL_UUID, chunk.hidden());
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                NetworkHelper.sendTo(p, teamData.isAlly(p.getUUID()) ? this : hidden);
            }
        } else {
            NetworkHelper.sendToAll(server, this);
        }
    }

    @Override
    public Type<SendChunkPayload> type() {
        return TYPE;
    }

    public static void handle(SendChunkPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onChunksUpdated(msg.dimension, msg.teamId, List.of(msg.chunk)));
    }
}
