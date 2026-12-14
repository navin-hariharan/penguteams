package dev.penguteams.claims.data;

import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.api.ClaimedChunk;
import dev.penguteams.claims.api.event.ClaimedChunkEvent;
import dev.penguteams.claims.forceload.ForceLoading;
import dev.penguteams.claims.net.SendChunkPayload;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import dev.penguteams.claims.api.TrustLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Server-side claimed chunk. Serialised as {@code {x, z, time, force_loaded?, expiry_time?}} in the owning team's
 * file under {@code chunks.<dimension>}.
 */
public class ClaimedChunkImpl implements ClaimedChunk {
    private ChunkTeamDataImpl teamData;
    private final ChunkDimPos pos;
    private long time;
    private long forceLoaded;
    private long forceLoadExpiryTime;
    /** The named claim this chunk is part of; set when the chunk is registered with its team. */
    @Nullable
    ClaimRegion region;
    /** Region id read from disk, resolved when the chunk is registered (-1 = none). */
    int savedRegionId = -1;

    public ClaimedChunkImpl(ChunkTeamDataImpl teamData, ChunkDimPos pos) {
        this.teamData = teamData;
        this.pos = pos;
        this.time = System.currentTimeMillis();
    }

    @Override
    public ChunkTeamDataImpl getTeamData() {
        return teamData;
    }

    /** Moves the claim to another team (party join/leave). Caller handles tickets and sync. */
    public void setTeamData(ChunkTeamDataImpl newData) {
        ChunkTeamDataImpl old = teamData;
        boolean registered = old.getManager().isRegistered(this);
        ClaimRegion template = region;
        old.removeOwnedChunk(this);
        old.clearClaimCaches();
        teamData = newData;
        region = null;
        if (registered) {
            newData.addOwnedChunk(this, template);
        }
        newData.clearClaimCaches();
        newData.getManager().clearForceLoadedCache();
    }

    @Override
    public ChunkDimPos getPos() {
        return pos;
    }

    @Override
    public long getTimeClaimed() {
        return time;
    }

    @Override
    public String getResultId() {
        return "ok";
    }

    @Override
    public boolean isSuccess() {
        return true;
    }

    @Override
    public MutableComponent getMessage() {
        return Component.literal("OK");
    }

    public void setClaimedTime(long t) {
        time = t;
        sendUpdateToAll();
    }

    @Override
    public long getForceLoadedTime() {
        return forceLoaded;
    }

    @Override
    public boolean isForceLoaded() {
        return forceLoaded > 0L;
    }

    @Override
    public boolean isActuallyForceLoaded() {
        return isForceLoaded() && teamData.canDoOfflineForceLoading();
    }

    /** Sets the force-load start time (0 = not force-loaded) and adds / removes the chunk ticket. */
    public void setForceLoadedTime(long t) {
        if (forceLoaded == t) {
            return;
        }
        forceLoaded = t;
        teamData.getManager().clearForceLoadedCache();
        teamData.clearForcedChunkCache();
        sendUpdateToAll();
        MinecraftServer server = teamData.getManager().getMinecraftServer();
        ServerLevel level = server.getLevel(pos.dimension());
        if (level == null) {
            ClaimsModule.LOGGER.warn("Cannot change force-loading of {}: dimension not loaded", pos);
            return;
        }
        boolean load = forceLoaded > 0L;
        if (load) {
            // make sure the chunk is generated/loaded right away
            level.getChunk(pos.x(), pos.z());
        }
        ForceLoading.forceChunk(level, teamData.getTeamId(), pos.x(), pos.z(), load);
        level.getChunkSource().save(false);
    }

    /** The named claim this chunk belongs to (null only while it isn't registered). */
    @Nullable
    public ClaimRegion getRegion() {
        return region;
    }

    @Nullable
    @Override
    public TrustLevel getPlayerTrust(ServerPlayer player) {
        TrustLevel best = teamData.getPlayerTrust(player);
        ClaimRegion r = region;
        if (r != null) {
            // machines (fake players) never inherit trust, public trust included: they follow the team's fake-player settings
            if (!(player instanceof FakePlayer)) {
                best = max(best, r.getTrustLevel(player.getUUID()));
                best = max(best, r.getPublicTrust());
            }
        }
        return best;
    }

    @Nullable
    private static TrustLevel max(@Nullable TrustLevel a, @Nullable TrustLevel b) {
        if (a == null) {
            return b;
        }
        return b == null || a.isAtLeast(b) ? a : b;
    }

    @Override
    public boolean allowExplosions() {
        return region == null ? teamData.canExplosionsDamageTerrain() : region.getFlag(ClaimRegion.Flag.EXPLOSIONS).get(teamData.canExplosionsDamageTerrain());
    }

    @Override
    public boolean allowMobGriefing() {
        return region == null ? teamData.allowMobGriefing() : region.getFlag(ClaimRegion.Flag.MOB_GRIEFING).get(teamData.allowMobGriefing());
    }

    /** Sends this chunk's state to every player (anonymised for players who may not see the owner's claims). */
    public void sendUpdateToAll() {
        MinecraftServer server = teamData.getManager().getMinecraftServer();
        new SendChunkPayload(pos.dimension(), teamData.getTeamId(), ChunkSyncInfo.create(System.currentTimeMillis(), pos.x(), pos.z(), this))
                .sendToAll(server, teamData);
    }

    @Override
    public void unload(CommandSourceStack source) {
        if (isForceLoaded()) {
            setForceLoadedTime(0L);
            NeoForge.EVENT_BUS.post(new ClaimedChunkEvent.AfterUnload(source, this));
            teamData.clearForcedChunkCache();
            forceLoadExpiryTime = 0L;
            teamData.markDirty();
        }
    }

    @Override
    public void unclaim(CommandSourceStack source, boolean sync) {
        unload(source);
        teamData.getManager().unregisterClaim(pos);
        NeoForge.EVENT_BUS.post(new ClaimedChunkEvent.AfterUnclaim(source, this));
        teamData.markDirty();
        if (sync) {
            SendChunkPayload payload = new SendChunkPayload(pos.dimension(), Util.NIL_UUID, ChunkSyncInfo.create(System.currentTimeMillis(), pos.x(), pos.z(), null));
            NetworkHelper.sendToAll(source.getServer(), payload);
        }
    }

    @Override
    public long getForceLoadExpiryTime() {
        return forceLoadExpiryTime;
    }

    @Override
    public void setForceLoadExpiryTime(long forceLoadExpiryTime) {
        this.forceLoadExpiryTime = forceLoadExpiryTime;
        teamData.markDirty();
    }

    @Override
    public boolean hasForceLoadExpired(long now) {
        return forceLoadExpiryTime > 0L && forceLoadExpiryTime < now;
    }

    @Override
    public String toString() {
        return "[ " + pos + " - " + teamData + " ]";
    }

    public CompoundTag serializeNBT() {
        SNBTCompoundTag tag = new SNBTCompoundTag();
        tag.singleLine();
        tag.putInt("x", pos.x());
        tag.putInt("z", pos.z());
        tag.putLong("time", time);
        if (isForceLoaded()) {
            tag.putLong("force_loaded", forceLoaded);
        }
        if (forceLoadExpiryTime > 0L) {
            tag.putLong("expiry_time", forceLoadExpiryTime);
        }
        if (region != null) {
            tag.putInt("claim", region.getId());
        }
        return tag;
    }

    public static ClaimedChunkImpl deserializeNBT(ChunkTeamDataImpl data, ResourceKey<Level> dimension, CompoundTag tag) {
        ClaimedChunkImpl chunk = new ClaimedChunkImpl(data, new ChunkDimPos(dimension, tag.getInt("x"), tag.getInt("z")));
        chunk.time = tag.getLong("time");
        chunk.forceLoaded = tag.getLong("force_loaded");
        chunk.forceLoadExpiryTime = tag.getLong("expiry_time");
        chunk.savedRegionId = tag.contains("claim") ? tag.getInt("claim") : -1;
        return chunk;
    }
}
