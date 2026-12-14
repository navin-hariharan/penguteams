package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.ClaimMarketPanel;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * C2S: an action in the in-game claim market screen ({@code info}, {@code buy}, {@code confirm}, {@code cancel},
 * {@code collect}, {@code list}, {@code unlist}) with its arguments as a small JSON object. The server answers with
 * {@link MarketPanelPayload}; {@code open} asks the client to open the screen when the answer arrives.
 */
public record MarketRequestPayload(String action, String arg, boolean open) implements CustomPacketPayload {
    public static final Type<MarketRequestPayload> TYPE = new Type<>(PenguTeams.id("claims/market_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MarketRequestPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(32), MarketRequestPayload::action,
            ByteBufCodecs.stringUtf8(512), MarketRequestPayload::arg,
            ByteBufCodecs.BOOL, MarketRequestPayload::open,
            MarketRequestPayload::new
    );

    @Override
    public Type<MarketRequestPayload> type() {
        return TYPE;
    }

    /** Per player: start of the current 5 s window and requests in it (a client can't flood the server). */
    private static final java.util.Map<java.util.UUID, long[]> RATE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final int MAX_PER_WINDOW = 15;

    private static boolean allowed(ServerPlayer player) {
        long now = System.currentTimeMillis();
        long[] w = RATE.computeIfAbsent(player.getUUID(), k -> new long[]{now, 0});
        if (now - w[0] > 5000L) {
            w[0] = now;
            w[1] = 0;
        }
        if (RATE.size() > 4096) {
            RATE.clear();
        }
        return ++w[1] <= MAX_PER_WINDOW;
    }

    public static void handle(MarketRequestPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player && ClaimedChunkManagerImpl.getInstance() != null && allowed(player)) {
                ClaimMarketPanel.handle(player, msg.action, msg.arg, msg.open);
            }
        });
    }
}
