package dev.penguteams.teams.data;

import dev.penguteams.core.icon.Color4I;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamMessage;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.property.TeamProperties;
import dev.penguteams.teams.api.property.TeamProperty;
import dev.penguteams.teams.api.property.TeamPropertyCollection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** State shared by server teams and their client copies: id, ranks, properties, extra data, chat history. */
public abstract class AbstractTeamBase implements Team {
    protected final UUID id;
    protected final TeamPropertyCollectionImpl properties;
    protected final Map<UUID, TeamRank> ranks = new LinkedHashMap<>();
    protected CompoundTag extraData = new CompoundTag();
    protected final Deque<TeamMessage> messageHistory = new ArrayDeque<>();
    private boolean valid = true;

    protected AbstractTeamBase(UUID id) {
        this(id, new TeamPropertyCollectionImpl());
    }

    protected AbstractTeamBase(UUID id, TeamPropertyCollection properties) {
        this.id = id;
        this.properties = properties instanceof TeamPropertyCollectionImpl impl ? impl : new TeamPropertyCollectionImpl();
        if (!(properties instanceof TeamPropertyCollectionImpl)) {
            this.properties.updateFrom(properties);
        }
    }

    public abstract TeamType getType();

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public UUID getTeamId() {
        return id;
    }

    @Override
    public TeamPropertyCollection getProperties() {
        return properties;
    }

    @Override
    public CompoundTag getExtraData() {
        return extraData;
    }

    @Override
    public <T> T getProperty(TeamProperty<T> property) {
        return properties.get(property);
    }

    @Override
    public <T> void setProperty(TeamProperty<T> property, T value) {
        properties.set(property, value);
        markDirty();
    }

    @Override
    public void markDirty() {
    }

    public int getMaxMessageHistorySize() {
        return getProperty(TeamProperties.MAX_MSG_HISTORY_SIZE);
    }

    @Override
    public String getShortName() {
        String clean = getDisplayName().replaceAll("\\W", "_");
        if (clean.length() > 50) {
            clean = clean.substring(0, 50);
        }
        return clean + "#" + id.toString().substring(0, 8);
    }

    private Style infoClickStyle(Style base) {
        return base.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/penguteams team info " + getShortName()))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("penguteams.teams.click_show_info")));
    }

    @Override
    public Component getName() {
        return Component.literal(getDisplayName()).withStyle(infoClickStyle(Style.EMPTY.withColor(getType().getColor())));
    }

    @Override
    public Component getColoredName() {
        Color4I c = getProperty(TeamProperties.COLOR);
        return Component.literal(getDisplayName()).withStyle(infoClickStyle(c.toStyle()));
    }

    @Override
    public TeamRank getRankForPlayer(UUID playerId) {
        TeamRank rank = ranks.get(playerId);
        if (rank != null) {
            return rank;
        }
        return isFreeToJoin() ? TeamRank.INVITED : TeamRank.NONE;
    }

    @Override
    public Map<UUID, TeamRank> getPlayersByRank(TeamRank minRank) {
        if (minRank == TeamRank.NONE) {
            return Collections.unmodifiableMap(ranks);
        }
        Map<UUID, TeamRank> res = new HashMap<>();
        ranks.forEach((player, rank) -> {
            if (rank.isAtLeast(minRank)) {
                res.put(player, rank);
            }
        });
        return Collections.unmodifiableMap(res);
    }

    @Override
    public Set<UUID> getMembers() {
        return getPlayersByRank(TeamRank.MEMBER).keySet();
    }

    @Override
    public String getTypeTranslationKey() {
        return "penguteams.teams.team_type." + getType().getSerializedName();
    }

    @Override
    public Team createParty(String description, @Nullable Color4I color) {
        if (!(this instanceof PlayerTeam playerTeam) || isClientTeam()) {
            throw new IllegalStateException("not a server player team: " + getId());
        }
        UUID playerId = playerTeam.getId();
        Optional<Team> current = TeamsAPI.api().getManager().getTeamForPlayerID(playerId);
        if (current.isPresent() && current.get().isPartyTeam()) {
            throw new IllegalStateException("player " + playerId + " already belongs to party " + current.get().getId());
        }
        MinecraftServer server = playerTeam.manager.getServer();
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        Color4I c = color == null ? TeamUtils.randomColor() : color;
        return playerTeam.createParty(playerId, player, TeamUtils.getDefaultPartyName(server, playerId, player), description, c.rgb(), Set.of());
    }

    public void addMessage(TeamMessage message) {
        addMessages(List.of(message));
    }

    public void addMessages(Collection<TeamMessage> messages) {
        messageHistory.addAll(messages);
        int max = Math.max(0, getMaxMessageHistorySize());
        while (messageHistory.size() > max) {
            messageHistory.removeFirst();
        }
        markDirty();
    }

    @Override
    public List<TeamMessage> getMessageHistory() {
        return Collections.unmodifiableList(new ArrayList<>(messageHistory));
    }

    public void addMember(UUID playerId, TeamRank rank) {
        ranks.put(playerId, rank);
    }

    public void removeMember(UUID playerId) {
        ranks.remove(playerId);
    }

    @Override
    public boolean isValid() {
        return valid;
    }

    public void invalidateTeam() {
        valid = false;
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public boolean equals(Object o) {
        return o == this || o instanceof AbstractTeamBase other && id.equals(other.id) && isClientTeam() == other.isClientTeam();
    }

    @Override
    public String toString() {
        return getShortName();
    }
}
