package dev.penguteams.teams.data;

import dev.penguteams.teams.api.TeamMessage;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.event.ClientTeamPropertiesChangedEvent;
import dev.penguteams.teams.api.property.TeamProperty;
import dev.penguteams.teams.api.property.TeamPropertyCollection;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Read-only client copy of a team. Built on the server as a snapshot ({@link #snapshot}) and sent in
 * team syncs; a {@link #removal} entry tells the client to forget a deleted team.
 */
public class ClientTeam extends AbstractTeamBase {
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientTeam> STREAM_CODEC = StreamCodec.of(ClientTeam::encode, ClientTeam::decode);

    private final TeamType type;
    private final UUID ownerId;
    private final boolean toBeRemoved;

    private ClientTeam(UUID id, UUID ownerId, TeamType type, boolean toBeRemoved, TeamPropertyCollection properties) {
        super(id, properties);
        this.ownerId = ownerId;
        this.type = type;
        this.toBeRemoved = toBeRemoved;
    }

    /** Copy of a server team; {@code allProperties} false keeps only the syncToAll properties. */
    public static ClientTeam snapshot(AbstractTeam team, boolean allProperties) {
        TeamPropertyCollectionImpl props = allProperties ? team.properties.copy() : team.properties.copyIf(TeamProperty::shouldSyncToAll);
        ClientTeam copy = new ClientTeam(team.getId(), team.getOwner(), team.getType(), false, props);
        copy.ranks.putAll(team.rawRanks());
        copy.extraData = team.getExtraData().copy();
        return copy;
    }

    public static ClientTeam removal(AbstractTeam team) {
        return new ClientTeam(team.getId(), Util.NIL_UUID, team.getType(), true, new TeamPropertyCollectionImpl());
    }

    @Override
    public TeamType getType() {
        return type;
    }

    @Override
    public UUID getOwner() {
        return ownerId;
    }

    @Override
    public TeamRank getRankForPlayer(UUID playerId) {
        if (type == TeamType.PARTY && ownerId.equals(playerId)) {
            return TeamRank.OWNER;
        }
        if (type == TeamType.PLAYER && id.equals(playerId)) {
            return TeamRank.OWNER;
        }
        return super.getRankForPlayer(playerId);
    }

    @Override
    public boolean isClientTeam() {
        return true;
    }

    @Override
    public boolean isPlayerTeam() {
        return type == TeamType.PLAYER;
    }

    @Override
    public boolean isPartyTeam() {
        return type == TeamType.PARTY;
    }

    @Override
    public boolean isServerTeam() {
        return type == TeamType.SERVER;
    }

    @Override
    public boolean isValid() {
        return !toBeRemoved && super.isValid();
    }

    public boolean toBeRemoved() {
        return toBeRemoved;
    }

    @Override
    public <T> void syncOnePropertyToAll(MinecraftServer server, TeamProperty<T> property, T value) {
    }

    @Override
    public <T> void syncOnePropertyToTeam(TeamProperty<T> property, T value) {
    }

    @Override
    public void sendMessage(UUID senderId, String message) {
    }

    @Override
    public void sendMessage(UUID senderId, Component message) {
    }

    @Override
    public List<Component> getTeamInfo() {
        return List.of();
    }

    @Override
    public Collection<ServerPlayer> getOnlineMembers() {
        return List.of();
    }

    public void setMessageHistory(List<TeamMessage> messages) {
        messageHistory.clear();
        messageHistory.addAll(messages);
    }

    /** Applies a property update from the server and posts {@link ClientTeamPropertiesChangedEvent}. */
    public void updateProperties(TeamPropertyCollection newProps) {
        TeamPropertyCollection old = properties.copy();
        properties.updateFrom(newProps);
        NeoForge.EVENT_BUS.post(new ClientTeamPropertiesChangedEvent(this, old));
    }

    private static void encode(RegistryFriendlyByteBuf buf, ClientTeam team) {
        buf.writeUUID(team.id);
        boolean hasOwner = !team.ownerId.equals(Util.NIL_UUID);
        buf.writeBoolean(hasOwner);
        if (hasOwner) {
            buf.writeUUID(team.ownerId);
        }
        buf.writeEnum(team.type);
        buf.writeBoolean(team.toBeRemoved);
        team.properties.write(buf);
        buf.writeVarInt(team.ranks.size());
        for (Map.Entry<UUID, TeamRank> e : team.ranks.entrySet()) {
            buf.writeUUID(e.getKey());
            buf.writeEnum(e.getValue());
        }
        buf.writeNbt(team.extraData);
    }

    private static ClientTeam decode(RegistryFriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        UUID owner = buf.readBoolean() ? buf.readUUID() : Util.NIL_UUID;
        TeamType type = buf.readEnum(TeamType.class);
        boolean remove = buf.readBoolean();
        TeamPropertyCollection props = TeamPropertyCollectionImpl.STREAM_CODEC.decode(buf);
        ClientTeam team = new ClientTeam(id, owner, type, remove, props);
        int n = buf.readVarInt();
        for (int i = 0; i < n; i++) {
            team.ranks.put(buf.readUUID(), buf.readEnum(TeamRank.class));
        }
        CompoundTag extra = buf.readNbt();
        team.extraData = extra == null ? new CompoundTag() : extra;
        return team;
    }
}
