package dev.penguteams.core.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.KeyModifiers;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.ui.misc.LoadingScreen;
import dev.penguteams.core.client.util.ClientUtils;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.BooleanConsumer;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

/**
 * Root panel of a toolkit GUI. Wrapped in a vanilla {@link ScreenWrapper} by {@link #openGui()}.
 * Besides its own widgets it keeps a stack of {@link ModalPanel}s (context menus, dropdowns, colour
 * pickers, overlays); only the top one receives input and everything below it is dimmed.
 */
public abstract class BaseScreen extends Panel {
    private static final long DOUBLE_CLICK_MS = 300L;

    @Nullable
    private Screen prevScreen;
    private final Deque<ModalPanel> modalPanels = new ArrayDeque<>();
    private int mouseX;
    private int mouseY;
    private float partialTicks;
    private boolean refreshPending;
    private long lastClickTime;
    @Nullable
    private Widget focusedWidget;
    private boolean renderBlur = true;

    public BaseScreen(@Nullable Screen previousScreen) {
        super(null);
        setSize(176, 166);
        setOnlyRenderWidgetsInside(false);
        setOnlyInteractWithWidgetsInside(false);
        prevScreen = previousScreen;
    }

    public BaseScreen() {
        this(Minecraft.getInstance().screen);
    }

    @Override
    public final BaseScreen getGui() {
        return this;
    }

    @Override
    public void alignWidgets() {
    }

    /** Called by the wrapper on (re)initialisation; runs {@link #onInit()}, builds widgets, then {@link #onPostInit()}. */
    public final void initGui() {
        if (onInit()) {
            super.refreshWidgets();
            onPostInit();
        }
    }

    public Theme getTheme() {
        return ThemeManager.INSTANCE.getActiveTheme();
    }

    /** Screens are centred in the window. */
    @Override
    public int getX() {
        return (getWindow().getGuiScaledWidth() - width) / 2;
    }

    @Override
    public int getY() {
        return (getWindow().getGuiScaledHeight() - height) / 2;
    }

    @Override
    public double getScrollX() {
        return 0;
    }

    @Override
    public void setScrollX(double v) {
    }

    @Override
    public double getScrollY() {
        return 0;
    }

    @Override
    public void setScrollY(double v) {
    }

    /** Return false to abort opening (e.g. if a required resource is missing). Set the size here. */
    public boolean onInit() {
        return true;
    }

    public void onPostInit() {
    }

    public boolean shouldRenderBlur() {
        return renderBlur;
    }

    public void setRenderBlur(boolean blur) {
        renderBlur = blur;
    }

    public boolean shouldCloseOnEsc() {
        return true;
    }

    protected boolean setFullscreen() {
        return setSizeProportional(1F, 1F);
    }

    /** Sizes this screen to a fraction (0, 1] of the scaled window. Always returns true (convenient in {@link #onInit()}). */
    protected boolean setSizeProportional(float w, float h) {
        if (w <= 0F || w > 1F || h <= 0F || h > 1F) {
            throw new IllegalArgumentException("Proportions must be in (0, 1]: " + w + ", " + h);
        }
        setWidth((int) (getWindow().getGuiScaledWidth() * w));
        setHeight((int) (getWindow().getGuiScaledHeight() * h));
        return true;
    }

    // ---------------------------------------------------------------- modal panels

    public void pushModalPanel(ModalPanel panel) {
        modalPanels.addFirst(panel);
        panel.refreshWidgets();
        panel.setX(Math.min(panel.getPosX(), getWidth() - panel.getWidth() - 10));
        panel.setY(Math.min(panel.getPosY(), getHeight() - panel.getHeight() - 10));
    }

    @Nullable
    public ModalPanel popModalPanel() {
        ModalPanel panel = modalPanels.pollFirst();
        if (panel != null) {
            panel.onClosed();
            focusedWidget = null;
        }
        return panel;
    }

    /** Pops panels until (and including) the given one. */
    public void closeModalPanel(ModalPanel panel) {
        if (modalPanels.contains(panel)) {
            while (!modalPanels.isEmpty() && popModalPanel() != panel) {
                // keep popping
            }
        }
    }

    public boolean anyModalPanelOpen() {
        return !modalPanels.isEmpty();
    }

    public int getMaxZLevel() {
        int max = 0;
        for (ModalPanel p : modalPanels) {
            max = Math.max(max, p.getExtraZlevel());
        }
        return max;
    }

    public Optional<ModalPanel> getContextMenu() {
        for (ModalPanel p : modalPanels) {
            if (p instanceof PopupMenu) {
                return Optional.of(p);
            }
        }
        return Optional.empty();
    }

    /** Opens a popup at the mouse position (clamped to the window); null closes every popup. */
    public void openPopupMenu(@Nullable PopupMenu menu) {
        if (menu == null) {
            modalPanels.removeIf(p -> p instanceof PopupMenu);
            return;
        }
        ModalPanel panel = menu.getModalPanel();
        pushModalPanel(panel);
        int sx = getX();
        int sy = getY();
        Window win = getWindow();
        int px = Math.min(getMouseX() - sx, win.getGuiScaledWidth() - panel.width - sx) - 3;
        int py = Math.min(getMouseY() - sy, win.getGuiScaledHeight() - panel.height - sy) - 3;
        panel.setPos(px, py);
    }

    public void openContextMenu(@Nullable ContextMenu menu) {
        openPopupMenu(menu);
    }

    public ContextMenu openContextMenu(List<ContextMenuItem> items) {
        ContextMenu menu = new ContextMenu(this, items);
        openContextMenu(menu);
        return menu;
    }

    public void openDropdownMenu(@Nullable DropDownMenu menu) {
        openPopupMenu(menu);
    }

    public DropDownMenu openDropdownMenu(List<ContextMenuItem> items) {
        DropDownMenu menu = new DropDownMenu(this, items);
        openDropdownMenu(menu);
        return menu;
    }

    @Override
    public void closeContextMenu() {
        openPopupMenu(null);
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    public void tick() {
        super.tick();
        for (ModalPanel p : modalPanels) {
            p.tick();
        }
    }

    @Nullable
    public Screen getPrevScreen() {
        if (prevScreen instanceof ScreenWrapper sw && sw.getGui() instanceof LoadingScreen) {
            return sw.getGui().getPrevScreen();
        }
        return prevScreen instanceof ChatScreen ? null : prevScreen;
    }

    @Override
    public final void closeGui(boolean openPrevScreen) {
        Minecraft mc = getMinecraft();
        double mx = mc.mouseHandler.xpos();
        double my = mc.mouseHandler.ypos();
        if (mc.player != null) {
            mc.player.closeContainer();
            if (mc.screen == null) {
                mc.setWindowActive(true);
            }
        }
        if (usePreviousScreenOnBack() && openPrevScreen) {
            Screen prev = getPrevScreen();
            if (prev != null) {
                mc.setScreen(prev);
                GLFW.glfwSetCursorPos(getWindow().getWindow(), mx, my);
            }
        }
        modalPanels.clear();
        onClosed();
    }

    /** Whether this key closes the screen (default: Esc or the inventory key). */
    public boolean onClosedByKey(Key key) {
        return key.escOrInventory();
    }

    public void onBack() {
        closeGui(true);
    }

    public boolean doesGuiPauseGame() {
        return false;
    }

    public boolean usePreviousScreenOnBack() {
        return true;
    }

    /** Deferred: widgets are rebuilt at the start of the next frame. */
    @Override
    public final void refreshWidgets() {
        refreshPending = true;
    }

    /** Per-frame update from the wrapper. */
    public final void updateGui(int mx, int my, float pt) {
        mouseX = mx;
        mouseY = my;
        partialTicks = pt;
        if (refreshPending) {
            refreshPending = false;
            super.refreshWidgets();
            for (ModalPanel p : modalPanels) {
                p.refreshWidgets();
            }
        }
        posX = getX();
        posY = getY();
        updateMouseOver(mx, my);
    }

    @Override
    public void updateMouseOver(int mx, int my) {
        isMouseOver = checkMouseOver(mx, my);
        setOffset(true);
        for (ModalPanel p : modalPanels) {
            p.updateMouseOver(mx, my);
        }
        for (Widget w : widgets) {
            w.updateMouseOver(mx, my);
        }
        setOffset(false);
    }

    @Override
    public void onClosed() {
        super.onClosed();
        closeContextMenu();
        CursorType.set(null);
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public final void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        super.draw(graphics, theme, x, y, w, h);
        if (modalPanels.isEmpty()) {
            return;
        }
        boolean clipRender = getOnlyRenderWidgetsInside();
        boolean clipInput = getOnlyInteractWithWidgetsInside();
        setOnlyRenderWidgetsInside(false);
        setOnlyInteractWithWidgetsInside(false);
        graphics.pose().pushPose();
        graphics.pose().translate(0F, 0F, 10F);
        Iterator<ModalPanel> it = modalPanels.descendingIterator();
        while (it.hasNext()) {
            ModalPanel panel = it.next();
            if (!it.hasNext()) {
                // shade everything underneath the topmost panel
                graphics.pose().translate(0F, 0F, -0.05F);
                Color4I.rgba(0xA0202020).draw(graphics, 0, 0, getWindow().getGuiScaledWidth(), getWindow().getGuiScaledHeight());
                graphics.pose().translate(0F, 0F, 0.05F);
            }
            graphics.pose().translate(0F, 0F, panel.getExtraZlevel());
            panel.draw(graphics, theme, panel.getX(), panel.getY(), panel.width, panel.height);
            graphics.pose().translate(0F, 0F, 1F);
        }
        graphics.pose().popPose();
        setOnlyRenderWidgetsInside(clipRender);
        setOnlyInteractWithWidgetsInside(clipInput);
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        theme.drawGui(graphics, x, y, w, h, WidgetType.NORMAL);
    }

    /** Return false to skip the vanilla dark/blurred background. */
    public boolean drawDefaultBackground(GuiGraphics graphics) {
        return true;
    }

    /** Drawn after all widgets (and modal panels), before tooltips. */
    public void drawForeground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
    }

    // ---------------------------------------------------------------- input

    @Nullable
    private Panel topPanel() {
        return modalPanels.peekFirst();
    }

    @Override
    public boolean mousePressed(MouseButton button) {
        if (button == MouseButton.BACK) {
            closeGui(true);
            return true;
        }
        long now = System.currentTimeMillis();
        if (lastClickTime != 0L && now - lastClickTime <= DOUBLE_CLICK_MS) {
            Panel target = modalPanels.isEmpty() ? this : topPanel();
            if (target != null && (target == this ? super.mouseDoubleClicked(button) : target.mouseDoubleClicked(button))) {
                lastClickTime = 0L;
                return true;
            }
        }
        lastClickTime = now;
        Panel top = topPanel();
        if (top == null) {
            return super.mousePressed(button);
        } else if (top.isMouseOver()) {
            return top.mousePressed(button);
        }
        popModalPanel();
        return false;
    }

    @Override
    public boolean mouseDoubleClicked(MouseButton button) {
        Panel top = topPanel();
        return top == null ? super.mouseDoubleClicked(button) : top.mouseDoubleClicked(button);
    }

    @Override
    public void mouseReleased(MouseButton button) {
        Panel top = topPanel();
        if (top == null) {
            super.mouseReleased(button);
        } else {
            top.mouseReleased(button);
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (focusedWidget != null && focusedWidget.mouseScrolled(mx, my, sx, sy)) {
            return true;
        }
        Panel top = topPanel();
        return top == null ? super.mouseScrolled(mx, my, sx, sy) : top.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean mouseDragged(int button, double dx, double dy) {
        Panel top = topPanel();
        return top == null ? super.mouseDragged(button, dx, dy) : top.mouseDragged(button, dx, dy);
    }

    @Override
    public boolean keyPressed(Key key) {
        if (focusedWidget != null && focusedWidget.keyPressed(key)) {
            return true;
        }
        Panel top = topPanel();
        if (top != null) {
            if (key.esc()) {
                popModalPanel();
                return true;
            }
            return top.keyPressed(key);
        }
        if (super.keyPressed(key)) {
            return true;
        }
        if (key.is(GLFW.GLFW_KEY_B) && InputConstants.isKeyDown(getWindow().getWindow(), GLFW.GLFW_KEY_F3)) {
            Theme.renderDebugBoxes = !Theme.renderDebugBoxes;
            return true;
        }
        return false;
    }

    @Override
    public void keyReleased(Key key) {
        Panel top = topPanel();
        if (top == null) {
            super.keyReleased(key);
        } else {
            top.keyReleased(key);
        }
    }

    @Override
    public boolean charTyped(char c, KeyModifiers modifiers) {
        if (focusedWidget != null && focusedWidget.charTyped(c, modifiers)) {
            return true;
        }
        Panel top = topPanel();
        return top == null ? super.charTyped(c, modifiers) : top.charTyped(c, modifiers);
    }

    @Override
    public boolean shouldAddMouseOverText() {
        return getContextMenu().isEmpty();
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        Panel top = topPanel();
        if (top != null) {
            top.addMouseOverText(list);
        } else {
            super.addMouseOverText(list);
        }
    }

    /** Only one widget at a time can hold keyboard focus; it gets keys before anything else. */
    public void setFocusedWidget(@Nullable Widget widget) {
        if (widget != null && !(widget instanceof IFocusableWidget)) {
            throw new IllegalArgumentException("Widget is not focusable: " + widget);
        }
        if (focusedWidget instanceof IFocusableWidget f && focusedWidget != widget) {
            f.setFocused(false);
        }
        focusedWidget = widget;
    }

    // ---------------------------------------------------------------- environment

    @Override
    public final void openGui() {
        closeContextMenu();
        getMinecraft().setScreen(new ScreenWrapper(this));
    }

    @Override
    public Window getWindow() {
        return getMinecraft().getWindow();
    }

    @Override
    public final int getMouseX() {
        return mouseX;
    }

    @Override
    public final int getMouseY() {
        return mouseY;
    }

    @Override
    public final float getPartialTicks() {
        return partialTicks;
    }

    public boolean isMouseOver(int x, int y, int w, int h) {
        return mouseX >= x && mouseY >= y && mouseX < x + w && mouseY < y + h;
    }

    /** Whether the mouse is over the widget and every one of its ancestors. */
    public boolean isMouseOver(Widget widget) {
        if (widget == this) {
            return isMouseOver(getX(), getY(), width, height);
        }
        if (!isMouseOver(widget.getX(), widget.getY(), widget.width, widget.height)) {
            return false;
        }
        Panel p = widget.parent;
        boolean offset = p.isOffset();
        p.setOffset(false);
        boolean result = isMouseOver(p);
        p.setOffset(offset);
        return result;
    }

    @Override
    public boolean handleClick(String scheme, String path) {
        return ClientUtils.handleClick(scheme, path);
    }

    /** Vanilla confirm screen; this screen reopens afterwards and the callback gets the answer. */
    public void openYesNoFull(Component title, Component desc, BooleanConsumer callback) {
        getMinecraft().setScreen(new ConfirmScreen(result -> {
            openGui();
            callback.accept(result);
            refreshWidgets();
        }, title, desc));
    }

    public final void openYesNo(Component title, Component desc, Runnable onYes) {
        openYesNoFull(title, desc, yes -> {
            if (yes) {
                onYes.run();
            }
        });
    }

    public Minecraft getMinecraft() {
        return Minecraft.getInstance();
    }

    /** A clickable span of laid-out text. */
    public static class PositionedTextData {
        public final int posX;
        public final int posY;
        public final int width;
        public final int height;
        @Nullable
        public final ClickEvent clickEvent;
        @Nullable
        public final HoverEvent hoverEvent;
        @Nullable
        public final String insertion;

        public PositionedTextData(int x, int y, int w, int h, Style style) {
            posX = x;
            posY = y;
            width = w;
            height = h;
            clickEvent = style.getClickEvent();
            hoverEvent = style.getHoverEvent();
            insertion = style.getInsertion();
        }
    }
}
