package dev.penguteams.teams.api;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Server-side registry of all teams. Obtain with {@code TeamsAPI.api().getManager()}. */
public interface TeamManager {
    MinecraftServer getServer();

    /** Random id identifying this world's team data (stable once saved). */
    UUID getId();

    /** All live teams (player, party and server). */
    Collection<Team> getTeams();

    /** The team the player is effectively in (their party if any, else their player team). */
    Optional<Team> getTeamForPlayerID(UUID uuid);

    Optional<Team> getTeamForPlayer(ServerPlayer player);

    /** The player's personal player team, regardless of party membership. */
    Optional<Team> getPlayerTeamForPlayerID(UUID uuid);

    /** Lookup by {@link Team#getShortName()}. */
    Optional<Team> getTeamByName(String teamName);

    Optional<Team> getTeamByID(UUID teamId);

    boolean arePlayersInSameTeam(UUID id1, UUID id2);

    /** Player UUID → personal player team, for every player that ever joined. */
    Map<UUID, ? extends Team> getKnownPlayerTeams();

    /** Free-form data saved in {@code teams.snbt}; call {@link #markDirty()} after changing it. */
    CompoundTag getExtraData();

    void markDirty();

    /** Creates a party with {@code player} as owner (permission checks as for the command). */
    Team createPartyTeam(ServerPlayer player, String name, @Nullable String description, @Nullable Color4I color) throws CommandSyntaxException;

    Team createServerTeam(CommandSourceStack source, String name, @Nullable String description, @Nullable Color4I color, @Nullable UUID teamUUID) throws CommandSyntaxException;

    default Team createServerTeam(CommandSourceStack source, String name, @Nullable String description, @Nullable Color4I color) throws CommandSyntaxException {
        return createServerTeam(source, name, description, color, null);
    }

    void setChatRedirected(ServerPlayer player, boolean redirected);

    boolean isChatRedirected(ServerPlayer player);

    // ---------------------------------------------------------------- extras

    /** Known player name ("System" for nil/null, "Unknown" if never seen), yellow/purple styled. */
    Component getPlayerName(@Nullable UUID id);

    /** Known player name as plain string, or empty if never seen. */
    Optional<String> getPlayerNameString(UUID id);

    /** Whether the player is currently logged in (per the team manager's presence tracking). */
    boolean isPlayerOnline(UUID id);

    /** Saves all dirty team files immediately. */
    void saveNow();
}
