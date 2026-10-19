package dev.penguteams.claims.api;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** Tags under the {@code penguteams} namespace that tweak protection (data/penguteams/tags/...). */
public final class ClaimsTags {
    private ClaimsTags() {
    }

    public static final class Blocks {
        /** Blocks anyone may break or place in any claim. */
        public static final TagKey<Block> EDIT_WHITELIST_TAG = TagKey.create(Registries.BLOCK, ClaimsAPI.rl("edit_whitelist"));
        /** Blocks anyone may right-click in any claim. */
        public static final TagKey<Block> INTERACT_WHITELIST_TAG = TagKey.create(Registries.BLOCK, ClaimsAPI.rl("interact_whitelist"));

        private Blocks() {
        }
    }

    public static final class Items {
        /** Items that may not be used (right-click in air) in claims where the player lacks interact rights. */
        public static final TagKey<Item> RIGHT_CLICK_BLACKLIST_TAG = TagKey.create(Registries.ITEM, ClaimsAPI.rl("right_click_blacklist"));
        /** Items that may always be used. */
        public static final TagKey<Item> RIGHT_CLICK_WHITELIST_TAG = TagKey.create(Registries.ITEM, ClaimsAPI.rl("right_click_whitelist"));

        private Items() {
        }
    }

    public static final class Entities {
        /** Entities anyone may right-click in any claim. */
        public static final TagKey<EntityType<?>> ENTITY_INTERACT_WHITELIST_TAG = TagKey.create(Registries.ENTITY_TYPE, ClaimsAPI.rl("entity_interact_whitelist"));
        /** Non-living entities anyone may attack in any claim. */
        public static final TagKey<EntityType<?>> NONLIVING_ENTITY_ATTACK_WHITELIST_TAG = TagKey.create(Registries.ENTITY_TYPE, ClaimsAPI.rl("nonliving_entity_attack_whitelist"));
        /** Mobs whose griefing (e.g. enderman block pickup) is blocked in claims that disallow mob griefing. */
        public static final TagKey<EntityType<?>> ENTITY_MOB_GRIEFING_BLACKLIST_TAG = TagKey.create(Registries.ENTITY_TYPE, ClaimsAPI.rl("entity_mob_griefing_blacklist"));

        private Entities() {
        }
    }
}
