package dev.penguteams.claims;

import com.mojang.authlib.GameProfile;
import dev.penguteams.claims.ClaimActions.Outcome;
import dev.penguteams.claims.api.TrustLevel;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimRegion;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.core.config.Tristate;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamsAPI;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Named-claim, claim-mode and allowance actions shared by the commands ({@link ClaimRegionCommands}) and the web
 * panel, so both apply the same rules, send the same messages and log the same lines. Server thread only.
 */
public final class RegionActions {
    private RegionActions() {
    }

    // ---------------------------------------------------------------- claim settings

    @Nullable
    private static Outcome checkEdit(ClaimRegion region, UUID actor, boolean operator) {
        return ClaimActions.canEditRegion(region, actor, operator) ? null : Outcome.fail(noEditKey(region), region.ownerData().getTeam().getColoredName());
    }

    /** Lang key for "you can't change this claim", worded for personal or team claims (argument: the owner's name). */
    public static String noEditKey(ClaimRegion region) {
        return region.ownerData().getTeam().isPlayerTeam() ? "penguteams.claims.region.no_permission_personal" : "penguteams.claims.region.no_permission";
    }

    public static Outcome rename(ClaimRegion region, UUID actor, String actorName, boolean operator, String name) {
        Outcome pre = checkEdit(region, actor, operator);
        if (pre != null) {
            return pre;
        }
        String clean = ClaimRegion.cleanName(name);
        if (!name.isBlank() && (clean.isEmpty() || name.trim().length() > ClaimRegion.MAX_NAME_LENGTH)) {
            return Outcome.fail("penguteams.claims.region.bad_name", ClaimRegion.MAX_NAME_LENGTH);
        }
        Component before = region.describe();
        region.setName(clean);
        ClaimsModule.LOGGER.info("{} renamed claim #{} of team {} to '{}'", actorName, region.getId(), region.ownerData().getTeam().getShortName(), clean);
        return Outcome.ok(1, clean.isEmpty()
                ? Component.translatable("penguteams.claims.region.name_cleared", before)
                : Component.translatable("penguteams.claims.region.renamed", before, region.getDisplayComponent()));
    }

    public static Outcome setFlag(ClaimRegion region, UUID actor, boolean operator, ClaimRegion.Flag flag, Tristate value) {
        Outcome pre = checkEdit(region, actor, operator);
        if (pre != null) {
            return pre;
        }
        region.setFlag(flag, value);
        return Outcome.ok(1, Component.translatable("penguteams.claims.region.flag_set", Component.translatable("penguteams.claims.region.flag." + flag.id), region.getDisplayComponent(), flagText(region, flag)));
    }

    public static Outcome setPublic(ClaimRegion region, UUID actor, boolean operator, @Nullable TrustLevel level) {
        Outcome pre = checkEdit(region, actor, operator);
        if (pre != null) {
            return pre;
        }
        region.setPublicTrust(level);
        TrustLevel now = region.getPublicTrust();
        return Outcome.ok(1, now == null
                ? Component.translatable("penguteams.claims.region.public_cleared", region.getDisplayComponent())
                : Component.translatable("penguteams.claims.region.public_set", now.getDisplayName(), region.getDisplayComponent()));
    }

    /** Gives the claim its own map colour; {@code value} "reset" / "default" / "team" goes back to the owner's colour. */
    public static Outcome setColor(ClaimRegion region, UUID actor, boolean operator, String value) {
        Outcome pre = checkEdit(region, actor, operator);
        if (pre != null) {
            return pre;
        }
        String v = value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
        if (v.equals("reset") || v.equals("default") || v.equals("team") || v.equals("none")) {
            region.setColor(-1);
            return Outcome.ok(1, Component.translatable("penguteams.claims.color.claim_reset", region.getDisplayComponent()));
        }
        dev.penguteams.core.icon.Color4I c = ClaimColors.parse(v);
        if (c == null) {
            return Outcome.fail("penguteams.claims.color.bad", value);
        }
        region.setColor(c.rgb() & 0xFFFFFF);
        return Outcome.ok(1, Component.translatable("penguteams.claims.color.claim_set", region.getDisplayComponent(), ClaimColors.hex(c)));
    }

    /** Releases every chunk of the claim. */
    public static Outcome abandon(CommandSourceStack source, ClaimRegion region, UUID actor, boolean operator) {
        Outcome pre = checkEdit(region, actor, operator);
        if (pre != null) {
            return pre;
        }
        if (!operator && region.getListing() != null && region.getListing().isRented(System.currentTimeMillis())) {
            return Outcome.fail("penguteams.claims.market.cant_unclaim_rented");
        }
        ChunkTeamDataImpl data = region.ownerData();
        Component name = region.describe();
        int n = 0;
        for (ClaimedChunkImpl c : new ArrayList<>(region.getChunks())) {
            if (data.unclaim(source, c.getPos(), false, true).isSuccess()) {
                n++;
            }
        }
        ClaimsModule.LOGGER.info("{} abandoned claim #{} of team {} ({} chunks)", source.getTextName(), region.getId(), data.getTeam().getShortName(), n);
        return Outcome.ok(n, Component.translatable("penguteams.claims.region.abandoned", name, n));
    }

    /** Moves the claim with its name, trust and settings to another team (operators only; not checked here). */
    public static Outcome transfer(ClaimRegion region, ChunkTeamDataImpl to, String actorName) {
        ChunkTeamDataImpl from = region.ownerData();
        if (from == to) {
            return Outcome.fail("penguteams.claims.region.transfer_same", to.getTeam().getColoredName());
        }
        Component name = region.getDisplayComponent();
        List<ClaimedChunkImpl> chunks = new ArrayList<>(region.getChunks());
        ClaimsEventHandler.transferClaims(from, to, chunks, false);
        ClaimsModule.LOGGER.info("{} moved claim #{} ({} chunks) from team {} to team {}", actorName, region.getId(), chunks.size(),
                from.getTeam().getShortName(), to.getTeam().getShortName());
        return Outcome.ok(chunks.size(), Component.translatable("penguteams.claims.region.transferred", name, chunks.size(), to.getTeam().getColoredName()));
    }

    public static Component flagText(ClaimRegion region, ClaimRegion.Flag flag) {
        Tristate t = region.getFlag(flag);
        if (t != Tristate.DEFAULT) {
            return bool(t == Tristate.TRUE).copy().withStyle(t == Tristate.TRUE ? ChatFormatting.GREEN : ChatFormatting.RED);
        }
        return Component.translatable("penguteams.claims.region.info.flag_default", bool(teamDefault(region, flag))).withStyle(ChatFormatting.GRAY);
    }

    public static boolean teamDefault(ClaimRegion region, ClaimRegion.Flag flag) {
        ChunkTeamDataImpl data = region.ownerData();
        return switch (flag) {
            case EXPLOSIONS -> data.canExplosionsDamageTerrain();
            case MOB_GRIEFING -> data.allowMobGriefing();
            case MESSAGES -> ClaimsWorldConfig.ENTRY_MESSAGES.get();
        };
    }

    private static Component bool(boolean value) {
        return Component.translatable(value ? "penguteams.claims.region.info.flag_allow" : "penguteams.claims.region.info.flag_deny");
    }

    // ---------------------------------------------------------------- claim mode

    /** Null if the player isn't in a party (all their claims are personal anyway). */
    @Nullable
    public static Boolean claimMode(ClaimedChunkManagerImpl m, UUID player) {
        ChunkTeamDataImpl effective = TeamsAPI.api().getManager().getTeamForPlayerID(player).map(m::getOrCreateData).orElse(null);
        ChunkTeamDataImpl own = m.getPersonalData(player);
        if (effective == null || own == null || !effective.getTeam().isPartyTeam() || !ClaimsWorldConfig.PERSONAL_CLAIMS_ENABLED.get()) {
            return null;
        }
        return own.isPersonalClaimMode();
    }

    public static Outcome setClaimMode(ClaimedChunkManagerImpl m, UUID player, boolean personal) {
        if (!ClaimsWorldConfig.PERSONAL_CLAIMS_ENABLED.get()) {
            return Outcome.fail("penguteams.claims.mode.disabled");
        }
        ChunkTeamDataImpl effective = TeamsAPI.api().getManager().getTeamForPlayerID(player).map(m::getOrCreateData).orElse(null);
        ChunkTeamDataImpl own = m.getPersonalData(player);
        if (effective == null || own == null || !effective.getTeam().isPartyTeam()) {
            return Outcome.fail("penguteams.claims.mode.no_party");
        }
        own.setPersonalClaimMode(personal);
        ServerPlayer online = effective.getTeam().getOnlineMembers().stream().filter(p -> p.getUUID().equals(player)).findFirst().orElse(null);
        if (online != null) {
            ClaimPanel.syncMode(online);
        }
        return Outcome.ok(1, Component.translatable(personal ? "penguteams.claims.mode.set_personal" : "penguteams.claims.mode.set_team",
                effective.getTeam().getColoredName()));
    }

    // ---------------------------------------------------------------- allowance

    /**
     * A player's claim allowance. {@code start}/{@code playtime} are 0 when playtime chunks are off; {@code base} is
     * the allowance without bonus; {@code nextMinutes} is -1 when no more chunks can be earned.
     */
    public record Allowance(boolean playtimeEnabled, int start, int playtime, int base, int bonus, int total, long activeMinutes,
                            double perHour, int cap, long nextMinutes, int personalUsed, @Nullable Team team, int teamUsed,
                            int teamLimit, int contribution) {
    }

    public static Allowance allowance(ChunkTeamDataImpl personal, @Nullable ServerPlayer online) {
        boolean enabled = ClaimsWorldConfig.PLAYTIME_ENABLED.get();
        int base = ClaimsWorldConfig.getBaseClaimedChunks(personal, online);
        int bonus = personal.getExtraClaimChunks();
        int start = enabled ? ClaimsWorldConfig.getStartingChunks(personal, online) : 0;
        double rate = ClaimsWorldConfig.PLAYTIME_CHUNKS_PER_HOUR.get();
        int cap = ClaimsWorldConfig.PLAYTIME_MAX_CHUNKS.get();
        long next = -1;
        if (enabled && rate > 0 && (cap == 0 || base < cap)) {
            long earned = ClaimsWorldConfig.getPlaytimeChunks(personal);
            next = Math.max(1, (long) Math.ceil((earned + 1) * 60D / rate) - personal.getActivePlayMinutes());
        }
        int personalUsed = personal.getClaimedChunks().size();
        Team team = TeamsAPI.api().getManager().getTeamForPlayerID(personal.getTeamId()).orElse(null);
        int teamUsed = 0;
        int teamLimit = 0;
        int contribution = 0;
        if (team != null && team.isPartyTeam() && ClaimedChunkManagerImpl.getInstance() != null) {
            ChunkTeamDataImpl td = ClaimedChunkManagerImpl.getInstance().getOrCreateData(team);
            teamUsed = td.getClaimedChunks().size();
            teamLimit = td.getMaxClaimChunks();
            contribution = Math.max(0, base + bonus - (ClaimsWorldConfig.PERSONAL_CLAIMS_ENABLED.get() ? personalUsed : 0));
        } else {
            team = null;
        }
        return new Allowance(enabled, start, enabled ? base - start : 0, base, bonus, Math.max(0, base + bonus), personal.getActivePlayMinutes(),
                rate, cap, next, personalUsed, team, teamUsed, teamLimit, contribution);
    }

    public enum Change { ADD, SET_TOTAL, SET_BONUS }

    public static Outcome changeAllowance(MinecraftServer server, ChunkTeamDataImpl personal, GameProfile profile, int amount, Change change, String actorName) {
        ServerPlayer online = server.getPlayerList().getPlayer(profile.getId());
        int base = ClaimsWorldConfig.getBaseClaimedChunks(personal, online);
        long bonusL = switch (change) {
            case ADD -> (long) personal.getExtraClaimChunks() + amount;
            case SET_TOTAL -> (long) amount - base;
            case SET_BONUS -> amount;
        };
        if (change != Change.SET_BONUS) {
            bonusL = Math.max(bonusL, -base); // "take" and "set" never push the allowance below 0
        }
        int bonus = (int) Math.max(-1_000_000, Math.min(1_000_000, bonusL));
        personal.setExtraClaimChunks(bonus);
        personal.markDirty();
        refresh(personal, profile.getId(), online);
        int total = Math.max(0, base + bonus);
        if (online != null) {
            online.sendSystemMessage(Component.translatable("penguteams.claims.allowance.notify", total).withStyle(ChatFormatting.GOLD));
        }
        ClaimsModule.LOGGER.info("{} set the claim bonus of {} to {} (allowance {})", actorName, profile.getName(), bonus, total);
        return Outcome.ok(total, Component.translatable("penguteams.claims.allowance.changed",
                Component.literal(profile.getName()).withStyle(ChatFormatting.YELLOW), bonus, total));
    }

    public static Outcome setPlaytime(MinecraftServer server, ChunkTeamDataImpl personal, GameProfile profile, double hours, boolean add, String actorName) {
        long minutes = Math.round(hours * 60D) + (add ? personal.getActivePlayMinutes() : 0L);
        personal.setActivePlayMinutes(Math.max(0L, minutes));
        personal.setPlaytimeCredited(true);
        ServerPlayer online = server.getPlayerList().getPlayer(profile.getId());
        refresh(personal, profile.getId(), online);
        int total = ClaimsWorldConfig.getMaxClaimedChunks(personal, online);
        String h = String.format(java.util.Locale.ROOT, "%.1f", personal.getActivePlayMinutes() / 60D);
        ClaimsModule.LOGGER.info("{} set the counted playtime of {} to {} hours", actorName, profile.getName(), h);
        return Outcome.ok(total, Component.translatable("penguteams.claims.playtime.set",
                Component.literal(profile.getName()).withStyle(ChatFormatting.YELLOW), h, total));
    }

    /** Recomputes the limits of the player's personal team and party after their allowance changed. */
    public static void refresh(ChunkTeamDataImpl personal, UUID id, @Nullable ServerPlayer online) {
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        if (m == null) {
            return;
        }
        if (online != null) {
            PlaytimeTracker.allowanceChanged(m, online, personal);
        } else {
            personal.updateLimits();
            TeamsAPI.api().getManager().getTeamForPlayerID(id).filter(Team::isPartyTeam).ifPresent(t -> m.getOrCreateData(t).updateLimits());
        }
    }
}
