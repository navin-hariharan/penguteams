package dev.penguteams.teams.api;

import dev.penguteams.core.icon.Color4I;
import dev.penguteams.teams.api.property.TeamProperties;
import dev.penguteams.teams.api.property.TeamProperty;
import dev.penguteams.teams.api.property.TeamPropertyCollection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A team: every player has a personal <em>player team</em> (id = player UUID); players may join one
 * <em>party team</em>; admins may create <em>server teams</em>. On the client the same interface is
 * implemented by read-only client copies ({@link #isClientTeam()}).
 */
public interface Team {
    /** This team's own id. */
    UUID getId();

    /**
     * The id of the team that is effectively in use: for a player team whose player has joined a party
     * this is the party's id, otherwise the same as {@link #getId()}.
     */
    UUID getTeamId();

    /** Sanitised display name plus "#" and the first 8 characters of the id; unique, used in commands. */
    String getShortName();

    /** Party owner; {@code Util.NIL_UUID} for player and server teams. */
    UUID getOwner();

    TeamPropertyCollection getProperties();

    <T> T getProperty(TeamProperty<T> property);

    /** Sets the value and marks the team dirty. Does not fire events or sync (see syncOneProperty*). */
    <T> void setProperty(TeamProperty<T> property, T value);

    default boolean isPlayerTeam() {
        return false;
    }

    default boolean isPartyTeam() {
        return false;
    }

    default boolean isServerTeam() {
        return false;
    }

    default boolean isClientTeam() {
        return false;
    }

    List<TeamMessage> getMessageHistory();

    TeamRank getRankForPlayer(UUID playerId);

    /** Display name coloured by team type, clicking runs {@code /penguteams team info <short name>}. */
    Component getName();

    /** Display name in the team colour, clicking runs {@code /penguteams team info <short name>}. */
    Component getColoredName();

    /** Sends a chat line to all online members (URLs become links) and records it in the history. */
    void sendMessage(UUID senderId, String message);

    void sendMessage(UUID senderId, Component message);

    /** Lines shown by {@code /penguteams team info}. */
    List<Component> getTeamInfo();

    /** All players whose rank is at least {@code minRank} (NONE = every player with an explicit rank). */
    Map<UUID, TeamRank> getPlayersByRank(TeamRank minRank);

    /** Players with rank MEMBER or better. */
    Set<UUID> getMembers();

    /** {@code penguteams.teams.team_type.<player|party|server>} */
    String getTypeTranslationKey();

    /** Free-form data saved with the team ({@code extra} tag); call {@link #markDirty()} after changing it. */
    CompoundTag getExtraData();

    void markDirty();

    Collection<ServerPlayer> getOnlineMembers();

    /** False once a party has been disbanded or a server team deleted. */
    boolean isValid();

    /**
     * Server only, player teams only: creates a party owned by this team's player.
     * Throws IllegalStateException if this is not a player team or the player is already in a party.
     */
    Team createParty(String description, @Nullable Color4I color);

    /** Sends the new value to every online player, but only if the property is {@code syncToAll()}. */
    <T> void syncOnePropertyToAll(MinecraftServer server, TeamProperty<T> property, T value);

    /** Sends the new value to this team's online members. */
    <T> void syncOnePropertyToTeam(TeamProperty<T> property, T value);

    // ---------------------------------------------------------------- convenience

    default boolean isMember(UUID playerId) {
        return getRankForPlayer(playerId).isMemberOrBetter();
    }

    default boolean isAllyOrBetter(UUID playerId) {
        return getRankForPlayer(playerId).isAllyOrBetter();
    }

    default boolean isOfficerOrBetter(UUID playerId) {
        return getRankForPlayer(playerId).isOfficerOrBetter();
    }

    default boolean isInvited(UUID playerId) {
        return getRankForPlayer(playerId).isInvitedOrBetter();
    }

    default String getDisplayName() {
        return getProperty(TeamProperties.DISPLAY_NAME);
    }

    default String getDescription() {
        return getProperty(TeamProperties.DESCRIPTION);
    }

    default Color4I getColor() {
        return getProperty(TeamProperties.COLOR);
    }

    default boolean isFreeToJoin() {
        return getProperty(TeamProperties.FREE_TO_JOIN);
    }
}
