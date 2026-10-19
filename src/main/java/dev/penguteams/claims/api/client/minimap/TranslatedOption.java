package dev.penguteams.claims.api.client.minimap;

import java.util.Locale;

/** A setting choice of a {@link MinimapInfoComponent}, with its translation key. */
public record TranslatedOption(String optionName, String translationKey) {
    /** Key is {@code minimap.option.<name lower-cased, non-alphanumerics replaced by _>}. */
    public static TranslatedOption of(String optionName) {
        String key = optionName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "_");
        return new TranslatedOption(optionName, "minimap.option." + key);
    }
}
