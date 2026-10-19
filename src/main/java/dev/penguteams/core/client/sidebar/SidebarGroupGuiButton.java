package dev.penguteams.core.client.sidebar;

import dev.penguteams.core.client.config.ConfigManagerClient;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.GuiHelper;
import dev.penguteams.core.config.CoreClientConfig;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The sidebar: a grid of 16px buttons in a corner of inventory screens.
 * <p>
 * Normal mode: left-click runs a button, right-click on the grid enters edit mode.
 * Edit mode: drag buttons to rearrange them (dropping into the spare row/column adds a row or
 * column), click a button's small x to hide it, click "+" to list hidden buttons and drag one into
 * the grid. Right-click or click elsewhere to leave edit mode. While editing, the widget covers the
 * whole screen so drops are always received.
 */
public class SidebarGroupGuiButton extends AbstractWidget {
    private static final int CELL = 17;
    /** Area currently occupied on screen, for recipe-viewer exclusion zones. */
    public static Rect2i lastDrawnArea = new Rect2i(0, 0, 0, 0);

    private final Map<SidebarGuiButton, GridLocation> placed = new HashMap<>();
    private boolean editMode = false;
    private boolean addListOpen = false;
    private boolean anchorRight;
    private boolean anchorBottom;
    private int gridW = 1;
    private int gridH = 1;
    private int originX;
    private int originY;

    @Nullable
    private SidebarGuiButton pressed;
    @Nullable
    private SidebarGuiButton dragged;
    private int dragOffX;
    private int dragOffY;

    public SidebarGroupGuiButton() {
        super(0, 0, 0, 0, Component.empty());
        relayout();
    }

    // ---------------------------------------------------------------- layout

    private static SidebarButtonManager manager() {
        return SidebarButtonManager.INSTANCE;
    }

    /** Compacts visible buttons into rows and recomputes the grid rectangle and widget bounds. */
    private void relayout() {
        placed.clear();
        Map<Integer, List<SidebarGuiButton>> rows = new TreeMap<>();
        for (SidebarGuiButton b : manager().getEnabledButtonList(editMode)) {
            if (b != dragged) {
                rows.computeIfAbsent(b.getGridLocation().y(), k -> new ArrayList<>()).add(b);
            }
        }
        int y = 0;
        int maxX = 0;
        for (List<SidebarGuiButton> row : rows.values()) {
            row.sort((a, b) -> Integer.compare(a.getGridLocation().x(), b.getGridLocation().x()));
            for (int x = 0; x < row.size(); x++) {
                placed.put(row.get(x), new GridLocation(x, y));
            }
            maxX = Math.max(maxX, row.size());
            y++;
        }
        gridW = Math.max(1, maxX) + (editMode ? 1 : 0);
        gridH = Math.max(1, y) + (editMode ? 1 : 0);

        var window = Minecraft.getInstance().getWindow();
        int sw = window.getGuiScaledWidth();
        int sh = window.getGuiScaledHeight();
        gridW = Math.min(gridW, Math.max(1, sw / CELL - 2));
        gridH = Math.min(gridH, Math.max(1, sh / CELL - 1));
        CoreClientConfig.SidebarPosition pos = CoreClientConfig.SIDEBAR_POSITION.get();
        anchorRight = pos.isRight();
        anchorBottom = pos.isBottom();
        originX = anchorRight ? sw - gridW * CELL - 1 : 0;
        originY = anchorBottom ? sh - gridH * CELL - 1 : 0;

        int areaX = originX;
        int areaW = gridW * CELL + 1;
        if (editMode) {
            // room for the "+" cell and the hidden-buttons list next to the grid
            int extra = CELL * 2 + (addListOpen ? widestHiddenName() + CELL + 8 : 0);
            areaW += extra;
            if (anchorRight) {
                areaX -= extra;
            }
        }
        lastDrawnArea = new Rect2i(Math.max(0, areaX), originY, areaW, gridH * CELL + 1);
        if (editMode) {
            setRectangle(sw, sh, 0, 0);
        } else {
            setRectangle(gridW * CELL + 1, gridH * CELL + 1, originX, originY);
        }
    }

    private int cellPixelX(int cx) {
        return anchorRight ? originX + (gridW - 1 - cx) * CELL : originX + cx * CELL;
    }

    private int cellPixelY(int cy) {
        return anchorBottom ? originY + (gridH - 1 - cy) * CELL : originY + cy * CELL;
    }

    /** Grid cell under the given screen point, or {@link GridLocation#OUT_OF_BOUNDS}. */
    private GridLocation cellAt(double mx, double my) {
        int rx = (int) Math.floor((mx - originX - 1) / CELL);
        int ry = (int) Math.floor((my - originY - 1) / CELL);
        if (rx < 0 || ry < 0 || rx >= gridW || ry >= gridH) {
            return GridLocation.OUT_OF_BOUNDS;
        }
        return new GridLocation(anchorRight ? gridW - 1 - rx : rx, anchorBottom ? gridH - 1 - ry : ry);
    }

    @Nullable
    private SidebarGuiButton buttonAt(GridLocation cell) {
        for (Map.Entry<SidebarGuiButton, GridLocation> e : placed.entrySet()) {
            if (e.getValue().equals(cell)) {
                return e.getKey();
            }
        }
        return null;
    }

    private List<SidebarGuiButton> hiddenButtons() {
        return manager().getDisabledButtonList(true);
    }

    private int widestHiddenName() {
        Font font = Minecraft.getInstance().font;
        int w = 0;
        for (SidebarGuiButton b : hiddenButtons()) {
            w = Math.max(w, font.width(I18n.get(b.getSidebarButton().getLangKey())));
        }
        return w;
    }

    /** Top-left of the "+" cell (edit mode). */
    private int plusX() {
        return anchorRight ? originX - CELL * 2 : originX + gridW * CELL + CELL;
    }

    private int plusY() {
        return anchorBottom ? originY + (gridH - 1) * CELL : originY;
    }

    /** Top-left of the n-th row of the hidden-buttons list. */
    private int hiddenRowY(int n) {
        return anchorBottom ? plusY() - (n + 1) * CELL : plusY() + (n + 1) * CELL;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private static boolean overCloseCorner(double mx, double my, SidebarGuiButton b) {
        return inside(mx, my, b.x + 11, b.y - 1, 6, 6);
    }

    // ---------------------------------------------------------------- rendering

    @Override
    protected void renderWidget(GuiGraphics graphics, int mx, int my, float partialTick) {
        if (dragged != null && GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
            drop(mx, my);
        }
        if (dragged == null) {
            relayout();
        }
        Font font = Minecraft.getInstance().font;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 500);
        GuiHelper.setupDrawing();

        List<Component> tooltip = null;
        if (editMode) {
            drawGrid(graphics, originX, originY, gridW, gridH, CELL, Color4I.GRAY.withAlpha(70), Color4I.BLACK.withAlpha(90));
            GridLocation hover = cellAt(mx, my);
            if (!hover.isOutOfBounds()) {
                Color4I.WHITE.withAlpha(60).draw(graphics, cellPixelX(hover.x()) + 1, cellPixelY(hover.y()) + 1, CELL - 1, CELL - 1);
            }
            tooltip = renderHiddenList(graphics, font, mx, my);
        }

        boolean any = false;
        for (Map.Entry<SidebarGuiButton, GridLocation> e : placed.entrySet()) {
            SidebarGuiButton b = e.getKey();
            any = true;
            if (b == dragged) {
                continue;
            }
            b.x = cellPixelX(e.getValue().x()) + 1;
            b.y = cellPixelY(e.getValue().y()) + 1;
            b.getSidebarButton().getData().icon().draw(graphics, b.x, b.y, 16, 16);
            boolean over = inside(mx, my, b.x, b.y, 16, 16) && dragged == null;
            if (editMode) {
                int s = overCloseCorner(mx, my, b) ? 6 : 4;
                Icons.CANCEL.draw(graphics, b.x + 16 - s, b.y, s, s);
            } else {
                graphics.pose().pushPose();
                graphics.pose().translate(b.x, b.y, 0);
                for (ButtonOverlayRender r : b.getSidebarButton().getExtraRenderers()) {
                    r.render(graphics, font, 16);
                }
                graphics.pose().popPose();
                GuiHelper.setupDrawing();
                if (over) {
                    tooltip = b.getSidebarButton().getTooltip(Screen.hasShiftDown());
                }
            }
            if (over) {
                Color4I.WHITE.withAlpha(33).draw(graphics, b.x, b.y, 16, 16);
            }
        }

        if (!editMode && !any) {
            // nothing to show: offer a settings shortcut so the sidebar can be configured
            int x = cellPixelX(0) + 1;
            int y = cellPixelY(0) + 1;
            Icons.SETTINGS.draw(graphics, x, y, 16, 16);
            if (inside(mx, my, x, y, 16, 16)) {
                Color4I.WHITE.withAlpha(33).draw(graphics, x, y, 16, 16);
                tooltip = List.of(Component.translatable("sidebar_button.penguteams.config"),
                        Component.translatable("sidebar_button.penguteams.core.config.enter_edit_mode"));
            }
        }

        if (dragged != null) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 100);
            dragged.x = mx - dragOffX;
            dragged.y = my - dragOffY;
            dragged.getSidebarButton().getData().icon().draw(graphics, dragged.x, dragged.y, 16, 16);
            graphics.pose().popPose();
        }

        if (tooltip != null && !tooltip.isEmpty()) {
            graphics.renderTooltip(font, tooltip, Optional.empty(), mx, Math.max(7, my - 9) + 10);
        }
        graphics.pose().popPose();
    }

    @Nullable
    private List<Component> renderHiddenList(GuiGraphics graphics, Font font, int mx, int my) {
        List<SidebarGuiButton> hidden = hiddenButtons();
        if (hidden.isEmpty()) {
            addListOpen = false;
            return null;
        }
        int px = plusX();
        int py = plusY();
        drawGrid(graphics, px, py, 1, 1, CELL, Color4I.GRAY, Color4I.BLACK);
        Icons.ADD.draw(graphics, px + 1, py + 1, 16, 16);
        List<Component> tooltip = null;
        if (inside(mx, my, px, py, CELL, CELL)) {
            Color4I.WHITE.withAlpha(120).draw(graphics, px + 1, py + 1, 16, 16);
            tooltip = List.of(Component.translatable("gui.add"));
        }
        if (!addListOpen) {
            return tooltip;
        }
        int textW = widestHiddenName() + 6;
        for (int i = 0; i < hidden.size(); i++) {
            SidebarGuiButton b = hidden.get(i);
            int rowY = hiddenRowY(i);
            int labelX = anchorRight ? px - textW : px + CELL;
            drawGrid(graphics, px, rowY, 1, 1, CELL, Color4I.GRAY, Color4I.BLACK);
            drawGrid(graphics, labelX, rowY, 1, 1, textW, CELL, Color4I.GRAY, Color4I.BLACK);
            if (b == dragged) {
                continue;
            }
            b.x = px + 1;
            b.y = rowY + 1;
            b.getSidebarButton().getData().icon().draw(graphics, b.x, b.y, 16, 16);
            if (inside(mx, my, px, rowY, CELL, CELL)) {
                Color4I.WHITE.withAlpha(120).draw(graphics, b.x, b.y, 16, 16);
            }
            graphics.drawString(font, I18n.get(b.getSidebarButton().getLangKey()), labelX + 3, rowY + 5, 0xFFFFFFFF);
            GuiHelper.setupDrawing();
        }
        return tooltip;
    }

    private static void drawGrid(GuiGraphics graphics, int x, int y, int cols, int rows, int cellW, int cellH, Color4I bg, Color4I lines) {
        bg.draw(graphics, x, y, cols * cellW, rows * cellH);
        for (int i = 0; i <= cols; i++) {
            lines.draw(graphics, x + i * cellW, y, 1, rows * cellH + 1);
        }
        for (int i = 0; i <= rows; i++) {
            lines.draw(graphics, x, y + i * cellH, cols * cellW, 1);
        }
    }

    private static void drawGrid(GuiGraphics graphics, int x, int y, int cols, int rows, int cell, Color4I bg, Color4I lines) {
        drawGrid(graphics, x, y, cols, rows, cell, cell, bg, lines);
    }

    // ---------------------------------------------------------------- input

    private void setEditMode(boolean v) {
        editMode = v;
        addListOpen = false;
        dragged = null;
        manager().saveConfigFromButtonList();
        relayout();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!active || !visible) {
            return false;
        }
        return editMode ? clickEditMode(mx, my, button) : clickNormalMode(mx, my, button);
    }

    private boolean clickNormalMode(double mx, double my, int button) {
        GridLocation cell = cellAt(mx, my);
        if (cell.isOutOfBounds()) {
            return false;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            setEditMode(true);
            return true;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        SidebarGuiButton b = buttonAt(cell);
        if (b != null) {
            pressed = b;
            return true;
        }
        if (placed.isEmpty() && cell.x() == 0 && cell.y() == 0) {
            playDownSound(Minecraft.getInstance().getSoundManager());
            ConfigManagerClient.editConfig(CoreClientConfig.KEY);
            return true;
        }
        return false;
    }

    private boolean clickEditMode(double mx, double my, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            setEditMode(false);
            return true;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return true;
        }
        List<SidebarGuiButton> hidden = hiddenButtons();
        if (!hidden.isEmpty()) {
            if (inside(mx, my, plusX(), plusY(), CELL, CELL)) {
                addListOpen = !addListOpen;
                relayout();
                return true;
            }
            if (addListOpen) {
                for (int i = 0; i < hidden.size(); i++) {
                    if (inside(mx, my, plusX(), hiddenRowY(i), CELL, CELL)) {
                        startDrag(hidden.get(i), mx, my);
                        return true;
                    }
                }
            }
        }
        for (SidebarGuiButton b : placed.keySet()) {
            if (overCloseCorner(mx, my, b)) {
                b.setEnabled(false);
                manager().saveConfigFromButtonList();
                relayout();
                return true;
            }
            if (inside(mx, my, b.x, b.y, 16, 16)) {
                startDrag(b, mx, my);
                return true;
            }
        }
        if (!lastDrawnArea.contains((int) mx, (int) my)) {
            setEditMode(false);
        }
        return true;
    }

    private void startDrag(SidebarGuiButton b, double mx, double my) {
        dragged = b;
        dragOffX = (int) mx - b.x;
        dragOffY = (int) my - b.y;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        if (dragged != null) {
            drop(mx, my);
            return true;
        }
        if (pressed != null) {
            SidebarGuiButton b = pressed;
            pressed = null;
            if (!editMode && inside(mx, my, b.x, b.y, 16, 16)) {
                playDownSound(Minecraft.getInstance().getSoundManager());
                b.getSidebarButton().clickButton(Screen.hasShiftDown());
            }
            return true;
        }
        return false;
    }

    /** Inserts the dragged button into the row under the mouse, shifting the rest of the row right. */
    private void drop(double mx, double my) {
        SidebarGuiButton b = dragged;
        dragged = null;
        if (b == null) {
            return;
        }
        GridLocation target = cellAt(mx, my);
        if (!target.isOutOfBounds()) {
            List<SidebarGuiButton> row = new ArrayList<>();
            for (Map.Entry<SidebarGuiButton, GridLocation> e : placed.entrySet()) {
                SidebarGuiButton other = e.getKey();
                GridLocation at = e.getValue();
                other.setGridLocation(at.x(), at.y() * 2);
                if (at.y() == target.y() && other != b) {
                    row.add(other);
                }
            }
            row.sort((p, q) -> Integer.compare(p.getGridLocation().x(), q.getGridLocation().x()));
            row.add(Math.min(target.x(), row.size()), b);
            // rows are spaced by 2 above so a drop past the last row lands in a new row of its own
            int rowY = target.y() * 2;
            for (int i = 0; i < row.size(); i++) {
                row.get(i).setGridLocation(i, rowY);
            }
            b.setEnabled(true);
            manager().saveConfigFromButtonList();
        }
        relayout();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
    }
}
