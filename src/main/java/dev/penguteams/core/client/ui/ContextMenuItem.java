package dev.penguteams.core.client.ui;

import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/** One entry of a {@link ContextMenu} or {@link DropDownMenu}. */
public class ContextMenuItem implements Comparable<ContextMenuItem> {
    public static final ContextMenuItem SEPARATOR = new ContextMenuItem(Component.empty(), Icon.empty(), b -> {
    }) {
        @Override
        public Widget createWidget(ContextMenu menu) {
            return new ContextMenu.CSeparator(menu);
        }
    };

    private final Component title;
    private final Icon icon;
    @Nullable
    private final Consumer<Button> callback;
    private boolean enabled = true;
    private Component yesNoText = Component.empty();
    private boolean closeMenu = true;

    /** A null callback makes a non-clickable (label) row. */
    public ContextMenuItem(Component title, Icon icon, @Nullable Consumer<Button> callback) {
        this.title = title;
        this.icon = icon;
        this.callback = callback;
    }

    /** A non-clickable heading row. */
    public static ContextMenuItem title(Component title) {
        return new ContextMenuItem(title, Icon.empty(), null).setCloseMenu(false);
    }

    /** Opens {@code items} as a second menu beside this row (flipped left if it would leave the screen). */
    public static ContextMenuItem subMenu(Component title, Icon icon, List<ContextMenuItem> items) {
        return new ContextMenuItem(title, icon, button -> {
            ContextMenu sub = new ContextMenu(button.getParent(), items);
            button.getGui().openContextMenu(sub);
            int sx = button.getPosX() + button.width;
            int sy = button.getPosY();
            if (button.getX() + button.width + sub.width >= button.getWindow().getGuiScaledWidth()) {
                sx = button.getPosX() - sub.width;
            }
            int overflow = button.getY() + sub.height - button.getWindow().getGuiScaledHeight();
            if (overflow > 0) {
                sy -= overflow;
            }
            sub.setPos(sx, sy);
        }).setCloseMenu(false);
    }

    public void addMouseOverText(TooltipList list) {
    }

    public void drawIcon(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        icon.draw(graphics, x, y, w, h);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public ContextMenuItem setEnabled(boolean v) {
        enabled = v;
        return this;
    }

    public Component getTitle() {
        return title;
    }

    public Icon getIcon() {
        return icon;
    }

    public Component getYesNoText() {
        return yesNoText;
    }

    /** When non-empty, clicking first asks for confirmation with this text. */
    public ContextMenuItem setYesNoText(Component text) {
        yesNoText = text;
        return this;
    }

    public ContextMenuItem setCloseMenu(boolean v) {
        closeMenu = v;
        return this;
    }

    public boolean isClickable() {
        return callback != null;
    }

    public Widget createWidget(ContextMenu menu) {
        return new ContextButton(menu, this, menu.hasIcons());
    }

    @Override
    public int compareTo(ContextMenuItem o) {
        return title.getString().compareToIgnoreCase(o.title.getString());
    }

    public void onClicked(Button button, Panel panel, MouseButton mouseButton) {
        if (closeMenu) {
            panel.getGui().closeContextMenu();
        }
        if (callback != null) {
            callback.accept(button);
        }
    }
}
