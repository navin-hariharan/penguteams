package dev.penguteams.claims.data;

import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * What a team remembers about one member: their personal limits (used for party limit calculation), whether they
 * can keep chunks loaded while offline, and which chunks they brought with them when joining (returned on leave).
 * Stored under {@code member_data.<uuid>} in the team file.
 */
public class TeamMemberData {
    private int maxClaims;
    private int maxForceLoads;
    private boolean offlineForceLoader;
    private final Set<ChunkDimPos> originalClaims;

    private TeamMemberData(int maxClaims, int maxForceLoads, boolean offlineForceLoader, Set<ChunkDimPos> originalClaims) {
        this.maxClaims = maxClaims;
        this.maxForceLoads = maxForceLoads;
        this.offlineForceLoader = offlineForceLoader;
        this.originalClaims = originalClaims;
    }

    public static TeamMemberData defaultData() {
        return new TeamMemberData(ClaimsWorldConfig.MAX_CLAIMED_CHUNKS.get(), ClaimsWorldConfig.MAX_FORCE_LOADED_CHUNKS.get(), false, new HashSet<>());
    }

    public static TeamMemberData fromPlayerData(ServerPlayer player, ChunkTeamDataImpl personal) {
        Set<ChunkDimPos> claims = new HashSet<>();
        personal.getClaimedChunks().forEach(c -> claims.add(c.getPos()));
        return new TeamMemberData(
                personal.getMaxClaimChunks() + personal.getExtraClaimChunks(),
                personal.getMaxForceLoadChunks() + personal.getExtraForceLoadChunks(),
                ClaimsWorldConfig.canPlayerOfflineForceload(player),
                claims);
    }

    public static TeamMemberData deserializeNBT(CompoundTag tag) {
        return new TeamMemberData(tag.getInt("max_claimed_chunks"), tag.getInt("max_force_loaded_chunks"),
                tag.getBoolean("offline_force_loader"), readClaims(tag.getCompound("original_claims")));
    }

    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("max_claimed_chunks", maxClaims);
        tag.putInt("max_force_loaded_chunks", maxForceLoads);
        tag.putBoolean("offline_force_loader", offlineForceLoader);
        CompoundTag claims = writeClaims();
        if (!claims.isEmpty()) {
            tag.put("original_claims", claims);
        }
        return tag;
    }

    private CompoundTag writeClaims() {
        Map<String, ListTag> byDim = new HashMap<>();
        for (ChunkDimPos pos : originalClaims) {
            SNBTCompoundTag p = new SNBTCompoundTag();
            p.singleLine();
            p.putInt("x", pos.x());
            p.putInt("z", pos.z());
            byDim.computeIfAbsent(pos.dimension().location().toString(), k -> new ListTag()).add(p);
        }
        CompoundTag out = new CompoundTag();
        byDim.forEach(out::put);
        return out;
    }

    private static Set<ChunkDimPos> readClaims(CompoundTag tag) {
        Set<ChunkDimPos> res = new HashSet<>();
        for (String dim : tag.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(dim);
            if (id == null) {
                continue;
            }
            ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, id);
            for (Tag t : tag.getList(dim, Tag.TAG_COMPOUND)) {
                if (t instanceof CompoundTag c) {
                    res.add(new ChunkDimPos(key, c.getInt("x"), c.getInt("z")));
                }
            }
        }
        return res;
    }

    public int getMaxClaims() {
        return maxClaims;
    }

    public void setMaxClaims(int maxClaims) {
        this.maxClaims = maxClaims;
    }

    public int getMaxForceLoads() {
        return maxForceLoads;
    }

    public void setMaxForceLoads(int maxForceLoads) {
        this.maxForceLoads = maxForceLoads;
    }

    public boolean isOfflineForceLoader() {
        return offlineForceLoader;
    }

    public void setOfflineForceLoader(boolean offlineForceLoader) {
        this.offlineForceLoader = offlineForceLoader;
    }

    public Set<ChunkDimPos> getOriginalClaims() {
        return originalClaims;
    }
}
