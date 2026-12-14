package dev.penguteams.teams.data;

import dev.penguteams.teams.TeamsModule;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.config.TeamsServerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Agreed wars between two parties. One officer declares (with a length), an officer of the other party accepts within
 * {@link #DECLARATION_MS}; then, until the war ends, members of the two parties may hurt each other in claims and may
 * break, place and use blocks in each other's claims (team claims and the personal claims of members).
 * <p>
 * A party is in at most one war at a time. The war itself is saved with both parties ({@link PartyTeam}); open
 * declarations only live in memory. All methods run on the server thread.
 */
public final class PartyWars {
    public static final long DECLARATION_MS = 10L * 60L * 1000L;
    private static final long HOUR_MS = 3_600_000L;

    /** An open declaration by {@code from} against the party it is stored under. */
    public record Declaration(UUID from, int minutes, long expires) {
    }

    /** target party -> (declaring party -> declaration) */
    private static final Map<UUID, Map<UUID, Declaration>> DECLARATIONS = new HashMap<>();
    /** war key (smaller id + larger id) -> boss bar shown to both parties */
    private static final Map<String, ServerBossEvent> BARS = new HashMap<>();
    private static int tick;

    private PartyWars() {
    }

    // ---------------------------------------------------------------- queries

    @Nullable
    public static PartyTeam enemyOf(PartyTeam party) {
        if (party.warEnemy == null || party.warEnd <= System.currentTimeMillis()) {
            return null;
        }
        return party.manager.getTeamByID(party.warEnemy).orElse(null) instanceof PartyTeam p ? p : null;
    }

    /** The party a player's claims count for: their party, or the party holding a solo player's team. */
    @Nullable
    private static PartyTeam partyOf(@Nullable Team team) {
        if (team == null) {
            return null;
        }
        if (team instanceof PartyTeam p) {
            return p;
        }
        TeamManagerImpl mgr = TeamManagerImpl.INSTANCE;
        if (mgr != null && team.isPlayerTeam()) {
            return mgr.getTeamForPlayerID(team.getId()).orElse(null) instanceof PartyTeam p ? p : null;
        }
        return null;
    }

    /** True while the two players' parties are at war with each other. */
    public static boolean atWar(UUID playerA, UUID playerB) {
        TeamManagerImpl mgr = TeamManagerImpl.INSTANCE;
        if (mgr == null) {
            return false;
        }
        PartyTeam a = mgr.getTeamForPlayerID(playerA).orElse(null) instanceof PartyTeam p ? p : null;
        PartyTeam b = mgr.getTeamForPlayerID(playerB).orElse(null) instanceof PartyTeam p ? p : null;
        return a != null && b != null && a != b && enemyOf(a) == b;
    }

    /** True when {@code player} may raid claims of {@code claimOwner} (a team, or a member's personal team) right now. */
    public static boolean canRaid(UUID player, @Nullable Team claimOwner) {
        TeamManagerImpl mgr = TeamManagerImpl.INSTANCE;
        if (mgr == null || claimOwner == null || claimOwner.isServerTeam()) {
            return false;
        }
        PartyTeam own = mgr.getTeamForPlayerID(player).orElse(null) instanceof PartyTeam p ? p : null;
        PartyTeam target = partyOf(claimOwner);
        return own != null && target != null && own != target && enemyOf(own) == target;
    }

    public static Map<UUID, Declaration> declarationsAgainst(PartyTeam party) {
        Map<UUID, Declaration> m = DECLARATIONS.get(party.getId());
        if (m == null) {
            return Map.of();
        }
        long now = System.currentTimeMillis();
        m.values().removeIf(d -> d.expires() <= now);
        return Map.copyOf(m);
    }

    /** The open declaration {@code from} made against someone, if any (target id -> declaration). */
    public static Map<UUID, Declaration> declarationsBy(PartyTeam from) {
        Map<UUID, Declaration> out = new HashMap<>();
        long now = System.currentTimeMillis();
        DECLARATIONS.forEach((target, m) -> {
            Declaration d = m.get(from.getId());
            if (d != null && d.expires() > now) {
                out.put(target, d);
            }
        });
        return out;
    }

    public static long cooldownUntil(PartyTeam a, PartyTeam b) {
        return a.warCooldowns.getOrDefault(b.getId(), 0L);
    }

    // ---------------------------------------------------------------- actions

    private static PartyTeam.AllianceResult check(UUID actor, PartyTeam own, PartyTeam other) {
        if (!TeamsServerConfig.WARS_ENABLED.get()) {
            return PartyTeam.AllianceResult.fail("penguteams.teams.war.disabled");
        }
        if (!own.getRankForPlayer(actor).isOfficerOrBetter()) {
            return PartyTeam.AllianceResult.fail("penguteams.teams.war.not_officer");
        }
        if (own == other) {
            return PartyTeam.AllianceResult.fail("penguteams.teams.war.self");
        }
        if (own.isAlliedWith(other.getId())) {
            return PartyTeam.AllianceResult.fail("penguteams.teams.war.allied", other.getColoredName());
        }
        PartyTeam e = enemyOf(own);
        if (e != null) {
            return PartyTeam.AllianceResult.fail("penguteams.teams.war.busy_self", e.getColoredName());
        }
        if (enemyOf(other) != null) {
            return PartyTeam.AllianceResult.fail("penguteams.teams.war.busy_other", other.getColoredName());
        }
        long cd = Math.max(cooldownUntil(own, other), cooldownUntil(other, own));
        long now = System.currentTimeMillis();
        if (cd > now) {
            long hours = Math.max(1L, (cd - now + HOUR_MS - 1) / HOUR_MS);
            return PartyTeam.AllianceResult.fail("penguteams.teams.war.cooldown", other.getColoredName(), String.valueOf(hours));
        }
        return null;
    }

    public static PartyTeam.AllianceResult declare(UUID actor, PartyTeam own, PartyTeam other, int minutes) {
        PartyTeam.AllianceResult pre = check(actor, own, other);
        if (pre != null) {
            return pre;
        }
        int min = TeamsServerConfig.MIN_WAR_MINUTES.get();
        int max = Math.max(min, TeamsServerConfig.MAX_WAR_MINUTES.get());
        if (minutes < min || minutes > max) {
            return PartyTeam.AllianceResult.fail("penguteams.teams.war.bad_length", String.valueOf(min), String.valueOf(max));
        }
        // the other side already declared on us: accepting it is what this means
        Declaration theirs = DECLARATIONS.getOrDefault(own.getId(), Map.of()).get(other.getId());
        if (theirs != null && theirs.expires() > System.currentTimeMillis()) {
            return accept(actor, own, other);
        }
        DECLARATIONS.computeIfAbsent(other.getId(), k -> new HashMap<>())
                .put(own.getId(), new Declaration(own.getId(), minutes, System.currentTimeMillis() + DECLARATION_MS));
        own.sendMessage(actor, Component.translatable("penguteams.teams.war.declared_log", other.getColoredName(), String.valueOf(minutes)).withStyle(ChatFormatting.GOLD));
        Component accept = Component.translatable("penguteams.teams.war.click_accept").withStyle(Style.EMPTY.withColor(ChatFormatting.RED)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/penguteams team party war accept " + own.getId())));
        Component decline = Component.translatable("penguteams.teams.war.click_decline").withStyle(Style.EMPTY.withColor(ChatFormatting.GRAY)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/penguteams team party war decline " + own.getId())));
        boolean anyOfficer = false;
        for (ServerPlayer p : other.getOnlineMembers()) {
            if (other.getRankForPlayer(p.getUUID()).isOfficerOrBetter()) {
                anyOfficer = true;
                p.displayClientMessage(Component.translatable("penguteams.teams.war.incoming", own.getColoredName(), String.valueOf(minutes))
                        .withStyle(ChatFormatting.GOLD).append(" ").append(accept).append(" ").append(decline), false);
            } else {
                p.displayClientMessage(Component.translatable("penguteams.teams.war.incoming_member", own.getColoredName(), String.valueOf(minutes))
                        .withStyle(ChatFormatting.GOLD), false);
            }
        }
        return PartyTeam.AllianceResult.ok(anyOfficer ? "penguteams.teams.war.declared" : "penguteams.teams.war.declared_offline",
                other.getColoredName(), String.valueOf(DECLARATION_MS / 60000L));
    }

    public static PartyTeam.AllianceResult accept(UUID actor, PartyTeam own, PartyTeam other) {
        Map<UUID, Declaration> m = DECLARATIONS.get(own.getId());
        Declaration d = m == null ? null : m.get(other.getId());
        if (d == null || d.expires() <= System.currentTimeMillis()) {
            return PartyTeam.AllianceResult.fail("penguteams.teams.war.no_declaration", other.getColoredName());
        }
        PartyTeam.AllianceResult pre = check(actor, own, other);
        if (pre != null) {
            return pre;
        }
        m.remove(other.getId());
        // neither party may have other open declarations once at war
        DECLARATIONS.values().forEach(x -> {
            x.remove(own.getId());
            x.remove(other.getId());
        });
        DECLARATIONS.remove(own.getId());
        DECLARATIONS.remove(other.getId());
        long now = System.currentTimeMillis();
        long end = now + d.minutes() * 60_000L;
        own.setWar(other.getId(), now, end);
        other.setWar(own.getId(), now, end);
        Component started = Component.translatable("penguteams.teams.war.started", other.getColoredName(), own.getColoredName(), String.valueOf(d.minutes()))
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
        broadcast(own, started);
        own.recordSystemMessage(started);
        other.recordSystemMessage(started);
        TeamsModule.LOGGER.info("War started: {} vs {} for {} minutes", other.getShortName(), own.getShortName(), d.minutes());
        warChanged(own, other);
        return PartyTeam.AllianceResult.ok("penguteams.teams.war.accepted", other.getColoredName());
    }

    public static PartyTeam.AllianceResult decline(UUID actor, PartyTeam own, PartyTeam other) {
        if (!own.getRankForPlayer(actor).isOfficerOrBetter()) {
            return PartyTeam.AllianceResult.fail("penguteams.teams.war.not_officer");
        }
        Map<UUID, Declaration> theirs = DECLARATIONS.get(own.getId());
        boolean declined = theirs != null && theirs.remove(other.getId()) != null;
        Map<UUID, Declaration> ours = DECLARATIONS.get(other.getId());
        boolean withdrawn = ours != null && ours.remove(own.getId()) != null;
        if (!declined && !withdrawn) {
            return PartyTeam.AllianceResult.fail("penguteams.teams.war.no_declaration", other.getColoredName());
        }
        if (declined) {
            other.sendMessage(net.minecraft.Util.NIL_UUID, Component.translatable("penguteams.teams.war.declined_log", own.getColoredName()).withStyle(ChatFormatting.GRAY));
        }
        return PartyTeam.AllianceResult.ok(declined ? "penguteams.teams.war.declined" : "penguteams.teams.war.withdrawn", other.getColoredName());
    }

    /** Ends a war early (admin) or when its time is up. */
    public static void end(PartyTeam a, @Nullable PartyTeam b, boolean early) {
        long now = System.currentTimeMillis();
        long cooldown = TeamsServerConfig.WAR_COOLDOWN_HOURS.get() * HOUR_MS;
        a.endWar(b == null ? null : b.getId(), cooldown > 0 ? now + cooldown : 0L);
        if (b != null) {
            b.endWar(a.getId(), cooldown > 0 ? now + cooldown : 0L);
            Component over = Component.translatable(early ? "penguteams.teams.war.ended_early" : "penguteams.teams.war.ended", a.getColoredName(), b.getColoredName())
                    .withStyle(ChatFormatting.GREEN);
            broadcast(a, over);
            a.recordSystemMessage(over);
            b.recordSystemMessage(over);
            TeamsModule.LOGGER.info("War ended: {} vs {}", a.getShortName(), b.getShortName());
            warChanged(a, b);
        }
        removeBar(a.getId(), b == null ? null : b.getId());
    }

    /** A party is being deleted: end its war and forget its declarations. */
    static void forget(PartyTeam deleted) {
        PartyTeam e = enemyOf(deleted);
        if (e != null) {
            end(e, deleted, true);
        }
        DECLARATIONS.remove(deleted.getId());
        DECLARATIONS.values().forEach(m -> m.remove(deleted.getId()));
    }

    private static void warChanged(PartyTeam a, PartyTeam b) {
        a.manager.syncToAll(a, b);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new dev.penguteams.teams.api.event.TeamEvent.Updated(a));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new dev.penguteams.teams.api.event.TeamEvent.Updated(b));
    }

    private static void broadcast(PartyTeam any, Component msg) {
        MinecraftServer server = any.manager.getServer();
        if (server != null) {
            server.getPlayerList().broadcastSystemMessage(msg, false);
        }
    }

    // ---------------------------------------------------------------- ticking

    public static void tick(MinecraftServer server) {
        if (++tick % 20 != 0) {
            return;
        }
        TeamManagerImpl mgr = TeamManagerImpl.INSTANCE;
        if (mgr == null) {
            return;
        }
        long now = System.currentTimeMillis();
        DECLARATIONS.values().forEach(m -> m.values().removeIf(d -> d.expires() <= now));
        DECLARATIONS.values().removeIf(Map::isEmpty);
        Set<String> live = new HashSet<>();
        List<PartyTeam> ended = new ArrayList<>();
        for (Team t : mgr.getTeams()) {
            if (!(t instanceof PartyTeam p) || p.warEnemy == null) {
                continue;
            }
            if (p.warEnd <= now) {
                ended.add(p);
                continue;
            }
            PartyTeam e = mgr.getTeamByID(p.warEnemy).orElse(null) instanceof PartyTeam x ? x : null;
            if (e == null) {
                ended.add(p);
                continue;
            }
            String key = key(p.getId(), e.getId());
            if (!live.add(key)) {
                continue;
            }
            ServerBossEvent bar = BARS.computeIfAbsent(key, k -> {
                ServerBossEvent b = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
                b.setDarkenScreen(false);
                return b;
            });
            long left = p.warEnd - now;
            long total = Math.max(1L, p.warEnd - p.warStart);
            bar.setProgress(Math.max(0F, Math.min(1F, left / (float) total)));
            bar.setName(Component.translatable("penguteams.teams.war.bar", p.getColoredName(), e.getColoredName(), formatLeft(left)));
            Set<ServerPlayer> want = new HashSet<>(p.getOnlineMembers());
            want.addAll(e.getOnlineMembers());
            for (ServerPlayer sp : List.copyOf(bar.getPlayers())) {
                if (!want.contains(sp)) {
                    bar.removePlayer(sp);
                }
            }
            want.forEach(bar::addPlayer);
        }
        for (PartyTeam p : ended) {
            if (p.warEnemy != null) {
                PartyTeam e = mgr.getTeamByID(p.warEnemy).orElse(null) instanceof PartyTeam x ? x : null;
                end(p, e, false);
            }
        }
        for (Iterator<Map.Entry<String, ServerBossEvent>> it = BARS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, ServerBossEvent> e = it.next();
            if (!live.contains(e.getKey())) {
                e.getValue().removeAllPlayers();
                it.remove();
            }
        }
    }

    public static void clear() {
        DECLARATIONS.clear();
        BARS.values().forEach(ServerBossEvent::removeAllPlayers);
        BARS.clear();
    }

    private static void removeBar(UUID a, @Nullable UUID b) {
        if (b == null) {
            return;
        }
        ServerBossEvent bar = BARS.remove(key(a, b));
        if (bar != null) {
            bar.removeAllPlayers();
        }
    }

    private static String key(UUID a, UUID b) {
        return a.compareTo(b) < 0 ? a + "+" + b : b + "+" + a;
    }

    public static String formatLeft(long ms) {
        long s = Math.max(0L, ms / 1000L);
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
    }
}
