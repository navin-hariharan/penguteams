package dev.penguteams.teams.data;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import dev.penguteams.teams.net.UpdatePresencePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** A player's personal team; its id is the player's UUID. Tracks the party the player is in (if any). */
public class PlayerTeam extends AbstractTeam {
    private String playerName = "";
    private boolean online = false;
    private AbstractTeam effectiveTeam;

    public PlayerTeam(TeamManagerImpl manager, UUID id) {
        super(manager, id);
        effectiveTeam = this;
    }

    @Override
    public TeamType getType() {
        return TeamType.PLAYER;
    }

    @Override
    public boolean isPlayerTeam() {
        return true;
    }

    @Override
    public UUID getTeamId() {
        return effectiveTeam.getId();
    }

    public String getPlayerName() {
        return playerName;
    }

    public void setPlayerName(String playerName) {
        this.playerName = playerName;
    }

    public boolean isOnline() {
        return online;
    }

    public void setOnline(boolean online) {
        this.online = online;
    }

    public AbstractTeam getEffectiveTeam() {
        return effectiveTeam;
    }

    public void setEffectiveTeam(AbstractTeam team) {
        effectiveTeam = team;
    }

    @Override
    protected void serializeExtraNBT(CompoundTag tag) {
        tag.putString("player_name", playerName);
    }

    @Override
    public void deserializeNBT(CompoundTag tag, HolderLookup.Provider provider) {
        super.deserializeNBT(tag, provider);
        playerName = tag.getString("player_name");
    }

    @Nullable
    public ServerPlayer getPlayer() {
        return TeamUtils.getPlayerByUUID(manager.getServer(), id);
    }

    @Override
    public TeamRank getRankForPlayer(UUID playerId) {
        return id.equals(playerId) ? TeamRank.OWNER : super.getRankForPlayer(playerId);
    }

    @Override
    public List<ServerPlayer> getOnlineMembers() {
        ServerPlayer p = getPlayer();
        return p == null ? List.of() : List.of(p);
    }

    /** Broadcasts this player's name/online state/effective team to all clients. */
    public void updatePresence() {
        NetworkHelper.sendToAll(manager.getServer(), new UpdatePresencePayload(createClientPlayer()));
    }

    /**
     * Creates a party (from the GUI) and invites the given players. Errors are shown to the player;
     * returns null on failure.
     */
    @Nullable
    public Team createParty(UUID playerId, @Nullable ServerPlayer player, String name, String description, int color, Collection<GameProfile> invited) {
        try {
            PartyTeam party = manager.createParty(playerId, player, name, description, Color4I.rgb(color));
            if (player != null && !invited.isEmpty()) {
                party.invite(player, invited);
            }
            return party;
        } catch (CommandSyntaxException ex) {
            if (player != null) {
                player.displayClientMessage(Component.literal(ex.getMessage()).withStyle(ChatFormatting.RED), false);
            }
            return null;
        }
    }

    public KnownClientPlayer createClientPlayer() {
        return new KnownClientPlayer(id, playerName, online, getTeamId(), new GameProfile(id, playerName), extraData.copy());
    }
}
