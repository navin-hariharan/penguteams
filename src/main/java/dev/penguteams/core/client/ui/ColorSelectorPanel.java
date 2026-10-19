package dev.penguteams.core.client.ui;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.client.config.ColorConfig;
import dev.penguteams.core.client.config.ConfigCallback;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.config.CoreClientConfig;
import dev.penguteams.core.config.manager.ConfigManager;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TextComponentUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Modal colour picker for a {@link ColorConfig}: a hue/saturation wheel, a brightness strip, an
 * optional alpha strip, a hex text box and selectable palettes (including recently used colours,
 * stored in the client config). Shift+Enter accepts, Esc cancels.
 */
public class ColorSelectorPanel extends ModalPanel {
    private static final Icon WHEEL = Icon.getIcon(PenguTeams.MOD_ID + ":textures/core/gui/color_wheel.png");
    private static final Map<String, Supplier<List<Integer>>> PALETTES = new LinkedHashMap<>();
    private static final int PALETTE_SLOTS = 16;
    private static String currentPalette = "chat";

    static {
        PALETTES.put("chat", () -> {
            List<Integer> l = new ArrayList<>();
            for (ChatFormatting f : ChatFormatting.values()) {
                if (f.isColor() && f.getColor() != null) {
                    l.add(0xFF000000 | f.getColor());
                }
            }
            return l;
        });
        PALETTES.put("dye", () -> {
            List<Integer> l = new ArrayList<>();
            for (DyeColor d : DyeColor.values()) {
                l.add(0xFF000000 | d.getTextColor());
            }
            return l;
        });
        PALETTES.put("nord", () -> List.of(0xFF2E3440, 0xFF3B4252, 0xFF434C5E, 0xFF4C566A, 0xFFD8DEE9, 0xFFE5E9F0, 0xFFECEFF4, 0xFF8FBCBB,
                0xFF88C0D0, 0xFF81A1C1, 0xFF5E81AC, 0xFFBF616A, 0xFFD08770, 0xFFEBCB8B, 0xFFA3BE8C, 0xFFB48EAD));
        PALETTES.put("reds", () -> ramp(0.0F));
        PALETTES.put("greens", () -> ramp(0.33F));
        PALETTES.put("blues", () -> ramp(0.62F));
        PALETTES.put("recent", () -> {
            List<Integer> l = new ArrayList<>();
            for (int c : CoreClientConfig.RECENT.get()) {
                l.add(c);
            }
            return l;
        });
    }

    private static List<Integer> ramp(float hue) {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            l.add(0xFF000000 | Color4I.HSBtoRGB(hue, 0.9F - i * 0.08F, 0.3F + i * 0.1F));
        }
        return l;
    }

    private final ColorConfig config;
    private final ConfigCallback callback;
    private final float[] hsb = new float[3];
    private boolean allowAlphaEdit = false;

    private final BrightnessStrip brightness = new BrightnessStrip();
    private final HueWheel wheel = new HueWheel();
    private final AlphaStrip alpha = new AlphaStrip();
    private final HexBox hexBox = new HexBox();
    private final PaletteChooser paletteChooser = new PaletteChooser();
    private final List<Swatch> swatches = new ArrayList<>();
    private final Button acceptButton;
    private final Button cancelButton;

    public ColorSelectorPanel(Panel parent, ColorConfig config, ConfigCallback callback) {
        super(parent);
        this.config = config;
        this.callback = callback;
        setSize(224, 138);
        acceptButton = SimpleTextButton.accept(this, b -> close(true), Component.translatable("gui.accept"), TextComponentUtils.hotkeyTooltip("Shift + Enter"));
        cancelButton = SimpleTextButton.cancel(this, b -> close(false), Component.translatable("gui.cancel"), TextComponentUtils.hotkeyTooltip("Esc"));
        for (int i = 0; i < PALETTE_SLOTS; i++) {
            swatches.add(new Swatch());
        }
        readHSB(current());
        choosePalette(currentPalette);
    }

    /** Opens the picker near the mouse. */
    public static ColorSelectorPanel popupAtMouse(BaseScreen gui, ColorConfig config, ConfigCallback callback) {
        ColorSelectorPanel p = new ColorSelectorPanel(gui, config, callback);
        p.setAllowAlphaEdit(config.isAllowAlphaEdit());
        int ax = Math.min(gui.getMouseX(), gui.getWindow().getGuiScaledWidth() - p.width - 10);
        int ay = Math.min(gui.getMouseY(), gui.getWindow().getGuiScaledHeight() - p.height - 10);
        p.setPos(ax - gui.getX(), ay - gui.getY());
        gui.pushModalPanel(p);
        return p;
    }

    private static MutableComponent paletteName(String id) {
        return Component.translatable("penguteams.core.palette." + id);
    }

    public void setAllowAlphaEdit(boolean v) {
        allowAlphaEdit = v;
        hexBox.showColor(current());
    }

    private Color4I current() {
        Color4I c = config.getValue();
        return c == null || c.isEmpty() ? Color4I.WHITE : c;
    }

    @Override
    public void addWidgets() {
        add(brightness);
        add(wheel);
        add(alpha);
        add(hexBox);
        add(paletteChooser);
        add(acceptButton);
        add(cancelButton);
        addAll(swatches);
    }

    @Override
    public void alignWidgets() {
        brightness.setPosAndSize(5, 5, 16, 128);
        wheel.setPosAndSize(26, 5, 96, 96);
        alpha.setPosAndSize(26, 106, 100, 27);
        hexBox.setPosAndSize(159, 5, 60, 16);
        paletteChooser.setPosAndSize(130, 26, 90, 16);
        acceptButton.setPosAndSize(177, 113, 20, 20);
        cancelButton.setPosAndSize(199, 113, 20, 20);
        for (int i = 0; i < swatches.size(); i++) {
            swatches.get(i).setPosAndSize(132 + (i % 4) * 12, 45 + (i / 4) * 12, 10, 10);
        }
    }

    @Override
    public boolean keyPressed(Key key) {
        if (key.esc()) {
            close(false);
            return true;
        }
        if (key.enter() && isShiftKeyDown()) {
            close(true);
            return true;
        }
        return super.keyPressed(key);
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        theme.drawContextMenuBackground(graphics, x - 1, y - 1, w + 2, h + 2);
        Color4I.GRAY.withAlpha(40).draw(graphics, x + 130, y + 43, 50, 50);
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        super.draw(graphics, theme, x, y, w, h);
        String label = allowAlphaEdit ? "ARGB" : "RGB";
        theme.drawString(graphics, label, x + 157 - theme.getStringWidth(label), y + 9);
    }

    private void close(boolean accept) {
        if (accept) {
            int c = current().rgba();
            List<Integer> recent = new ArrayList<>();
            for (int r : CoreClientConfig.RECENT.get()) {
                recent.add(r);
            }
            if (!recent.contains(c)) {
                recent.add(c);
                while (recent.size() > PALETTE_SLOTS) {
                    recent.remove(0);
                }
                CoreClientConfig.RECENT.set(recent.stream().mapToInt(Integer::intValue).toArray());
                try {
                    ConfigManager.getInstance().save(CoreClientConfig.KEY);
                } catch (IllegalArgumentException ignored) {
                    // client config not registered (e.g. in a test harness)
                }
            }
        }
        callback.save(accept);
        getGui().closeModalPanel(this);
    }

    private void applyColor(Color4I c) {
        if (config.setCurrentValue(c)) {
            hexBox.showColor(c);
        }
    }

    private Color4I fromHSB(int a) {
        return Color4I.rgb(Color4I.HSBtoRGB(hsb[0], hsb[1], hsb[2])).withAlpha(a);
    }

    private void readHSB(Color4I c) {
        Color4I.RGBtoHSB(c.redi(), c.greeni(), c.bluei(), hsb);
    }

    private void choosePalette(String id) {
        Supplier<List<Integer>> p = PALETTES.get(id);
        if (p == null) {
            return;
        }
        currentPalette = id;
        paletteChooser.setTitle(paletteName(id).append(" ▼"));
        List<Integer> colors = p.get();
        for (int i = 0; i < swatches.size(); i++) {
            swatches.get(i).color = i < colors.size() ? Color4I.rgba(colors.get(i)) : Color4I.empty();
        }
    }

    private abstract class Area extends Widget {
        Area() {
            super(ColorSelectorPanel.this);
        }

        abstract void pick();

        @Override
        public boolean mousePressed(MouseButton button) {
            if (isMouseOver() && button.isLeft()) {
                pick();
                return true;
            }
            return false;
        }

        @Override
        public boolean mouseDragged(int button, double dx, double dy) {
            if (isMouseOver()) {
                pick();
                return true;
            }
            return false;
        }

        @Override
        public CursorType getCursor() {
            return CursorType.CROSSHAIR;
        }
    }

    private class BrightnessStrip extends Area {
        @Override
        void pick() {
            float b = 1F - (getMouseY() - getY()) / (float) Math.max(1, height - 1);
            hsb[2] = Mth.clamp(b, 0F, 1F);
            applyColor(fromHSB(current().alphai()));
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            GuiHelper.drawGradientRect(graphics, x, y, w, h, Color4I.rgb(Color4I.HSBtoRGB(hsb[0], hsb[1], 1F)), Color4I.BLACK);
            GuiHelper.drawHollowRect(graphics, x, y, w, h, Color4I.BLACK, false);
            int my = y + (int) (h * (1F - hsb[2]));
            Color4I.BLACK.draw(graphics, x - 2, my - 1, w + 4, 3);
            Color4I.WHITE.draw(graphics, x - 1, my, w + 2, 1);
        }
    }

    private class HueWheel extends Area {
        @Override
        void pick() {
            double r = width / 2D;
            double dx = getMouseX() - getX() - r;
            double dy = r - (getMouseY() - getY());
            double dist = Math.sqrt(dx * dx + dy * dy);
            if (dist > r) {
                return;
            }
            // hue 0 at the top, increasing clockwise
            double angle = Math.atan2(dx, dy);
            if (angle < 0) {
                angle += Math.PI * 2;
            }
            hsb[0] = (float) (angle / (Math.PI * 2));
            hsb[1] = (float) Math.min(1D, dist / r);
            applyColor(fromHSB(current().alphai()));
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            WHEEL.draw(graphics, x, y, w, h);
            double r = w / 2D;
            double a = hsb[0] * Math.PI * 2;
            int px = x + (int) (r + Math.sin(a) * hsb[1] * r);
            int py = y + (int) (r - Math.cos(a) * hsb[1] * r);
            Color4I.BLACK.draw(graphics, px - 1, py - 4, 3, 9);
            Color4I.BLACK.draw(graphics, px - 4, py - 1, 9, 3);
            Color4I.WHITE.draw(graphics, px, py - 3, 1, 7);
            Color4I.WHITE.draw(graphics, px - 3, py, 7, 1);
        }
    }

    private class AlphaStrip extends Area {
        @Override
        void pick() {
            if (!allowAlphaEdit) {
                return;
            }
            int a = Mth.clamp((getMouseX() - getX()) * 255 / Math.max(1, width - 1), 0, 255);
            applyColor(fromHSB(a));
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            Color4I c = current();
            if (allowAlphaEdit && c.alphai() < 255) {
                GuiHelper.pushScissor(getWindow(), x, y, w, h);
                for (int i = 0; i < w; i += 8) {
                    for (int j = 0; j < h; j += 8) {
                        ((i + j) / 8 % 2 == 0 ? Color4I.WHITE : Color4I.GRAY).draw(graphics, x + i, y + j, 8, 8);
                    }
                }
                GuiHelper.popScissor(getWindow());
            }
            c.draw(graphics, x, y, w, h);
            GuiHelper.drawHollowRect(graphics, x, y, w, h, Color4I.BLACK, false);
            if (allowAlphaEdit) {
                int ax = x + (w - 1) * c.alphai() / 255;
                Color4I.BLACK.draw(graphics, ax - 1, y - 2, 3, h + 4);
                Color4I.WHITE.draw(graphics, ax, y - 1, 1, h + 2);
            }
        }

        @Override
        public CursorType getCursor() {
            return allowAlphaEdit ? CursorType.HRESIZE : null;
        }
    }

    private class HexBox extends TextBox {
        private static final Pattern HEX = Pattern.compile("#?[0-9a-fA-F]{0,8}");

        HexBox() {
            super(ColorSelectorPanel.this);
            setFilter(s -> HEX.matcher(s).matches());
            showColor(config.getValue() == null ? Color4I.WHITE : config.getValue());
        }

        void showColor(Color4I c) {
            setText(allowAlphaEdit ? String.format("#%08X", c.rgba()) : String.format("#%06X", c.rgb()), false);
        }

        @Override
        public void onEnterPressed() {
            String s = getText().startsWith("#") ? getText().substring(1) : getText();
            if (s.isEmpty()) {
                return;
            }
            try {
                long v = Long.parseLong(s, 16);
                Color4I c = allowAlphaEdit && s.length() == 8 ? Color4I.rgba((int) v) : Color4I.rgb((int) v);
                applyColor(c);
                readHSB(c);
            } catch (NumberFormatException ignored) {
                // filter prevents this
            }
        }
    }

    private class PaletteChooser extends SimpleTextButton {
        PaletteChooser() {
            super(ColorSelectorPanel.this, paletteName(currentPalette).append(" ▼"), Icon.empty());
        }

        @Override
        public void onClicked(MouseButton button) {
            List<ContextMenuItem> items = new ArrayList<>();
            for (String id : PALETTES.keySet()) {
                items.add(new ContextMenuItem(paletteName(id), Icon.empty(), b -> choosePalette(id)));
            }
            getGui().openContextMenu(items);
        }
    }

    private class Swatch extends Widget {
        private Color4I color = Color4I.empty();

        Swatch() {
            super(ColorSelectorPanel.this);
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            if (color.isEmpty()) {
                return;
            }
            color.draw(graphics, x, y, w, h);
            Color4I edge = color.addBrightness(-0.15F);
            edge.draw(graphics, x, y + h - 1, w, 1);
            edge.draw(graphics, x + w - 1, y, 1, h);
            if (isMouseOver()) {
                GuiHelper.drawHollowRect(graphics, x - 1, y - 1, w + 2, h + 2, Color4I.WHITE, false);
            }
        }

        @Override
        public boolean mousePressed(MouseButton button) {
            if (!isMouseOver() || color.isEmpty()) {
                return false;
            }
            playClickSound();
            applyColor(color);
            readHSB(color);
            return true;
        }

        @Override
        public CursorType getCursor() {
            return color.isEmpty() ? null : CursorType.HAND;
        }
    }
}
