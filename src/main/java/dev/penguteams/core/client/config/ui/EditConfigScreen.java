package dev.penguteams.core.client.config.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.ConfigValue;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.Button;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.SimpleButton;
import dev.penguteams.core.client.ui.TextField;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.VerticalSpaceWidget;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.WidgetLayout;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.ui.misc.AbstractThreePanelScreen;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.icon.MutableColor4I;
import dev.penguteams.core.util.TextComponentUtils;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The generic editor for a {@link ConfigGroup}: one row per value (key on the left, value on the
 * right), grouped under collapsible headers when the group has subgroups. Accept saves the group,
 * cancel asks for confirmation if anything changed.
 */
public class EditConfigScreen extends AbstractThreePanelScreen<EditConfigScreen.ConfigPanel> {
    private final ConfigGroup group;
    private final Component title;
    private final boolean readOnly;
    /** Group headers, spacers and entries in display order. */
    private final List<Widget> rows = new ArrayList<>();
    private final Button expandAllButton;
    private final Button collapseAllButton;
    private int groupCount = 0;
    private boolean autoclose = false;
    private boolean openPrevScreenOnClose = true;
    private boolean changed = false;
    private int widestKey = 0;

    public EditConfigScreen(ConfigGroup configGroup) {
        this(configGroup, false);
    }

    public EditConfigScreen(ConfigGroup configGroup, boolean readOnly) {
        this.group = configGroup;
        this.readOnly = readOnly;
        MutableComponent t = configGroup.getName().copy().withStyle(ChatFormatting.BOLD);
        title = readOnly ? t.append(" (").append(Component.translatable("penguteams.core.read_only")).append(")") : t;

        List<ConfigValue<?>> values = new ArrayList<>();
        collect(configGroup, values);
        ConfigGroupButton header = null;
        for (ConfigValue<?> v : values) {
            if (header == null || header.group != v.getGroup()) {
                rows.add(new VerticalSpaceWidget(mainPanel, 4));
                header = new ConfigGroupButton(mainPanel, v.getGroup());
                rows.add(header);
                groupCount++;
            }
            rows.add(new ConfigEntryButton<>(mainPanel, header, v));
        }
        if (groupCount == 1) {
            // a single group needs no header
            rows.removeIf(w -> w instanceof ConfigGroupButton || w instanceof VerticalSpaceWidget);
        }

        expandAllButton = new SimpleButton(topPanel,
                List.of(Component.translatable("gui.expand_all"), TextComponentUtils.hotkeyTooltip("+"), TextComponentUtils.hotkeyTooltip("=")),
                Icons.EXPAND, (b, mb) -> setAllCollapsed(false));
        collapseAllButton = new SimpleButton(topPanel,
                List.of(Component.translatable("gui.collapse_all"), TextComponentUtils.hotkeyTooltip("-")),
                Icons.COLLAPSE, (b, mb) -> setAllCollapsed(true));
    }

    private static void collect(ConfigGroup g, List<ConfigValue<?>> out) {
        g.getValues().stream().sorted().forEach(out::add);
        for (ConfigGroup sub : g.getSubgroups()) {
            collect(sub, out);
        }
    }

    public EditConfigScreen setAutoclose(boolean v) {
        autoclose = v;
        return this;
    }

    public ConfigGroup getGroup() {
        return group;
    }

    private void setAllCollapsed(boolean v) {
        for (Widget w : rows) {
            if (w instanceof ConfigGroupButton g) {
                g.setCollapsed(v);
            }
        }
        scrollBar.setValue(0);
        refreshWidgets();
    }

    @Override
    public boolean onInit() {
        Theme theme = getTheme();
        widestKey = 0;
        int widestValue = 0;
        int widestGroup = 0;
        int contentH = 0;
        for (Widget w : rows) {
            if (w instanceof ConfigEntryButton<?> e) {
                widestKey = Math.max(widestKey, theme.getStringWidth(e.keyText()));
                widestValue = Math.max(widestValue, theme.getStringWidth(e.valueText()));
            } else if (w instanceof ConfigGroupButton g) {
                widestGroup = Math.max(widestGroup, theme.getStringWidth(g.getTitle()));
            }
            contentH += w.height + 2;
        }
        setHeight(Mth.clamp(contentH + getTopPanelHeight() + BOTTOM_PANEL_H, 100, (int) (getWindow().getGuiScaledHeight() * 0.9F)));
        setWidth(Mth.clamp(Math.max(widestKey + widestValue + 16, widestGroup) + 50, 176, (int) (getWindow().getGuiScaledWidth() * 0.9F)));
        return true;
    }

    @Override
    protected int getTopPanelHeight() {
        return 20;
    }

    @Override
    protected Panel createTopPanel() {
        return new CustomTopPanel();
    }

    @Override
    protected ConfigPanel createMainPanel() {
        return new ConfigPanel();
    }

    @Override
    protected void doAccept() {
        if (!readOnly) {
            group.save(true);
        }
        if (autoclose) {
            closeGui(openPrevScreenOnClose);
        }
    }

    @Override
    protected void doCancel() {
        if (changed && !readOnly) {
            openYesNo(Component.translatable("penguteams.core.unsaved_changes"), Component.empty(), this::cancelNow);
        } else {
            cancelNow();
        }
    }

    private void cancelNow() {
        group.save(false);
        if (autoclose) {
            closeGui(openPrevScreenOnClose);
        }
    }

    @Override
    public boolean onClosedByKey(Key key) {
        if (super.onClosedByKey(key)) {
            doCancel();
            return true;
        }
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean keyPressed(Key key) {
        if (super.keyPressed(key)) {
            return true;
        }
        if (groupCount > 1) {
            if (key.is(InputConstants.KEY_ADD) || key.is(InputConstants.KEY_EQUALS)) {
                setAllCollapsed(false);
                return true;
            }
            if (key.is(InputConstants.KEY_MINUS) || key.is(GLFW.GLFW_KEY_KP_SUBTRACT)) {
                setAllCollapsed(true);
                return true;
            }
        }
        return false;
    }

    @Override
    public Component getTitle() {
        return title;
    }

    /** Header row for one (sub)group, showing its path, e.g. "General → Advanced". */
    public static class ConfigGroupButton extends Button {
        final ConfigGroup group;
        private final Component label;
        @Nullable
        private final Component info;
        private boolean collapsed = false;

        public ConfigGroupButton(Panel panel, ConfigGroup g) {
            super(panel);
            setHeight(14);
            group = g;
            if (g.getParent() == null) {
                label = Component.translatable("stat.generalButton").withStyle(ChatFormatting.YELLOW);
            } else {
                List<ConfigGroup> chain = new ArrayList<>();
                for (ConfigGroup c = g; c.getParent() != null; c = c.getParent()) {
                    chain.add(0, c);
                }
                MutableComponent text = Component.empty();
                for (int i = 0; i < chain.size(); i++) {
                    if (i > 0) {
                        text.append(Component.literal(" → ").withStyle(ChatFormatting.GOLD));
                    }
                    text.append(chain.get(i).getName().copy().withStyle(ChatFormatting.YELLOW));
                }
                label = text;
            }
            String infoKey = g.getPath() + ".info";
            info = I18n.exists(infoKey) ? Component.translatable(infoKey) : null;
            setCollapsed(false);
        }

        public boolean isCollapsed() {
            return collapsed;
        }

        public void setCollapsed(boolean v) {
            collapsed = v;
            setTitle(Component.literal(v ? "▶ " : "▼ ").withStyle(v ? ChatFormatting.RED : ChatFormatting.GREEN).append(label));
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            theme.drawWidget(graphics, x, y, w, h, getWidgetType());
            theme.drawString(graphics, getTitle(), x + 3, y + (h + 1 - theme.getFontHeight()) / 2);
            if (isMouseOver()) {
                Color4I.WHITE.withAlpha(33).draw(graphics, x, y, w, h);
            }
        }

        @Override
        public void addMouseOverText(TooltipList list) {
            if (info != null) {
                list.add(info);
            }
        }

        @Override
        public void onClicked(MouseButton button) {
            setCollapsed(!collapsed);
            playClickSound();
            getGui().refreshWidgets();
        }
    }

    private class ConfigEntryButton<T> extends Button implements EditStringConfigOverlay.PosProvider {
        @Nullable
        private final ConfigGroupButton header;
        private final ConfigValue<T> value;

        ConfigEntryButton(Panel panel, @Nullable ConfigGroupButton header, ConfigValue<T> value) {
            super(panel);
            setHeight(getTheme().getFontHeight() + 2);
            this.header = header;
            this.value = value;
        }

        boolean hidden() {
            return header != null && header.isCollapsed() && groupCount > 1;
        }

        Component keyText() {
            MutableComponent c = Component.literal(value.getName());
            return value.getCanEdit() ? c : c.withStyle(ChatFormatting.DARK_GRAY);
        }

        Component valueText() {
            return value.getStringForGUI(value.getValue());
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            boolean over = isMouseOver();
            Icons.COLOR_BLANK.withColor(Color4I.GRAY).draw(graphics, x, y + 1, 10, 10);
            Icons.INFO.draw(graphics, x + 1, y + 2, 8, 8);
            theme.drawString(graphics, keyText(), x + 13, y + 2, over ? Theme.SHADOW : 0);

            Component text = valueText();
            int room = w - widestKey - 26;
            if (theme.getStringWidth(text) > room) {
                text = Component.literal(theme.trimStringToWidth(text, Math.max(0, room - 8)).getString().trim() + "...");
            }
            MutableColor4I col = value.getColor().mutable();
            col.setAlpha(value.getCanEdit() && !readOnly ? 255 : 128);
            if (over) {
                col.addBrightness(60);
                Color4I.WHITE.withAlpha(33).draw(graphics, x, y, w, h);
            }
            Color4I.GRAY.withAlpha(33).draw(graphics, x + widestKey + 18, y, 1, h);
            theme.drawString(graphics, text, x + widestKey + 23, y + 2, col, 0);
        }

        @Override
        public void onClicked(MouseButton button) {
            if (readOnly || !value.getCanEdit() || getMouseY() < mainPanel.getY()) {
                return;
            }
            playClickSound();
            value.onClicked(this, button, accepted -> {
                if (accepted) {
                    changed = true;
                }
                run();
            });
        }

        @Override
        public void addMouseOverText(TooltipList list) {
            if (getMouseY() < mainPanel.getY() || getMouseX() - getX() >= 16) {
                return;
            }
            list.add(keyText().copy().withStyle(ChatFormatting.UNDERLINE));
            String tip = value.getTooltip();
            if (!tip.isEmpty()) {
                for (String line : tip.split("\n")) {
                    list.styledString(line, Style.EMPTY.withItalic(true).withColor(ChatFormatting.GRAY));
                }
            }
            list.blankLine();
            value.addInfo(list);
        }

        @Override
        public Offset getOverlayOffset() {
            return new Offset(widestKey + 20, -2);
        }
    }

    public class ConfigPanel extends Panel {
        public ConfigPanel() {
            super(EditConfigScreen.this);
        }

        @Override
        public void addWidgets() {
            for (Widget w : rows) {
                if (!(w instanceof ConfigEntryButton<?> e) || !e.hidden()) {
                    add(w);
                }
            }
        }

        @Override
        public void alignWidgets() {
            for (Widget w : widgets) {
                w.setX(1);
                w.setWidth(width - 2);
            }
            align(WidgetLayout.VERTICAL);
        }
    }

    protected class CustomTopPanel extends TopPanel {
        private final TextField titleLabel = new TextField(this).addFlags(Theme.SHADOW | Theme.CENTERED_V);

        @Override
        public void addWidgets() {
            super.addWidgets();
            titleLabel.setText(getGui().getTitle());
            add(titleLabel);
            if (groupCount > 1) {
                add(expandAllButton);
                add(collapseAllButton);
            }
        }

        @Override
        public void alignWidgets() {
            super.alignWidgets();
            titleLabel.setPosAndSize(4, 0, titleLabel.width, height);
            if (groupCount > 1) {
                expandAllButton.setPosAndSize(width - 18, 2, 16, 16);
                collapseAllButton.setPosAndSize(width - 36, 2, 16, 16);
            }
        }
    }
}
