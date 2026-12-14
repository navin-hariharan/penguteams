package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.ClaimPanel;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * C2S: an action in the in-game claim panel for the claim at a chunk ({@code info}, {@code rename}, {@code flag},
 * {@code public}, {@code trust}, {@code untrust}, {@code abandon}, {@code mode}); the server answers with
 * {@link ClaimPanelPayload}. {@code open} asks the client to open the panel when the answer arrives.
 */
public record ClaimPanelRequestPayload(String dim, int cx, int cz, String action, String arg, boolean open) implements CustomPacketPayload {
    public static final Type<ClaimPanelRequestPayload> TYPE = new Type<>(PenguTeams.id("claims/claim_panel_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClaimPanelRequestPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256), ClaimPanelRequestPayload::dim,
            ByteBufCodecs.VAR_INT, ClaimPanelRequestPayload::cx,
            ByteBufCodecs.VAR_INT, ClaimPanelRequestPayload::cz,
            ByteBufCodecs.stringUtf8(32), ClaimPanelRequestPayload::action,
            ByteBufCodecs.stringUtf8(128), ClaimPanelRequestPayload::arg,
            ByteBufCodecs.BOOL, ClaimPanelRequestPayload::open,
            ClaimPanelRequestPayload::new
    );

    @Override
    public Type<ClaimPanelRequestPayload> type() {
        return TYPE;
    }

    /** Per player: start of the current 5 s window and requests in it (a client can't flood the server). */
    private static final java.util.Map<java.util.UUID, long[]> RATE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final int MAX_PER_WINDOW = 25;

    private static boolean allowed(ServerPlayer player) {
        long now = System.currentTimeMillis();
        long[] w = RATE.computeIfAbsent(player.getUUID(), k -> new long[]{now, 0});
        if (now - w[0] > 5000L) {
            w[0] = now;
            w[1] = 0;
        }
        if (RATE.size() > 4096) {
            RATE.clear(); // stale entries of players who left; cheap to rebuild
        }
        return ++w[1] <= MAX_PER_WINDOW;
    }

    public static void handle(ClaimPanelRequestPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player && ClaimedChunkManagerImpl.getInstance() != null && allowed(player)) {
                ClaimPanel.handle(player, msg.dim, msg.cx, msg.cz, msg.action, msg.arg, msg.open);
            }
        });
    }
}
