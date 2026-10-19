package dev.penguteams.core.util;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.CommonHooks;

/**
 * Component helpers usable on both sides.
 */
public final class TextComponentUtils {
    private TextComponentUtils() {
    }

    /** Plain text with any URLs turned into clickable links. */
    public static Component withLinks(String message) {
        return CommonHooks.newChatWithLinks(message);
    }

    /** "[key]" with grey brackets, for hotkey hints in tooltips. */
    public static Component hotkeyTooltip(String key) {
        return Component.literal("[").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.literal(key).withStyle(ChatFormatting.GRAY))
                .append(Component.literal("]").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static Component translatedDimension(ResourceKey<Level> key) {
        return translatedDimension(key.location());
    }

    /** {@code dimension.<ns>.<path>} with the raw id as fallback. */
    public static Component translatedDimension(ResourceLocation id) {
        return Component.translatableWithFallback(id.toLanguageKey("dimension"), id.toString());
    }
}
