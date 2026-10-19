package dev.penguteams.core.client.ui.misc;

import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.TextBox;
import dev.penguteams.core.client.ui.TextField;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.WidgetLayout;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * A three-panel screen whose main panel is a vertical list of buttons, optionally filtered by a
 * search box in the header. Subclasses fill the list in {@link #addButtons(Panel)}.
 */
public abstract class AbstractButtonListScreen extends AbstractThreePanelScreen<AbstractButtonListScreen.ButtonPanel> {
    private static final int GAP = 5;

    private final TextBox searchBox;
    private final TextField titleField;
    private Component title = Component.empty();
    private boolean hasSearchBox = false;
    private int borderH;
    private int borderV;
    private int borderW;

    public AbstractButtonListScreen() {
        scrollBar.setCanAlwaysScroll(true);
        scrollBar.setScrollStep(20);
        titleField = new TextField(topPanel).addFlags(Theme.SHADOW);
        searchBox = new TextBox(topPanel) {
            @Override
            public void onTextChanged() {
                mainPanel.refreshWidgets();
            }
        };
        searchBox.ghostText = I18n.get("gui.search_box");
    }

    public abstract void addButtons(Panel panel);

    public void setHasSearchBox(boolean enabled) {
        if (hasSearchBox != enabled) {
            hasSearchBox = enabled;
            refreshWidgets();
        }
    }

    public boolean hasSearchBox() {
        return hasSearchBox;
    }

    /** Text matched against the search box (lower case). */
    public String getFilterText(Widget widget) {
        return widget.getTitle().getString().toLowerCase(Locale.ROOT);
    }

    @Override
    public Component getTitle() {
        return title;
    }

    public void setTitle(Component text) {
        title = text;
        titleField.setText(text);
    }

    @Override
    protected int getTopPanelHeight() {
        int h = GAP * 2 + titleField.getHeight();
        return hasSearchBox ? h + GAP + searchBox.getHeight() : h;
    }

    @Override
    protected Panel createTopPanel() {
        return new ButtonListTopPanel();
    }

    @Override
    protected ButtonPanel createMainPanel() {
        return new ButtonPanel();
    }

    @Override
    protected Inset mainPanelInset() {
        return new Inset(2, 2);
    }

    public class ButtonPanel extends Panel {
        public ButtonPanel() {
            super(AbstractButtonListScreen.this);
        }

        @Override
        public void add(Widget widget) {
            String filter = searchBox.getText();
            if (!hasSearchBox || filter.isEmpty() || getFilterText(widget).contains(filter.toLowerCase(Locale.ROOT))) {
                super.add(widget);
            }
        }

        @Override
        public void addWidgets() {
            addButtons(this);
        }

        @Override
        public void alignWidgets() {
            align(new WidgetLayout.Vertical(borderV, borderW, borderV));
            for (Widget w : widgets) {
                w.setX(borderH);
                w.setWidth(width - borderH * 2);
            }
        }
    }

    protected class ButtonListTopPanel extends TopPanel {
        @Override
        public void addWidgets() {
            super.addWidgets();
            add(titleField);
            if (hasSearchBox) {
                add(searchBox);
                searchBox.setFocused(true);
            }
        }

        @Override
        public void alignWidgets() {
            super.alignWidgets();
            int fullW = AbstractButtonListScreen.this.width - GAP * 2;
            titleField.setPosAndSize(GAP, GAP, fullW, titleField.getHeight());
            if (hasSearchBox) {
                int boxW = shouldShowCloseButton() ? fullW - 16 : fullW;
                int boxH = getTheme().getFontHeight() + 6;
                int boxY = titleField.getHeight() == 0 ? (height - boxH) / 2 : titleField.getPosY() + titleField.getHeight() + GAP;
                searchBox.setPosAndSize(GAP, boxY, boxW, boxH);
            }
        }
    }
}
