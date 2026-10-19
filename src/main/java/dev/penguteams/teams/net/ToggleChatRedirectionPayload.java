package dev.penguteams.teams.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.teams.api.TeamManager;
import dev.penguteams.teams.api.TeamsAPI;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: flip the sender's chat redirection. */
public record ToggleChatRedirectionPayload() implements CustomPacketPayload {
    public static final ToggleChatRedirectionPayload INSTANCE = new ToggleChatRedirectionPayload();
    public static final Type<ToggleChatRedirectionPayload> TYPE = new Type<>(PenguTeams.id("teams/toggle_chat_redirection"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ToggleChatRedirectionPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<ToggleChatRedirectionPayload> type() {
        return TYPE;
    }

    public static void handle(ToggleChatRedirectionPayload p, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer sp && TeamsAPI.api().isManagerLoaded()) {
            TeamManager mgr = TeamsAPI.api().getManager();
            mgr.setChatRedirected(sp, !mgr.isChatRedirected(sp));
        }
    }
}
