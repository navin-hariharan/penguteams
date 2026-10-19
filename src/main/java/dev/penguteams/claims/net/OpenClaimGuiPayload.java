package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.client.ClaimsClientHooks;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** S2C ({@code /penguteams claims admin open_claim_gui_as}): open the claim screen acting as the given team. */
public record OpenClaimGuiPayload(UUID teamId) implements CustomPacketPayload {
    public static final Type<OpenClaimGuiPayload> TYPE = new Type<>(PenguTeams.id("claims/open_claim_gui"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenClaimGuiPayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, OpenClaimGuiPayload::teamId,
            OpenClaimGuiPayload::new
    );

    @Override
    public Type<OpenClaimGuiPayload> type() {
        return TYPE;
    }

    public static void handle(OpenClaimGuiPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onOpenClaimGui(msg.teamId));
    }
}
