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
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.UUID;

/** S2C: claim state of many chunks of one team in one dimension ({@code teamId} nil = unclaimed / hidden). */
public record SendManyChunksPayload(ResourceKey<Level> dimension, UUID teamId, List<ChunkSyncInfo> chunks) implements CustomPacketPayload {
    public static final Type<SendManyChunksPayload> TYPE = new Type<>(PenguTeams.id("claims/send_many_chunks"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SendManyChunksPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION), SendManyChunksPayload::dimension,
            UUIDUtil.STREAM_CODEC, SendManyChunksPayload::teamId,
            ChunkSyncInfo.STREAM_CODEC.apply(ByteBufCodecs.list()), SendManyChunksPayload::chunks,
            SendManyChunksPayload::new
    );

    public SendManyChunksPayload hidden() {
        return new SendManyChunksPayload(dimension, Util.NIL_UUID, chunks.stream().map(ChunkSyncInfo::hidden).toList());
    }

    private boolean canSee(ServerPlayer player, ChunkTeamData teamData) {
        // updates to hidden claims go to the team's allies (login sync uses the visibility property instead)
        return !teamData.shouldHideClaims() || teamData.isAlly(player.getUUID());
    }

    public void sendToAll(MinecraftServer server, ChunkTeamData teamData) {
        if (!teamData.shouldHideClaims()) {
            NetworkHelper.sendToAll(server, this);
            return;
        }
        SendManyChunksPayload hidden = hidden();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            NetworkHelper.sendTo(p, canSee(p, teamData) ? this : hidden);
        }
    }

    public void sendToPlayer(ServerPlayer player, ChunkTeamData teamData) {
        NetworkHelper.sendTo(player, canSee(player, teamData) ? this : hidden());
    }

    @Override
    public Type<SendManyChunksPayload> type() {
        return TYPE;
    }

    public static void handle(SendManyChunksPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onChunksUpdated(msg.dimension, msg.teamId, msg.chunks));
    }
}
