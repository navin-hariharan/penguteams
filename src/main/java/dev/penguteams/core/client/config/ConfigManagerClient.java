package dev.penguteams.core.client.config;

import dev.penguteams.core.client.config.ui.EditConfigScreen;
import dev.penguteams.core.config.manager.ConfigManager;
import dev.penguteams.core.snbt.config.SNBTConfig;

import java.util.Optional;

/** Client-side entry points for opening the editor of a registered {@link SNBTConfig}. */
public final class ConfigManagerClient {
    private ConfigManagerClient() {
    }

    /** Builds an editable group for the registered config {@code key} (empty if unknown or startup-only). */
    public static Optional<ConfigGroup> createConfigGroup(String key) {
        ConfigManager mgr = ConfigManager.getInstance();
        if (!mgr.isEditable(key)) {
            return Optional.empty();
        }
        return mgr.getConfig(key).map(cfg -> ConfigGroup.forConfig(cfg, mgr.getGroupPrefix(key).orElse(key), mgr.isServerConfig(key)));
    }

    public static boolean editConfig(String key) {
        return editConfig(key, false);
    }

    /** Opens the editor; returns false when there is no editable config under that key. */
    public static boolean editConfig(String key, boolean readOnly) {
        Optional<ConfigGroup> group = createConfigGroup(key);
        group.ifPresent(g -> new EditConfigScreen(g, readOnly).setAutoclose(true).openGui());
        return group.isPresent();
    }
}
