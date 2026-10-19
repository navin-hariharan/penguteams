package dev.penguteams.claims.api;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Per-player trust in all claims of one team. Each level includes everything the levels below it allow.
 * Trust only ever adds rights on top of the team's privacy settings; it never takes any away.
 * <ul>
 * <li>{@link #ACCESS}: doors, trapdoors, gates, buttons, levers, pressure plates, beds and other blocks without an inventory</li>
 * <li>{@link #CONTAINER}: also containers and other blocks with an inventory or menu, and right-clicking entities
 * (animals, villagers, item frames, armor stands...)</li>
 * <li>{@link #BUILD}: also breaking and placing blocks, buckets and hitting non-living entities</li>
 * <li>{@link #MANAGER}: also managing the trust of others for that team (granting at most {@link #BUILD})</li>
 * </ul>
 */
public enum TrustLevel {
    ACCESS("access"),
    CONTAINER("container"),
    BUILD("build"),
    MANAGER("manager");

    private static final TrustLevel[] VALUES = values();

    private final String id;

    TrustLevel(String id) {
        this.id = id;
    }

    public String getSerializedName() {
        return id;
    }

    public boolean isAtLeast(TrustLevel other) {
        return ordinal() >= other.ordinal();
    }

    public Component getDisplayName() {
        return Component.translatable("penguteams.claims.trust_level." + id);
    }

    @Nullable
    public static TrustLevel byName(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        for (TrustLevel level : VALUES) {
            if (level.id.equals(n)) {
                return level;
            }
        }
        return null;
    }

    /**
     * Trust needed to right-click the block at {@code pos}: {@link #ACCESS} for plain blocks, {@link #CONTAINER} for
     * blocks with an inventory or menu, {@link #BUILD} for signs (right-clicking edits their text). Only called
     * for players that hold some trust, so ordinary protection checks never pay for the block entity lookup.
     */
    public static TrustLevel requiredToUseBlock(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return ACCESS;
        }
        if (be instanceof SignBlockEntity) {
            return BUILD;
        }
        return be instanceof Container || be instanceof MenuProvider ? CONTAINER : ACCESS;
    }
}
