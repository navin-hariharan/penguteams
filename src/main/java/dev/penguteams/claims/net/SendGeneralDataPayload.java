package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.api.ChunkTeamData;
import dev.penguteams.claims.api.ClaimedChunk;
import dev.penguteams.claims.client.ClaimsClientHooks;
import dev.penguteams.core.net.NetworkHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Collection;
import java.util.List;

/** S2C: the receiving player's team claim / force-load counts and limits. */
public record SendGeneralDataPayload(GeneralChunkData data) implements CustomPacketPayload {
    public static final Type<SendGeneralDataPayload> TYPE = new Type<>(PenguTeams.id("claims/send_general_data"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SendGeneralDataPayload> STREAM_CODEC = StreamCodec.composite(
            GeneralChunkData.STREAM_CODEC, SendGeneralDataPayload::data,
            SendGeneralDataPayload::new
    );

    @Override
    public Type<SendGeneralDataPayload> type() {
        return TYPE;
    }

    public static void handle(SendGeneralDataPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onGeneralData(msg.data));
    }

    public static void send(ChunkTeamData teamData, ServerPlayer player) {
        send(teamData, List.of(player));
    }

    /** Sends the team's numbers to those of {@code players} whose current team is that team. */
    public static void send(ChunkTeamData teamData, Collection<ServerPlayer> players) {
        Collection<? extends ClaimedChunk> claimed = teamData.getClaimedChunks();
        int loaded = (int) claimed.stream().filter(ClaimedChunk::isForceLoaded).count();
        SendGeneralDataPayload payload = new SendGeneralDataPayload(new GeneralChunkData(claimed.size(), loaded,
                teamData.getMaxClaimChunks(), teamData.getMaxForceLoadChunks()));
        for (ServerPlayer p : players) {
            teamData.getTeamManager().getTeamForPlayer(p).ifPresent(team -> {
                if (team.getId().equals(teamData.getTeam().getId())) {
                    NetworkHelper.sendTo(p, payload);
                }
            });
        }
    }

    public record GeneralChunkData(int claimed, int loaded, int maxClaimChunks, int maxForceLoadChunks) {
        public static final StreamCodec<FriendlyByteBuf, GeneralChunkData> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, GeneralChunkData::claimed,
                ByteBufCodecs.VAR_INT, GeneralChunkData::loaded,
                ByteBufCodecs.VAR_INT, GeneralChunkData::maxClaimChunks,
                ByteBufCodecs.VAR_INT, GeneralChunkData::maxForceLoadChunks,
                GeneralChunkData::new
        );
    }
}
