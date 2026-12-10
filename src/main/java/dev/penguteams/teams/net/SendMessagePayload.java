package dev.penguteams.teams.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.teams.api.TeamsAPI;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: a line typed into the My Team chat box. */
public record SendMessagePayload(String msg) implements CustomPacketPayload {
    public static final Type<SendMessagePayload> TYPE = new Type<>(PenguTeams.id("teams/send_message"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SendMessagePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, SendMessagePayload::msg,
            SendMessagePayload::new
    );

    @Override
    public Type<SendMessagePayload> type() {
        return TYPE;
    }

    public static void handle(SendMessagePayload p, IPayloadContext ctx) {
        String text = p.msg().strip();
        // same limit as the web panel; the stock client can't send more, so a longer one is a modified client
        if (text.isEmpty() || text.length() > 512 || !(ctx.player() instanceof ServerPlayer player) || !TeamsAPI.api().isManagerLoaded()) {
            return;
        }
        TeamsAPI.api().getManager().getTeamForPlayer(player).ifPresent(team -> team.sendMessage(player.getUUID(), text));
    }
}
