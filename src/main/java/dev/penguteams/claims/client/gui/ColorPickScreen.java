package dev.penguteams.claims.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;

import java.util.Locale;
import java.util.function.Consumer;

/** Picks a claim colour: the 16 dye colours, a random one, or a typed #RRGGBB code. */
public class ColorPickScreen extends Screen {
    private static final int SW = 22;
    private final Screen parent;
    /** What a pick changes: a label, the colour it has now, and what to do with the chosen value. */
    public record Target(Component label, int current, boolean canReset, Consumer<String> onPick) {
    }

    private final java.util.List<Target> targets;
    private int target;
    private int current;
    private EditBox hexBox;

    public ColorPickScreen(Screen parent, java.util.List<Target> targets) {
        super(Component.translatable("penguteams.claims.panel.color_title"));
        this.parent = parent;
        this.targets = targets;
        this.current = targets.get(0).current() & 0xFFFFFF;
    }

    public ColorPickScreen(Screen parent, int current, Consumer<String> onPick) {
        this(parent, java.util.List.of(new Target(Component.empty(), current, false, onPick)));
    }

    private int left() {
        return width / 2 - (8 * (SW + 4) - 4) / 2;
    }

    private int top() {
        return height / 2 - 60;
    }

    @Override
    protected void init() {
        int x = left(), y = top() + 20;
        int w0 = 8 * (SW + 4) - 4;
        if (targets.size() > 1) {
            addRenderableWidget(Button.builder(targets.get(target).label(), b -> {
                target = (target + 1) % targets.size();
                current = targets.get(target).current() & 0xFFFFFF;
                rebuildWidgets();
            }).bounds(x, top() - 14, w0, 20).build());
        }
        DyeColor[] dyes = DyeColor.values();
        for (int i = 0; i < dyes.length; i++) {
            DyeColor d = dyes[i];
            int bx = x + (i % 8) * (SW + 4), by = y + (i / 8) * (SW + 4);
            addRenderableWidget(Button.builder(Component.empty(), b -> pick(d.getName()))
                    .bounds(bx, by, SW, SW)
                    .tooltip(Tooltip.create(Component.translatable("color.minecraft." + d.getName()))).build());
        }
        int rowY = y + 2 * (SW + 4) + 6;
        int w = 8 * (SW + 4) - 4;
        hexBox = new EditBox(font, x, rowY, w - 84, 20, Component.translatable("penguteams.claims.panel.color_hex"));
        hexBox.setMaxLength(7);
        hexBox.setValue(String.format(Locale.ROOT, "#%06X", current));
        hexBox.setResponder(v -> {
            if (v.matches("#?[0-9a-fA-F]{6}")) {
                current = Integer.parseInt(v.startsWith("#") ? v.substring(1) : v, 16);
            }
        });
        addRenderableWidget(hexBox);
        addRenderableWidget(Button.builder(Component.translatable("penguteams.claims.panel.color_use"), b -> {
            String v = hexBox.getValue().trim();
            if (v.matches("#?[0-9a-fA-F]{6}")) {
                pick(v.startsWith("#") ? v : "#" + v);
            }
        }).bounds(x + w - 60, rowY, 60, 20).build());
        boolean reset = targets.get(target).canReset();
        int third = (w - 8) / 3;
        int bw = reset ? third : (w - 4) / 2;
        addRenderableWidget(Button.builder(Component.translatable("penguteams.claims.panel.color_random"), b -> pick("random"))
                .bounds(x, rowY + 26, bw, 20).build());
        if (reset) {
            addRenderableWidget(Button.builder(Component.translatable("penguteams.claims.panel.color_reset"), b -> pick("reset"))
                    .bounds(x + bw + 4, rowY + 26, bw, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(x + w - bw, rowY + 26, bw, 20).build());
    }

    private void pick(String value) {
        targets.get(target).onPick().accept(value);
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int x = left(), y = top() + 20;
        g.drawCenteredString(font, title, width / 2, top() - (targets.size() > 1 ? 30 : 0), 0xFFFFFF);
        DyeColor[] dyes = DyeColor.values();
        for (int i = 0; i < dyes.length; i++) {
            int rgb = dyes[i].getTextureDiffuseColor() & 0xFFFFFF;
            int bx = x + (i % 8) * (SW + 4), by = y + (i / 8) * (SW + 4);
            g.fill(bx + 3, by + 3, bx + SW - 3, by + SW - 3, 0xFF000000 | rgb);
        }
        int rowY = y + 2 * (SW + 4) + 6;
        int w = 8 * (SW + 4) - 4;
        // preview of the typed colour
        g.fill(x + w - 80, rowY + 2, x + w - 66, rowY + 18, 0xFF000000 | current);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
