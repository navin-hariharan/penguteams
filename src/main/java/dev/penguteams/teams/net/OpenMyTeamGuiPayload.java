package dev.penguteams.teams.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.teams.api.property.TeamPropertyCollection;
import dev.penguteams.teams.client.TeamsClientHandlers;
import dev.penguteams.teams.data.PlayerPermissions;
import dev.penguteams.teams.data.TeamPropertyCollectionImpl;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C: open the My Team screen with the team's current properties and the player's permissions. */
public record OpenMyTeamGuiPayload(TeamPropertyCollection properties, PlayerPermissions permissions) implements CustomPacketPayload {
    public static final Type<OpenMyTeamGuiPayload> TYPE = new Type<>(PenguTeams.id("teams/open_my_team_gui"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenMyTeamGuiPayload> STREAM_CODEC = StreamCodec.composite(
            TeamPropertyCollectionImpl.STREAM_CODEC, OpenMyTeamGuiPayload::properties,
            PlayerPermissions.STREAM_CODEC, OpenMyTeamGuiPayload::permissions,
            OpenMyTeamGuiPayload::new
    );

    @Override
    public Type<OpenMyTeamGuiPayload> type() {
        return TYPE;
    }

    public static void handle(OpenMyTeamGuiPayload p, IPayloadContext ctx) {
        TeamsClientHandlers.openMyTeamGui(p.properties(), p.permissions());
    }
}
