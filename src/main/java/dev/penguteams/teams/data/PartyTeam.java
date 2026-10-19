package dev.penguteams.teams.data;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.event.PlayerTransferredTeamOwnershipEvent;
import dev.penguteams.teams.api.event.TeamAllyEvent;
import dev.penguteams.teams.api.property.TeamProperties;
import dev.penguteams.teams.config.TeamsServerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A party: one owner, officers, members, plus allies and pending invitations. */
public class PartyTeam extends AbstractTeam {
    UUID owner = Util.NIL_UUID;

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
    }

    @Override
    public void deserializeNBT(CompoundTag tag, HolderLookup.Provider provider) {
        super.deserializeNBT(tag, provider);
        try {
            owner = UUID.fromString(tag.getString("owner"));
        } catch (IllegalArgumentException ex) {
            owner = Util.NIL_UUID;
        }
    }

    @Override
    public TeamRank getRankForPlayer(UUID playerId) {
        return owner.equals(playerId) ? TeamRank.OWNER : super.getRankForPlayer(playerId);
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
