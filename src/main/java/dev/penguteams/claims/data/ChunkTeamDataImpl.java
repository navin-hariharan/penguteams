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
import dev.penguteams.claims.api.event.ClaimRegionChangedEvent;
import net.minecraft.world.level.ChunkPos;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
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
public class ChunkTeamDataImpl implements ChunkTeamData, TrustTarget {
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
    /** Named claims (groups of side-by-side chunks), by id. */
    private final Map<Integer, ClaimRegion> regions = new LinkedHashMap<>();
    private int nextRegionId = 1;
    /** Claims that lost a chunk and may have fallen apart; checked at the end of the tick. */
    private final Set<ClaimRegion> pendingSplitCheck = new LinkedHashSet<>();
    // personal-team only: playtime allowance and claim mode
    private long activePlayMinutes;
    private boolean playtimeCredited;
    private int rememberedStartingChunks = -1;
    private boolean personalClaimMode;
    /** Items earned from claim sales and rent, waiting to be collected: item id -> count. */
    private final java.util.Map<String, Long> marketPayouts = new java.util.LinkedHashMap<>();
    /** Recent market events for this player (newest last), so they learn what happened while they were away. */
    private final java.util.ArrayDeque<MarketLogEntry> marketLog = new java.util.ArrayDeque<>();
    private long marketLogSeen;
    /** Deals this player accepted on the web that wait for them to confirm in game (personal teams only). */
    private final java.util.List<PendingDeal> pendingDeals = new java.util.ArrayList<>();
    private int nextDealId = 1;
    public static final int MAX_PENDING_DEALS = 10;

    /** A claim purchase or rental accepted on the web; nothing is paid until the player confirms it in game. */
    public record PendingDeal(int id, UUID team, int region, int periods, String terms, String claimName, String priceText,
                              boolean rent, long created, long expires) {
    }
    public static final int MARKET_LOG_SIZE = 30;

    /** One market event: a translation key of {@code penguteams.claims.market.log.*} with plain text arguments. */
    public record MarketLogEntry(long time, String key, java.util.List<String> args) {
        public net.minecraft.network.chat.Component text() {
            return net.minecraft.network.chat.Component.translatable(key, args.toArray());
        }
    }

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
        addOwnedChunk(chunk, null);
    }

    /** Like {@link #addOwnedChunk(ClaimedChunkImpl)}; a chunk starting a new claim copies {@code template}'s name and settings. */
    void addOwnedChunk(ClaimedChunkImpl chunk, @Nullable ClaimRegion template) {
        if (ownedChunks.add(chunk)) {
            clearClaimCaches();
        }
        assignRegion(chunk, template);
    }

    /** Manager bookkeeping: the chunk is no longer registered under this team. */
    void removeOwnedChunk(ClaimedChunkImpl chunk) {
        if (ownedChunks.remove(chunk)) {
            clearClaimCaches();
        }
        detachRegion(chunk);
    }

    // ---------------------------------------------------------------- named claims (regions)

    public Collection<ClaimRegion> getRegions() {
        processPendingSplits();
        return Collections.unmodifiableCollection(regions.values());
    }

    @Nullable
    public ClaimRegion getRegion(int id) {
        processPendingSplits();
        return regions.get(id);
    }

    private ClaimRegion newRegion(ResourceKey<Level> dimension) {
        while (regions.containsKey(nextRegionId)) {
            nextRegionId++;
        }
        ClaimRegion r = new ClaimRegion(this, nextRegionId++, dimension);
        regions.put(r.getId(), r);
        markDirty();
        return r;
    }

    /** Puts the chunk into its saved claim, the claim next to it (merging claims it connects), or a new claim. */
    private void assignRegion(ClaimedChunkImpl chunk, @Nullable ClaimRegion template) {
        ResourceKey<Level> dim = chunk.getPos().dimension();
        ClaimRegion current = chunk.region;
        if (current != null && current.ownerData() == this && regions.get(current.getId()) == current) {
            current.chunks.add(chunk);
            return;
        }
        chunk.region = null;
        if (chunk.savedRegionId >= 0) {
            ClaimRegion saved = regions.get(chunk.savedRegionId);
            chunk.savedRegionId = -1;
            if (saved != null && saved.getDimension().equals(dim)) {
                chunk.region = saved;
                saved.chunks.add(chunk);
                return;
            }
        }
        List<ClaimRegion> adjacent = new ArrayList<>(4);
        int[][] offsets = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] o : offsets) {
            ClaimedChunkImpl n = manager.getChunk(new ChunkDimPos(dim, chunk.getPos().x() + o[0], chunk.getPos().z() + o[1]));
            if (n != null && n != chunk && n.getTeamData() == this && n.region != null && n.region.ownerData() == this
                    && regions.get(n.region.getId()) == n.region && !adjacent.contains(n.region)) {
                adjacent.add(n.region);
            }
        }
        ClaimRegion target;
        if (adjacent.isEmpty()) {
            target = newRegion(dim);
            if (template != null) {
                target.copySettingsFrom(template, true);
            }
        } else {
            adjacent.sort(Comparator.comparingLong(ClaimRegion::getCreated).thenComparingInt(ClaimRegion::getId));
            target = adjacent.get(0);
            for (int i = 1; i < adjacent.size(); i++) {
                mergeInto(adjacent.get(i), target);
            }
            if (template != null) {
                target.copySettingsFrom(template, false);
            }
        }
        chunk.region = target;
        target.chunks.add(chunk);
    }

    private void mergeInto(ClaimRegion from, ClaimRegion into) {
        for (ClaimedChunkImpl c : from.chunks) {
            c.region = into;
            into.chunks.add(c);
        }
        from.chunks.clear();
        into.copySettingsFrom(from, true);
        regions.remove(from.getId());
        pendingSplitCheck.remove(from);
        markDirty();
        ClaimsModule.LOGGER.debug("Merged claim {} into {}", from, into);
        NeoForge.EVENT_BUS.post(new ClaimRegionChangedEvent(into));
    }

    private void detachRegion(ClaimedChunkImpl chunk) {
        ClaimRegion r = chunk.region;
        if (r == null || r.ownerData() != this) {
            return;
        }
        r.chunks.remove(chunk);
        chunk.region = null;
        if (r.chunks.isEmpty()) {
            regions.remove(r.getId());
            pendingSplitCheck.remove(r);
            NeoForge.EVENT_BUS.post(new ClaimRegionChangedEvent(r));
        } else {
            pendingSplitCheck.add(r);
        }
        markDirty();
    }

    /** Splits claims that fell apart into separate claims; the largest piece keeps the id. */
    public void processPendingSplits() {
        if (pendingSplitCheck.isEmpty()) {
            return;
        }
        List<ClaimRegion> list = new ArrayList<>(pendingSplitCheck);
        pendingSplitCheck.clear();
        for (ClaimRegion r : list) {
            if (regions.get(r.getId()) != r || r.chunks.size() < 2) {
                continue;
            }
            List<List<ClaimedChunkImpl>> parts = components(r.chunks);
            if (parts.size() < 2) {
                continue;
            }
            parts.sort(Comparator.comparingInt((List<ClaimedChunkImpl> l) -> l.size()).reversed());
            for (int i = 1; i < parts.size(); i++) {
                ClaimRegion piece = newRegion(r.getDimension());
                piece.copySettingsFrom(r, false);
                if (r.hasName()) {
                    piece.setName(r.getName() + " (" + (i + 1) + ")");
                }
                for (ClaimedChunkImpl c : parts.get(i)) {
                    r.chunks.remove(c);
                    c.region = piece;
                    piece.chunks.add(c);
                }
            }
            ClaimsModule.LOGGER.debug("Claim {} split into {} parts", r, parts.size());
            markDirty();
            NeoForge.EVENT_BUS.post(new ClaimRegionChangedEvent(r));
        }
    }

    private static List<List<ClaimedChunkImpl>> components(Collection<ClaimedChunkImpl> chunks) {
        Map<Long, ClaimedChunkImpl> byPos = new HashMap<>();
        for (ClaimedChunkImpl c : chunks) {
            byPos.put(ChunkPos.asLong(c.getPos().x(), c.getPos().z()), c);
        }
        List<List<ClaimedChunkImpl>> out = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        ArrayDeque<Long> queue = new ArrayDeque<>();
        for (Long start : byPos.keySet()) {
            if (!seen.add(start)) {
                continue;
            }
            List<ClaimedChunkImpl> part = new ArrayList<>();
            queue.add(start);
            while (!queue.isEmpty()) {
                long k = queue.poll();
                part.add(byPos.get(k));
                int x = ChunkPos.getX(k);
                int z = ChunkPos.getZ(k);
                long[] next = {ChunkPos.asLong(x + 1, z), ChunkPos.asLong(x - 1, z), ChunkPos.asLong(x, z + 1), ChunkPos.asLong(x, z - 1)};
                for (long n : next) {
                    if (byPos.containsKey(n) && seen.add(n)) {
                        queue.add(n);
                    }
                }
            }
            out.add(part);
        }
        return out;
    }

    @Override
    public ChunkTeamDataImpl ownerData() {
        return this;
    }

    @Override
    public Component describe() {
        return Component.translatable("penguteams.claims.target.team", team.getColoredName());
    }

    // ---------------------------------------------------------------- playtime / claim mode (personal teams)

    public long getActivePlayMinutes() {
        return activePlayMinutes;
    }

    public void setActivePlayMinutes(long minutes) {
        activePlayMinutes = Math.max(0L, minutes);
        markDirty();
    }

    public boolean isPlaytimeCredited() {
        return playtimeCredited;
    }

    public void setPlaytimeCredited(boolean credited) {
        playtimeCredited = credited;
        markDirty();
    }

    public int getRememberedStartingChunks() {
        return rememberedStartingChunks;
    }

    /** Starting chunks from a permission node, kept so offline members are counted right (-1 = config value). */
    public void rememberStartingChunks(int value) {
        if (rememberedStartingChunks != value) {
            rememberedStartingChunks = value;
            markDirty();
        }
    }

    public java.util.Map<String, Long> getMarketPayouts() {
        return java.util.Collections.unmodifiableMap(marketPayouts);
    }

    public void addMarketPayout(String itemId, long count) {
        if (count > 0L) {
            marketPayouts.merge(itemId, count, Long::sum);
            markDirty();
        }
    }

    /** How many of this item are in the wallet. */
    public long getMarketPayout(String itemId) {
        return marketPayouts.getOrDefault(itemId, 0L);
    }

    public java.util.List<MarketLogEntry> getMarketLog() {
        return java.util.List.copyOf(marketLog);
    }

    public void addMarketLog(String key, String... args) {
        // the same thing again (a player accepting the same deal twice) just moves the entry up
        if (!marketLog.isEmpty() && marketLog.getLast().key().equals(key) && marketLog.getLast().args().equals(java.util.List.of(args))) {
            marketLog.removeLast();
        }
        marketLog.addLast(new MarketLogEntry(System.currentTimeMillis(), key, java.util.List.of(args)));
        while (marketLog.size() > MARKET_LOG_SIZE) {
            marketLog.removeFirst();
        }
        markDirty();
    }

    /** Entries newer than the last time the player was shown the log. */
    public java.util.List<MarketLogEntry> getUnseenMarketLog() {
        return marketLog.stream().filter(e -> e.time() > marketLogSeen).toList();
    }

    public void markMarketLogSeen() {
        if (!marketLog.isEmpty() && marketLog.getLast().time() > marketLogSeen) {
            marketLogSeen = marketLog.getLast().time();
            markDirty();
        }
    }

    public java.util.List<PendingDeal> getPendingDeals() {
        return java.util.List.copyOf(pendingDeals);
    }

    /** Adds a deal, replacing an earlier one for the same claim; returns the new deal. */
    public PendingDeal addPendingDeal(UUID team, int region, int periods, String terms, String claimName, String priceText, boolean rent, long expires) {
        pendingDeals.removeIf(d -> d.team().equals(team) && d.region() == region);
        PendingDeal d = new PendingDeal(nextDealId++, team, region, periods, terms, claimName, priceText, rent, System.currentTimeMillis(), expires);
        pendingDeals.add(d);
        markDirty();
        return d;
    }

    @Nullable
    public PendingDeal getPendingDeal(int id) {
        return pendingDeals.stream().filter(d -> d.id() == id).findFirst().orElse(null);
    }

    public boolean removePendingDeal(int id) {
        boolean removed = pendingDeals.removeIf(d -> d.id() == id);
        if (removed) {
            markDirty();
        }
        return removed;
    }

    /** Removes {@code count} of an item from the payouts (after it was handed out). */
    public void takeMarketPayout(String itemId, long count) {
        Long have = marketPayouts.get(itemId);
        if (have != null) {
            if (have - count <= 0L) {
                marketPayouts.remove(itemId);
            } else {
                marketPayouts.put(itemId, have - count);
            }
            markDirty();
        }
    }

    public boolean isPersonalClaimMode() {
        return personalClaimMode;
    }

    public void setPersonalClaimMode(boolean personal) {
        personalClaimMode = personal;
        markDirty();
    }

    /** After this personal team's claims changed: the party the player is in adds less (or more) to its limit. */
    private void personalClaimsChanged() {
        if (team.isPlayerTeam()) {
            getTeamManager().getTeamForPlayerID(team.getId())
                    .filter(Team::isPartyTeam)
                    .ifPresent(party -> manager.getOrCreateData(party).updateLimits());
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
        personalClaimsChanged();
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
        ChunkTeamDataImpl owner = chunk.getTeamData();
        chunk.unclaim(source, true);
        markDirty();
        owner.personalClaimsChanged();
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
        processPendingSplits();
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
        if (team.isPartyTeam() && ClaimsWorldConfig.POOL_MEMBER_CHUNKS.get()) {
            // Team pool: every member's unused chunks (allowance minus personal claims) added together.
            long pool = 0;
            for (UUID id : team.getMembers()) {
                TeamMemberData m = memberData.get(id);
                if (m != null) {
                    pool += Math.max(0, m.getMaxClaims());
                }
            }
            maxClaimChunks = (int) Math.min(Integer.MAX_VALUE, pool);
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
                m.setMaxClaims(contribution(personal, ClaimsWorldConfig.getMaxClaimedChunks(personal, p)));
                m.setMaxForceLoads(ClaimsWorldConfig.getMaxForceLoadedChunks(personal, p));
            } else {
                m.setMaxClaims(ClaimsWorldConfig.MAX_CLAIMED_CHUNKS.get());
                m.setMaxForceLoads(ClaimsWorldConfig.MAX_FORCE_LOADED_CHUNKS.get());
            }
            offline.remove(p.getUUID());
        }
        // offline members: claim allowances come from stored data (playtime, remembered starting chunks, bonus), so
        // they are always recomputed; force-load permissions are unknown until login, so those only get config defaults
        // the first time
        for (UUID id : offline) {
            TeamMemberData m = getTeamMemberData(id);
            ChunkTeamDataImpl personal = manager.getPersonalData(id);
            m.setMaxClaims(personal == null ? ClaimsWorldConfig.getBaseClaimedChunks(this, null)
                    : contribution(personal, ClaimsWorldConfig.getMaxClaimedChunks(personal, null)));
            if (!onlinePlayersOnly) {
                int extraF = personal == null ? 0 : personal.getExtraForceLoadChunks();
                m.setMaxForceLoads(ClaimsWorldConfig.MAX_FORCE_LOADED_CHUNKS.get() + extraF);
            }
        }
        markDirty();
    }

    /** What a member adds to this team's limit: their allowance, minus their personal claims when this is a party. */
    private int contribution(ChunkTeamDataImpl personal, int allowance) {
        if (!team.isPartyTeam() || personal == this || !ClaimsWorldConfig.PERSONAL_CLAIMS_ENABLED.get()) {
            return allowance;
        }
        return Math.max(0, allowance - personal.ownedChunks.size());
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
        ClaimRegion region = chunk == null ? null : chunk.getRegion();
        String ownerKey = chunk == null ? "-" : chunk.getTeamData().getTeamId() + (region == null ? "" : "#" + region.getId() + region.getName());
        String prev = lastChunkOwnerSeen.put(player.getUUID(), ownerKey);
        if (!ownerKey.equals(prev)) {
            if (chunk != null) {
                Component owner = chunk.getTeamData().getTeam().getColoredName();
                player.displayClientMessage(region != null && region.hasName()
                        ? Component.translatable("penguteams.claims.region.entered", owner, region.getDisplayComponent()) : owner, true);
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
        if (extraClaimChunks != 0 && !team.isPartyTeam()) {
            tag.putInt("extra_claim_chunks", extraClaimChunks);
        }
        if (extraForceLoadChunks > 0 && !team.isPartyTeam()) {
            tag.putInt("extra_force_load_chunks", extraForceLoadChunks);
        }
        tag.putLong("last_login_time", lastLoginTime);
        if (!marketPayouts.isEmpty()) {
            CompoundTag mp = new CompoundTag();
            marketPayouts.forEach(mp::putLong);
            tag.put("market_payouts", mp);
        }
        if (!marketLog.isEmpty()) {
            net.minecraft.nbt.ListTag ml = new net.minecraft.nbt.ListTag();
            for (MarketLogEntry e : marketLog) {
                CompoundTag et = new CompoundTag();
                et.putLong("time", e.time());
                et.putString("key", e.key());
                net.minecraft.nbt.ListTag args = new net.minecraft.nbt.ListTag();
                e.args().forEach(a -> args.add(net.minecraft.nbt.StringTag.valueOf(a)));
                et.put("args", args);
                ml.add(et);
            }
            tag.put("market_log", ml);
            tag.putLong("market_log_seen", marketLogSeen);
        }
        if (!pendingDeals.isEmpty()) {
            net.minecraft.nbt.ListTag dl = new net.minecraft.nbt.ListTag();
            for (PendingDeal d : pendingDeals) {
                CompoundTag dt = new CompoundTag();
                dt.putInt("id", d.id());
                dt.putString("team", d.team().toString());
                dt.putInt("region", d.region());
                dt.putInt("periods", d.periods());
                dt.putString("terms", d.terms());
                dt.putString("claim_name", d.claimName());
                dt.putString("price", d.priceText());
                dt.putBoolean("rent", d.rent());
                dt.putLong("created", d.created());
                dt.putLong("expires", d.expires());
                dl.add(dt);
            }
            tag.put("pending_deals", dl);
        }
        if (nextDealId > 1) {
            tag.putInt("next_deal_id", nextDealId);
        }
        if (team.isPlayerTeam()) {
            tag.putLong("playtime_minutes", activePlayMinutes);
            tag.putBoolean("playtime_credited", playtimeCredited);
            if (rememberedStartingChunks >= 0) {
                tag.putInt("starting_chunks", rememberedStartingChunks);
            }
            if (personalClaimMode) {
                tag.putString("claim_mode", "personal");
            }
        }
        if (!regions.isEmpty()) {
            tag.putInt("next_region_id", nextRegionId);
            SNBTCompoundTag r = new SNBTCompoundTag();
            regions.forEach((id, region) -> r.put(String.valueOf(id), region.serializeNBT()));
            tag.put("regions", r);
        }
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
        marketPayouts.clear();
        CompoundTag mp = tag.getCompound("market_payouts");
        for (String k : mp.getAllKeys()) {
            if (mp.getLong(k) > 0L) {
                marketPayouts.put(k, mp.getLong(k));
            }
        }
        marketLog.clear();
        net.minecraft.nbt.ListTag ml = tag.getList("market_log", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < ml.size(); i++) {
            CompoundTag et = ml.getCompound(i);
            net.minecraft.nbt.ListTag args = et.getList("args", net.minecraft.nbt.Tag.TAG_STRING);
            java.util.List<String> a = new java.util.ArrayList<>();
            for (int j = 0; j < args.size(); j++) {
                a.add(args.getString(j));
            }
            if (!et.getString("key").isEmpty()) {
                marketLog.addLast(new MarketLogEntry(et.getLong("time"), et.getString("key"), java.util.List.copyOf(a)));
            }
        }
        marketLogSeen = tag.getLong("market_log_seen");
        pendingDeals.clear();
        net.minecraft.nbt.ListTag dl = tag.getList("pending_deals", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < dl.size(); i++) {
            CompoundTag dt = dl.getCompound(i);
            try {
                pendingDeals.add(new PendingDeal(dt.getInt("id"), UUID.fromString(dt.getString("team")), dt.getInt("region"),
                        Math.max(1, dt.getInt("periods")), dt.getString("terms"), dt.getString("claim_name"), dt.getString("price"),
                        dt.getBoolean("rent"), dt.getLong("created"), dt.getLong("expires")));
            } catch (IllegalArgumentException ignored) {
                // a damaged entry is dropped; nothing was paid for it
            }
        }
        nextDealId = Math.max(tag.getInt("next_deal_id"), pendingDeals.stream().mapToInt(PendingDeal::id).max().orElse(0) + 1);
        activePlayMinutes = tag.getLong("playtime_minutes");
        playtimeCredited = tag.getBoolean("playtime_credited");
        rememberedStartingChunks = tag.contains("starting_chunks") ? tag.getInt("starting_chunks") : -1;
        personalClaimMode = "personal".equals(tag.getString("claim_mode"));
        canForceLoadChunks = null;
        clearClaimCaches();

        regions.clear();
        pendingSplitCheck.clear();
        nextRegionId = Math.max(1, tag.getInt("next_region_id"));
        CompoundTag regionTag = tag.getCompound("regions");
        for (String key : regionTag.getAllKeys()) {
            try {
                int id = Integer.parseInt(key);
                CompoundTag rt = regionTag.getCompound(key);
                ResourceLocation dimId = ResourceLocation.tryParse(rt.getString("dimension"));
                if (dimId == null || id <= 0) {
                    continue;
                }
                regions.put(id, ClaimRegion.deserializeNBT(this, id, ResourceKey.create(Registries.DIMENSION, dimId), rt));
                nextRegionId = Math.max(nextRegionId, id + 1);
            } catch (NumberFormatException ex) {
                ClaimsModule.LOGGER.warn("Skipping claim with invalid id '{}' in team {}", key, getTeamId());
            }
        }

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
        // claims whose chunks are all gone (edited files, older versions) are dropped
        regions.values().removeIf(r -> r.chunks.isEmpty());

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
