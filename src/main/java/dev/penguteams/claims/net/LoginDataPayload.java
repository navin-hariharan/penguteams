package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.client.ClaimsClientHooks;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** S2C, on login: the server's team-manager id, which the client uses to pick its local map data folder. */
public record LoginDataPayload(UUID serverId) implements CustomPacketPayload {
    public static final Type<LoginDataPayload> TYPE = new Type<>(PenguTeams.id("claims/login_data"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LoginDataPayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, LoginDataPayload::serverId,
            LoginDataPayload::new
    );

    @Override
    public Type<LoginDataPayload> type() {
        return TYPE;
    }

    public static void handle(LoginDataPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onLoginData(msg.serverId));
    }
}
