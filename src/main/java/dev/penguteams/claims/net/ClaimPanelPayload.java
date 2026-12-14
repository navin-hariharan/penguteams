package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.client.ClaimsClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C: the in-game claim panel's data for one chunk, as JSON (see {@code ClaimPanel#describe}). */
public record ClaimPanelPayload(String json) implements CustomPacketPayload {
    public static final Type<ClaimPanelPayload> TYPE = new Type<>(PenguTeams.id("claims/claim_panel"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClaimPanelPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(262144), ClaimPanelPayload::json,
            ClaimPanelPayload::new
    );

    @Override
    public Type<ClaimPanelPayload> type() {
        return TYPE;
    }

    public static void handle(ClaimPanelPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onClaimPanel(msg.json));
    }
}
