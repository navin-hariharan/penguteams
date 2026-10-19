package dev.penguteams.core.client.config.ui;

import dev.penguteams.core.client.config.ConfigCallback;
import dev.penguteams.core.client.config.ConfigFromString;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.Button;
import dev.penguteams.core.client.ui.ModalPanel;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.SimpleButton;
import dev.penguteams.core.client.ui.TextBox;
import dev.penguteams.core.client.ui.TextField;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * A small modal text field with accept/cancel buttons for editing a {@link ConfigFromString} value
 * in place. Invalid input greys out the accept button; Enter accepts, Esc cancels and the mouse
 * wheel steps the value when the config supports it.
 */
public class EditStringConfigOverlay<T> extends ModalPanel {
    /** Implemented by widgets that want the overlay placed somewhere other than their top-left corner. */
    public interface PosProvider {
        Offset getOverlayOffset();

        record Offset(int x, int y) {
            public static final Offset NONE = new Offset(0, 0);
        }
    }

    protected final EditField textBox;
    private final Button accept;
    private final Button cancel;
    private final ConfigFromString<T> config;
    private final ConfigCallback callback;
    private final TextField titleField;
    @Nullable
    private final Component title;
    private boolean addAcceptCancelButtons = true;
    @Nullable
    private T currentValue;

    public EditStringConfigOverlay(Panel panel, ConfigFromString<T> config, ConfigCallback callback) {
        this(panel, config, callback, null);
    }

    public EditStringConfigOverlay(Panel panel, ConfigFromString<T> config, ConfigCallback callback, @Nullable Component title) {
        super(panel);
        this.config = config;
        this.callback = callback;
        this.title = title;
        T v = config.getValue();
        currentValue = v == null ? null : config.copy(v);
        int textW = currentValue == null ? 0 : getGui().getTheme().getStringWidth(config.getStringFromValue(currentValue));
        width = Math.max(150, Math.min(textW + 86, getWindow().getGuiScaledWidth() * 3 / 4));
        titleField = new TextField(this).addFlags(Theme.SHADOW).setText(title == null ? Component.empty() : title);
        accept = new SimpleButton(this, Component.translatable("gui.accept"), Icons.ACCEPT, (b, mb) -> onAccepted());
        cancel = new SimpleButton(this, Component.translatable("gui.cancel"), Icons.CANCEL, (b, mb) -> onCancelled());
        textBox = new EditField();
        height = title == null ? 16 : 30;
    }

    public EditStringConfigOverlay<T> atPosition(int x, int y) {
        setPos(x, y);
        return this;
    }

    /** Places the overlay at the mouse, kept inside the window. */
    public EditStringConfigOverlay<T> atMousePosition() {
        int ax = Math.min(getMouseX(), getWindow().getGuiScaledWidth() - width);
        int ay = Math.min(getMouseY(), getWindow().getGuiScaledHeight() - height);
        return atPosition(ax - parent.getX(), ay - parent.getY() - (int) parent.getScrollY());
    }

    @Override
    public void addWidgets() {
        if (title != null) {
            add(titleField);
        }
        add(textBox);
        if (addAcceptCancelButtons) {
            add(accept);
            add(cancel);
        }
    }

    @Override
    public void alignWidgets() {
        int top = 1;
        if (title != null) {
            titleField.setPosAndSize(2, 2, width - 4, getGui().getTheme().getFontHeight() + 4);
            top = titleField.getHeight() + 2;
        }
        textBox.setPosAndSize(2, top, addAcceptCancelButtons ? width - 38 : width - 4, 14);
        if (addAcceptCancelButtons) {
            accept.setPosAndSize(textBox.getPosX() + textBox.width + 2, top - 1, 16, 16);
            cancel.setPosAndSize(accept.getPosX() + 18, top - 1, 16, 16);
        }
        height = title == null ? 16 : 30;
    }

    @Override
    public boolean keyPressed(Key key) {
        if (key.esc()) {
            onCancelled();
            return true;
        }
        return super.keyPressed(key);
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        theme.drawContextMenuBackground(graphics, x - 1, y - 1, w + 2, h + 2);
    }

    protected void onAccepted() {
        if (textBox.isTextValid()) {
            config.setCurrentValue(currentValue);
            callback.save(true);
            getGui().popModalPanel();
        }
    }

    protected void onCancelled() {
        callback.save(false);
        getGui().popModalPanel();
    }

    protected class EditField extends TextBox {
        public EditField() {
            super(EditStringConfigOverlay.this);
            setText(config.getStringFromValue(currentValue), false);
            textColor = Color4I.WHITE;
            setCursorPos(0);
            setSelectionPos(getText().length());
            setFocused(true);
        }

        @Override
        public boolean allowInput() {
            return config.getCanEdit();
        }

        @Override
        public boolean isValid(String txt) {
            return config.parse(null, txt);
        }

        @Override
        public void onTextChanged() {
            config.parse(t -> currentValue = t, getText());
            if (accept != null) {
                accept.setIcon(isTextValid() ? Icons.ACCEPT : Icons.ACCEPT.withTint(Color4I.DARK_GRAY.withAlpha(160)));
            }
        }

        @Override
        public void onEnterPressed() {
            if (config.getCanEdit()) {
                onAccepted();
            }
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            double delta = scrollX != 0 ? scrollX : scrollY;
            if (currentValue != null && config.canScroll()) {
                var next = config.scrollValue(currentValue, delta > 0);
                if (next.isPresent()) {
                    setText(config.getStringFromValue(next.get()));
                    setSelectionPos(getCursorPos());
                    return true;
                }
            }
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
    }
}
