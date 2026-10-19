package dev.penguteams.claims.client.gui;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.config.NameMap;
import net.minecraft.network.chat.Component;

/** Shape used when dragging over chunks in the claim screen. */
public enum GuiClaimMode {
    FREEHAND("freehand"),
    RECTANGLE("rectangle"),
    CIRCLE("circle");

    public static final NameMap<GuiClaimMode> NAME_MAP = NameMap.of(FREEHAND, values()).baseNameKey("penguteams.claims.claim_mode").create();

    private final String key;
    private Icon icon;

    GuiClaimMode(String key) {
        this.key = key;
    }

    public Component description() {
        return Component.translatable("penguteams.claims.claim_mode." + key);
    }

    public Icon icon() {
        if (icon == null) {
            icon = Icon.getIcon(PenguTeams.id("textures/claims/claim_" + key + ".png"));
        }
        return icon;
    }

    public GuiClaimMode next() {
        GuiClaimMode[] all = values();
        return all[(ordinal() + 1) % all.length];
    }
}
