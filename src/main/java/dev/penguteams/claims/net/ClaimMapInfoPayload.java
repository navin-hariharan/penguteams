package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.client.ClaimsClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C: claim names of one team and its relation to the receiver, as JSON (see {@code ClaimMapInfo}). */
public record ClaimMapInfoPayload(String json) implements CustomPacketPayload {
    public static final Type<ClaimMapInfoPayload> TYPE = new Type<>(PenguTeams.id("claims/map_info"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClaimMapInfoPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(1048576), ClaimMapInfoPayload::json,
            ClaimMapInfoPayload::new
    );

    @Override
    public Type<ClaimMapInfoPayload> type() {
        return TYPE;
    }

    public static void handle(ClaimMapInfoPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onClaimMapInfo(msg.json));
    }
}
