package dev.penguteams.claims.data;

import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.api.TrustLevel;
import dev.penguteams.claims.api.TrustedPlayer;
import dev.penguteams.claims.api.event.ClaimRegionChangedEvent;
import dev.penguteams.claims.api.event.TrustChangedEvent;
import dev.penguteams.core.config.Tristate;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * One claim in the GriefPrevention sense: a group of side-by-side chunks of one team in one dimension, with a
 * name, its own trust list and optional settings that override the team's (explosions, mob griefing, and a
 * trust level everyone gets). Trust here adds to the team-wide trust, never takes it away.
 * <p>
 * Persisted in the owning team's file under {@code regions.<id>}; every chunk stores its region id under
 * {@code claim}. Ids are only unique within the team.
 */
public final class ClaimRegion implements TrustTarget {
    public static final int MAX_NAME_LENGTH = 48;

    /** A per-claim setting that overrides the team's. */
    public enum Flag {
        EXPLOSIONS("explosions"),
        MOB_GRIEFING("mob_griefing"),
        /** "Entering ..." / "Leaving ..." messages above the hotbar. */
        MESSAGES("messages");

        public final String id;

        Flag(String id) {
            this.id = id;
        }

        @Nullable
        public static Flag byName(String name) {
            for (Flag f : values()) {
                if (f.id.equalsIgnoreCase(name)) {
                    return f;
                }
            }
            return null;
        }
    }

    private final ChunkTeamDataImpl owner;
    private final int id;
    private final ResourceKey<Level> dimension;
    private String name = "";
    /** Own map colour (0xRRGGBB), or -1 to use the owner's colour. */
    private int color = -1;
    private long created;
    private final Map<UUID, TrustedPlayer> trusted = new HashMap<>();
    private final Map<UUID, TrustedPlayer> trustedView = Collections.unmodifiableMap(trusted);
    @Nullable
    private TrustLevel publicTrust;
    private final Map<Flag, Tristate> flags = new HashMap<>();
    @Nullable
    private ClaimListing listing;
    /** Chunks currently in this claim (bookkeeping, not persisted: chunks store their region id). */
    final Set<ClaimedChunkImpl> chunks = new LinkedHashSet<>();

    ClaimRegion(ChunkTeamDataImpl owner, int id, ResourceKey<Level> dimension) {
        this.owner = owner;
        this.id = id;
        this.dimension = dimension;
        this.created = System.currentTimeMillis();
    }

    @Override
    public ChunkTeamDataImpl ownerData() {
        return owner;
    }

    public int getId() {
        return id;
    }

    public ResourceKey<Level> getDimension() {
        return dimension;
    }

    public long getCreated() {
        return created;
    }

    public Set<ClaimedChunkImpl> getChunks() {
        return Collections.unmodifiableSet(chunks);
    }

    public int size() {
        return chunks.size();
    }

    /** The name the owner gave, or "" when unnamed. */
    public String getName() {
        return name;
    }

    public boolean hasName() {
        return !name.isEmpty();
    }

    /** The name, or "Unnamed claim" when unnamed (the id is shown next to it where it matters). */
    public String getDisplayName() {
        return hasName() ? name : "Unnamed claim";
    }

    public MutableComponent getDisplayComponent() {
        return Component.literal(getDisplayName()).withStyle(ChatFormatting.AQUA);
    }

    public static String cleanName(String raw) {
        String s = raw.replaceAll("[\\p{Cntrl}§]", "").trim();
        return s.length() > MAX_NAME_LENGTH ? s.substring(0, MAX_NAME_LENGTH) : s;
    }

    public void setName(String newName) {
        String clean = cleanName(newName);
        if (!clean.equals(name)) {
            name = clean;
            changed();
        }
    }

    @Override
    public Component describe() {
        return hasName()
                ? Component.translatable("penguteams.claims.target.region", getDisplayComponent(), owner.getTeam().getColoredName())
                : Component.translatable("penguteams.claims.target.region_unnamed", Component.literal("#" + id).withStyle(ChatFormatting.AQUA), owner.getTeam().getColoredName());
    }

    /** Centre block of the claim (average of the chunk centres), for lists and teleports. */
    public int[] centre() {
        if (chunks.isEmpty()) {
            return new int[]{0, 0};
        }
        double sx = 0;
        double sz = 0;
        for (ClaimedChunkImpl c : chunks) {
            sx += c.getPos().x() * 16 + 8;
            sz += c.getPos().z() * 16 + 8;
        }
        return new int[]{(int) Math.floor(sx / chunks.size()), (int) Math.floor(sz / chunks.size())};
    }

    // ---------------------------------------------------------------- trust

    @Nullable
    @Override
    public TrustLevel getTrustLevel(UUID playerId) {
        if (trusted.isEmpty()) {
            return null;
        }
        TrustedPlayer e = trusted.get(playerId);
        return e == null ? null : e.level();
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
            owner.markDirty();
            NeoForge.EVENT_BUS.post(new TrustChangedEvent(owner));
        }
        return prev;
    }

    @Override
    public int removeTrust(Predicate<TrustedPlayer> filter) {
        int before = trusted.size();
        trusted.values().removeIf(filter);
        int removed = before - trusted.size();
        if (removed > 0) {
            owner.markDirty();
            NeoForge.EVENT_BUS.post(new TrustChangedEvent(owner));
        }
        return removed;
    }

    /** Trust level everyone has in this claim (GriefPrevention's "public" trust), or null. */
    @Nullable
    /** The claim's own colour (0xRRGGBB), or -1 if it uses its owner's colour. */
    public int getColor() {
        return color;
    }

    public boolean hasColor() {
        return color >= 0;
    }

    /** The colour the claim is drawn in: its own, else the owner's. */
    public int effectiveColor() {
        return color >= 0 ? color : owner.getTeam().getColor().rgb() & 0xFFFFFF;
    }

    /** {@code rgb} -1 (or below 0) resets to the owner's colour. */
    public void setColor(int rgb) {
        int c = rgb < 0 ? -1 : rgb & 0xFFFFFF;
        if (c != color) {
            color = c;
            changed();
        }
    }

    public TrustLevel getPublicTrust() {
        return publicTrust;
    }

    public void setPublicTrust(@Nullable TrustLevel level) {
        if (level == TrustLevel.MANAGER) {
            level = TrustLevel.BUILD;
        }
        if (publicTrust != level) {
            publicTrust = level;
            changed();
        }
    }

    public Tristate getFlag(Flag flag) {
        return flags.getOrDefault(flag, Tristate.DEFAULT);
    }

    public void setFlag(Flag flag, Tristate value) {
        Tristate prev = value == Tristate.DEFAULT ? flags.remove(flag) : flags.put(flag, value);
        if (prev == null ? value != Tristate.DEFAULT : prev != value) {
            changed();
        }
    }

    /** Sale or rent offer (and the current rental), or null. */
    @Nullable
    public ClaimListing getListing() {
        return listing;
    }

    public void setListing(@Nullable ClaimListing l) {
        listing = l;
        changed();
    }

    /** Saves a change made inside the listing object. */
    public void listingChanged() {
        changed();
    }

    private void changed() {
        owner.markDirty();
        NeoForge.EVENT_BUS.post(new ClaimRegionChangedEvent(this));
    }

    /** Copies name, trust and settings from another claim (merges, transfers, splits). Keeps entries already here. */
    void copySettingsFrom(ClaimRegion other, boolean copyName) {
        if (copyName && !hasName()) {
            name = other.name;
        }
        other.trusted.forEach(trusted::putIfAbsent);
        if (publicTrust == null) {
            publicTrust = other.publicTrust;
        }
        other.flags.forEach(flags::putIfAbsent);
        if (color < 0 && other.owner == owner) {
            color = other.color;
        }
        if (listing == null && other.listing != null && other.owner == owner) {
            listing = other.listing.copy();
        }
        if (other.created < created) {
            created = other.created;
        }
        owner.markDirty();
    }

    // ---------------------------------------------------------------- persistence

    CompoundTag serializeNBT() {
        SNBTCompoundTag tag = new SNBTCompoundTag();
        tag.putString("dimension", dimension.location().toString());
        if (hasName()) {
            tag.putString("name", name);
        }
        tag.putLong("created", created);
        if (color >= 0) {
            tag.putInt("color", color);
        }
        if (publicTrust != null) {
            tag.putString("public", publicTrust.getSerializedName());
        }
        if (!flags.isEmpty()) {
            CompoundTag f = new CompoundTag();
            flags.forEach((flag, value) -> value.write(f, flag.id));
            tag.put("flags", f);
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
        if (listing != null) {
            tag.put("listing", listing.save());
        }
        return tag;
    }

    static ClaimRegion deserializeNBT(ChunkTeamDataImpl owner, int id, ResourceKey<Level> dimension, CompoundTag tag) {
        ClaimRegion r = new ClaimRegion(owner, id, dimension);
        r.name = cleanName(tag.getString("name"));
        if (tag.contains("created")) {
            r.created = tag.getLong("created");
        }
        r.color = tag.contains("color") ? tag.getInt("color") & 0xFFFFFF : -1;
        r.publicTrust = tag.contains("public") ? TrustLevel.byName(tag.getString("public")) : null;
        CompoundTag f = tag.getCompound("flags");
        for (String key : f.getAllKeys()) {
            Flag flag = Flag.byName(key);
            if (flag != null) {
                r.flags.put(flag, f.getBoolean(key) ? Tristate.TRUE : Tristate.FALSE);
            }
        }
        CompoundTag trust = tag.getCompound("trusted");
        for (String key : trust.getAllKeys()) {
            CompoundTag e = trust.getCompound(key);
            TrustLevel level = TrustLevel.byName(e.getString("level"));
            try {
                UUID pid = UUID.fromString(key);
                if (level != null && !Util.NIL_UUID.equals(pid)) {
                    r.trusted.put(pid, new TrustedPlayer(pid, e.getString("name"), level));
                }
            } catch (IllegalArgumentException ex) {
                ClaimsModule.LOGGER.warn("Skipping trust entry with invalid id '{}' in claim {} of team {}", key, id, owner.getTeamId());
            }
        }
        if (tag.contains("listing")) {
            r.listing = ClaimListing.load(tag.getCompound("listing"));
            if (r.listing == null) {
                ClaimsModule.LOGGER.warn("Dropping a damaged sale/rent listing of claim {} of team {}", id, owner.getTeamId());
            }
        }
        return r;
    }

    @Override
    public String toString() {
        return "ClaimRegion[" + owner.getTeamId() + "#" + id + " '" + name + "' " + dimension.location() + " " + chunks.size() + " chunks]";
    }

    public String flagSummary() {
        StringBuilder b = new StringBuilder();
        for (Flag f : Flag.values()) {
            Tristate t = getFlag(f);
            if (t != Tristate.DEFAULT) {
                if (!b.isEmpty()) {
                    b.append(", ");
                }
                b.append(f.id).append('=').append(t == Tristate.TRUE ? "allow" : "deny");
            }
        }
        return b.toString().toLowerCase(Locale.ROOT);
    }
}
