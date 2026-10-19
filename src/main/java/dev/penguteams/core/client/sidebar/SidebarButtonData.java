package dev.penguteams.core.client.sidebar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.penguteams.core.client.icon.Icon;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

import java.util.List;
import java.util.Optional;

/**
 * Contents of a {@code assets/<ns>/sidebar_buttons/<path>.json} file. {@code click} and
 * {@code shift_click} hold click strings ({@code command:/...}, {@code custom:ns:id}, URLs...).
 * {@code environment_condition} names an environment variable that must be set (or, with a
 * leading {@code !}, unset).
 */
public record SidebarButtonData(
        Icon icon,
        boolean defaultEnabled,
        List<String> clickEvents,
        Optional<List<String>> shiftClickEvent,
        boolean loadingScreen,
        Optional<List<Component>> tooltip,
        Optional<List<Component>> shiftTooltip,
        boolean requiresOp,
        Optional<List<String>> requiredMods,
        int sortIndex,
        String envCondition
) implements Comparable<SidebarButtonData> {
    private static final Codec<List<String>> NON_EMPTY_STRINGS = Codec.STRING.listOf(1, Integer.MAX_VALUE);

    public static final Codec<SidebarButtonData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Icon.CODEC.fieldOf("icon").forGetter(SidebarButtonData::icon),
            Codec.BOOL.optionalFieldOf("default_enabled", true).forGetter(SidebarButtonData::defaultEnabled),
            NON_EMPTY_STRINGS.fieldOf("click").forGetter(SidebarButtonData::clickEvents),
            NON_EMPTY_STRINGS.optionalFieldOf("shift_click").forGetter(SidebarButtonData::shiftClickEvent),
            Codec.BOOL.optionalFieldOf("loading_screen", false).forGetter(SidebarButtonData::loadingScreen),
            ComponentSerialization.CODEC.listOf().optionalFieldOf("tooltip").forGetter(SidebarButtonData::tooltip),
            ComponentSerialization.CODEC.listOf().optionalFieldOf("shift_tooltip").forGetter(SidebarButtonData::shiftTooltip),
            Codec.BOOL.optionalFieldOf("requires_op", false).forGetter(SidebarButtonData::requiresOp),
            NON_EMPTY_STRINGS.optionalFieldOf("required_mods").forGetter(SidebarButtonData::requiredMods),
            Codec.INT.optionalFieldOf("sort_index", 0).forGetter(SidebarButtonData::sortIndex),
            Codec.STRING.optionalFieldOf("environment_condition", "").forGetter(SidebarButtonData::envCondition)
    ).apply(i, SidebarButtonData::new));

    @Override
    public int compareTo(SidebarButtonData o) {
        return Integer.compare(sortIndex, o.sortIndex);
    }
}
