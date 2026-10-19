package dev.penguteams.core.util;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLLoader;

import java.util.Optional;

public final class ModUtils {
    private ModUtils() {
    }

    public static Optional<String> getModName(String modId) {
        return ModList.get().getModContainerById(modId).map(c -> c.getModInfo().getDisplayName());
    }

    public static Optional<String> getModName(Item item) {
        return getModName(BuiltInRegistries.ITEM.getKey(item).getNamespace());
    }

    public static Optional<String> getModName(Fluid fluid) {
        return getModName(BuiltInRegistries.FLUID.getKey(fluid).getNamespace());
    }

    /** True in a development environment or when the PENGU_DEVMODE environment variable is set. */
    public static boolean isDevMode() {
        return !FMLLoader.isProduction() || System.getenv().containsKey("PENGU_DEVMODE");
    }
}
