package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.client.ClaimsClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C: the in-game claim market screen's data, as JSON (see {@code ClaimMarketPanel#describe}). */
public record MarketPanelPayload(String json) implements CustomPacketPayload {
    public static final Type<MarketPanelPayload> TYPE = new Type<>(PenguTeams.id("claims/market_panel"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MarketPanelPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(1048576), MarketPanelPayload::json,
            MarketPanelPayload::new
    );

    @Override
    public Type<MarketPanelPayload> type() {
        return TYPE;
    }

    public static void handle(MarketPanelPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onMarketPanel(msg.json));
    }
}
