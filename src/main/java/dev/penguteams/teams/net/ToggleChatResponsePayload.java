package dev.penguteams.teams.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.teams.client.TeamsClientHandlers;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C: current state of the player's team chat redirection. */
public record ToggleChatResponsePayload(boolean chatRedirected) implements CustomPacketPayload {
    public static final Type<ToggleChatResponsePayload> TYPE = new Type<>(PenguTeams.id("teams/toggle_chat_response"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ToggleChatResponsePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ToggleChatResponsePayload::chatRedirected,
            ToggleChatResponsePayload::new
    );

    @Override
    public Type<ToggleChatResponsePayload> type() {
        return TYPE;
    }

    public static void handle(ToggleChatResponsePayload p, IPayloadContext ctx) {
        TeamsClientHandlers.setChatRedirected(p.chatRedirected());
    }
}
