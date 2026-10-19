package dev.penguteams.teams.api.property;

import dev.penguteams.core.config.NameMap;
import net.minecraft.util.StringRepresentable;

/** Who may do something: members+allies, members only, or everyone. Used by the claims module. */
public enum PrivacyMode implements StringRepresentable {
    ALLIES("allies"),
    PRIVATE("private"),
    PUBLIC("public");

    public static final PrivacyMode[] VALUES = values();
    public static final NameMap<PrivacyMode> NAME_MAP = NameMap.of(ALLIES, VALUES)
            .id(PrivacyMode::getSerializedName)
            .baseNameKey("penguteams.teams.privacy_mode")
            .create();

    public final String name;

    PrivacyMode(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
