package dev.penguteams.core.client.config.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.penguteams.core.client.config.ConfigCallback;
import dev.penguteams.core.client.config.ConfigValue;
import dev.penguteams.core.client.config.ListConfig;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.Button;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.SimpleButton;
import dev.penguteams.core.client.ui.TextField;
import dev.penguteams.core.client.ui.Theme;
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
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Editor for a {@link ListConfig}: one row per element (click to edit, the [X] at the right or Del
 * to remove) and a "+" button (or Insert) to append. Changes are applied to the config only on accept.
 */
public class EditConfigListScreen<E, CV extends ConfigValue<E>> extends AbstractThreePanelScreen<EditConfigListScreen<E, CV>.ConfigPanel> {
    private static final Component DELETE_TEXT = Component.literal("[").withStyle(ChatFormatting.RED)
            .append(Component.literal("X").withStyle(ChatFormatting.GOLD))
            .append(Component.literal("]").withStyle(ChatFormatting.RED));
    private static final int DELETE_W = 19;

    private final ListConfig<E, CV> listConfig;
    private final ConfigCallback callback;
    private final List<E> localValues;
    private final Component title;
    private final AddButton addButton;
    private boolean changed = false;

    public EditConfigListScreen(ListConfig<E, CV> listConfig, ConfigCallback callback) {
        this.listConfig = listConfig;
        this.callback = callback;
        localValues = new ArrayList<>(listConfig.getValue());
        title = Component.literal(listConfig.getName()).withStyle(ChatFormatting.BOLD);
        addButton = new AddButton(topPanel);
    }

    @Override
    public boolean onInit() {
        Theme theme = getTheme();
        int widest = theme.getStringWidth(title) + 25;
        for (E e : localValues) {
            widest = Math.max(widest, theme.getStringWidth(listConfig.getType().getStringForGUI(e)));
        }
        setHeight(Mth.clamp(localValues.size() * 12 + getTopPanelHeight() + getBottomPanelHeight(), 176, (int) (getWindow().getGuiScaledHeight() * 0.8F)));
        setWidth(Mth.clamp(widest + 20 + DELETE_W, 176, (int) (getWindow().getGuiScaledWidth() * 0.9F)));
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public Component getTitle() {
        return title;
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
        if (changed) {
            listConfig.getValue().clear();
            listConfig.getValue().addAll(localValues);
        }
        callback.save(changed);
    }

    @Override
    protected void doCancel() {
        if (changed) {
            openYesNo(Component.translatable("penguteams.core.unsaved_changes"), Component.empty(), () -> callback.save(false));
        } else {
            callback.save(false);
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
    public boolean keyPressed(Key key) {
        if (super.keyPressed(key)) {
            return true;
        }
        if (key.is(InputConstants.KEY_INSERT)) {
            addButton.onClicked(MouseButton.LEFT);
            return true;
        }
        if (key.is(InputConstants.KEY_DELETE) && listConfig.getCanEdit()) {
            Optional<Deletable> d = mainPanel.getHoveredDeletable();
            d.ifPresent(Deletable::deleteItem);
            return d.isPresent();
        }
        return false;
    }

    @FunctionalInterface
    public interface Deletable {
        void deleteItem();
    }

    public class AddButton extends SimpleButton implements EditStringConfigOverlay.PosProvider {
        public AddButton(Panel panel) {
            super(panel, Component.translatable("gui.add"), Icons.ADD, null);
        }

        @Override
        public void addMouseOverText(TooltipList list) {
            list.translate("gui.add");
            list.add(TextComponentUtils.hotkeyTooltip("Ins"));
        }

        @Override
        public void onClicked(MouseButton button) {
            if (!listConfig.getCanEdit()) {
                return;
            }
            playClickSound();
            CV type = listConfig.getType();
            E def = type.getDefaultValue();
            type.setValue(def == null ? null : type.copy(def));
            type.onClicked(this, button, accepted -> {
                if (accepted) {
                    localValues.add(type.getValue());
                    changed = true;
                }
                openGui();
            });
        }

        @Override
        public Offset getOverlayOffset() {
            return new Offset(-getGui().width / 2, 20);
        }
    }

    public class ValueButton extends Button implements Deletable, EditStringConfigOverlay.PosProvider {
        public final int index;

        public ValueButton(int index) {
            super(mainPanel);
            this.index = index;
            setHeight(12);
        }

        private boolean overDelete() {
            return listConfig.getCanEdit() && getMouseX() >= getX() + width - DELETE_W;
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            E element = localValues.get(index);
            boolean over = isMouseOver() && getMouseY() >= mainPanel.getY();
            MutableColor4I col = listConfig.getType().getColor(element).mutable();
            col.setAlpha(255);
            if (over) {
                col.addBrightness(60);
                Color4I.WHITE.withAlpha(33).draw(graphics, x, y, w, h);
                if (overDelete()) {
                    Color4I.WHITE.withAlpha(33).draw(graphics, x + w - DELETE_W, y, DELETE_W, h);
                }
            }
            Component text = listConfig.getType().getStringForGUI(element);
            theme.drawString(graphics, theme.trimStringToWidth(text, w - DELETE_W - 6), x + 4, y + 2, col, 0);
            if (over && listConfig.getCanEdit()) {
                theme.drawString(graphics, DELETE_TEXT, x + w - 16, y + 2, Color4I.WHITE, 0);
            }
        }

        @Override
        public void onClicked(MouseButton button) {
            playClickSound();
            if (overDelete()) {
                deleteItem();
                return;
            }
            CV type = listConfig.getType();
            type.setValue(localValues.get(index));
            type.onClicked(this, button, accepted -> {
                if (accepted) {
                    localValues.set(index, type.getValue());
                    changed = true;
                }
                openGui();
            });
        }

        @Override
        public void addMouseOverText(TooltipList list) {
            if (overDelete()) {
                list.translate("selectServer.delete");
                list.add(TextComponentUtils.hotkeyTooltip("Del"));
            } else {
                listConfig.getType().setValue(localValues.get(index));
                listConfig.getType().addInfo(list);
            }
        }

        @Override
        public void deleteItem() {
            localValues.remove(index);
            changed = true;
            parent.refreshWidgets();
        }

        @Override
        public Offset getOverlayOffset() {
            return Offset.NONE;
        }
    }

    public class ConfigPanel extends Panel {
        public ConfigPanel() {
            super(EditConfigListScreen.this);
        }

        @Override
        public void addWidgets() {
            for (int i = 0; i < localValues.size(); i++) {
                add(new ValueButton(i));
            }
        }

        @Override
        public void alignWidgets() {
            for (Widget w : widgets) {
                w.setX(2);
                w.setWidth(width - 4);
            }
            align(WidgetLayout.VERTICAL);
        }

        public Optional<Deletable> getHoveredDeletable() {
            for (Widget w : widgets) {
                if (w.isMouseOver() && w instanceof Deletable d) {
                    return Optional.of(d);
                }
            }
            return Optional.empty();
        }
    }

    private class CustomTopPanel extends TopPanel {
        private final TextField titleLabel = new TextField(this).addFlags(Theme.SHADOW | Theme.CENTERED_V);

        @Override
        public void addWidgets() {
            super.addWidgets();
            titleLabel.setText(getTitle());
            add(titleLabel);
            if (listConfig.getCanEdit()) {
                add(addButton);
            }
        }

        @Override
        public void alignWidgets() {
            super.alignWidgets();
            titleLabel.setPosAndSize(4, 0, titleLabel.width, height);
            addButton.setPosAndSize(width - 18, 2, 16, 16);
        }
    }
}
