package dev.penguteams.core.client.ui;

import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.KeyModifiers;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/** Vanilla {@link Screen} hosting a {@link BaseScreen}. */
public class ScreenWrapper extends Screen implements IScreenWrapper {
    private final BaseScreen wrappedGui;
    private final TooltipList tooltipList = new TooltipList();

    public ScreenWrapper(BaseScreen gui) {
        super(gui.getTitle());
        wrappedGui = gui;
    }

    @Override
    public BaseScreen getGui() {
        return wrappedGui;
    }

    @Override
    protected void init() {
        super.init();
        wrappedGui.initGui();
    }

    @Override
    public boolean isPauseScreen() {
        return wrappedGui.doesGuiPauseGame();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return wrappedGui.shouldCloseOnEsc();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        wrappedGui.updateMouseOver((int) x, (int) y);
        if (button == MouseButton.BACK.id) {
            wrappedGui.onBack();
            return true;
        }
        return wrappedGui.mousePressed(MouseButton.get(button)) || super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        wrappedGui.updateMouseOver((int) x, (int) y);
        wrappedGui.mouseReleased(MouseButton.get(button));
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        return wrappedGui.mouseScrolled(x, y, scrollX, scrollY) || super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return wrappedGui.mouseDragged(button, dx, dy) || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        Key key = new Key(keyCode, scanCode, modifiers);
        if (wrappedGui.keyPressed(key)) {
            return true;
        }
        if (key.backspace()) {
            wrappedGui.onBack();
            return true;
        }
        if (wrappedGui.onClosedByKey(key)) {
            if (shouldCloseOnEsc()) {
                wrappedGui.closeGui(true);
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        wrappedGui.keyReleased(new Key(keyCode, scanCode, modifiers));
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        return wrappedGui.charTyped(c, new KeyModifiers(modifiers)) || super.charTyped(c, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        wrappedGui.updateGui(mouseX, mouseY, partialTicks);
        renderBackground(graphics, mouseX, mouseY, partialTicks);
        GuiHelper.setupDrawing();
        int x = wrappedGui.getX();
        int y = wrappedGui.getY();
        int w = wrappedGui.width;
        int h = wrappedGui.height;
        Theme theme = wrappedGui.getTheme();
        wrappedGui.draw(graphics, theme, x, y, w, h);
        wrappedGui.drawForeground(graphics, theme, x, y, w, h);
        renderTooltips(wrappedGui, tooltipList, graphics, theme, mouseX, mouseY);
        CursorType.set(wrappedGui.getCursor());
    }

    static void renderTooltips(BaseScreen gui, TooltipList list, GuiGraphics graphics, Theme theme, int mouseX, int mouseY) {
        gui.addMouseOverText(list);
        int z = gui.getMaxZLevel() + 100;
        graphics.pose().pushPose();
        graphics.pose().translate(0F, 0F, z);
        if (list.shouldRender()) {
            graphics.renderTooltip(theme.getFont(), list.getLines(), Optional.empty(), mouseX, Math.max(mouseY, 18));
        } else {
            gui.getIngredientUnderMouse().ifPresent(pi -> {
                if (pi.tooltip() && pi.ingredient() instanceof ItemStack stack && !stack.isEmpty()) {
                    graphics.renderTooltip(theme.getFont(), stack, mouseX, mouseY);
                }
            });
        }
        graphics.pose().popPose();
        list.reset();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        if (wrappedGui.drawDefaultBackground(graphics)) {
            super.renderBackground(graphics, mouseX, mouseY, partialTicks);
        }
    }

    @Override
    protected void renderBlurredBackground(float partialTicks) {
        if (wrappedGui.shouldRenderBlur()) {
            super.renderBlurredBackground(partialTicks);
        }
    }

    @Override
    public void tick() {
        super.tick();
        wrappedGui.tick();
    }

    @Override
    public void removed() {
        wrappedGui.onClosed();
        super.removed();
    }
}
