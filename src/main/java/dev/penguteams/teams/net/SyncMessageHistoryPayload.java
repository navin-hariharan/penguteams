package dev.penguteams.teams.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamMessage;
import dev.penguteams.teams.client.TeamsClientHandlers;
import dev.penguteams.teams.data.TeamMessageImpl;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/** S2C: the complete chat history of the receiver's team. */
public record SyncMessageHistoryPayload(List<TeamMessage> messages) implements CustomPacketPayload {
    public static final Type<SyncMessageHistoryPayload> TYPE = new Type<>(PenguTeams.id("teams/sync_msg_history"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SyncMessageHistoryPayload> STREAM_CODEC = StreamCodec.composite(
            TeamMessageImpl.STREAM_CODEC.apply(ByteBufCodecs.list()), SyncMessageHistoryPayload::messages,
            SyncMessageHistoryPayload::new
    );

    public static SyncMessageHistoryPayload forTeam(Team team) {
        return new SyncMessageHistoryPayload(List.copyOf(team.getMessageHistory()));
    }

    @Override
    public Type<SyncMessageHistoryPayload> type() {
        return TYPE;
    }

    public static void handle(SyncMessageHistoryPayload p, IPayloadContext ctx) {
        TeamsClientHandlers.syncMessageHistory(p.messages());
    }
}
