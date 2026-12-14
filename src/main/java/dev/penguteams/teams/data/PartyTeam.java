package dev.penguteams.teams.data;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.event.PlayerTransferredTeamOwnershipEvent;
import dev.penguteams.teams.api.event.AllyChatEvent;
import dev.penguteams.teams.api.event.TeamAllyEvent;
import dev.penguteams.teams.api.property.TeamProperties;
import dev.penguteams.teams.config.TeamsServerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import dev.penguteams.teams.TeamsModule;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A party: one owner, officers, members, plus allies and pending invitations. */
public class PartyTeam extends AbstractTeam {
    UUID owner = Util.NIL_UUID;
    private final Set<UUID> alliedTeams = new LinkedHashSet<>();
    private final Set<UUID> allianceRequests = new LinkedHashSet<>();
    /** Ally chat lines this party sent or received, oldest first, at most {@link #ALLY_CHAT_HISTORY}. */
    private final Deque<AllyMessage> allyChat = new ArrayDeque<>();
    public static final int ALLY_CHAT_HISTORY = 100;
    /** Party this one is at war with until {@link #warEnd} (see {@link PartyWars}), or null. */
    @Nullable
    UUID warEnemy;
    long warStart;
    long warEnd;
    /** Other party -> time until which a new war with it can't start. */
    final Map<UUID, Long> warCooldowns = new java.util.HashMap<>();

    /** One ally chat line. {@code date} is unique within a party's history (used for "since" paging). */
    public record AllyMessage(UUID sender, String senderName, UUID party, String partyName, long date, String text) {
    }

    public PartyTeam(TeamManagerImpl manager, UUID id) {
        super(manager, id);
    }

    @Override
    public TeamType getType() {
        return TeamType.PARTY;
    }

    @Override
    public boolean isPartyTeam() {
        return true;
    }

    @Override
    public UUID getOwner() {
        return owner;
    }

    public boolean isOwner(UUID playerId) {
        return owner.equals(playerId);
    }

    @Override
    protected void serializeExtraNBT(CompoundTag tag) {
        tag.putString("owner", owner.toString());
        ListTag allied = new ListTag();
        alliedTeams.forEach(id -> allied.add(StringTag.valueOf(id.toString())));
        tag.put("allied_teams", allied);
        ListTag requests = new ListTag();
        allianceRequests.forEach(id -> requests.add(StringTag.valueOf(id.toString())));
        tag.put("alliance_requests", requests);
        ListTag chat = new ListTag();
        for (AllyMessage m : allyChat) {
            CompoundTag c = new CompoundTag();
            c.putString("from", m.sender().toString());
            c.putString("name", m.senderName());
            c.putString("party", m.party().toString());
            c.putString("party_name", m.partyName());
            c.putLong("date", m.date());
            c.putString("text", m.text());
            chat.add(c);
        }
        tag.put("ally_chat", chat);
        if (warEnemy != null) {
            CompoundTag war = new CompoundTag();
            war.putString("enemy", warEnemy.toString());
            war.putLong("start", warStart);
            war.putLong("end", warEnd);
            tag.put("war", war);
        }
        long now = System.currentTimeMillis();
        CompoundTag cds = new CompoundTag();
        warCooldowns.forEach((id, until) -> {
            if (until > now) {
                cds.putLong(id.toString(), until);
            }
        });
        if (!cds.isEmpty()) {
            tag.put("war_cooldowns", cds);
        }
    }

    @Override
    public void deserializeNBT(CompoundTag tag, HolderLookup.Provider provider) {
        super.deserializeNBT(tag, provider);
        try {
            owner = UUID.fromString(tag.getString("owner"));
        } catch (IllegalArgumentException ex) {
            owner = Util.NIL_UUID;
        }
        alliedTeams.clear();
        allianceRequests.clear();
        readIds(tag.getList("allied_teams", Tag.TAG_STRING), alliedTeams);
        readIds(tag.getList("alliance_requests", Tag.TAG_STRING), allianceRequests);
        allyChat.clear();
        ListTag chat = tag.getList("ally_chat", Tag.TAG_COMPOUND);
        for (int i = 0; i < chat.size(); i++) {
            CompoundTag c = chat.getCompound(i);
            try {
                allyChat.addLast(new AllyMessage(UUID.fromString(c.getString("from")), c.getString("name"),
                        UUID.fromString(c.getString("party")), c.getString("party_name"), c.getLong("date"), c.getString("text")));
            } catch (IllegalArgumentException ex) {
                TeamsModule.LOGGER.warn("Ignoring a damaged ally chat line in team {}", getId());
            }
        }
        while (allyChat.size() > ALLY_CHAT_HISTORY) {
            allyChat.removeFirst();
        }
        warEnemy = null;
        warStart = warEnd = 0L;
        if (tag.contains("war", Tag.TAG_COMPOUND)) {
            CompoundTag war = tag.getCompound("war");
            try {
                warEnemy = UUID.fromString(war.getString("enemy"));
                warStart = war.getLong("start");
                warEnd = war.getLong("end");
            } catch (IllegalArgumentException ex) {
                TeamsModule.LOGGER.warn("Ignoring a damaged war entry in team {}", getId());
            }
        }
        warCooldowns.clear();
        CompoundTag cds = tag.getCompound("war_cooldowns");
        for (String key : cds.getAllKeys()) {
            try {
                warCooldowns.put(UUID.fromString(key), cds.getLong(key));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void readIds(ListTag list, Set<UUID> into) {
        for (int i = 0; i < list.size(); i++) {
            try {
                into.add(UUID.fromString(list.getString(i)));
            } catch (IllegalArgumentException ex) {
                TeamsModule.LOGGER.warn("Ignoring invalid team id '{}' in alliances of team {}", list.getString(i), getId());
            }
        }
    }


    private static UUID idOf(@Nullable CommandSourceStack source) {
        return source != null && source.getEntity() != null ? source.getEntity().getUUID() : Util.NIL_UUID;
    }

    private void checkCanGrow() throws CommandSyntaxException {
        if (TeamsServerConfig.limitedLives().isPresent() && getProperty(TeamProperties.LIVES_REMAINING) <= 0) {
            throw TeamArgument.OUT_OF_LIVES.create();
        }
        if (TeamsServerConfig.isPartyFull(getMembers().size())) {
            throw TeamArgument.PARTY_FULL.create(TeamsServerConfig.MAX_TEAM_SIZE.get());
        }
    }

    // ---------------------------------------------------------------- joining

    public int join(ServerPlayer player) throws CommandSyntaxException {
        return join(player, player.getGameProfile());
    }

    /** Moves the player (online or not) from their player team into this party as MEMBER. */
    public int join(@Nullable ServerPlayer player, GameProfile profile) throws CommandSyntaxException {
        UUID playerId = profile.getId();
        checkCanGrow();
        Team oldTeam = manager.getTeamForPlayerID(playerId).orElseThrow(() -> TeamArgument.TEAM_NOT_FOUND.create(playerId));
        if (!(oldTeam instanceof PlayerTeam playerTeam)) {
            throw TeamArgument.ALREADY_IN_PARTY.create();
        }
        playerTeam.setEffectiveTeam(this);
        ranks.put(playerId, TeamRank.MEMBER);
        String name = profile.getName() == null || profile.getName().isEmpty() ? manager.getPlayerName(playerId).getString() : profile.getName();
        sendMessage(Util.NIL_UUID, Component.translatable("penguteams.teams.message.joined", name).withStyle(ChatFormatting.GREEN));
        markDirty();
        playerTeam.ranks.remove(playerId);
        playerTeam.markDirty();
        playerTeam.updatePresence();
        manager.syncToAll(this, oldTeam);
        onPlayerChangeTeam(oldTeam, playerId, player, false);
        return Command.SINGLE_SUCCESS;
    }

    // ---------------------------------------------------------------- invitations

    public int invite(ServerPlayer inviter, Collection<GameProfile> profiles) throws CommandSyntaxException {
        if (!TeamUtils.canPlayerUseCommand(inviter, "penguteams.team.party.invite")) {
            throw TeamArgument.NO_PERMISSION.create();
        }
        return invite(inviter.getUUID(), inviter.getName(), profiles);
    }

    /** Invites players who are not in a party; online invitees get clickable accept/decline buttons. */
    public int invite(UUID inviterId, Component inviterName, Collection<GameProfile> profiles) throws CommandSyntaxException {
        checkCanGrow();
        boolean changed = false;
        for (GameProfile profile : profiles) {
            Team current = manager.getTeamForPlayerID(profile.getId()).orElse(null);
            if (current == null || current instanceof PartyTeam) {
                continue;
            }
            ranks.put(profile.getId(), TeamRank.INVITED);
            changed = true;
            markDirty();
            String name = profile.getName() == null || profile.getName().isEmpty() ? manager.getPlayerName(profile.getId()).getString() : profile.getName();
            sendMessage(inviterId, Component.translatable("penguteams.teams.message.invited", Component.literal(name).withStyle(ChatFormatting.YELLOW))
                    .withStyle(ChatFormatting.GREEN));
            ServerPlayer invitee = TeamUtils.getPlayerByUUID(manager.getServer(), profile.getId());
            if (invitee != null && !invitee.getUUID().equals(inviterId)) {
                invitee.displayClientMessage(Component.translatable("penguteams.teams.message.invite_sent", inviterName.copy().withStyle(ChatFormatting.YELLOW)), false);
                Component accept = commandButton("penguteams.teams.accept", ChatFormatting.GREEN, "/penguteams team party join " + getShortName());
                Component decline = commandButton("penguteams.teams.decline", ChatFormatting.RED, "/penguteams team party decline " + getShortName());
                invitee.displayClientMessage(Component.literal("[").append(accept).append("] [").append(decline).append("]"), false);
            }
        }
        if (changed) {
            manager.syncToAll(this);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static Component commandButton(String key, ChatFormatting color, String command) {
        return Component.translatable(key).withStyle(Style.EMPTY.withColor(color).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
    }

    // ---------------------------------------------------------------- kicking / ranks

    public int kick(CommandSourceStack from, Collection<GameProfile> players) throws CommandSyntaxException {
        return kick(idOf(from), players);
    }

    public int kick(UUID fromId, Collection<GameProfile> players) throws CommandSyntaxException {
        for (GameProfile profile : players) {
            UUID playerId = profile.getId();
            Team current = manager.getTeamForPlayerID(playerId).orElseThrow(TeamArgument.NOT_IN_PARTY::create);
            if (current != this) {
                throw TeamArgument.NOT_IN_PARTY.create();
            }
            if (isOwner(playerId)) {
                throw TeamArgument.CANT_KICK_OWNER.create();
            }
            PlayerTeam personal = manager.getPersonalTeamForPlayerID(playerId);
            personal.setEffectiveTeam(personal);
            personal.ranks.put(playerId, TeamRank.OWNER);
            ServerPlayer kicked = TeamUtils.getPlayerByUUID(manager.getServer(), playerId);
            sendMessage(fromId, Component.translatable("penguteams.teams.message.kicked",
                    manager.getPlayerName(playerId).copy().withStyle(ChatFormatting.YELLOW), getName()).withStyle(ChatFormatting.GOLD));
            personal.markDirty();
            ranks.remove(playerId);
            markDirty();
            personal.updatePresence();
            manager.syncToAll(this, personal);
            if (kicked != null) {
                kicked.displayClientMessage(Component.translatable("penguteams.teams.message.kicked",
                        kicked.getName().copy().withStyle(ChatFormatting.YELLOW), getName().copy().withStyle(ChatFormatting.AQUA)), false);
                updateCommands(kicked);
            }
            personal.onPlayerChangeTeam(this, playerId, kicked, false);
        }
        return Command.SINGLE_SUCCESS;
    }

    public int promote(ServerPlayer from, Collection<GameProfile> players) throws CommandSyntaxException {
        return changeRank(from.getUUID(), players, TeamRank.MEMBER, TeamRank.OFFICER);
    }

    public int promote(UUID fromId, Collection<GameProfile> players) throws CommandSyntaxException {
        return changeRank(fromId, players, TeamRank.MEMBER, TeamRank.OFFICER);
    }

    public int demote(ServerPlayer from, Collection<GameProfile> players) throws CommandSyntaxException {
        return changeRank(from.getUUID(), players, TeamRank.OFFICER, TeamRank.MEMBER);
    }

    public int demote(UUID fromId, Collection<GameProfile> players) throws CommandSyntaxException {
        return changeRank(fromId, players, TeamRank.OFFICER, TeamRank.MEMBER);
    }

    private int changeRank(UUID fromId, Collection<GameProfile> players, TeamRank required, TeamRank result) throws CommandSyntaxException {
        boolean changed = false;
        for (GameProfile profile : players) {
            UUID playerId = profile.getId();
            if (getRankForPlayer(playerId) != required) {
                if (required == TeamRank.MEMBER) {
                    throw TeamArgument.NOT_MEMBER.create(manager.getPlayerName(playerId), getName());
                }
                throw TeamArgument.NOT_OFFICER.create(manager.getPlayerName(playerId), getName());
            }
            ranks.put(playerId, result);
            Component name = manager.getPlayerName(playerId).copy().withStyle(ChatFormatting.YELLOW);
            if (result == TeamRank.OFFICER) {
                sendMessage(fromId, Component.translatable("penguteams.teams.message.promoted", name).withStyle(ChatFormatting.GREEN));
            } else {
                sendMessage(fromId, Component.translatable("penguteams.teams.message.demoted", name).withStyle(ChatFormatting.GOLD));
            }
            changed = true;
        }
        if (changed) {
            markDirty();
            manager.syncToAll(this);
        }
        return Command.SINGLE_SUCCESS;
    }

    // ---------------------------------------------------------------- ownership

    public int transferOwnership(CommandSourceStack from, Collection<GameProfile> toProfiles) throws CommandSyntaxException {
        GameProfile first = toProfiles.stream().findFirst().orElseThrow(() -> TeamArgument.TEAM_NOT_FOUND.create("?"));
        return transferOwnership(from, first);
    }

    public int transferOwnership(CommandSourceStack from, GameProfile toProfile) throws CommandSyntaxException {
        UUID newOwner = toProfile.getId();
        String displayName = toProfile.getName() == null || toProfile.getName().isEmpty() ? manager.getPlayerName(newOwner).getString() : toProfile.getName();
        if (!getMembers().contains(newOwner)) {
            throw TeamArgument.NOT_MEMBER.create(String.format("%s (%s)", displayName, newOwner), getName());
        }
        if (owner.equals(newOwner)) {
            from.sendFailure(Component.translatable("penguteams.teams.message.already_owner"));
            return 0;
        }
        ranks.put(owner, TeamRank.OFFICER);
        owner = newOwner;
        ranks.put(owner, TeamRank.OWNER);
        markDirty();
        ServerPlayer fromPlayer = from.getPlayer();
        if (fromPlayer != null) {
            updateCommands(fromPlayer);
        }
        ServerPlayer toPlayer = from.getServer().getPlayerList().getPlayer(newOwner);
        if (toPlayer != null) {
            NeoForge.EVENT_BUS.post(new PlayerTransferredTeamOwnershipEvent(this, fromPlayer, toPlayer));
            updateCommands(toPlayer);
        } else {
            NeoForge.EVENT_BUS.post(new PlayerTransferredTeamOwnershipEvent(this, fromPlayer, new GameProfile(newOwner, displayName)));
        }
        Component msg = Component.translatable("penguteams.teams.message.transfer_owner", Component.literal(displayName).withStyle(ChatFormatting.YELLOW))
                .withStyle(ChatFormatting.GREEN);
        sendMessage(fromPlayer == null ? Util.NIL_UUID : fromPlayer.getUUID(), msg);
        if (fromPlayer == null) {
            from.sendSystemMessage(msg);
        }
        manager.syncToAll(this);
        return Command.SINGLE_SUCCESS;
    }

    // ---------------------------------------------------------------- leaving

    /** The player goes back to their player team; the party is deleted when it becomes empty. */
    public int leave(UUID playerId) throws CommandSyntaxException {
        ServerPlayer player = manager.getServer().getPlayerList().getPlayer(playerId);
        if (isOwner(playerId) && getMembers().size() > 1) {
            throw TeamArgument.OWNER_CANT_LEAVE.create();
        }
        PlayerTeam personal = manager.getPersonalTeamForPlayerID(playerId);
        if (personal == null) {
            throw TeamArgument.TEAM_NOT_FOUND.create(playerId);
        }
        personal.setEffectiveTeam(personal);
        personal.ranks.put(playerId, TeamRank.OWNER);
        String name = player != null ? player.getGameProfile().getName() : manager.getPlayerNameString(playerId).orElse(playerId.toString());
        sendMessage(Util.NIL_UUID, Component.translatable("penguteams.teams.message.left_party", Component.literal(name).withStyle(ChatFormatting.YELLOW))
                .withStyle(ChatFormatting.GOLD));
        personal.markDirty();
        ranks.remove(playerId);
        markDirty();
        manager.markDirty();
        boolean deleted = false;
        if (getMembers().isEmpty()) {
            deleted = true;
            invalidateTeam();
            manager.deleteTeam(this);
        }
        personal.updatePresence();
        personal.onPlayerChangeTeam(this, playerId, player, deleted);
        manager.syncToAll(this, personal);
        return Command.SINGLE_SUCCESS;
    }

    // ---------------------------------------------------------------- allies

    public int addAlly(CommandSourceStack source, Collection<GameProfile> players) throws CommandSyntaxException {
        if (source.getPlayer() != null && !TeamUtils.canPlayerUseCommand(source.getPlayer(), "penguteams.teams.party.allies.add")) {
            throw TeamArgument.NO_PERMISSION.create();
        }
        return addAlly(idOf(source), players);
    }

    public int addAlly(UUID fromId, Collection<GameProfile> players) {
        List<GameProfile> added = new ArrayList<>();
        for (GameProfile profile : players) {
            UUID playerId = profile.getId();
            if (isAllyOrBetter(playerId)) {
                continue;
            }
            ranks.put(playerId, TeamRank.ALLY);
            sendMessage(fromId, Component.translatable("penguteams.teams.message.add_ally",
                    manager.getPlayerName(playerId).copy().withStyle(ChatFormatting.YELLOW)).withStyle(ChatFormatting.GREEN));
            added.add(profile);
            ServerPlayer p = manager.getServer().getPlayerList().getPlayer(playerId);
            if (p != null) {
                p.displayClientMessage(Component.translatable("penguteams.teams.message.now_allied", getDisplayName()).withStyle(ChatFormatting.GREEN), false);
            }
        }
        if (added.isEmpty()) {
            return 0;
        }
        markDirty();
        manager.syncToAll(this);
        NeoForge.EVENT_BUS.post(new TeamAllyEvent.Add(this, added));
        return Command.SINGLE_SUCCESS;
    }

    public int removeAlly(CommandSourceStack source, Collection<GameProfile> players) {
        return removeAlly(idOf(source), players);
    }

    public int removeAlly(UUID fromId, Collection<GameProfile> players) {
        List<GameProfile> removed = new ArrayList<>();
        for (GameProfile profile : players) {
            UUID playerId = profile.getId();
            if (!isAllyOrBetter(playerId) || isMember(playerId)) {
                continue;
            }
            ranks.remove(playerId);
            sendMessage(fromId, Component.translatable("penguteams.teams.message.remove_ally",
                    manager.getPlayerName(playerId).copy().withStyle(ChatFormatting.YELLOW)).withStyle(ChatFormatting.GOLD));
            removed.add(profile);
            ServerPlayer p = manager.getServer().getPlayerList().getPlayer(playerId);
            if (p != null) {
                p.displayClientMessage(Component.translatable("penguteams.teams.message.no_longer_allied", getDisplayName()).withStyle(ChatFormatting.GOLD), false);
            }
        }
        if (removed.isEmpty()) {
            return 0;
        }
        markDirty();
        manager.syncToAll(this);
        NeoForge.EVENT_BUS.post(new TeamAllyEvent.Remove(this, removed));
        return Command.SINGLE_SUCCESS;
    }

    public int listAllies(CommandSourceStack source) {
        source.sendSuccess(() -> Component.translatable("penguteams.teams.message.allies_header"), false);
        boolean any = false;
        for (Map.Entry<UUID, TeamRank> e : getPlayersByRank(TeamRank.ALLY).entrySet()) {
            if (!e.getValue().isMemberOrBetter()) {
                Component name = manager.getPlayerName(e.getKey());
                source.sendSuccess(() -> name, false);
                any = true;
            }
        }
        if (!any) {
            source.sendSuccess(() -> Component.translatable("penguteams.teams.message.allies_none"), false);
        }
        return Command.SINGLE_SUCCESS;
    }

    // ---------------------------------------------------------------- team alliances
    //
    // Two parties can be allied as whole teams: every member of one counts as an ally (TeamRank.ALLY) of the other,
    // on top of single players added with /penguteams team party allies add. An officer of one team sends a request;
    // an officer of the other accepts it (or sends one back). Either side can end the alliance at any time.

    /** Parties allied with this one. */
    public Set<UUID> getAlliedTeams() {
        return Collections.unmodifiableSet(alliedTeams);
    }

    /** Parties this one has asked for an alliance and that haven't answered yet. */
    public Set<UUID> getAllianceRequests() {
        return Collections.unmodifiableSet(allianceRequests);
    }

    public boolean isAlliedWith(UUID teamId) {
        return alliedTeams.contains(teamId);
    }

    @Override
    public TeamRank getRankForPlayer(UUID playerId) {
        if (owner.equals(playerId)) {
            return TeamRank.OWNER;
        }
        TeamRank rank = super.getRankForPlayer(playerId);
        if (rank == TeamRank.NONE && !alliedTeams.isEmpty()) {
            Team theirs = manager.getTeamForPlayerID(playerId).orElse(null);
            if (theirs != null && alliedTeams.contains(theirs.getId())) {
                return TeamRank.ALLY;
            }
        }
        return rank;
    }

    /** The result of an alliance action: a message key for the actor and its arguments. */
    public record AllianceResult(boolean success, Component message) {
        static AllianceResult ok(String key, Object... args) {
            return new AllianceResult(true, Component.translatable(key, args).withStyle(ChatFormatting.GREEN));
        }

        static AllianceResult fail(String key, Object... args) {
            return new AllianceResult(false, Component.translatable(key, args).withStyle(ChatFormatting.RED));
        }
    }

    private AllianceResult checkOfficer(UUID actor) {
        return getRankForPlayer(actor).isOfficerOrBetter() ? null : AllianceResult.fail("penguteams.teams.alliance.not_officer");
    }

    /** Asks {@code other} for an alliance; accepts at once when {@code other} already asked us. */
    public AllianceResult requestAlliance(UUID actor, PartyTeam other) {
        AllianceResult pre = checkOfficer(actor);
        if (pre != null) {
            return pre;
        }
        if (other == this) {
            return AllianceResult.fail("penguteams.teams.alliance.self");
        }
        if (alliedTeams.contains(other.getId())) {
            return AllianceResult.fail("penguteams.teams.alliance.already", other.getColoredName());
        }
        if (PartyWars.enemyOf(this) == other) {
            return AllianceResult.fail("penguteams.teams.alliance.at_war", other.getColoredName());
        }
        if (other.allianceRequests.contains(getId())) {
            return acceptAlliance(actor, other);
        }
        int max = TeamsServerConfig.MAX_ALLIANCES.get();
        if (max > 0 && alliedTeams.size() >= max) {
            return AllianceResult.fail("penguteams.teams.alliance.limit", max);
        }
        if (!allianceRequests.add(other.getId())) {
            return AllianceResult.fail("penguteams.teams.alliance.already_requested", other.getColoredName());
        }
        markDirty();
        sendMessage(actor, Component.translatable("penguteams.teams.alliance.requested_log", other.getColoredName()).withStyle(ChatFormatting.YELLOW));
        Component accept = Component.translatable("penguteams.teams.alliance.click_accept").withStyle(Style.EMPTY.withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/penguteams team party alliance accept " + getId())));
        Component decline = Component.translatable("penguteams.teams.alliance.click_decline").withStyle(Style.EMPTY.withColor(ChatFormatting.RED)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/penguteams team party alliance decline " + getId())));
        for (ServerPlayer p : other.getOnlineMembers()) {
            if (other.getRankForPlayer(p.getUUID()).isOfficerOrBetter()) {
                p.displayClientMessage(Component.translatable("penguteams.teams.alliance.incoming", getColoredName())
                        .withStyle(ChatFormatting.YELLOW).append(" ").append(accept).append(" ").append(decline), false);
            }
        }
        return AllianceResult.ok("penguteams.teams.alliance.requested", other.getColoredName());
    }

    /** Accepts {@code other}'s request. */
    public AllianceResult acceptAlliance(UUID actor, PartyTeam other) {
        AllianceResult pre = checkOfficer(actor);
        if (pre != null) {
            return pre;
        }
        if (!other.allianceRequests.contains(getId())) {
            return AllianceResult.fail("penguteams.teams.alliance.no_request", other.getColoredName());
        }
        if (PartyWars.enemyOf(this) == other) {
            return AllianceResult.fail("penguteams.teams.alliance.at_war", other.getColoredName());
        }
        int max = TeamsServerConfig.MAX_ALLIANCES.get();
        if (max > 0 && (alliedTeams.size() >= max || other.alliedTeams.size() >= max)) {
            return AllianceResult.fail("penguteams.teams.alliance.limit", max);
        }
        other.allianceRequests.remove(getId());
        allianceRequests.remove(other.getId());
        alliedTeams.add(other.getId());
        other.alliedTeams.add(getId());
        markDirty();
        other.markDirty();
        Component line = Component.translatable("penguteams.teams.alliance.formed", getColoredName(), other.getColoredName()).withStyle(ChatFormatting.GREEN);
        sendMessage(Util.NIL_UUID, line);
        other.sendMessage(Util.NIL_UUID, line);
        allianceChanged(other, true);
        return AllianceResult.ok("penguteams.teams.alliance.accepted", other.getColoredName());
    }

    /** Turns down {@code other}'s request, or withdraws ours to {@code other}. */
    public AllianceResult declineAlliance(UUID actor, PartyTeam other) {
        AllianceResult pre = checkOfficer(actor);
        if (pre != null) {
            return pre;
        }
        boolean theirs = other.allianceRequests.remove(getId());
        boolean ours = allianceRequests.remove(other.getId());
        if (!theirs && !ours) {
            return AllianceResult.fail("penguteams.teams.alliance.no_request", other.getColoredName());
        }
        markDirty();
        other.markDirty();
        if (theirs) {
            other.sendMessage(Util.NIL_UUID, Component.translatable("penguteams.teams.alliance.declined_log", getColoredName()).withStyle(ChatFormatting.GOLD));
        }
        return AllianceResult.ok(theirs ? "penguteams.teams.alliance.declined" : "penguteams.teams.alliance.withdrawn", other.getColoredName());
    }

    /** Ends the alliance with {@code other}. */
    public AllianceResult endAlliance(@Nullable UUID actor, PartyTeam other) {
        if (actor != null) {
            AllianceResult pre = checkOfficer(actor);
            if (pre != null) {
                return pre;
            }
        }
        if (!alliedTeams.remove(other.getId())) {
            return AllianceResult.fail("penguteams.teams.alliance.not_allied", other.getColoredName());
        }
        other.alliedTeams.remove(getId());
        markDirty();
        other.markDirty();
        Component line = Component.translatable("penguteams.teams.alliance.ended", getColoredName(), other.getColoredName()).withStyle(ChatFormatting.GOLD);
        sendMessage(Util.NIL_UUID, line);
        other.sendMessage(Util.NIL_UUID, line);
        allianceChanged(other, false);
        return AllianceResult.ok("penguteams.teams.alliance.ended_you", other.getColoredName());
    }

    // ---------------------------------------------------------------- wars (see PartyWars)

    void setWar(UUID enemy, long start, long end) {
        warEnemy = enemy;
        warStart = start;
        warEnd = end;
        markDirty();
    }

    void endWar(@Nullable UUID enemy, long cooldownUntil) {
        warEnemy = null;
        warStart = warEnd = 0L;
        if (enemy != null && cooldownUntil > 0L) {
            warCooldowns.put(enemy, cooldownUntil);
        }
        markDirty();
    }

    @Nullable
    public UUID getWarEnemy() {
        return warEnemy;
    }

    public long getWarStart() {
        return warStart;
    }

    public long getWarEnd() {
        return warEnd;
    }

    // ---------------------------------------------------------------- ally chat

    public List<AllyMessage> getAllyChat() {
        return List.copyOf(allyChat);
    }

    private void recordAllyMessage(UUID sender, String senderName, PartyTeam from, String text, long now) {
        long date = allyChat.isEmpty() ? now : Math.max(now, allyChat.peekLast().date() + 1);
        allyChat.addLast(new AllyMessage(sender, senderName, from.getId(), from.getShortName(), date, text));
        while (allyChat.size() > ALLY_CHAT_HISTORY) {
            allyChat.removeFirst();
        }
        markDirty();
    }

    /**
     * Sends an ally chat line from a member of this party to everyone online in this party and its allied parties,
     * and records it in each party's ally chat history (so it shows on the web panel too).
     * @return false when this party has no allies (nothing is sent)
     */
    public boolean sendAllyChat(UUID sender, String senderName, String message) {
        if (alliedTeams.isEmpty()) {
            return false;
        }
        String text = message.length() > 256 ? message.substring(0, 256) : message;
        Component line = Component.literal("[").append(Component.translatable("penguteams.teams.alliance.chat_tag").withStyle(ChatFormatting.AQUA))
                .append("] ").append(getColoredName()).append(" <" + senderName + "> ").append(Component.literal(text));
        long now = System.currentTimeMillis();
        Set<ServerPlayer> to = new LinkedHashSet<>(getOnlineMembers());
        Set<UUID> parties = new LinkedHashSet<>();
        parties.add(getId());
        recordAllyMessage(sender, senderName, this, text, now);
        for (UUID id : alliedTeams) {
            if (manager.getTeamByID(id).orElse(null) instanceof PartyTeam ally) {
                to.addAll(ally.getOnlineMembers());
                ally.recordAllyMessage(sender, senderName, this, text, now);
                parties.add(ally.getId());
            }
        }
        to.forEach(p -> p.sendSystemMessage(line));
        TeamsModule.LOGGER.info("[Ally chat] {} <{}> {}", getShortName(), senderName, text);
        NeoForge.EVENT_BUS.post(new AllyChatEvent(this, parties));
        return true;
    }

    /** Forgets every alliance and request that names {@code deleted} (a party that no longer exists). */
    void forgetTeam(UUID deleted) {
        if (alliedTeams.remove(deleted) | allianceRequests.remove(deleted)) {
            markDirty();
        }
    }

    /** Syncs both teams and lets other modules (claims, maps) refresh what the members of each may see. */
    private void allianceChanged(PartyTeam other, boolean formed) {
        manager.syncToAll(this, other);
        List<GameProfile> theirs = other.getMembers().stream().map(id -> new GameProfile(id, manager.getPlayerNameString(id).orElse(""))).toList();
        List<GameProfile> ours = getMembers().stream().map(id -> new GameProfile(id, manager.getPlayerNameString(id).orElse(""))).toList();
        NeoForge.EVENT_BUS.post(formed ? new TeamAllyEvent.Add(this, theirs) : new TeamAllyEvent.Remove(this, theirs));
        NeoForge.EVENT_BUS.post(formed ? new TeamAllyEvent.Add(other, ours) : new TeamAllyEvent.Remove(other, ours));
    }

    // ---------------------------------------------------------------- disbanding

    /** Kicks everyone but the owner, then makes the owner leave (which deletes the party). */
    public int forceDisband(CommandSourceStack from) throws CommandSyntaxException {
        List<GameProfile> others = getMembers().stream()
                .filter(m -> !m.equals(owner))
                .map(m -> new GameProfile(m, manager.getPlayerNameString(m).orElse("")))
                .toList();
        if (!others.isEmpty()) {
            kick(from, others);
        }
        leave(owner);
        Component name = getName();
        from.sendSuccess(() -> Component.translatable("penguteams.teams.message.team_disbanded", name, id.toString()).withStyle(ChatFormatting.GOLD), false);
        return Command.SINGLE_SUCCESS;
    }

    /**
     * Removes a player who ran out of lives. The last member disbands the party; an owner first hands
     * ownership to the highest-ranked remaining member (officers first).
     */
    public void kickPlayerForcibly(ServerPlayer player) throws CommandSyntaxException {
        CommandSourceStack console = player.server.createCommandSourceStack();
        int size = getMembers().size();
        if (size <= 1) {
            forceDisband(console);
            return;
        }
        if (isOwner(player.getUUID())) {
            UUID heir = getMembers().stream()
                    .filter(m -> !m.equals(player.getUUID()))
                    .max(Comparator.comparingInt((UUID m) -> getRankForPlayer(m).getPower()))
                    .orElseThrow();
            transferOwnership(console, new GameProfile(heir, manager.getPlayerNameString(heir).orElse(heir.toString())));
        }
        kick(console, List.of(player.getGameProfile()));
    }
}
