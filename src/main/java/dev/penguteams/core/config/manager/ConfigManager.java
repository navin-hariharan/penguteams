package dev.penguteams.core.config.manager;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.core.net.SyncConfigFromServerPayload;
import dev.penguteams.core.snbt.SNBT;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import dev.penguteams.core.snbt.config.ConfigUtil;
import dev.penguteams.core.snbt.config.SNBTConfig;
import dev.penguteams.core.util.BooleanConsumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Central registry for SNBT config files.
 * <p>
 * File locations:
 * <ul>
 * <li>Primary file: {@code config/<key>.snbt} for every config type.</li>
 * <li>Server configs: an override in {@code <world>/serverconfig/<key>.snbt} wins when present. If only
 * the override exists it is moved to the primary path (migration); an override identical to the
 * primary file is deleted. Loaded when the server is about to start.</li>
 * <li>Client configs: override in {@code local/<key>.snbt}; loaded once the client has finished loading.</li>
 * <li>Startup configs: override in {@code local/<key>.snbt}; loaded immediately on registration.</li>
 * </ul>
 * Server configs registered with {@code sync = true} are sent to each player on login and mirrored
 * (never saved) on clients. The {@code onEdited} callback receives {@code true} when the change
 * happened on the server side.
 */
public final class ConfigManager {
    private static final BooleanConsumer NO_ACTION = isServer -> {
    };

    private final Map<String, Tracked> pendingClient = new LinkedHashMap<>();
    private final Map<String, Tracked> pendingServer = new LinkedHashMap<>();
    private final Map<String, Tracked> tracked = new ConcurrentHashMap<>();
    private boolean clientLoaded = false;

    private static final ConfigManager INSTANCE = new ConfigManager();

    private ConfigManager() {
    }

    public static ConfigManager getInstance() {
        return INSTANCE;
    }

    public SNBTConfig registerClientConfig(SNBTConfig config, String groupPrefix) {
        return registerClientConfig(config, groupPrefix, NO_ACTION);
    }

    public synchronized SNBTConfig registerClientConfig(SNBTConfig config, String groupPrefix, BooleanConsumer onEdited) {
        Tracked t = new Tracked(null, ConfigType.CLIENT, config, false, onEdited, groupPrefix);
        if (clientLoaded) {
            findAndLoad(config.key, t, ConfigUtil.LOCAL_DIR::resolve);
        } else {
            pendingClient.put(config.key, t);
        }
        return config;
    }

    public SNBTConfig registerServerConfig(SNBTConfig config, String groupPrefix, boolean sync) {
        return registerServerConfig(config, groupPrefix, sync, NO_ACTION);
    }

    public synchronized SNBTConfig registerServerConfig(SNBTConfig config, String groupPrefix, boolean sync, BooleanConsumer onEdited) {
        Tracked t = new Tracked(null, ConfigType.SERVER, config, sync, onEdited, groupPrefix);
        pendingServer.put(config.key, t);
        if (clientLoaded && sync && !tracked.containsKey(config.key)) {
            tracked.put(config.key, t);
        }
        return config;
    }

    /** Loads immediately (from {@code config/} or the {@code local/} override). */
    public SNBTConfig registerStartupConfig(SNBTConfig config, String groupPrefix) {
        findAndLoad(config.key, new Tracked(null, ConfigType.STARTUP, config, false, NO_ACTION, groupPrefix), ConfigUtil.LOCAL_DIR::resolve);
        return config;
    }

    /** Writes the config back to the file it was loaded from. No-op for client mirrors of server configs. */
    public void save(String key) {
        Tracked t = tracked.get(key);
        if (t == null) {
            throw new IllegalArgumentException("Config '" + key + "' is not registered");
        }
        if (t.loadedFrom == null) {
            return;
        }
        try {
            SNBT.tryWrite(t.loadedFrom, t.config.toTag());
        } catch (IOException ex) {
            PenguTeams.LOGGER.error("Could not save config {} to {}: {}", key, t.loadedFrom, ex.getMessage());
        }
    }

    /** Client: values received from the server. */
    public void syncFromServer(String key, SNBTCompoundTag tag) {
        Tracked t = tracked.get(key);
        if (t == null) {
            PenguTeams.LOGGER.warn("Server sent values for unknown config {}", key);
            return;
        }
        t.config.read(tag);
        t.onEdited.accept(false);
        PenguTeams.LOGGER.debug("Applied server values for config {}", key);
    }

    /** Server: values edited by an operator in the GUI. Returns false for unknown configs. */
    public boolean syncFromClient(String key, SNBTCompoundTag tag, String playerName) {
        Tracked t = tracked.get(key);
        if (t == null || t.type != ConfigType.SERVER) {
            PenguTeams.LOGGER.warn("{} tried to update unknown server config {}", playerName, key);
            return false;
        }
        t.config.read(tag);
        t.onEdited.accept(true);
        save(key);
        PenguTeams.LOGGER.info("{} updated server config {}", playerName, key);
        return true;
    }

    /** Client: a client config was edited and saved. */
    public void editedOnClient(String key) {
        Tracked t = tracked.get(key);
        if (t != null) {
            t.onEdited.accept(false);
        }
    }

    public Optional<SNBTConfig> getConfig(String key) {
        Tracked t = tracked.get(key);
        return t == null ? Optional.empty() : Optional.of(t.config);
    }

    public boolean isServerConfig(String key) {
        Tracked t = tracked.get(key);
        return t != null && t.type == ConfigType.SERVER;
    }

    /** True for server configs that are mirrored to clients (registered with {@code sync = true}). */
    public boolean isSynced(String key) {
        Tracked t = tracked.get(key);
        return t != null && t.type == ConfigType.SERVER && t.synced;
    }

    public boolean isEditable(String key) {
        Tracked t = tracked.get(key);
        return t != null && t.type != ConfigType.STARTUP;
    }

    public Optional<String> getGroupPrefix(String key) {
        Tracked t = tracked.get(key);
        return t == null ? Optional.empty() : Optional.of(t.groupPrefix);
    }

    // ---------------------------------------------------------------- lifecycle hooks (called by CoreModule / CoreClient)

    public synchronized void onServerAboutToStart(MinecraftServer server) {
        Path dir = server.getWorldPath(ConfigUtil.SERVER_CONFIG_DIR);
        pendingServer.forEach((key, t) -> findAndLoad(key, t, dir::resolve));
    }

    public void onPlayerLoggedIn(ServerPlayer player) {
        tracked.values().forEach(t -> {
            if (t.synced && t.type == ConfigType.SERVER && t.loadedFrom != null) {
                NetworkHelper.sendTo(player, SyncConfigFromServerPayload.create(t.config));
            }
        });
    }

    /** Client: load registered client configs and mirror synced server configs. */
    public synchronized void onClientLoaded() {
        if (clientLoaded) {
            return;
        }
        clientLoaded = true;
        pendingClient.forEach((key, t) -> findAndLoad(key, t, ConfigUtil.LOCAL_DIR::resolve));
        pendingClient.clear();
        pendingServer.forEach((key, t) -> {
            if (t.synced && !tracked.containsKey(key)) {
                tracked.put(key, t);
            }
        });
    }

    private void findAndLoad(String key, Tracked proto, Function<String, Path> overrideResolver) {
        String fileName = key + ".snbt";
        Path primary = ConfigUtil.CONFIG_DIR.resolve(fileName);
        Path override = overrideResolver.apply(fileName);
        if (Files.notExists(primary) && Files.exists(override)) {
            try {
                Files.createDirectories(primary.getParent());
                Files.move(override, primary);
                PenguTeams.LOGGER.info("Moved config {} to {}", override, primary);
            } catch (IOException ex) {
                PenguTeams.LOGGER.error("Could not move config {} to {}: {}", override, primary, ex.getMessage());
            }
        } else {
            deleteIdenticalOverride(primary, override);
        }
        Path source = Files.exists(override) ? override : primary;
        proto.config.load(source);
        tracked.put(key, proto.withPath(source));
        PenguTeams.LOGGER.debug("Loaded config {} from {}", key, source);
    }

    private static void deleteIdenticalOverride(Path primary, Path override) {
        try {
            if (Files.exists(primary) && Files.exists(override) && Files.mismatch(primary, override) == -1L) {
                Files.delete(override);
                PenguTeams.LOGGER.info("Deleted {} because it is identical to {}", override, primary);
            }
        } catch (IOException ex) {
            PenguTeams.LOGGER.error("Could not compare {} and {}: {}", primary, override, ex.getMessage());
        }
    }

    enum ConfigType {
        CLIENT,
        SERVER,
        STARTUP
    }

    private record Tracked(@Nullable Path loadedFrom, ConfigType type, SNBTConfig config, boolean synced,
                           BooleanConsumer onEdited, String groupPrefix) {
        Tracked withPath(Path p) {
            return new Tracked(p, type, config, synced, onEdited, groupPrefix);
        }
    }
}
