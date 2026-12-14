package dev.penguteams.claims;

import dev.penguteams.claims.data.ClaimRegion;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.core.math.ChunkDimPos;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Shows "Entering Wolf Den (Wolves)" / "Leaving Wolf Den" above the hotbar when a player walks into or out of a claim.
 * Checked a few times a second; a claim's "messages" setting (or the server's {@code claiming.entry_messages}) turns it off.
 */
public final class ClaimEntryTracker {
    public static final ClaimEntryTracker INSTANCE = new ClaimEntryTracker();
    private static final int INTERVAL_TICKS = 10;

    /** Last claim each player stood in: "teamId:regionId", "teamId" for a chunk without a region, or "" for wilderness. */
    private final Map<UUID, String> last = new HashMap<>();
    private int tick;

    private ClaimEntryTracker() {
    }

    public void tick(MinecraftServer server) {
        if (++tick % INTERVAL_TICKS != 0) {
            return;
        }
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        if (m == null) {
            return;
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            try {
                check(m, p);
            } catch (RuntimeException ex) {
                ClaimsModule.LOGGER.debug("Claim entry check failed for {}", p.getGameProfile().getName(), ex);
            }
        }
    }

    private void check(ClaimedChunkManagerImpl m, ServerPlayer p) {
        ClaimedChunkImpl chunk = m.getChunk(new ChunkDimPos(p));
        String key = key(chunk);
        String prev = last.put(p.getUUID(), key);
        if (prev == null || prev.equals(key)) {
            return;  // first check after login: say nothing
        }
        if (chunk != null) {
            if (showFor(chunk)) {
                MutableComponent msg = Component.translatable("penguteams.claims.entry.entering", name(chunk), chunk.getTeamData().getTeam().getColoredName())
                        .withStyle(ChatFormatting.GRAY);
                ClaimRegion region = chunk.getRegion();
                dev.penguteams.claims.data.ClaimListing listing = region == null ? null : region.getListing();
                if (listing != null && listing.open && !listing.isRented(System.currentTimeMillis())) {
                    msg.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(Component.translatable(listing.kind == dev.penguteams.claims.data.ClaimListing.Kind.SALE
                                    ? "penguteams.claims.entry.for_sale" : "penguteams.claims.entry.for_rent", listing.priceText()).withStyle(ChatFormatting.GREEN));
                }
                if (dev.penguteams.teams.data.PartyWars.canRaid(p.getUUID(), chunk.getTeamData().getTeam())) {
                    msg.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(Component.translatable("penguteams.claims.entry.war").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
                }
                p.displayClientMessage(msg, true);
            }
        } else if (!prev.isEmpty() && lastShowedLeaving(prev)) {
            p.displayClientMessage(Component.translatable("penguteams.claims.entry.wilderness").withStyle(ChatFormatting.GRAY), true);
        }
    }

    /** "Leaving" is only shown when the claim the player left would have shown its entry message. */
    private final Map<String, Boolean> leaveShown = new HashMap<>();

    private boolean lastShowedLeaving(String prevKey) {
        return leaveShown.getOrDefault(prevKey, true);
    }

    private boolean showFor(ClaimedChunkImpl chunk) {
        ClaimRegion r = chunk.getRegion();
        boolean show = r == null ? ClaimsWorldConfig.ENTRY_MESSAGES.get()
                : r.getFlag(ClaimRegion.Flag.MESSAGES).get(ClaimsWorldConfig.ENTRY_MESSAGES.get());
        leaveShown.put(key(chunk), show);
        if (leaveShown.size() > 4096) {
            leaveShown.clear();
        }
        return show;
    }

    private static Component name(ClaimedChunkImpl chunk) {
        ClaimRegion r = chunk.getRegion();
        if (r != null && r.hasName()) {
            return r.getDisplayComponent();
        }
        return Component.translatable("penguteams.claims.entry.unnamed").withStyle(ChatFormatting.AQUA);
    }

    private static String key(ClaimedChunkImpl chunk) {
        if (chunk == null) {
            return "";
        }
        UUID team = chunk.getTeamData().getTeam().getId();
        ClaimRegion r = chunk.getRegion();
        return r == null ? team.toString() : team + ":" + r.getId() + ":" + r.getDimension().location();
    }

    public void forget(UUID player) {
        last.remove(player);
    }
}
