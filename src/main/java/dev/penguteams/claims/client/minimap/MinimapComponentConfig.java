package dev.penguteams.claims.client.minimap;

import dev.penguteams.claims.client.gui.MinimapInfoSortScreen;
import dev.penguteams.core.client.config.ConfigCallback;
import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.ConfigValue;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.snbt.config.SNBTConfig;
import dev.penguteams.core.snbt.config.StringMapValue;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/** The per-component option strings ({@code info_settings}); in the config GUI it opens the info line screen. */
public class MinimapComponentConfig extends StringMapValue {
    public MinimapComponentConfig(@Nullable SNBTConfig parent, String key, Map<String, String> def) {
        super(parent, key, def);
    }

    @Override
    public void createClientConfig(ConfigGroup group) {
        group.add(key, new OpenScreenValue(), get(), v -> {
        }, defaultValue);
    }

    private static class OpenScreenValue extends ConfigValue<Map<String, String>> {
        @Override
        public void onClicked(Widget clicked, MouseButton button, ConfigCallback callback) {
            new MinimapInfoSortScreen().openGui();
        }

        @Override
        public Component getStringForGUI(@Nullable Map<String, String> v) {
            return Component.translatable("penguteams.claims.gui.sort_minimap_info");
        }
    }
}
