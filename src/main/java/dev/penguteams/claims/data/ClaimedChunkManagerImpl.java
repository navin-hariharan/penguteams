package dev.penguteams.claims.data;

import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.PlayerNotifier;
import dev.penguteams.claims.api.ClaimedChunk;
import dev.penguteams.claims.api.ClaimedChunkManager;
import dev.penguteams.claims.api.Protection;
import dev.penguteams.claims.api.ProtectionPolicy;
import dev.penguteams.claims.forceload.ForceLoading;
import dev.penguteams.claims.util.ClaimsUtils;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.core.snbt.SNBT;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamManager;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Server-side claim registry. Exists from {@code TeamManagerEvent.Created} to {@code TeamManagerEvent.Destroyed}.
 * Team data is loaded lazily per team from {@code <world>/penguteams/claims/<team uuid>.snbt}.
 */
public class ClaimedChunkManagerImpl implements ClaimedChunkManager {
    public static final LevelResource DATA_DIR = new LevelResource("penguteams/claims");
    /** Boolean in the personal team's extra data. */
    public static final String BYPASS_PROTECTION_KEY = "BypassClaimProtection";

    @Nullable
    private static ClaimedChunkManagerImpl instance;

    private final TeamManager teamManager;
    private final Map<UUID, ChunkTeamDataImpl> teamData = new HashMap<>();
    private final Map<ChunkDimPos, ClaimedChunkImpl> claimedChunks = new HashMap<>();
    private final Path dataDirectory;
    @Nullable
    private Map<ResourceKey<Level>, Long2ObjectMap<UUID>> forceLoadedCache;

    private ClaimedChunkManagerImpl(TeamManager teamManager) {
        this.teamManager = teamManager;
        this.dataDirectory = teamManager.getServer().getWorldPath(DATA_DIR);
        Path local = FMLPaths.GAMEDIR.get().resolve("local").resolve("penguteams");
        try {
            Files.createDirectories(dataDirectory);
            Files.createDirectories(local);
        } catch (IOException ex) {
            ClaimsModule.LOGGER.error("Could not create chunk data directories: {}", ex.getMessage());
        }
    }

    @Nullable
    public static ClaimedChunkManagerImpl getInstance() {
        return instance;
    }

    public static void init(TeamManager teamManager) {
        instance = new ClaimedChunkManagerImpl(teamManager);
    }

    public static void shutdown() {
        if (instance != null) {
            instance.saveAll();
        }
        instance = null;
    }

    public TeamManager getTeamManager() {
        return teamManager;
    }

    public MinecraftServer getMinecraftServer() {
        return teamManager.getServer();
    }

    public void saveAll() {
        processPendingRegionSplits();
        teamData.values().forEach(ChunkTeamDataImpl::saveNow);
    }

    /** Re-adds the tickets of every actually-force-loaded chunk of a level that just loaded. */
    public void initForceLoadedChunks(ServerLevel level) {
        Long2ObjectMap<UUID> map = getForceLoadedChunks(level.dimension());
        if (map.isEmpty()) {
            return;
        }
        for (Long2ObjectMap.Entry<UUID> e : map.long2ObjectEntrySet()) {
            ChunkPos cp = new ChunkPos(e.getLongKey());
            ForceLoading.forceChunk(level, e.getValue(), cp.x, cp.z, true);
        }
        level.getChunkSource().save(false);
        ClaimsModule.LOGGER.info("Force-loaded {} chunks in {}", map.size(), level.dimension().location());
    }

    private ChunkTeamDataImpl loadTeamData(Team team) {
        Path path = dataDirectory.resolve(team.getId() + ".snbt");
        ChunkTeamDataImpl data = new ChunkTeamDataImpl(this, path, team);
        SNBTCompoundTag tag = SNBT.read(path);
        if (tag != null) {
            try {
                data.deserializeNBT(tag);
            } catch (RuntimeException ex) {
                // what was read is kept and saved over the file later; keep the original for fixing by hand
                ClaimsModule.LOGGER.error("Could not fully load claim data {}", path, ex);
                SNBT.keepBrokenCopy(path);
            }
        }
        return data;
    }

    @Override
    public ChunkTeamDataImpl getOrCreateData(Team team) {
        ChunkTeamDataImpl data = teamData.get(team.getId());
        if (data == null) {
            data = loadTeamData(team);
            teamData.put(team.getId(), data);
        }
        return data;
    }

    /** Data of a team that is already loaded; never loads or creates anything. */
    @Nullable
    public ChunkTeamDataImpl getDataIfLoaded(UUID teamId) {
        return teamData.get(teamId);
    }

    @Nullable
    @Override
    public ChunkTeamDataImpl getOrCreateData(ServerPlayer player) {
        return teamManager.getTeamForPlayer(player).map(t -> getOrCreateData(t)).orElse(null);
    }

    @Nullable
    @Override
    public ChunkTeamDataImpl getPersonalData(UUID id) {
        return teamManager.getPlayerTeamForPlayerID(id).map(t -> getOrCreateData(t)).orElse(null);
    }

    /** Drops a disbanded (empty) team's data and deletes its file. */
    public void deleteTeam(Team team) {
        ChunkTeamDataImpl data = teamData.get(team.getId());
        if (data != null && team.getMembers().isEmpty()) {
            teamData.remove(team.getId());
            try {
                Files.deleteIfExists(data.getFile());
            } catch (IOException ex) {
                ClaimsModule.LOGGER.error("Could not delete {}: {}", data.getFile(), ex.getMessage());
            }
        }
    }

    @Nullable
    @Override
    public ClaimedChunkImpl getChunk(ChunkDimPos pos) {
        return claimedChunks.get(pos);
    }

    @Override
    public Collection<ClaimedChunkImpl> getAllClaimedChunks() {
        return Collections.unmodifiableCollection(claimedChunks.values());
    }

    @Override
    public Map<UUID, Collection<ClaimedChunk>> getClaimedChunksByTeam(Predicate<ClaimedChunk> predicate) {
        Map<UUID, Collection<ClaimedChunk>> map = new HashMap<>();
        for (ClaimedChunkImpl c : claimedChunks.values()) {
            if (predicate.test(c)) {
                map.computeIfAbsent(c.getTeamData().getTeamId(), k -> new ArrayList<>()).add(c);
            }
        }
        return Collections.unmodifiableMap(map);
    }

    @Override
    public boolean getBypassProtection(UUID player) {
        return teamManager.getPlayerTeamForPlayerID(player).map(t -> t.getExtraData().getBoolean(BYPASS_PROTECTION_KEY)).orElse(false);
    }

    @Override
    public void setBypassProtection(UUID player, boolean bypass) {
        teamManager.getPlayerTeamForPlayerID(player).ifPresent(t -> {
            t.getExtraData().putBoolean(BYPASS_PROTECTION_KEY, bypass);
            t.markDirty();
        });
    }

    @Override
    public boolean shouldPreventInteraction(@Nullable Entity actor, InteractionHand hand, BlockPos pos, Protection protection, @Nullable Entity targetEntity) {
        if (!(actor instanceof ServerPlayer player) || ClaimsWorldConfig.DISABLE_PROTECTION.get() || getBypassProtection(player.getUUID())) {
            return false;
        }
        boolean fake = ClaimsUtils.isFake(player);
        ProtectionPolicy global = ClaimsWorldConfig.ALLOW_FAKE_PLAYERS.get();
        if (fake && global.isOverride()) {
            return global.shouldPreventInteraction();
        }
        ClaimedChunkImpl chunk = getChunk(new ChunkDimPos(player.level(), pos));
        if (chunk == null && !ClaimsWorldConfig.noWilderness(player)) {
            return false;
        }
        if (chunk != null && !fake && dev.penguteams.teams.data.PartyWars.canRaid(player.getUUID(), chunk.getTeamData().getTeam())) {
            return false; // at war with the owner: raiding is allowed until the war ends
        }
        ProtectionPolicy policy = protection.getProtectionPolicy(player, pos, hand, chunk, targetEntity);
        boolean prevent = policy.isOverride() ? policy.shouldPreventInteraction() : fake || !player.isSpectator();
        if (prevent) {
            String key = chunk == null ? "penguteams.claims.need_to_claim_chunk" : "penguteams.claims.action_prevented";
            PlayerNotifier.notifyWithCooldown(player, Component.translatable(key).withStyle(ChatFormatting.GOLD), 2000L);
            if (fake && chunk != null) {
                chunk.getTeamData().logPreventedAccess(player, System.currentTimeMillis());
            }
        }
        return prevent;
    }

    public void clearForceLoadedCache() {
        forceLoadedCache = null;
    }

    @Override
    public Map<ResourceKey<Level>, Long2ObjectMap<UUID>> getForceLoadedChunks() {
        return Collections.unmodifiableMap(forceLoadedCache());
    }

    private Map<ResourceKey<Level>, Long2ObjectMap<UUID>> forceLoadedCache() {
        if (forceLoadedCache == null) {
            Map<ResourceKey<Level>, Long2ObjectMap<UUID>> map = new HashMap<>();
            for (ClaimedChunkImpl c : claimedChunks.values()) {
                if (c.isActuallyForceLoaded()) {
                    map.computeIfAbsent(c.getPos().dimension(), k -> new Long2ObjectOpenHashMap<>())
                            .put(ChunkPos.asLong(c.getPos().x(), c.getPos().z()), c.getTeamData().getTeamId());
                }
            }
            forceLoadedCache = map;
        }
        return forceLoadedCache;
    }

    @Override
    public Long2ObjectMap<UUID> getForceLoadedChunks(ResourceKey<Level> dimension) {
        Long2ObjectMap<UUID> map = forceLoadedCache().get(dimension);
        return map == null ? Long2ObjectMaps.emptyMap() : Long2ObjectMaps.unmodifiable(map);
    }

    /** Called for every ticking chunk without a nearby player (ChunkMapMixin): no wrapper allocations here. */
    @Override
    public boolean isChunkForceLoaded(ChunkDimPos pos) {
        return isChunkForceLoaded(pos.dimension(), pos.chunkPos().toLong());
    }

    public boolean isChunkForceLoaded(ResourceKey<Level> dimension, long chunkPos) {
        Long2ObjectMap<UUID> map = forceLoadedCache().get(dimension);
        return map != null && map.containsKey(chunkPos);
    }

    public void registerClaim(ChunkDimPos pos, ClaimedChunk chunk) {
        if (chunk instanceof ClaimedChunkImpl impl) {
            ClaimedChunkImpl old = claimedChunks.put(pos, impl);
            if (old != null && old != impl) {
                old.getTeamData().removeOwnedChunk(old);
            }
            impl.getTeamData().addOwnedChunk(impl);
            clearForceLoadedCache();
        }
    }

    public void unregisterClaim(ChunkDimPos pos) {
        ClaimedChunkImpl old = claimedChunks.remove(pos);
        if (old != null) {
            old.getTeamData().removeOwnedChunk(old);
            clearForceLoadedCache();
        }
    }

    /** True if this exact chunk object is the registered claim at its position. */
    boolean isRegistered(ClaimedChunkImpl chunk) {
        return claimedChunks.get(chunk.getPos()) == chunk;
    }

    /** Runs the deferred split checks of named claims (end of every server tick and before saving). */
    public void processPendingRegionSplits() {
        for (ChunkTeamDataImpl data : teamData.values()) {
            data.processPendingSplits();
        }
    }

    /**
     * Where a new claim of the player goes: their personal team when they are in a party and chose
     * {@code /claimmode personal}, else their team.
     */
    @Nullable
    public ChunkTeamDataImpl getClaimingData(ServerPlayer player) {
        return getClaimingData(player.getUUID());
    }

    @Nullable
    public ChunkTeamDataImpl getClaimingData(UUID playerId) {
        ChunkTeamDataImpl effective = teamManager.getTeamForPlayerID(playerId).map(this::getOrCreateData).orElse(null);
        if (effective == null || !effective.getTeam().isPartyTeam() || !ClaimsWorldConfig.PERSONAL_CLAIMS_ENABLED.get()) {
            return effective;
        }
        ChunkTeamDataImpl personal = getPersonalData(playerId);
        return personal != null && personal.isPersonalClaimMode() ? personal : effective;
    }

    /** For unclaiming / force-loading: the player's personal data if they own the chunk personally, else {@code fallback}. */
    public ChunkTeamDataImpl getOwnDataFor(ServerPlayer player, ChunkDimPos pos, ChunkTeamDataImpl fallback) {
        return getOwnDataFor(player.getUUID(), pos, fallback);
    }

    public ChunkTeamDataImpl getOwnDataFor(UUID playerId, ChunkDimPos pos, ChunkTeamDataImpl fallback) {
        ClaimedChunkImpl chunk = getChunk(pos);
        if (chunk != null && chunk.getTeamData() != fallback && chunk.getTeamData().getTeam().isPlayerTeam()
                && chunk.getTeamData().getTeamId().equals(playerId)) {
            return chunk.getTeamData();
        }
        return fallback;
    }

    /** Players currently online, convenience for sync code. */
    public List<ServerPlayer> getOnlinePlayers() {
        return getMinecraftServer().getPlayerList().getPlayers();
    }
}
