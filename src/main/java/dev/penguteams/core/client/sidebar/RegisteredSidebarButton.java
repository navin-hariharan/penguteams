package dev.penguteams.core.client.sidebar;

import dev.penguteams.core.client.ui.GuiHelper;
import dev.penguteams.core.client.ui.misc.LoadingScreen;
import dev.penguteams.core.client.util.ClientUtils;
import dev.penguteams.core.util.ChainedBooleanSupplier;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * A loaded sidebar button definition. Its name is the translation key
 * {@code sidebar_button.<ns>.<path>} (slashes become dots); {@code <key>.tooltip} is shown while
 * Shift is held.
 */
public class RegisteredSidebarButton implements SidebarButton {
    private final ResourceLocation id;
    private final SidebarButtonData data;
    private final String langKey;
    private final List<ButtonOverlayRender> overlays = new ArrayList<>();
    private ChainedBooleanSupplier visible = ChainedBooleanSupplier.TRUE;
    private boolean forceHidden = false;
    @Nullable
    private Supplier<List<Component>> tooltipOverride;

    public RegisteredSidebarButton(ResourceLocation id, SidebarButtonData data) {
        this.id = id;
        this.data = data;
        langKey = Util.makeDescriptionId("sidebar_button", id);
        if (data.requiresOp()) {
            addVisibilityCondition(ClientUtils.IS_CLIENT_OP);
        }
        data.requiredMods().ifPresent(mods -> addVisibilityCondition(() -> mods.stream().allMatch(ModList.get()::isLoaded)));
        String env = data.envCondition();
        if (!env.isEmpty()) {
            boolean negate = env.startsWith("!");
            String name = negate ? env.substring(1) : env;
            boolean present = System.getenv(name) != null;
            addVisibilityCondition(() -> present != negate);
        }
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    public SidebarButtonData getData() {
        return data;
    }

    public String getLangKey() {
        return langKey;
    }

    public List<Component> getTooltip(boolean shift) {
        if (tooltipOverride != null) {
            return tooltipOverride.get();
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(langKey));
        if (shift) {
            lines.add(Component.translatable(langKey + ".tooltip"));
        }
        (shift ? data.shiftTooltip() : data.tooltip()).ifPresent(lines::addAll);
        return lines;
    }

    /** Runs the click (or shift-click, when defined) actions. */
    public void clickButton(boolean shift) {
        if (data.loadingScreen()) {
            new LoadingScreen(Component.translatable(langKey)).openGui();
        }
        List<String> events = shift && data.shiftClickEvent().isPresent() ? data.shiftClickEvent().get() : data.clickEvents();
        for (String e : events) {
            GuiHelper.BLANK_GUI.handleClick(e);
        }
    }

    public boolean canSee() {
        return !forceHidden && visible.getAsBoolean();
    }

    /** Server-controlled override (see SidebarButtonVisibilityPayload). */
    public void setForceHidden(boolean hidden) {
        forceHidden = hidden;
    }

    @Override
    public void addVisibilityCondition(BooleanSupplier condition) {
        visible = visible.and(condition);
    }

    @Override
    public void addOverlayRender(ButtonOverlayRender renderer) {
        overlays.add(renderer);
    }

    @Override
    public void setTooltipOverride(Supplier<List<Component>> override) {
        tooltipOverride = override;
    }

    public List<ButtonOverlayRender> getExtraRenderers() {
        return overlays;
    }
}
