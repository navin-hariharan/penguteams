package dev.penguteams.teams.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.teams.client.TeamsClientHandlers;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** S2C: one new team chat message for the receiver's team. */
public record SendMessageResponsePayload(UUID senderId, Component text) implements CustomPacketPayload {
    public static final Type<SendMessageResponsePayload> TYPE = new Type<>(PenguTeams.id("teams/send_message_response"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SendMessageResponsePayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, SendMessageResponsePayload::senderId,
            ComponentSerialization.STREAM_CODEC, SendMessageResponsePayload::text,
            SendMessageResponsePayload::new
    );

    @Override
    public Type<SendMessageResponsePayload> type() {
        return TYPE;
    }

    public static void handle(SendMessageResponsePayload p, IPayloadContext ctx) {
        TeamsClientHandlers.receiveMessage(p.senderId(), p.text());
    }
}
