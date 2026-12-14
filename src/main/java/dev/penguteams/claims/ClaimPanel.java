package dev.penguteams.claims;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import dev.penguteams.claims.ClaimActions.Authority;
import dev.penguteams.claims.api.TrustLevel;
import dev.penguteams.claims.api.TrustedPlayer;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimRegion;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.net.ClaimPanelPayload;
import dev.penguteams.claims.net.SendGeneralDataPayload;
import dev.penguteams.core.config.Tristate;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.Team;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * The in-game claim panel (opened from JourneyMap's map menu, the toolbar, or {@code /claimmenu}): describes the claim
 * at a chunk, and applies the same actions as the claim commands and the web panel through {@link RegionActions} and
 * {@link ClaimActions}. Data goes to the client as a small JSON document. Server thread only.
 */
public final class ClaimPanel {
    private static final int MAX_ARG = 64;

    private ClaimPanel() {
    }

    /** Applies {@code action} for the claim at the chunk and sends the player the fresh panel (and the outcome). */
    public static void handle(ServerPlayer player, String dimId, int cx, int cz, String action, String arg, boolean open) {
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        if (m == null) {
            return;
        }
        ResourceLocation rl = ResourceLocation.tryParse(dimId);
        ResourceKey<Level> dim = rl == null ? player.level().dimension() : ResourceKey.create(Registries.DIMENSION, rl);
        ChunkDimPos pos = new ChunkDimPos(dim, cx, cz);
        String a = action == null ? "info" : action.toLowerCase(Locale.ROOT);
        String v = arg == null ? "" : arg.length() > MAX_ARG ? arg.substring(0, MAX_ARG) : arg;
        ClaimActions.Outcome outcome = null;
        try {
            outcome = apply(player, m, pos, a, v);
        } catch (RuntimeException ex) {
            ClaimsModule.LOGGER.warn("Claim panel action {} failed for {}", a, player.getGameProfile().getName(), ex);
            outcome = ClaimActions.Outcome.fail("penguteams.claims.panel.error");
        }
        JsonObject o = describe(player, m, pos);
        o.addProperty("open", open);
        if (outcome != null) {
            o.addProperty("ok", outcome.success());
            String msg = outcome.message().getString();
            if (outcome.note() != null) {
                msg += "\n" + outcome.note().getString();
            }
            o.addProperty("message", msg);
        }
        NetworkHelper.sendTo(player, new ClaimPanelPayload(o.toString()));
    }

    private static boolean op(ServerPlayer p) {
        return dev.penguteams.core.integration.permissions.CommandPerms.isAdmin(p);
    }

    @Nullable
    private static ClaimRegion regionAt(ClaimedChunkManagerImpl m, ChunkDimPos pos) {
        ClaimedChunkImpl chunk = m.getChunk(pos);
        return chunk == null ? null : chunk.getRegion();
    }

    @Nullable
    private static ClaimActions.Outcome apply(ServerPlayer player, ClaimedChunkManagerImpl m, ChunkDimPos pos, String action, String arg) {
        UUID id = player.getUUID();
        boolean op = op(player);
        MinecraftServer server = player.server;
        if (action.equals("info")) {
            return null;
        }
        if (action.equals("mode")) {
            Boolean current = RegionActions.claimMode(m, id);
            boolean personal = arg.equals("toggle") ? current == null || !current : arg.equals("personal");
            return RegionActions.setClaimMode(m, id, personal);
        }
        ClaimRegion r = regionAt(m, pos);
        if (r == null) {
            return ClaimActions.Outcome.fail("penguteams.claims.region.none_here");
        }
        ChunkTeamDataImpl owner = r.ownerData();
        switch (action) {
            case "rename":
                return RegionActions.rename(r, id, player.getGameProfile().getName(), op, arg.trim());
            case "flag": {
                String[] kv = arg.split("=", 2);
                ClaimRegion.Flag f = ClaimRegion.Flag.byName(kv[0]);
                Tristate t = kv.length < 2 ? null : switch (kv[1]) {
                    case "allow" -> Tristate.TRUE;
                    case "deny" -> Tristate.FALSE;
                    case "default" -> Tristate.DEFAULT;
                    default -> null;
                };
                return f == null || t == null ? ClaimActions.Outcome.fail("penguteams.claims.panel.error") : RegionActions.setFlag(r, id, op, f, t);
            }
            case "public": {
                TrustLevel level = arg.equals("none") ? null : TrustLevel.byName(arg);
                if (!arg.equals("none") && (level == null || level == TrustLevel.MANAGER)) {
                    return ClaimActions.Outcome.fail("penguteams.claims.panel.error");
                }
                return RegionActions.setPublic(r, id, op, level);
            }
            case "trust": {
                String[] kv = arg.split("=", 2);
                TrustLevel level = kv.length < 2 ? TrustLevel.BUILD : TrustLevel.byName(kv[1]);
                if (level == null) {
                    return ClaimActions.Outcome.fail("penguteams.claims.panel.error");
                }
                Authority authority = ClaimActions.authority(r, id, op);
                ClaimActions.Outcome pre = ClaimActions.checkGrant(r, authority, level);
                if (pre != null) {
                    return pre;
                }
                Optional<GameProfile> target = findPlayer(server, kv[0].trim());
                if (target.isEmpty()) {
                    return ClaimActions.Outcome.fail("penguteams.claims.panel.unknown_player", kv[0].trim());
                }
                return ClaimActions.grant(server, r, authority, player.getGameProfile(), target.get(), level);
            }
            case "untrust": {
                Authority authority = ClaimActions.authority(r, id, op);
                ClaimActions.Outcome pre = ClaimActions.checkManage(r, authority);
                if (pre != null) {
                    return pre;
                }
                GameProfile target = null;
                for (TrustedPlayer e : r.getTrustedPlayers().values()) {
                    if (e.id().toString().equals(arg) || ClaimActions.currentName(e).equalsIgnoreCase(arg)) {
                        target = new GameProfile(e.id(), ClaimActions.currentName(e));
                    }
                }
                if (target == null) {
                    return ClaimActions.Outcome.fail("penguteams.claims.panel.unknown_player", arg);
                }
                return ClaimActions.revoke(server, r, authority, player.getGameProfile(), target);
            }
            case "color": {
                Team team = owner.getTeam();
                if (!canColor(team, id, op)) {
                    return ClaimActions.Outcome.fail("penguteams.claims.color.officer_only");
                }
                dev.penguteams.core.icon.Color4I c = ClaimColors.parse(arg);
                if (c == null) {
                    return ClaimActions.Outcome.fail("penguteams.claims.color.bad", arg);
                }
                ClaimColors.set(team, c);
                return ClaimActions.Outcome.ok(1, team.isPlayerTeam()
                        ? Component.translatable("penguteams.claims.color.set_personal", ClaimColors.hex(c))
                        : Component.translatable("penguteams.claims.color.set_team", team.getDisplayName(), ClaimColors.hex(c)));
            }
            case "claimcolor":
                return RegionActions.setColor(r, id, op, arg);
            case "abandon": {
                ClaimActions.Outcome o = RegionActions.abandon(player.createCommandSourceStack(), r, id, op);
                if (o.success()) {
                    SendGeneralDataPayload.send(owner, owner.getTeam().getOnlineMembers());
                }
                return o;
            }
            default:
                return ClaimActions.Outcome.fail("penguteams.claims.panel.error");
        }
    }

    /** Your own personal claims, or a party's claims for its officers and owner (or an admin). */
    public static boolean canColor(Team team, UUID id, boolean op) {
        return op || (team.isPlayerTeam() ? team.getId().equals(id) : team.getRankForPlayer(id).isOfficerOrBetter());
    }

    private static Optional<GameProfile> findPlayer(MinecraftServer server, String name) {
        if (name.isEmpty() || name.length() > 16) {
            return Optional.empty();
        }
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) {
            return Optional.of(online.getGameProfile());
        }
        return server.getProfileCache() == null ? Optional.empty() : server.getProfileCache().get(name);
    }

    /** What the player may know about the claim at {@code pos}, plus their claim mode and allowance. */
    public static JsonObject describe(ServerPlayer player, ClaimedChunkManagerImpl m, ChunkDimPos pos) {
        UUID id = player.getUUID();
        boolean op = op(player);
        JsonObject o = new JsonObject();
        o.addProperty("dim", pos.dimension().location().toString());
        o.addProperty("cx", pos.x());
        o.addProperty("cz", pos.z());
        Boolean mode = RegionActions.claimMode(m, id);
        o.addProperty("mode", mode == null ? "none" : mode ? "personal" : "team");
        ChunkTeamDataImpl personal = m.getPersonalData(id);
        if (personal != null) {
            RegionActions.Allowance a = RegionActions.allowance(personal, player);
            JsonObject al = new JsonObject();
            al.addProperty("total", a.total());
            al.addProperty("personalUsed", a.personalUsed());
            al.addProperty("contribution", a.contribution());
            al.addProperty("nextMinutes", a.nextMinutes());
            if (a.team() != null) {
                al.addProperty("team", a.team().getDisplayName());
                al.addProperty("teamUsed", a.teamUsed());
                al.addProperty("teamLimit", a.teamLimit());
            }
            o.add("allowance", al);
        }
        ClaimRegion r = regionAt(m, pos);
        if (r == null) {
            return o;
        }
        ChunkTeamDataImpl data = r.ownerData();
        Team team = data.getTeam();
        JsonObject c = new JsonObject();
        c.addProperty("id", r.getId());
        c.addProperty("name", r.getName());
        c.addProperty("displayName", r.hasName() ? r.getName() : "Claim #" + r.getId());
        c.addProperty("team", team.getDisplayName());
        c.addProperty("color", team.getColor().rgb());
        c.addProperty("personal", team.isPlayerTeam());
        c.addProperty("chunks", r.size());
        int[] centre = r.centre();
        c.addProperty("x", centre[0]);
        c.addProperty("z", centre[1]);
        c.addProperty("canEdit", ClaimActions.canEditRegion(r, id, op));
        c.addProperty("canColor", canColor(team, id, op));
        c.addProperty("ownColor", r.getColor());
        c.addProperty("effectiveColor", r.effectiveColor());
        JsonObject flags = new JsonObject();
        for (ClaimRegion.Flag f : ClaimRegion.Flag.values()) {
            Tristate t = r.getFlag(f);
            JsonObject fo = new JsonObject();
            fo.addProperty("value", t == Tristate.DEFAULT ? "default" : t == Tristate.TRUE ? "allow" : "deny");
            fo.addProperty("teamDefault", RegionActions.teamDefault(r, f));
            flags.add(f.id, fo);
        }
        c.add("flags", flags);
        c.addProperty("public", r.getPublicTrust() == null ? "none" : r.getPublicTrust().getSerializedName());
        Authority authority = ClaimActions.authority(r, id, op);
        boolean canSeeTrust = ClaimActions.canViewTrust(data, id, op) || r.getTrustLevel(id) != null;
        c.addProperty("canManageTrust", authority.canManage());
        if (canSeeTrust) {
            List<TrustedPlayer> entries = new ArrayList<>(r.getTrustedPlayers().values());
            entries.sort(Comparator.comparingInt((TrustedPlayer e) -> -e.level().ordinal())
                    .thenComparing(e -> ClaimActions.currentName(e).toLowerCase(Locale.ROOT)));
            JsonArray arr = new JsonArray();
            for (TrustedPlayer e : entries) {
                JsonObject t = new JsonObject();
                t.addProperty("name", ClaimActions.currentName(e));
                t.addProperty("level", e.level().getSerializedName());
                t.addProperty("editable", authority.canChange(e.level()));
                arr.add(t);
            }
            c.add("trusted", arr);
        }
        TrustLevel mine = r.getTrustLevel(id);
        TrustLevel teamMine = data.getTrustLevel(id);
        TrustLevel best = mine == null ? teamMine : teamMine == null ? mine : mine.ordinal() >= teamMine.ordinal() ? mine : teamMine;
        c.addProperty("myTrust", data.isTeamMember(id) ? "member" : data.isAlly(id) ? "ally" : best == null ? "none" : best.getSerializedName());
        JsonArray levels = new JsonArray();
        for (TrustLevel l : TrustLevel.values()) {
            if (authority.canGrant(l)) {
                levels.add(l.getSerializedName());
            }
        }
        c.add("grantable", levels);
        o.add("claim", c);
        return o;
    }

    /** Tells the player's client their claim mode (toolbar toggles), without opening anything. */
    public static void syncMode(ServerPlayer player) {
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        if (m != null) {
            JsonObject o = describe(player, m, new ChunkDimPos(player));
            o.addProperty("open", false);
            NetworkHelper.sendTo(player, new ClaimPanelPayload(o.toString()));
        }
    }

    /** {@code /claimmenu}: opens the panel for the chunk the player stands in. */
    public static void open(ServerPlayer player) {
        ChunkDimPos pos = new ChunkDimPos(player);
        handle(player, pos.dimension().location().toString(), pos.x(), pos.z(), "info", "", true);
    }

}
