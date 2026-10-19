package dev.penguteams.claims.data;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.api.ChunkProperties;
import dev.penguteams.claims.api.ChunkTeamData;
import dev.penguteams.claims.api.ClaimResult;
import dev.penguteams.claims.api.TrustLevel;
import dev.penguteams.claims.api.TrustedPlayer;
import dev.penguteams.claims.api.event.ClaimedChunkEvent;
import dev.penguteams.claims.api.event.TrustChangedEvent;
import dev.penguteams.claims.forceload.ForceLoading;
import dev.penguteams.claims.net.SendGeneralDataPayload;
import dev.penguteams.claims.net.SendManyChunksPayload;
import dev.penguteams.claims.util.ClaimsUtils;
import dev.penguteams.claims.util.DimensionFilter;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.core.snbt.SNBT;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamManager;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.property.PrivacyMode;
import dev.penguteams.teams.api.property.PrivacyProperty;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Chunk data of one team, persisted as {@code <world>/penguteams/claims/<team id>.snbt} with the keys
 * {@code max_claim_chunks, max_force_load_chunks, extra_claim_chunks?, extra_force_load_chunks?, last_login_time,
 * chunks{<dim>:[...]}, member_data?{<uuid>:{...}}, prevented_access?{<uuid>:{name, when}},
 * trusted?{<uuid>:{name, level}}}. Every optional key may be missing (older files).
 */
public class ChunkTeamDataImpl implements ChunkTeamData {
    private final ClaimedChunkManagerImpl manager;
    private final Team team;
    private final Path file;
    private boolean shouldSave;
    private int maxClaimChunks = -1;
    private int maxForceLoadChunks = -1;
    private int extraClaimChunks;
    private int extraForceLoadChunks;
    private long lastLoginTime;
    @Nullable
    private Boolean canForceLoadChunks;
    private final Map<UUID, TeamMemberData> memberData = new HashMap<>();
    private final Map<UUID, String> lastChunkOwnerSeen = new HashMap<>();
    private final Map<UUID, PreventedAccess> preventedAccess = new HashMap<>();
    /** Per-player trust in all claims of this team; read on every protection check, so a plain hash lookup. */
    private final Map<UUID, TrustedPlayer> trusted = new HashMap<>();
    private final Map<UUID, TrustedPlayer> trustedView = Collections.unmodifiableMap(trusted);
    @Nullable
    private Set<String> fakePlayerNameCache;
    /** Claims currently registered for this team (kept in step by the manager); avoids scanning every claim. */
    private final Set<ClaimedChunkImpl> ownedChunks = new LinkedHashSet<>();
    @Nullable
    private List<ClaimedChunkImpl> claimedChunkCache;
    @Nullable
    private List<ClaimedChunkImpl> forcedChunkCache;

    public ChunkTeamDataImpl(ClaimedChunkManagerImpl manager, Path file, Team team) {
        this.manager = manager;
        this.file = file;
        this.team = team;
    }

    @Override
    public String toString() {
        return team.getId().toString();
    }

    @Override
    public ClaimedChunkManagerImpl getManager() {
        return manager;
    }

    public Path getFile() {
        return file;
    }

    @Override
    public TeamManager getTeamManager() {
        return manager.getTeamManager();
    }

    @Override
    public Team getTeam() {
        return team;
    }

    public UUID getTeamId() {
        return team.getId();
    }

    // ---------------------------------------------------------------- claims

    @Override
    public Collection<ClaimedChunkImpl> getClaimedChunks() {
        if (claimedChunkCache == null) {
            // a snapshot: callers may claim / unclaim while iterating it
            claimedChunkCache = new ArrayList<>(ownedChunks);
        }
        return claimedChunkCache;
    }

    /** Manager bookkeeping: the chunk is now registered under this team. */
    void addOwnedChunk(ClaimedChunkImpl chunk) {
        if (ownedChunks.add(chunk)) {
            clearClaimCaches();
        }
    }

    /** Manager bookkeeping: the chunk is no longer registered under this team. */
    void removeOwnedChunk(ClaimedChunkImpl chunk) {
        if (ownedChunks.remove(chunk)) {
            clearClaimCaches();
        }
    }

    /** Force-load state of one of the chunks changed; the claim list itself is unchanged. */
    void clearForcedChunkCache() {
        forcedChunkCache = null;
    }

    @Override
    public Collection<ClaimedChunkImpl> getForceLoadedChunks() {
        if (forcedChunkCache == null) {
            List<ClaimedChunkImpl> list = new ArrayList<>();
            for (ClaimedChunkImpl c : getClaimedChunks()) {
                if (c.isForceLoaded()) {
                    list.add(c);
                }
            }
            forcedChunkCache = list;
        }
        return forcedChunkCache;
    }

    /** Chunks the player owned when joining this party that this team still holds. */
    public Collection<ClaimedChunkImpl> getOriginalClaims(UUID playerId) {
        TeamMemberData m = memberData.get(playerId);
        if (m == null) {
            return Collections.emptyList();
        }
        List<ClaimedChunkImpl> res = new ArrayList<>();
        for (ChunkDimPos pos : m.getOriginalClaims()) {
            ClaimedChunkImpl cc = manager.getChunk(pos);
            if (cc != null && cc.getTeamData() == this) {
                res.add(cc);
            }
        }
        return res;
    }

    private static ClaimResult runBefore(ClaimedChunkEvent.Before event) {
        NeoForge.EVENT_BUS.post(event);
        return event.getResult();
    }

    private boolean isOwnerOrAdmin(ClaimedChunkImpl chunk, CommandSourceStack source, boolean adminOverride) {
        return chunk.getTeamData() == this || adminOverride && source.hasPermission(Commands.LEVEL_GAMEMASTERS);
    }

    @Override
    public ClaimResult claim(CommandSourceStack source, ChunkDimPos pos, boolean checkOnly) {
        if (manager.getChunk(pos) != null) {
            return ClaimResult.StandardProblem.ALREADY_CLAIMED;
        }
        if (!DimensionFilter.isDimensionOK(pos.dimension())) {
            return ClaimResult.StandardProblem.DIMENSION_FORBIDDEN;
        }
        if (!team.isServerTeam() && ownedChunks.size() >= getMaxClaimChunks()) {
            return ClaimResult.StandardProblem.NOT_ENOUGH_POWER;
        }
        ClaimedChunkImpl chunk = new ClaimedChunkImpl(this, pos);
        ClaimResult result = runBefore(new ClaimedChunkEvent.BeforeClaim(source, chunk));
        if (checkOnly || !result.isSuccess()) {
            return result;
        }
        manager.registerClaim(pos, chunk);
        chunk.setClaimedTime(System.currentTimeMillis());
        NeoForge.EVENT_BUS.post(new ClaimedChunkEvent.AfterClaim(source, chunk));
        markDirty();
        return chunk;
    }

    @Override
    public ClaimResult unclaim(CommandSourceStack source, ChunkDimPos pos, boolean checkOnly, boolean adminOverride) {
        ClaimedChunkImpl chunk = manager.getChunk(pos);
        if (chunk == null) {
            return ClaimResult.StandardProblem.NOT_CLAIMED;
        }
        if (!isOwnerOrAdmin(chunk, source, adminOverride)) {
            return ClaimResult.StandardProblem.NOT_OWNER;
        }
        ClaimResult result = runBefore(new ClaimedChunkEvent.BeforeUnclaim(source, chunk));
        if (checkOnly || !result.isSuccess()) {
            return result;
        }
        chunk.unclaim(source, true);
        markDirty();
        return chunk;
    }

    @Override
    public ClaimResult forceLoad(CommandSourceStack source, ChunkDimPos pos, boolean checkOnly, boolean adminOverride) {
        ClaimedChunkImpl chunk = manager.getChunk(pos);
        if (chunk == null) {
            return ClaimResult.StandardProblem.NOT_CLAIMED;
        }
        if (!isOwnerOrAdmin(chunk, source, adminOverride)) {
            return ClaimResult.StandardProblem.NOT_OWNER;
        }
        if (chunk.isForceLoaded()) {
            return ClaimResult.StandardProblem.ALREADY_LOADED;
        }
        if (!team.isServerTeam() && getForceLoadedChunks().size() >= getMaxForceLoadChunks()) {
            return ClaimResult.StandardProblem.NOT_ENOUGH_POWER;
        }
        ClaimResult result = runBefore(new ClaimedChunkEvent.BeforeLoad(source, chunk));
        if (checkOnly || !result.isSuccess()) {
            return result;
        }
        chunk.setForceLoadedTime(System.currentTimeMillis());
        NeoForge.EVENT_BUS.post(new ClaimedChunkEvent.AfterLoad(source, chunk));
        chunk.getTeamData().markDirty();
        return chunk;
    }

    @Override
    public ClaimResult unForceLoad(CommandSourceStack source, ChunkDimPos pos, boolean checkOnly, boolean adminOverride) {
        ClaimedChunkImpl chunk = manager.getChunk(pos);
        if (chunk == null) {
            return ClaimResult.StandardProblem.NOT_CLAIMED;
        }
        if (!isOwnerOrAdmin(chunk, source, adminOverride)) {
            return ClaimResult.StandardProblem.NOT_OWNER;
        }
        if (!chunk.isForceLoaded()) {
            return ClaimResult.StandardProblem.NOT_LOADED;
        }
        ClaimResult result = runBefore(new ClaimedChunkEvent.BeforeUnload(source, chunk));
        if (checkOnly || !result.isSuccess()) {
            return result;
        }
        chunk.unload(source);
        return chunk;
    }

    public void markDirty() {
        shouldSave = true;
        team.markDirty();
    }

    public void saveNow() {
        if (shouldSave && SNBT.write(file, serializeNBT())) {
            shouldSave = false;
        }
    }

    public void clearClaimCaches() {
        claimedChunkCache = null;
        forcedChunkCache = null;
    }

    // ---------------------------------------------------------------- permissions

    @Override
    public boolean isTeamMember(UUID playerId) {
        return playerId.equals(getTeamId()) || team.getMembers().contains(playerId);
    }

    @Override
    public boolean isAlly(UUID playerId) {
        AllyMode mode = ClaimsWorldConfig.ALLY_MODE.get();
        TeamRank rank = team.getRankForPlayer(playerId);
        if (mode == AllyMode.FORCED_ALL || rank.isMemberOrBetter()) {
            return true;
        }
        return mode != AllyMode.FORCED_NONE && rank == TeamRank.ALLY;
    }

    @Override
    public boolean canPlayerUse(ServerPlayer player, PrivacyProperty property) {
        PrivacyMode mode = team.getProperty(property);
        if (mode == PrivacyMode.PUBLIC) {
            return true;
        }
        if (ClaimsUtils.isFake(player)) {
            return canFakePlayerUse(player, mode);
        }
        return mode == PrivacyMode.ALLIES ? isAlly(player.getUUID()) : team.getRankForPlayer(player.getUUID()).isMemberOrBetter();
    }

    private boolean canFakePlayerUse(Player player, PrivacyMode mode) {
        if (team.getProperty(ChunkProperties.ALLOW_ALL_FAKE_PLAYERS)) {
            return mode == PrivacyMode.ALLIES;
        }
        UUID id = player.getUUID();
        boolean byId = team.getProperty(ChunkProperties.ALLOW_FAKE_PLAYERS_BY_ID) && id != null;
        if (mode == PrivacyMode.ALLIES) {
            return byId && isAlly(id) || fakePlayerMatches(player.getGameProfile());
        }
        if (mode == PrivacyMode.PRIVATE) {
            return byId && team.getRankForPlayer(id).isMemberOrBetter();
        }
        return false;
    }

    private boolean fakePlayerMatches(GameProfile profile) {
        Set<String> names = getCachedFakePlayerNames();
        return profile.getName() != null && names.contains(profile.getName().toLowerCase(Locale.ROOT))
                || profile.getId() != null && names.contains(profile.getId().toString().toLowerCase(Locale.ROOT));
    }

    private Set<String> getCachedFakePlayerNames() {
        if (fakePlayerNameCache == null) {
            Set<String> set = new HashSet<>();
            for (String s : team.getProperty(ChunkProperties.ALLOW_NAMED_FAKE_PLAYERS)) {
                set.add(s.toLowerCase(Locale.ROOT));
            }
            fakePlayerNameCache = set;
        }
        return fakePlayerNameCache;
    }

    public void clearFakePlayerNameCache() {
        fakePlayerNameCache = null;
    }

    // ---------------------------------------------------------------- trust

    @Nullable
    @Override
    public TrustLevel getTrustLevel(UUID playerId) {
        if (trusted.isEmpty()) {
            return null;
        }
        TrustedPlayer entry = trusted.get(playerId);
        return entry == null ? null : entry.level();
    }

    @Override
    public Map<UUID, TrustedPlayer> getTrustedPlayers() {
        return trustedView;
    }

    @Nullable
    @Override
    public TrustedPlayer setTrust(UUID playerId, String playerName, @Nullable TrustLevel level) {
        TrustedPlayer prev = level == null ? trusted.remove(playerId) : trusted.put(playerId, new TrustedPlayer(playerId, playerName, level));
        if (level != null || prev != null) {
            markDirty();
            NeoForge.EVENT_BUS.post(new TrustChangedEvent(this));
        }
        return prev;
    }

    /** Removes every entry matching the filter; returns how many were removed. */
    public int removeTrust(Predicate<TrustedPlayer> filter) {
        int before = trusted.size();
        trusted.values().removeIf(filter);
        int removed = before - trusted.size();
        if (removed > 0) {
            markDirty();
            NeoForge.EVENT_BUS.post(new TrustChangedEvent(this));
        }
        return removed;
    }

    @Override
    public boolean canExplosionsDamageTerrain() {
        return team.getProperty(ChunkProperties.ALLOW_EXPLOSIONS);
    }

    @Override
    public boolean allowMobGriefing() {
        return team.getProperty(ChunkProperties.ALLOW_MOB_GRIEFING);
    }

    @Override
    public boolean allowPVP() {
        return team.getProperty(ChunkProperties.ALLOW_PVP);
    }

    @Override
    public boolean shouldHideClaims() {
        return team.getProperty(ChunkProperties.CLAIM_VISIBILITY) != PrivacyMode.PUBLIC;
    }

    // ---------------------------------------------------------------- limits

    /** Extra claims belong to personal teams; values found in a party file are moved to the owner. */
    @Override
    public int getExtraClaimChunks() {
        if (extraClaimChunks > 0 && team.isPartyTeam()) {
            ChunkTeamDataImpl owner = manager.getPersonalData(team.getOwner());
            ClaimsModule.LOGGER.info("Moving extra_claim_chunks={} from party {} to its owner {}", extraClaimChunks, getTeamId(), team.getOwner());
            if (owner != null) {
                owner.extraClaimChunks = extraClaimChunks;
                owner.markDirty();
            }
            extraClaimChunks = 0;
            markDirty();
        }
        return extraClaimChunks;
    }

    @Override
    public void setExtraClaimChunks(int extraClaimChunks) {
        this.extraClaimChunks = extraClaimChunks;
    }

    @Override
    public int getExtraForceLoadChunks() {
        if (extraForceLoadChunks > 0 && team.isPartyTeam()) {
            ChunkTeamDataImpl owner = manager.getPersonalData(team.getOwner());
            ClaimsModule.LOGGER.info("Moving extra_force_load_chunks={} from party {} to its owner {}", extraForceLoadChunks, getTeamId(), team.getOwner());
            if (owner != null) {
                owner.extraForceLoadChunks = extraForceLoadChunks;
                owner.markDirty();
            }
            extraForceLoadChunks = 0;
            markDirty();
        }
        return extraForceLoadChunks;
    }

    @Override
    public void setExtraForceLoadChunks(int extraForceLoadChunks) {
        this.extraForceLoadChunks = extraForceLoadChunks;
    }

    @Override
    public int getMaxClaimChunks() {
        return maxClaimChunks;
    }

    @Override
    public int getMaxForceLoadChunks() {
        return maxForceLoadChunks;
    }

    private TeamMemberData getTeamMemberData(UUID id) {
        if (Util.NIL_UUID.equals(id)) {
            ClaimsModule.LOGGER.warn("Ignoring member data request for the nil UUID in team {}", getTeamId());
            return TeamMemberData.defaultData();
        }
        return memberData.computeIfAbsent(id, k -> TeamMemberData.defaultData());
    }

    /** Recomputes claim / force-load limits from member data and the party limit mode; syncs if they changed. */
    public void updateLimits() {
        updateMemberLimitData(!memberData.isEmpty());
        int prevClaims = maxClaimChunks;
        int prevForced = maxForceLoadChunks;
        if (!team.isPartyTeam()) {
            TeamMemberData m = getTeamMemberData(team.getId());
            maxClaimChunks = m.getMaxClaims();
            maxForceLoadChunks = m.getMaxForceLoads();
        } else {
            switch (ClaimsWorldConfig.PARTY_LIMIT_MODE.get()) {
                case OWNER -> {
                    TeamMemberData m = getTeamMemberData(team.getOwner());
                    maxClaimChunks = m.getMaxClaims();
                    maxForceLoadChunks = m.getMaxForceLoads();
                }
                case SUM, AVERAGE -> {
                    int c = 0;
                    int f = 0;
                    for (TeamMemberData m : memberData.values()) {
                        c += m.getMaxClaims();
                        f += m.getMaxForceLoads();
                    }
                    if (ClaimsWorldConfig.PARTY_LIMIT_MODE.get() == PartyLimitMode.AVERAGE && !memberData.isEmpty()) {
                        c /= memberData.size();
                        f /= memberData.size();
                    }
                    maxClaimChunks = c;
                    maxForceLoadChunks = f;
                }
                case LARGEST -> {
                    int c = 0;
                    int f = 0;
                    for (TeamMemberData m : memberData.values()) {
                        c = Math.max(c, m.getMaxClaims());
                        f = Math.max(f, m.getMaxForceLoads());
                    }
                    maxClaimChunks = c;
                    maxForceLoadChunks = f;
                }
            }
        }
        if (ClaimsWorldConfig.HARD_TEAM_CLAIM_LIMIT.get() > 0) {
            maxClaimChunks = Math.min(maxClaimChunks, ClaimsWorldConfig.HARD_TEAM_CLAIM_LIMIT.get());
        }
        if (ClaimsWorldConfig.HARD_TEAM_FORCE_LIMIT.get() > 0) {
            maxForceLoadChunks = Math.min(maxForceLoadChunks, ClaimsWorldConfig.HARD_TEAM_FORCE_LIMIT.get());
        }
        if (prevClaims != maxClaimChunks || prevForced != maxForceLoadChunks) {
            SendGeneralDataPayload.send(this, team.getOnlineMembers());
        }
        markDirty();
    }

    private void updateMemberLimitData(boolean onlinePlayersOnly) {
        Set<UUID> offline = new HashSet<>(team.getMembers());
        for (ServerPlayer p : team.getOnlineMembers()) {
            TeamMemberData m = getTeamMemberData(p.getUUID());
            ChunkTeamDataImpl personal = manager.getPersonalData(p.getUUID());
            if (personal != null) {
                m.setMaxClaims(ClaimsWorldConfig.getMaxClaimedChunks(personal, p));
                m.setMaxForceLoads(ClaimsWorldConfig.getMaxForceLoadedChunks(personal, p));
            } else {
                m.setMaxClaims(ClaimsWorldConfig.MAX_CLAIMED_CHUNKS.get());
                m.setMaxForceLoads(ClaimsWorldConfig.MAX_FORCE_LOADED_CHUNKS.get());
            }
            offline.remove(p.getUUID());
        }
        if (!onlinePlayersOnly) {
            // offline members: permissions are unknown until they log in, so use config defaults (+ their extras)
            for (UUID id : offline) {
                TeamMemberData m = getTeamMemberData(id);
                ChunkTeamDataImpl personal = manager.getPersonalData(id);
                int extraC = personal == null ? 0 : personal.getExtraClaimChunks();
                int extraF = personal == null ? 0 : personal.getExtraForceLoadChunks();
                m.setMaxClaims(ClaimsWorldConfig.MAX_CLAIMED_CHUNKS.get() + extraC);
                m.setMaxForceLoads(ClaimsWorldConfig.MAX_FORCE_LOADED_CHUNKS.get() + extraF);
            }
        }
        markDirty();
    }

    public void addMemberData(ServerPlayer player, ChunkTeamDataImpl personal) {
        if (personal.team.isPlayerTeam()) {
            memberData.put(personal.getTeamId(), TeamMemberData.fromPlayerData(player, personal));
            markDirty();
        }
    }

    public void deleteMemberData(UUID playerId) {
        if (memberData.remove(playerId) != null) {
            markDirty();
        }
    }

    // ---------------------------------------------------------------- force loading

    @Override
    public boolean canDoOfflineForceLoading() {
        if (canForceLoadChunks == null) {
            canForceLoadChunks = switch (ClaimsWorldConfig.FORCE_LOAD_MODE.get()) {
                case ALWAYS -> true;
                case NEVER -> false;
                case DEFAULT -> memberData.values().stream().anyMatch(TeamMemberData::isOfflineForceLoader);
            };
        }
        return canForceLoadChunks;
    }

    /** Records whether a member may keep chunks loaded while offline; returns true if it changed. */
    public boolean setForceLoadMember(UUID id, boolean value) {
        TeamMemberData m = getTeamMemberData(id);
        if (m.isOfflineForceLoader() == value) {
            return false;
        }
        m.setOfflineForceLoader(value);
        ClaimsModule.LOGGER.debug("team {}: offline force-loader {} = {}", getTeamId(), id, value);
        markDirty();
        canForceLoadChunks = null;
        manager.clearForceLoadedCache();
        return true;
    }

    /** Adds or removes the tickets of all force-loaded chunks of this team (online/offline transitions). */
    public void updateChunkTickets(boolean load) {
        MinecraftServer server = manager.getMinecraftServer();
        for (ClaimedChunkImpl chunk : getClaimedChunks()) {
            if (chunk.isForceLoaded()) {
                ServerLevel level = server.getLevel(chunk.getPos().dimension());
                if (level != null) {
                    ForceLoading.forceChunk(level, getTeamId(), chunk.getPos().x(), chunk.getPos().z(), load);
                }
            }
        }
    }

    @Override
    public void checkMemberForceLoading(UUID playerId) {
        if (isTeamMember(playerId)) {
            ServerPlayer player = manager.getMinecraftServer().getPlayerList().getPlayer(playerId);
            if (player != null && setForceLoadMember(playerId, ClaimsWorldConfig.canPlayerOfflineForceload(player))) {
                updateLimits();
            }
        }
    }

    // ---------------------------------------------------------------- login time

    public void setLastLoginTime(long when) {
        lastLoginTime = when;
        markDirty();
    }

    @Override
    public long getLastLoginTime() {
        if (lastLoginTime == 0L) {
            setLastLoginTime(System.currentTimeMillis());
        }
        return lastLoginTime;
    }

    // ---------------------------------------------------------------- sync

    private Map<ResourceKey<Level>, List<ChunkSyncInfo>> chunksByDimension() {
        long now = System.currentTimeMillis();
        Map<ResourceKey<Level>, List<ChunkSyncInfo>> map = new LinkedHashMap<>();
        for (ClaimedChunkImpl c : getClaimedChunks()) {
            map.computeIfAbsent(c.getPos().dimension(), k -> new ArrayList<>()).add(ChunkSyncInfo.create(now, c.getPos().x(), c.getPos().z(), c));
        }
        return map;
    }

    public void syncChunksToPlayer(ServerPlayer recipient) {
        chunksByDimension().forEach((dim, list) -> new SendManyChunksPayload(dim, getTeamId(), list).sendToPlayer(recipient, this));
    }

    public void syncChunksToAll(MinecraftServer server) {
        chunksByDimension().forEach((dim, list) -> new SendManyChunksPayload(dim, getTeamId(), list).sendToAll(server, this));
    }

    /** Shows the owner of the chunk the player just entered on the action bar when it differs from the last one. */
    public void checkForChunkChange(ServerPlayer player, int chunkX, int chunkZ) {
        ClaimedChunkImpl chunk = manager.getChunk(new ChunkDimPos(player.level().dimension(), chunkX, chunkZ));
        String ownerKey = chunk == null ? "-" : chunk.getTeamData().getTeamId().toString();
        String prev = lastChunkOwnerSeen.put(player.getUUID(), ownerKey);
        if (!ownerKey.equals(prev)) {
            if (chunk != null) {
                player.displayClientMessage(chunk.getTeamData().getTeam().getColoredName(), true);
            } else {
                player.displayClientMessage(Component.translatable("wilderness").withStyle(ChatFormatting.DARK_GREEN), true);
            }
        }
    }

    public void forgetPlayerPosition(UUID playerId) {
        lastChunkOwnerSeen.remove(playerId);
    }

    // ---------------------------------------------------------------- fake player log

    public void logPreventedAccess(ServerPlayer player, long when) {
        preventedAccess.put(player.getUUID(), new PreventedAccess(player.getGameProfile().getName(), when));
        markDirty();
    }

    private void prunePreventedLog() {
        long now = System.currentTimeMillis();
        long maxAge = ClaimsWorldConfig.MAX_PREVENTED_LOG_AGE.get() * 86_400_000L;
        if (preventedAccess.values().removeIf(p -> now - p.when() > maxAge)) {
            markDirty();
        }
    }

    // ---------------------------------------------------------------- persistence

    public SNBTCompoundTag serializeNBT() {
        SNBTCompoundTag tag = new SNBTCompoundTag();
        tag.putInt("max_claim_chunks", maxClaimChunks);
        tag.putInt("max_force_load_chunks", maxForceLoadChunks);
        if (extraClaimChunks > 0 && !team.isPartyTeam()) {
            tag.putInt("extra_claim_chunks", extraClaimChunks);
        }
        if (extraForceLoadChunks > 0 && !team.isPartyTeam()) {
            tag.putInt("extra_force_load_chunks", extraForceLoadChunks);
        }
        tag.putLong("last_login_time", lastLoginTime);
        CompoundTag chunks = new CompoundTag();
        for (ClaimedChunkImpl c : getClaimedChunks()) {
            String dim = c.getPos().dimension().location().toString();
            if (!chunks.contains(dim)) {
                chunks.put(dim, new ListTag());
            }
            chunks.getList(dim, Tag.TAG_COMPOUND).add(c.serializeNBT());
        }
        tag.put("chunks", chunks);
        if (!memberData.isEmpty()) {
            CompoundTag members = new CompoundTag();
            memberData.forEach((id, d) -> members.put(id.toString(), d.serializeNBT()));
            tag.put("member_data", members);
        }
        if (!preventedAccess.isEmpty()) {
            SNBTCompoundTag p = new SNBTCompoundTag();
            preventedAccess.forEach((id, access) -> PreventedAccess.CODEC.encodeStart(NbtOps.INSTANCE, access).result().ifPresent(t -> p.put(id.toString(), t)));
            tag.put("prevented_access", p);
        }
        if (!trusted.isEmpty()) {
            SNBTCompoundTag t = new SNBTCompoundTag();
            for (TrustedPlayer entry : trusted.values()) {
                CompoundTag e = new CompoundTag();
                e.putString("name", entry.name());
                e.putString("level", entry.level().getSerializedName());
                t.put(entry.id().toString(), e);
            }
            tag.put("trusted", t);
        }
        return tag;
    }

    public void deserializeNBT(CompoundTag tag) {
        maxClaimChunks = tag.getInt("max_claim_chunks");
        maxForceLoadChunks = tag.getInt("max_force_load_chunks");
        extraClaimChunks = tag.getInt("extra_claim_chunks");
        extraForceLoadChunks = tag.getInt("extra_force_load_chunks");
        lastLoginTime = tag.getLong("last_login_time");
        canForceLoadChunks = null;
        clearClaimCaches();

        CompoundTag chunks = tag.getCompound("chunks");
        for (String dim : chunks.getAllKeys()) {
            ResourceLocation dimId = ResourceLocation.tryParse(dim);
            if (dimId == null) {
                ClaimsModule.LOGGER.warn("Skipping claims in invalid dimension '{}' of team {}", dim, getTeamId());
                continue;
            }
            ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, dimId);
            ListTag list = chunks.getList(dim, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                ClaimedChunkImpl chunk = ClaimedChunkImpl.deserializeNBT(this, key, list.getCompound(i));
                manager.registerClaim(chunk.getPos(), chunk);
            }
        }

        memberData.clear();
        CompoundTag members = tag.getCompound("member_data");
        for (String key : members.getAllKeys()) {
            try {
                UUID id = UUID.fromString(key);
                if (!Util.NIL_UUID.equals(id)) {
                    memberData.put(id, TeamMemberData.deserializeNBT(members.getCompound(key)));
                }
            } catch (IllegalArgumentException ex) {
                ClaimsModule.LOGGER.warn("Skipping member data with invalid id '{}' in team {}", key, getTeamId());
            }
        }

        preventedAccess.clear();
        CompoundTag prevented = tag.getCompound("prevented_access");
        for (String key : prevented.getAllKeys()) {
            try {
                UUID id = UUID.fromString(key);
                PreventedAccess.CODEC.parse(NbtOps.INSTANCE, prevented.getCompound(key)).result().ifPresent(a -> preventedAccess.put(id, a));
            } catch (IllegalArgumentException ex) {
                ClaimsModule.LOGGER.warn("Skipping prevented-access entry with invalid id '{}' in team {}", key, getTeamId());
            }
        }
        prunePreventedLog();

        trusted.clear();
        CompoundTag trust = tag.getCompound("trusted");
        for (String key : trust.getAllKeys()) {
            CompoundTag e = trust.getCompound(key);
            TrustLevel level = TrustLevel.byName(e.getString("level"));
            try {
                UUID id = UUID.fromString(key);
                if (level == null || Util.NIL_UUID.equals(id)) {
                    ClaimsModule.LOGGER.warn("Skipping invalid trust entry '{}' (level '{}') in team {}", key, e.getString("level"), getTeamId());
                } else {
                    trusted.put(id, new TrustedPlayer(id, e.getString("name"), level));
                }
            } catch (IllegalArgumentException ex) {
                ClaimsModule.LOGGER.warn("Skipping trust entry with invalid id '{}' in team {}", key, getTeamId());
            }
        }
    }

    private record PreventedAccess(String name, long when) {
        static final Codec<PreventedAccess> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(PreventedAccess::name),
                Codec.LONG.fieldOf("when").forGetter(PreventedAccess::when)
        ).apply(i, PreventedAccess::new));
    }
}
