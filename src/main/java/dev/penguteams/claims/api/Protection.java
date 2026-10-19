package dev.penguteams.claims.api;

import dev.penguteams.teams.api.property.PrivacyProperty;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import org.jetbrains.annotations.Nullable;

/**
 * A kind of protected action. Given the acting player, the target position, the claim there (null for
 * wilderness) and an optional target entity, decide ALLOW / DENY or CHECK (CHECK = prevent, unless the player is
 * a spectator, see {@link ClaimedChunkManager#shouldPreventInteraction}).
 * <p>
 * Inside a claim, an action is allowed when the team's privacy property allows the player, or when the player
 * holds enough {@link TrustLevel trust} in that team's claims.
 */
@FunctionalInterface
public interface Protection {
    ProtectionPolicy getProtectionPolicy(ServerPlayer player, BlockPos pos, InteractionHand hand, @Nullable ClaimedChunk chunk, @Nullable Entity entity);

    /** Breaking / placing blocks. */
    Protection EDIT_BLOCK = (player, pos, hand, chunk, entity) -> {
        if (player.level().getBlockState(pos).is(ClaimsTags.Blocks.EDIT_WHITELIST_TAG)) {
            return ProtectionPolicy.ALLOW;
        }
        return chunk != null && allows(player, chunk, ChunkProperties.BLOCK_EDIT_MODE, TrustLevel.BUILD) ? ProtectionPolicy.ALLOW : ProtectionPolicy.CHECK;
    };

    /** Right-clicking blocks (doors, chests, levers...). */
    Protection INTERACT_BLOCK = (player, pos, hand, chunk, entity) -> {
        if (player.level().getBlockState(pos).is(ClaimsTags.Blocks.INTERACT_WHITELIST_TAG)) {
            return ProtectionPolicy.ALLOW;
        }
        if (chunk == null) {
            return ProtectionPolicy.CHECK;
        }
        ChunkTeamData data = chunk.getTeamData();
        if (data.canPlayerUse(player, ChunkProperties.BLOCK_INTERACT_MODE)) {
            return ProtectionPolicy.ALLOW;
        }
        TrustLevel trust = data.getPlayerTrust(player);
        // the block entity is only looked at for players below BUILD trust
        return trust != null && (trust.isAtLeast(TrustLevel.BUILD) || trust.isAtLeast(TrustLevel.requiredToUseBlock(player.level(), pos)))
                ? ProtectionPolicy.ALLOW : ProtectionPolicy.CHECK;
    };

    /**
     * Using an item in the air. Allowed by default; only items in the right-click blacklist tag are denied
     * inside claims the player can't interact with. Food, harmless potions and whitelisted items always pass.
     */
    Protection RIGHT_CLICK_ITEM = (player, pos, hand, chunk, entity) -> {
        ItemStack stack = player.getItemInHand(hand);
        if (isFood(stack) || isBeneficialPotion(stack) || stack.is(ClaimsTags.Items.RIGHT_CLICK_WHITELIST_TAG)) {
            return ProtectionPolicy.ALLOW;
        }
        if (chunk != null && allows(player, chunk, ChunkProperties.BLOCK_INTERACT_MODE, TrustLevel.CONTAINER)) {
            return ProtectionPolicy.ALLOW;
        }
        if (chunk != null && stack.is(ClaimsTags.Items.RIGHT_CLICK_BLACKLIST_TAG)) {
            return ProtectionPolicy.DENY;
        }
        return ProtectionPolicy.ALLOW;
    };

    /** Picking up / placing fluids with buckets. */
    Protection EDIT_FLUID = (player, pos, hand, chunk, entity) ->
            chunk != null && allows(player, chunk, ChunkProperties.BLOCK_EDIT_MODE, TrustLevel.BUILD) ? ProtectionPolicy.ALLOW : ProtectionPolicy.CHECK;

    /** Right-clicking entities (villagers, armor stands, item frames...). */
    Protection INTERACT_ENTITY = (player, pos, hand, chunk, entity) -> {
        if (entity != null && entity.getType().is(ClaimsTags.Entities.ENTITY_INTERACT_WHITELIST_TAG)) {
            return ProtectionPolicy.ALLOW;
        }
        return chunk != null && allows(player, chunk, ChunkProperties.ENTITY_INTERACT_MODE, TrustLevel.CONTAINER) ? ProtectionPolicy.ALLOW : ProtectionPolicy.CHECK;
    };

    /** Left-clicking non-living entities (paintings, item frames, armor stands, boats...). */
    Protection ATTACK_NONLIVING_ENTITY = (player, pos, hand, chunk, entity) -> {
        if (entity != null && entity.getType().is(ClaimsTags.Entities.NONLIVING_ENTITY_ATTACK_WHITELIST_TAG)) {
            return ProtectionPolicy.ALLOW;
        }
        return chunk != null && allows(player, chunk, ChunkProperties.NONLIVING_ENTITY_ATTACK_MODE, TrustLevel.BUILD) ? ProtectionPolicy.ALLOW : ProtectionPolicy.CHECK;
    };

    /** The team's privacy property allows the player, or the player has at least {@code trust} in the team's claims. */
    static boolean allows(ServerPlayer player, ClaimedChunk chunk, PrivacyProperty property, TrustLevel trust) {
        ChunkTeamData data = chunk.getTeamData();
        return data.canPlayerUse(player, property) || data.hasTrust(player, trust);
    }

    static boolean isFood(ItemStack stack) {
        FoodProperties food = stack.get(DataComponents.FOOD);
        return food != null && food.nutrition() > 0;
    }

    static boolean isBeneficialPotion(ItemStack stack) {
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) {
            return false;
        }
        for (MobEffectInstance effect : contents.getAllEffects()) {
            if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                return false;
            }
        }
        return true;
    }
}
