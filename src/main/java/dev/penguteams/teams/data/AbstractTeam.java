package dev.penguteams.teams.data;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.core.snbt.SNBT;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import dev.penguteams.core.util.TextComponentUtils;
import dev.penguteams.teams.TeamsModule;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamMessage;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.event.PlayerChangedTeamEvent;
import dev.penguteams.teams.api.event.PlayerJoinedPartyTeamEvent;
import dev.penguteams.teams.api.event.PlayerLeftPartyTeamEvent;
import dev.penguteams.teams.api.event.TeamCreatedEvent;
import dev.penguteams.teams.api.event.TeamEvent;
import dev.penguteams.teams.api.event.TeamMessageEvent;
import dev.penguteams.teams.api.event.TeamPropertiesChangedEvent;
import dev.penguteams.teams.api.property.TeamProperty;
import dev.penguteams.teams.api.property.TeamPropertyCollection;
import dev.penguteams.teams.net.SendMessageResponsePayload;
import dev.penguteams.teams.net.UpdatePropertiesResponsePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** A server-side team, persisted as {@code <world>/penguteams/teams/<type>/<uuid>.snbt}. */
public abstract class AbstractTeam extends AbstractTeamBase {
    protected final TeamManagerImpl manager;
    private boolean shouldSave;

    protected AbstractTeam(TeamManagerImpl manager, UUID id) {
        super(id);
        this.manager = manager;
        properties.collectProperties();
    }

    public TeamManagerImpl getManager() {
        return manager;
    }

    @Override
    public void markDirty() {
        shouldSave = true;
        manager.invalidateNameMap();
    }

    public List<ServerPlayer> getOnlineRanked(TeamRank minRank) {
        List<ServerPlayer> list = new ArrayList<>();
        for (UUID member : getPlayersByRank(minRank).keySet()) {
            ServerPlayer p = TeamUtils.getPlayerByUUID(manager.getServer(), member);
            if (p != null) {
                list.add(p);
            }
        }
        return list;
    }

    @Override
    public List<ServerPlayer> getOnlineMembers() {
        return getOnlineRanked(TeamRank.MEMBER);
    }

    void onCreated(@Nullable ServerPlayer player, UUID playerId) {
        if (player != null) {
            NeoForge.EVENT_BUS.post(new TeamCreatedEvent(this, player, playerId));
        }
        markDirty();
        manager.markDirty();
        manager.saveNow();
    }

    /** Re-sends the command tree (available sub-commands depend on party rank). */
    void updateCommands(ServerPlayer player) {
        player.server.getPlayerList().sendPlayerPermissionLevel(player);
    }

    /** Called on the player's new team. */
    void onPlayerChangeTeam(@Nullable Team prev, UUID playerId, @Nullable ServerPlayer player, boolean prevDeleted) {
        NeoForge.EVENT_BUS.post(new PlayerChangedTeamEvent(this, prev, playerId, player));
        if (prev instanceof PartyTeam && this instanceof PlayerTeam) {
            NeoForge.EVENT_BUS.post(new PlayerLeftPartyTeamEvent(prev, this, playerId, player, prevDeleted));
        } else if (prev instanceof PlayerTeam && player != null) {
            NeoForge.EVENT_BUS.post(new PlayerJoinedPartyTeamEvent(this, prev, player));
        }
        if (prevDeleted && prev != null) {
            NeoForge.EVENT_BUS.post(new TeamEvent.Deleted(prev));
        }
        if (player != null) {
            updateCommands(player);
        }
    }

    // ---------------------------------------------------------------- persistence

    public SNBTCompoundTag serializeNBT(HolderLookup.Provider provider) {
        SNBTCompoundTag tag = new SNBTCompoundTag();
        tag.putString("id", id.toString());
        tag.putString("type", getType().getSerializedName());
        serializeExtraNBT(tag);
        SNBTCompoundTag ranksTag = new SNBTCompoundTag();
        ranks.forEach((player, rank) -> ranksTag.putString(player.toString(), rank.getSerializedName()));
        tag.put("ranks", ranksTag);
        tag.put("properties", properties.write(new SNBTCompoundTag()));
        ListTag history = new ListTag();
        for (TeamMessage msg : messageHistory) {
            history.add(TeamMessageImpl.toNBT(msg, provider));
        }
        tag.put("message_history", history);
        NeoForge.EVENT_BUS.post(new TeamEvent.Saved(this));
        tag.put("extra", extraData);
        return tag;
    }

    protected void serializeExtraNBT(CompoundTag tag) {
    }

    public void deserializeNBT(CompoundTag tag, HolderLookup.Provider provider) {
        ranks.clear();
        CompoundTag ranksTag = tag.getCompound("ranks");
        for (String key : ranksTag.getAllKeys()) {
            try {
                ranks.put(UUID.fromString(key), TeamRank.NAME_MAP.get(ranksTag.getString(key)));
            } catch (IllegalArgumentException ex) {
                TeamsModule.LOGGER.warn("Ignoring invalid player id '{}' in ranks of team {}", key, id);
            }
        }
        properties.read(tag.getCompound("properties"));
        extraData = tag.getCompound("extra");
        messageHistory.clear();
        ListTag history = tag.getList("message_history", Tag.TAG_COMPOUND);
        List<TeamMessage> msgs = new ArrayList<>(history.size());
        for (int i = 0; i < history.size(); i++) {
            msgs.add(TeamMessageImpl.fromNBT(history.getCompound(i), provider));
        }
        addMessages(msgs);
        NeoForge.EVENT_BUS.post(new TeamEvent.Loaded(this));
    }

    void saveIfNeeded(Path directory, HolderLookup.Provider provider) {
        if (shouldSave) {
            shouldSave = false;
            if (!SNBT.write(directory.resolve(getType().getSerializedName()).resolve(id + ".snbt"), serializeNBT(provider))) {
                shouldSave = true; // keep the team dirty so the next save retries
            }
        }
    }

    void copyExtraData(Team from) {
        extraData = from.getExtraData().copy();
    }

    // ---------------------------------------------------------------- settings / info

    /** {@code settings <key> [value]} – shows or changes one property. */
    public <T> int settings(CommandSourceStack source, TeamProperty<T> key, String value) {
        MutableComponent keyText = Component.translatable(key.getTranslationKey("penguteamsconfig")).withStyle(ChatFormatting.YELLOW);
        if (value.isEmpty()) {
            Component current = Component.literal(key.toString(getProperty(key))).withStyle(ChatFormatting.AQUA);
            source.sendSuccess(() -> keyText.copy().append(" = ").append(current), true);
            return Command.SINGLE_SUCCESS;
        }
        if (!key.isPlayerEditable()) {
            source.sendFailure(Component.translatable("penguteams.teams.message.property_not_editable", keyText));
            return 0;
        }
        Optional<T> parsed = key.fromString(value);
        if (parsed.isEmpty()) {
            source.sendFailure(Component.translatable("penguteams.teams.message.parse_failed", value));
            return 0;
        }
        TeamPropertyCollection old = properties.copy();
        setProperty(key, parsed.get());
        Component valueText = Component.literal(value).withStyle(ChatFormatting.AQUA);
        source.sendSuccess(() -> Component.translatable("penguteams.teams.message.set_property", keyText, valueText), true);
        NeoForge.EVENT_BUS.post(new TeamPropertiesChangedEvent(this, old));
        syncOnePropertyToAll(source.getServer(), key, parsed.get());
        syncOnePropertyToTeam(key, parsed.get());
        return Command.SINGLE_SUCCESS;
    }

    public int declineInvitation(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return declineInvitation(player.getUUID(), source) ? Command.SINGLE_SUCCESS : 0;
    }

    /** Turns a pending invitation into an ally rank. */
    public boolean declineInvitation(UUID playerId, @Nullable CommandSourceStack source) {
        if (getRankForPlayer(playerId) != TeamRank.INVITED) {
            TeamsModule.LOGGER.debug("{} has no invitation to {} to decline", playerId, id);
            return false;
        }
        ranks.put(playerId, TeamRank.ALLY);
        if (source != null) {
            source.sendSuccess(() -> Component.translatable("penguteams.teams.message.declined"), true);
        }
        markDirty();
        manager.syncToAll(this);
        return true;
    }

    @Override
    public List<Component> getTeamInfo() {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("== ")
                .append(getName())
                .append(Component.literal(" [" + getType().getSerializedName() + "]").withStyle(getType().getColor()))
                .append(" =="));
        lines.add(Component.translatable("penguteams.teams.info.id", TeamUtils.copyable(id.toString()).withStyle(ChatFormatting.YELLOW)));
        lines.add(Component.translatable("penguteams.teams.info.short_id", TeamUtils.copyable(getShortName()).withStyle(ChatFormatting.YELLOW)));
        if (isPartyTeam()) {
            UUID owner = getOwner();
            lines.add(owner.equals(Util.NIL_UUID)
                    ? Component.translatable("penguteams.teams.info.owner", Component.translatable("penguteams.teams.info.owner.none").withStyle(ChatFormatting.GRAY))
                    : Component.translatable("penguteams.teams.info.owner", nameWithIdHover(owner)));
            lines.add(Component.translatable("penguteams.teams.info.members"));
            if (getMembers().isEmpty()) {
                lines.add(Component.literal("- ").append(Component.translatable("penguteams.teams.info.members.none")).withStyle(ChatFormatting.GRAY));
            } else {
                for (UUID member : getMembers()) {
                    lines.add(Component.literal("- ").append(nameWithIdHover(member)));
                }
            }
        }
        return lines;
    }

    private Component nameWithIdHover(UUID player) {
        return manager.getPlayerName(player).copy().withStyle(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(player.toString()))));
    }

    @Override
    public UUID getOwner() {
        return Util.NIL_UUID;
    }

    // ---------------------------------------------------------------- chat

    @Override
    public void sendMessage(UUID senderId, String message) {
        sendMessage(senderId, TextComponentUtils.withLinks(message));
    }

    @Override
    public void sendMessage(UUID senderId, Component text) {
        TeamMessage msg = TeamsAPI.api().createMessage(senderId, text);
        addMessage(msg);
        MutableComponent line = Component.literal("<")
                .append(manager.getPlayerName(senderId))
                .append(" @")
                .append(getName())
                .append("> ")
                .append(text);
        for (ServerPlayer p : getOnlineMembers()) {
            p.displayClientMessage(line, false);
            NetworkHelper.sendTo(p, new SendMessageResponsePayload(senderId, text));
        }
        markDirty();
        NeoForge.EVENT_BUS.post(new TeamMessageEvent(this, msg));
    }

    /** Adds a system line to the team chat history (web panel, team chat screen) without sending it to players again. */
    public void recordSystemMessage(Component text) {
        TeamMessage msg = TeamsAPI.api().createMessage(net.minecraft.Util.NIL_UUID, text);
        addMessage(msg);
        markDirty();
        NeoForge.EVENT_BUS.post(new TeamMessageEvent(this, msg));
    }

    // ---------------------------------------------------------------- properties

    /** Applies a (filtered) update from a client or the web panel, firing the changed event. */
    public void updatePropertiesFrom(TeamPropertyCollection newProperties) {
        TeamPropertyCollection old = properties.copy();
        properties.updateFrom(newProperties);
        NeoForge.EVENT_BUS.post(new TeamPropertiesChangedEvent(this, old));
        markDirty();
    }

    @Override
    public <T> void syncOnePropertyToAll(MinecraftServer server, TeamProperty<T> property, T value) {
        if (property.shouldSyncToAll()) {
            NetworkHelper.sendToAll(server, UpdatePropertiesResponsePayload.oneProperty(id, property, value));
        }
    }

    @Override
    public <T> void syncOnePropertyToTeam(TeamProperty<T> property, T value) {
        for (ServerPlayer p : getOnlineMembers()) {
            NetworkHelper.sendTo(p, UpdatePropertiesResponsePayload.oneProperty(id, property, value));
        }
    }

    /** Ranks map (read-only view) – used by client snapshots. */
    Map<UUID, TeamRank> rawRanks() {
        return ranks;
    }
}
