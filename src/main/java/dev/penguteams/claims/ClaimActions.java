package dev.penguteams.claims;

import com.mojang.authlib.GameProfile;
import dev.penguteams.claims.api.TrustLevel;
import dev.penguteams.claims.api.TrustedPlayer;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimRegion;
import dev.penguteams.claims.data.TrustTarget;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.teams.api.TeamsAPI;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Trust and claim-list actions shared by the trust and claim commands ({@link TrustCommands}) and the web
 * panel, so both enforce the same rules, send the same messages, notify the same players and log the same lines.
 * <p>
 * Trust in a team's claims may be managed by that team's owner and officers and by operators ({@link Authority#FULL}),
 * and by players with {@link TrustLevel#MANAGER} trust in it ({@link Authority#MANAGER}: they can grant at most
 * {@link TrustLevel#BUILD} and can't change or remove other managers). Server thread only.
 */
public final class ClaimActions {
    private ClaimActions() {
    }

    /** What a player may do with a team's trust list. */
    public enum Authority {
        NONE, MANAGER, FULL;

        public boolean canManage() {
            return this != NONE;
        }

        /** May grant the level (MANAGER only with full authority). */
        public boolean canGrant(TrustLevel level) {
            return this == FULL || this == MANAGER && level != TrustLevel.MANAGER;
        }

        /** May change or remove an entry that currently has the given level. */
        public boolean canChange(TrustLevel current) {
            return canGrant(current);
        }
    }

    /**
     * Result of an action: a translated line for the user ({@code message}), an optional extra line
     * ({@code note}) and how many entries / chunks were affected.
     */
    public record Outcome(boolean success, int count, Component message, @Nullable Component note) {
        static Outcome ok(int count, Component message) {
            return new Outcome(true, count, message, null);
        }

        static Outcome fail(String key, Object... args) {
            return new Outcome(false, 0, Component.translatable(key, args), null);
        }
    }

    // ---------------------------------------------------------------- permissions

    /** The user's authority over the team's trust list; {@code operator} = op level 2 or a web panel admin. */
    public static Authority authority(ChunkTeamDataImpl data, UUID actor, boolean operator) {
        return authority((TrustTarget) data, actor, operator);
    }

    /** As above for a team or one named claim: permission trust in the claim also counts there. */
    public static Authority authority(TrustTarget target, UUID actor, boolean operator) {
        ChunkTeamDataImpl data = target.ownerData();
        if (operator || data.getTeam().getRankForPlayer(actor).isOfficerOrBetter()) {
            return Authority.FULL;
        }
        return data.getTrustLevel(actor) == TrustLevel.MANAGER || target.getTrustLevel(actor) == TrustLevel.MANAGER
                ? Authority.MANAGER : Authority.NONE;
    }

    /** Renaming a claim and changing its settings: the team's owner and officers, and operators. */
    public static boolean canEditRegion(ClaimRegion region, UUID actor, boolean operator) {
        return operator || region.ownerData().getTeam().getRankForPlayer(actor).isOfficerOrBetter();
    }

    /** Members, trusted players and operators may see who is trusted. */
    public static boolean canViewTrust(ChunkTeamDataImpl data, UUID viewer, boolean operator) {
        return operator || data.getTeam().getRankForPlayer(viewer).isMemberOrBetter() || data.getTrustLevel(viewer) != null;
    }

    /** Checks done before looking at any player; null when the user may go ahead. */
    @Nullable
    public static Outcome checkManage(TrustTarget data, Authority authority) {
        return authority.canManage() ? null : Outcome.fail("penguteams.claims.trust.no_permission", data.describe());
    }

    /** Like {@link #checkManage}, plus the rule that only full authority may grant {@link TrustLevel#MANAGER}. */
    @Nullable
    public static Outcome checkGrant(TrustTarget data, Authority authority, TrustLevel level) {
        Outcome o = checkManage(data, authority);
        if (o == null && !authority.canGrant(level)) {
            o = Outcome.fail("penguteams.claims.trust.manager_only");
        }
        return o;
    }

    // ---------------------------------------------------------------- trust

    /** Gives {@code target} the level (adding or changing the entry), notifies the target when online and logs it. */
    public static Outcome grant(MinecraftServer server, TrustTarget holder, Authority authority, GameProfile actor, GameProfile target, TrustLevel level) {
        ChunkTeamDataImpl data = holder.ownerData();
        Outcome pre = checkGrant(holder, authority, level);
        if (pre != null) {
            return pre;
        }
        UUID id = target.getId();
        MutableComponent name = playerName(target.getName());
        if (id.equals(actor.getId())) {
            return Outcome.fail("penguteams.claims.trust.self");
        }
        if (data.getTeam().getRankForPlayer(id).isMemberOrBetter()) {
            return Outcome.fail("penguteams.claims.trust.is_member", name, teamName(data));
        }
        TrustLevel current = holder.getTrustLevel(id);
        if (current == level) {
            return Outcome.fail("penguteams.claims.trust.already", name, level.getDisplayName(), holder.describe());
        }
        if (current != null && !authority.canChange(current)) {
            return Outcome.fail("penguteams.claims.trust.manager_protected", name);
        }
        holder.setTrust(id, target.getName(), level);
        notifyPlayer(server, id, Component.translatable("penguteams.claims.trust.notify_granted",
                playerName(actor.getName()), level.getDisplayName(), holder.describe()));
        ClaimsModule.LOGGER.info("{} gave {} {} trust in {} of team {}", actor.getName(), target.getName(),
                level.getSerializedName(), holder instanceof ClaimRegion r ? "claim #" + r.getId() : "all claims", data.getTeam().getShortName());
        return Outcome.ok(1, current == null
                ? Component.translatable("penguteams.claims.trust.granted", name, level.getDisplayName(), holder.describe())
                : Component.translatable("penguteams.claims.trust.changed", name, current.getDisplayName(), level.getDisplayName(), holder.describe()));
    }

    /** Removes {@code target}'s trust, notifies the target when online and logs it. */
    public static Outcome revoke(MinecraftServer server, TrustTarget holder, Authority authority, GameProfile actor, GameProfile target) {
        ChunkTeamDataImpl data = holder.ownerData();
        Outcome pre = checkManage(holder, authority);
        if (pre != null) {
            return pre;
        }
        UUID id = target.getId();
        MutableComponent name = playerName(target.getName());
        TrustLevel current = holder.getTrustLevel(id);
        if (current == null) {
            if (holder != data && data.getTrustLevel(id) != null) {
                return Outcome.fail("penguteams.claims.untrust.team_wide", name, teamName(data), target.getName());
            }
            return Outcome.fail("penguteams.claims.untrust.not_trusted", name, holder.describe());
        }
        if (!authority.canChange(current)) {
            return Outcome.fail("penguteams.claims.trust.manager_protected", name);
        }
        holder.setTrust(id, target.getName(), null);
        notifyPlayer(server, id, Component.translatable("penguteams.claims.untrust.notify_removed", playerName(actor.getName()), holder.describe()));
        ClaimsModule.LOGGER.info("{} removed the trust of {} in {} of team {}", actor.getName(), target.getName(),
                holder instanceof ClaimRegion r ? "claim #" + r.getId() : "all claims", data.getTeam().getShortName());
        return Outcome.ok(1, Component.translatable("penguteams.claims.untrust.removed", name, holder.describe()));
    }

    /**
     * Removes every entry the user may remove (managers stay when the user only has {@link Authority#MANAGER});
     * {@code note} then says how many were kept.
     */
    public static Outcome revokeAll(MinecraftServer server, TrustTarget holder, Authority authority, GameProfile actor) {
        ChunkTeamDataImpl data = holder.ownerData();
        Outcome pre = checkManage(holder, authority);
        if (pre != null) {
            return pre;
        }
        if (holder.getTrustedPlayers().isEmpty()) {
            return Outcome.fail("penguteams.claims.trustlist.empty", holder.describe());
        }
        int removed = 0;
        int kept = 0;
        for (TrustedPlayer entry : new ArrayList<>(holder.getTrustedPlayers().values())) {
            if (!authority.canChange(entry.level())) {
                kept++;
                continue;
            }
            holder.setTrust(entry.id(), entry.name(), null);
            removed++;
            notifyPlayer(server, entry.id(), Component.translatable("penguteams.claims.untrust.notify_removed", playerName(actor.getName()), holder.describe()));
        }
        ClaimsModule.LOGGER.info("{} removed {} trusted players from the claims of team {}", actor.getName(), removed, data.getTeam().getShortName());
        Component note = kept > 0 ? Component.translatable("penguteams.claims.untrust.kept_managers", kept).withStyle(ChatFormatting.GRAY) : null;
        return new Outcome(true, removed, Component.translatable("penguteams.claims.untrust.all", removed, holder.describe()), note);
    }

    /** The player's current name if the server knows it, else the name stored with the trust entry. */
    public static String currentName(TrustedPlayer entry) {
        if (TeamsAPI.api().isManagerLoaded()) {
            return TeamsAPI.api().getManager().getPlayerNameString(entry.id()).orElse(entry.name());
        }
        return entry.name();
    }

    // ---------------------------------------------------------------- claims

    /** Releases every claim of the team (as {@code /abandonallclaims confirm} does). */
    public static Outcome abandonAll(CommandSourceStack source, ChunkTeamDataImpl data) {
        if (data.getClaimedChunks().isEmpty()) {
            return Outcome.fail("penguteams.claims.abandonall.none", teamName(data));
        }
        int n = 0;
        for (ClaimedChunkImpl c : new ArrayList<>(data.getClaimedChunks())) {
            if (data.unclaim(source, c.getPos(), false, true).isSuccess()) {
                n++;
            }
        }
        data.markDirty();
        ClaimsModule.LOGGER.info("{} abandoned {} claims of team {}", source.getTextName(), n, data.getTeam().getShortName());
        return Outcome.ok(n, Component.translatable("penguteams.claims.commands.unclaimed", n));
    }

    /** Claimed and force-loaded chunk counts per dimension id ({@code [claimed, forceLoaded]}), sorted by id. */
    public static Map<String, int[]> claimCounts(ChunkTeamDataImpl data) {
        Map<String, int[]> perDim = new TreeMap<>();
        for (ClaimedChunkImpl c : data.getClaimedChunks()) {
            int[] counts = perDim.computeIfAbsent(c.getPos().dimension().location().toString(), k -> new int[2]);
            counts[0]++;
            if (c.isForceLoaded()) {
                counts[1]++;
            }
        }
        return perDim;
    }

    // ---------------------------------------------------------------- helpers

    static Component teamName(ChunkTeamDataImpl data) {
        return data.getTeam().getColoredName();
    }

    static MutableComponent playerName(String name) {
        return Component.literal(name).withStyle(ChatFormatting.YELLOW);
    }

    private static void notifyPlayer(MinecraftServer server, UUID id, Component message) {
        ServerPlayer target = server.getPlayerList().getPlayer(id);
        if (target != null) {
            target.sendSystemMessage(message.copy().withStyle(ChatFormatting.GOLD));
        }
    }
}
