package dev.penguteams.claims.util;

import dev.penguteams.claims.ClaimsWorldConfig;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** Dimension allow/deny lists from the world config; entries are ids or {@code namespace:*}. */
public final class DimensionFilter {
    private static Matcher blacklist;
    private static Matcher whitelist;
    private static Matcher noWilderness;

    private DimensionFilter() {
    }

    /** May chunks be claimed in this dimension? */
    public static boolean isDimensionOK(ResourceKey<Level> levelKey) {
        ResourceLocation id = levelKey.location();
        Matcher white = whitelist();
        return !blacklist().test(id) && (white.isEmpty() || white.test(id));
    }

    public static boolean isNoWildernessDimension(ResourceKey<Level> levelKey) {
        return noWilderness().test(levelKey.location());
    }

    public static void clearMatcherCaches() {
        blacklist = null;
        whitelist = null;
        noWilderness = null;
    }

    private static Matcher blacklist() {
        if (blacklist == null) {
            blacklist = new Matcher(ClaimsWorldConfig.CLAIM_DIMENSION_BLACKLIST.get());
        }
        return blacklist;
    }

    private static Matcher whitelist() {
        if (whitelist == null) {
            whitelist = new Matcher(ClaimsWorldConfig.CLAIM_DIMENSION_WHITELIST.get());
        }
        return whitelist;
    }

    private static Matcher noWilderness() {
        if (noWilderness == null) {
            noWilderness = new Matcher(ClaimsWorldConfig.NO_WILDERNESS_DIMENSIONS.get());
        }
        return noWilderness;
    }

    private static final class Matcher {
        private final Set<String> namespaces = new HashSet<>();
        private final Set<ResourceLocation> ids = new HashSet<>();

        Matcher(Collection<String> entries) {
            for (String s : entries) {
                if (s.endsWith(":*")) {
                    namespaces.add(s.substring(0, s.length() - 2));
                } else {
                    ResourceLocation id = ResourceLocation.tryParse(s);
                    if (id != null) {
                        ids.add(id);
                    }
                }
            }
        }

        boolean isEmpty() {
            return namespaces.isEmpty() && ids.isEmpty();
        }

        boolean test(ResourceLocation id) {
            return ids.contains(id) || namespaces.contains(id.getNamespace());
        }
    }
}
