package dev.penguteams.core.client.ui;

import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** An icon-only button (no background) that runs a callback and plays the click sound. */
public class SimpleButton extends Button {
    @Nullable
    private Callback consumer;
    private final List<Component> tooltip;

    public SimpleButton(Panel parent, Component title, Icon icon, @Nullable Callback callback) {
        super(parent, title, icon);
        consumer = callback;
        tooltip = List.of();
    }

    /** First line becomes the title; all lines are shown as the tooltip. */
    public SimpleButton(Panel parent, List<Component> tooltip, Icon icon, @Nullable Callback callback) {
        super(parent, tooltip.isEmpty() ? Component.empty() : tooltip.get(0), icon);
        consumer = callback;
        this.tooltip = List.copyOf(tooltip);
    }

    public void setConsumer(@Nullable Callback callback) {
        consumer = callback;
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        if (tooltip.isEmpty()) {
            super.addMouseOverText(list);
        } else {
            list.addAll(tooltip);
        }
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
    }

    @Override
    public void onClicked(MouseButton button) {
        playClickSound();
        if (consumer != null) {
            consumer.onClicked(this, button);
        }
    }

    @FunctionalInterface
    public interface Callback {
        void onClicked(SimpleButton widget, MouseButton button);
    }
}
