package dev.penguteams.core.snbt.config;

import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Path;

/** Well-known folders used by the config system. */
public final class ConfigUtil {
    public static final Path ROOT_DIR = FMLPaths.GAMEDIR.get();
    public static final Path CONFIG_DIR = FMLPaths.CONFIGDIR.get();
    public static final Path LOCAL_DIR = ROOT_DIR.resolve("local");
    public static final LevelResource SERVER_CONFIG_DIR = new LevelResource("serverconfig");

    private ConfigUtil() {
    }
}
