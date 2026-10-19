package dev.penguteams.core.client.ui.misc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.Button;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.SimpleButton;
import dev.penguteams.core.client.ui.TextField;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TextComponentUtils;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A searchable button list split into collapsible groups. Each group has a header button
 * (click to fold/unfold) followed by one {@link RowPanel} per value. "+"/"=" expands every group,
 * "-" collapses them all.
 *
 * @param <G> group key type
 * @param <E> row value type
 */
public abstract class AbstractGroupedButtonListScreen<G, E> extends AbstractButtonListScreen {
    /** Mutable: subclasses may clear and refill it, then call {@link #refreshWidgets()}. */
    protected final List<GroupData<G, E>> groups;
    private final Set<G> collapsed = new HashSet<>();
    private final Button expandAllButton;
    private final Button collapseAllButton;
    private final Component screenTitle;

    public AbstractGroupedButtonListScreen(Component title) {
        showBottomPanel(false);
        showCloseButton(true);
        setHasSearchBox(true);
        screenTitle = title;
        groups = new ArrayList<>(getGroups());
        for (GroupData<G, E> g : groups) {
            if (g.defaultedCollapsed()) {
                collapsed.add(g.group());
            }
        }
        expandAllButton = new SimpleButton(topPanel,
                List.of(Component.translatable("gui.expand_all"), TextComponentUtils.hotkeyTooltip("+"), TextComponentUtils.hotkeyTooltip("=")),
                Icons.EXPAND, (b, mb) -> setAllCollapsed(false));
        collapseAllButton = new SimpleButton(topPanel,
                List.of(Component.translatable("gui.collapse_all"), TextComponentUtils.hotkeyTooltip("-")),
                Icons.COLLAPSE, (b, mb) -> setAllCollapsed(true));
    }

    protected abstract List<GroupData<G, E>> getGroups();

    protected abstract RowPanel createRowPanel(Panel panel, E value);

    protected GroupButton createGroupButton(Panel panel, GroupData<G, E> group) {
        return new GroupButton(panel, group.group(), group.groupName(), group.values());
    }

    public boolean isCollapsed(G group) {
        return collapsed.contains(group);
    }

    public void setCollapsed(G group, boolean value) {
        if (value) {
            collapsed.add(group);
        } else {
            collapsed.remove(group);
        }
    }

    private void setAllCollapsed(boolean value) {
        if (!value && groups.stream().noneMatch(g -> isCollapsed(g.group()))) {
            return;
        }
        for (GroupData<G, E> g : groups) {
            setCollapsed(g.group(), value);
        }
        scrollBar.setValue(0);
        refreshWidgets();
    }

    @Override
    protected void doCancel() {
    }

    @Override
    protected void doAccept() {
    }

    @Override
    public boolean onInit() {
        setWidth(220);
        setHeight(getWindow().getGuiScaledHeight() * 4 / 5);
        return true;
    }

    @Override
    public boolean keyPressed(Key key) {
        if (super.keyPressed(key)) {
            return true;
        }
        if (key.is(InputConstants.KEY_ADD) || key.is(InputConstants.KEY_EQUALS)) {
            setAllCollapsed(false);
            return true;
        }
        if (key.is(InputConstants.KEY_MINUS) || key.is(GLFW.GLFW_KEY_KP_SUBTRACT)) {
            setAllCollapsed(true);
            return true;
        }
        return false;
    }

    @Override
    protected int getTopPanelHeight() {
        return 22;
    }

    @Override
    protected Panel createTopPanel() {
        return new CustomTopPanel();
    }

    @Override
    public void addButtons(Panel panel) {
        for (GroupData<G, E> g : groups) {
            GroupButton header = createGroupButton(panel, g);
            panel.add(header);
            panel.addAll(header.collectPanels());
        }
    }

    public record GroupData<G, E>(G group, boolean defaultedCollapsed, Component groupName, List<E> values) {
    }

    /** Header with the screen title on the left and expand/collapse-all buttons on the right. */
    protected class CustomTopPanel extends TopPanel {
        private final TextField titleLabel = new TextField(this).addFlags(Theme.SHADOW | Theme.CENTERED_V);

        @Override
        public void addWidgets() {
            super.addWidgets();
            titleLabel.setText(screenTitle);
            add(titleLabel);
            if (groups.size() > 1) {
                add(expandAllButton);
                add(collapseAllButton);
            }
        }

        @Override
        public void alignWidgets() {
            super.alignWidgets();
            titleLabel.setPosAndSize(4, 0, titleLabel.width, height);
            if (groups.size() > 1) {
                int right = shouldShowCloseButton() ? width - 18 : width;
                expandAllButton.setPosAndSize(right - 18, 3, 16, 16);
                collapseAllButton.setPosAndSize(right - 36, 3, 16, 16);
            }
        }
    }

    protected class GroupButton extends Button {
        protected final G group;
        private final Component label;
        private final List<RowPanel> rows = new ArrayList<>();

        public GroupButton(Panel panel, G group, Component label, List<E> values) {
            super(panel);
            this.group = group;
            this.label = label;
            updateTitle();
            setHeight(16);
            for (E value : values) {
                rows.add(createRowPanel(panel, value));
            }
        }

        public List<RowPanel> collectPanels() {
            return isCollapsed() ? List.of() : List.copyOf(rows);
        }

        public boolean isCollapsed() {
            return AbstractGroupedButtonListScreen.this.isCollapsed(group);
        }

        public void setCollapsed(boolean value) {
            AbstractGroupedButtonListScreen.this.setCollapsed(group, value);
            updateTitle();
        }

        private void updateTitle() {
            boolean c = isCollapsed();
            setTitle(Component.literal(c ? "▶ " : "▼ ").withStyle(c ? ChatFormatting.DARK_GREEN : ChatFormatting.GREEN).append(label));
        }

        @Override
        public void onClicked(MouseButton button) {
            setCollapsed(!isCollapsed());
            playClickSound();
            getGui().refreshWidgets();
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            theme.drawWidget(graphics, x, y, w, h, getWidgetType());
            theme.drawString(graphics, getTitle(), x + 3, y + (h + 1 - theme.getFontHeight()) / 2, Theme.SHADOW);
            if (isMouseOver()) {
                Color4I.WHITE.withAlpha(33).draw(graphics, x, y, w, h);
            }
        }

        @Override
        public void addMouseOverText(TooltipList list) {
        }
    }

    /** One 18px-high row; highlighted on hover. Subclasses add their own widgets. */
    protected abstract class RowPanel extends Panel {
        protected final E value;

        public RowPanel(Panel panel, E value) {
            super(panel);
            this.value = value;
            setHeight(18);
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            super.draw(graphics, theme, x, y, w, h);
            if (isMouseOver() && getMouseY() >= mainPanel.getY()) {
                Color4I.WHITE.withAlpha(33).draw(graphics, x, y, w, h);
            }
        }

        @Override
        public boolean mousePressed(MouseButton button) {
            if (isMouseOver() && button.isRight()) {
                return true;
            }
            return super.mousePressed(button);
        }
    }
}
