package dev.penguteams.teams.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import dev.penguteams.teams.client.TeamsClientHandlers;
import dev.penguteams.teams.data.ClientTeam;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.UUID;

/** S2C: full (login) or delta team sync. Teams are snapshots made for the receiving player. */
public record SyncTeamsPayload(UUID managerId, List<ClientTeam> teams, List<KnownClientPlayer> players, UUID selfTeamId,
                               boolean fullSync) implements CustomPacketPayload {
    public static final Type<SyncTeamsPayload> TYPE = new Type<>(PenguTeams.id("teams/sync_teams"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SyncTeamsPayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, SyncTeamsPayload::managerId,
            ClientTeam.STREAM_CODEC.apply(ByteBufCodecs.list()), SyncTeamsPayload::teams,
            TeamNetCodecs.KNOWN_PLAYER.apply(ByteBufCodecs.list()), SyncTeamsPayload::players,
            UUIDUtil.STREAM_CODEC, SyncTeamsPayload::selfTeamId,
            ByteBufCodecs.BOOL, SyncTeamsPayload::fullSync,
            SyncTeamsPayload::new
    );

    @Override
    public Type<SyncTeamsPayload> type() {
        return TYPE;
    }

    public static void handle(SyncTeamsPayload p, IPayloadContext ctx) {
        TeamsClientHandlers.syncTeams(p);
    }
}
