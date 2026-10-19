package dev.penguteams.teams.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.data.PlayerPermissions;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: the player wants the My Team screen. */
public record OpenGuiPayload() implements CustomPacketPayload {
    public static final OpenGuiPayload INSTANCE = new OpenGuiPayload();
    public static final Type<OpenGuiPayload> TYPE = new Type<>(PenguTeams.id("teams/open_gui"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenGuiPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<OpenGuiPayload> type() {
        return TYPE;
    }

    public static void handle(OpenGuiPayload p, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer player && TeamsAPI.api().isManagerLoaded()) {
            TeamsAPI.api().getManager().getTeamForPlayer(player).ifPresent(team ->
                    NetworkHelper.sendTo(player, new OpenMyTeamGuiPayload(team.getProperties().copy(), PlayerPermissions.forPlayer(player))));
        }
    }
}
