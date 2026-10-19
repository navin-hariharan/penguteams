package dev.penguteams.core.client.ui;

import com.mojang.blaze3d.platform.Window;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.KeyModifiers;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.util.PositionedIngredient;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Optional;

/**
 * Base element of the GUI framework. Position ({@link #posX}, {@link #posY}) is relative to the
 * parent panel; {@link #getX()}/{@link #getY()} give absolute screen coordinates. {@code draw} is
 * called with absolute coordinates and size.
 * <p>
 * Event methods return true when they consumed the event. Override {@link #addMouseOverText} to
 * provide tooltips (the default shows {@link #getTitle()}).
 */
public class Widget implements IScreenWrapper, Comparable<Widget> {
    protected final Panel parent;
    public int posX;
    public int posY;
    public int width;
    public int height;
    protected boolean isMouseOver;
    private DrawLayer drawLayer = DrawLayer.FOREGROUND;

    public Widget(Panel parent) {
        this.parent = parent;
    }

    public static boolean isMouseButtonDown(MouseButton button) {
        return GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(), button.id) == GLFW.GLFW_PRESS;
    }

    public static String getClipboardString() {
        return Minecraft.getInstance().keyboardHandler.getClipboard();
    }

    public static void setClipboardString(String s) {
        Minecraft.getInstance().keyboardHandler.setClipboard(s);
    }

    public static boolean isShiftKeyDown() {
        return Screen.hasShiftDown();
    }

    public static boolean isCtrlKeyDown() {
        return Screen.hasControlDown();
    }

    public Panel getParent() {
        return parent;
    }

    @Override
    public BaseScreen getGui() {
        return parent.getGui();
    }

    public int getPosX() {
        return posX;
    }

    public int getPosY() {
        return posY;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public void setWidth(int w) {
        width = Math.max(0, w);
    }

    public void setHeight(int h) {
        height = Math.max(0, h);
    }

    public void setX(int x) {
        posX = x;
    }

    public void setY(int y) {
        posY = y;
    }

    public final void setPos(int x, int y) {
        setX(x);
        setY(y);
    }

    public final void setSize(int w, int h) {
        setWidth(w);
        setHeight(h);
    }

    public final Widget setPosAndSize(int x, int y, int w, int h) {
        setPos(x, y);
        setSize(w, h);
        return this;
    }

    /** Absolute X. */
    public int getX() {
        return parent.getX() + posX;
    }

    /** Absolute Y. */
    public int getY() {
        return parent.getY() + posY;
    }

    public boolean collidesWith(int x, int y, int w, int h) {
        int ax = getX();
        int ay = getY();
        return ax < x + w && ax + width > x && ay < y + h && ay + height > y;
    }

    /** Disabled widgets receive no input. */
    public boolean isEnabled() {
        return true;
    }

    /** Hidden widgets are neither drawn nor clickable. */
    public boolean shouldDraw() {
        return true;
    }

    public Component getTitle() {
        return Component.empty();
    }

    public WidgetType getWidgetType() {
        return WidgetType.mouseOver(isMouseOver());
    }

    public void addMouseOverText(TooltipList list) {
        Component title = getTitle();
        if (title.getContents() != PlainTextContents.EMPTY || !title.getSiblings().isEmpty()) {
            list.add(title);
        }
    }

    public final boolean isMouseOver() {
        return isMouseOver;
    }

    public boolean checkMouseOver(int mouseX, int mouseY) {
        if (parent == null) {
            return true;
        }
        if (!parent.isMouseOver()) {
            return false;
        }
        int ax = getX();
        int ay = getY();
        return mouseX >= ax && mouseY >= ay && mouseX < ax + width && mouseY < ay + height;
    }

    public void updateMouseOver(int mouseX, int mouseY) {
        isMouseOver = checkMouseOver(mouseX, mouseY);
    }

    public boolean shouldAddMouseOverText() {
        return isEnabled() && isMouseOver();
    }

    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
    }

    public boolean mousePressed(MouseButton button) {
        return false;
    }

    public boolean mouseDoubleClicked(MouseButton button) {
        return false;
    }

    public void mouseReleased(MouseButton button) {
    }

    /** Legacy vertical-only scroll hook; prefer the four-argument version. */
    public boolean mouseScrolled(double scroll) {
        return false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return mouseScrolled(scrollY);
    }

    public boolean mouseDragged(int button, double dragX, double dragY) {
        return false;
    }

    public boolean keyPressed(Key key) {
        return false;
    }

    public void keyReleased(Key key) {
    }

    public boolean charTyped(char c, KeyModifiers modifiers) {
        return false;
    }

    public Window getWindow() {
        return parent.getWindow();
    }

    /** Same as {@link #getWindow()}. */
    public Window getScreen() {
        return getWindow();
    }

    public int getMouseX() {
        return parent.getMouseX();
    }

    public int getMouseY() {
        return parent.getMouseY();
    }

    public float getPartialTicks() {
        return parent.getPartialTicks();
    }

    /** Handles a click action such as {@code "https://..."} or {@code "command:/foo"}; delegated up to the screen. */
    public boolean handleClick(String scheme, String path) {
        return parent.handleClick(scheme, path);
    }

    public final boolean handleClick(String click) {
        int i = click.indexOf(':');
        return i < 0 ? handleClick("", click) : handleClick(click.substring(0, i), click.substring(i + 1));
    }

    final boolean shouldRenderInLayer(DrawLayer layer, int x, int y, int w, int h) {
        return drawLayer == layer && shouldDraw() && (!parent.getOnlyRenderWidgetsInside() || collidesWith(x, y, w, h));
    }

    public void onClosed() {
    }

    /** For JEI/REI/EMI: the ingredient under the mouse, if any. */
    public Optional<PositionedIngredient> getIngredientUnderMouse() {
        return Optional.empty();
    }

    public void tick() {
    }

    public void playClickSound() {
        GuiHelper.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1F);
    }

    @Nullable
    public CursorType getCursor() {
        return null;
    }

    /** Draw order among siblings (widgets are sorted after {@code addWidgets}). Default: insertion order. */
    @Override
    public int compareTo(Widget o) {
        return 0;
    }

    @Override
    public String toString() {
        String s = getClass().getSimpleName();
        return s.isEmpty() ? getClass().getSuperclass().getSimpleName() : s;
    }

    public enum DrawLayer {
        BACKGROUND,
        FOREGROUND
    }
}
