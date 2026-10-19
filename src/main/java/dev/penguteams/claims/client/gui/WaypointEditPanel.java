package dev.penguteams.claims.client.gui;

import dev.penguteams.claims.client.map.MapManager;
import dev.penguteams.core.client.config.ColorConfig;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.ColorSelectorPanel;
import dev.penguteams.core.client.ui.ContextMenuItem;
import dev.penguteams.core.client.ui.DropDownMenu;
import dev.penguteams.core.client.ui.GuiHelper;
import dev.penguteams.core.client.ui.IntTextBox;
import dev.penguteams.core.client.ui.ModalPanel;
import dev.penguteams.core.client.ui.SimpleButton;
import dev.penguteams.core.client.ui.SimpleTextButton;
import dev.penguteams.core.client.ui.TextBox;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TextComponentUtils;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Small popup to create or change a waypoint: name, colour, dimension and position. */
public class WaypointEditPanel extends ModalPanel {
    @FunctionalInterface
    public interface Callback {
        void accept(String name, Color4I color, GlobalPos pos);
    }

    private static final int W = 160;

    private final BaseScreen screen;
    private final Component title;
    private final Callback callback;
    private Color4I color;
    private final TextBox nameBox;
    private final SimpleButton colorButton;
    private final TextBox dimensionBox;
    private final SimpleButton dimensionDropdown;
    private final IntTextBox xBox, yBox, zBox;
    private final SimpleTextButton acceptButton, cancelButton;
    private Runnable onClose = () -> {
    };

    public WaypointEditPanel(BaseScreen screen, Component title, GlobalPos pos, String name, Color4I color, Callback callback) {
        super(screen);
        this.screen = screen;
        this.title = title;
        this.callback = callback;
        this.color = color.withAlpha(255);

        nameBox = new TextBox(this) {
            @Override
            public void onEnterPressed() {
                accept();
            }
        };
        nameBox.setText(name);
        nameBox.setFocused(true);
        nameBox.setLabel(Component.translatable("penguteams.claims.gui.label.name"));

        colorButton = new SimpleButton(this, Component.translatable("penguteams.claims.gui.change_color"), Icon.empty(), (b, mb) -> {
            ColorConfig cfg = new ColorConfig();
            cfg.setValue(this.color);
            ColorSelectorPanel.popupAtMouse(screen, cfg, ok -> {
                if (ok) {
                    this.color = cfg.getValue().withAlpha(255);
                }
            });
        }) {
            @Override
            public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
                WaypointEditPanel.this.color.draw(graphics, x, y, w, h);
                GuiHelper.drawHollowRect(graphics, x, y, w, h, WaypointEditPanel.this.color.addBrightness(-0.15F), false);
            }
        };

        dimensionBox = new TextBox(this) {
            @Override
            public boolean allowInput() {
                return false;
            }
        };
        dimensionBox.setLabel(Component.translatable("penguteams.claims.gui.label.dimension"));
        dimensionBox.setText(pos.dimension().location().toString());
        dimensionDropdown = new SimpleButton(this, Component.empty(), Icons.DROPDOWN_OUT, (b, mb) -> {
            DropDownMenu menu = screen.openDropdownMenu(dimensionMenuItems(key -> {
                dimensionBox.setText(key.location().toString());
                screen.closeContextMenu();
            }));
            menu.setPos(dimensionBox.getX(), dimensionBox.getY() + dimensionBox.height);
        });

        xBox = coordBox(pos.pos().getX(), "X");
        yBox = coordBox(pos.pos().getY(), "Y");
        zBox = coordBox(pos.pos().getZ(), "Z");

        acceptButton = SimpleTextButton.create(this, Component.translatable("gui.accept"), Icons.ACCEPT, mb -> accept(),
                TextComponentUtils.hotkeyTooltip("Enter"));
        cancelButton = SimpleTextButton.create(this, Component.translatable("gui.cancel"), Icons.CANCEL, mb -> close(),
                TextComponentUtils.hotkeyTooltip("ESC"));
    }

    private IntTextBox coordBox(int value, String label) {
        IntTextBox box = new IntTextBox(this);
        box.setMinMax(Integer.MIN_VALUE, Integer.MAX_VALUE);
        box.setAmount(value);
        box.setLabel(Component.literal(label));
        return box;
    }

    /** One menu entry per dimension known to the map. */
    public static List<ContextMenuItem> dimensionMenuItems(Consumer<ResourceKey<Level>> onSelected) {
        List<ContextMenuItem> items = new ArrayList<>();
        MapManager.getInstance().ifPresent(m -> m.getDimensions().keySet().forEach(key ->
                items.add(new ContextMenuItem(TextComponentUtils.translatedDimension(key), Icon.empty(), b -> onSelected.accept(key)))));
        return items;
    }

    private boolean isValid() {
        return !nameBox.getText().isBlank() && ResourceLocation.tryParse(dimensionBox.getText()) != null;
    }

    private void accept() {
        if (!isValid()) {
            return;
        }
        ResourceLocation dim = ResourceLocation.tryParse(dimensionBox.getText());
        GlobalPos pos = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim), new BlockPos(xBox.getIntValue(), yBox.getIntValue(), zBox.getIntValue()));
        close();
        callback.accept(nameBox.getText().trim(), color, pos);
    }

    private void close() {
        screen.closeModalPanel(this);
    }

    /** Runs when the panel goes away (accepted, cancelled or closed with ESC). */
    public WaypointEditPanel onClose(Runnable r) {
        onClose = r;
        return this;
    }

    @Override
    public void onClosed() {
        super.onClosed();
        onClose.run();
    }

    /** Shows the panel centred on the screen. */
    public void openCentered() {
        setSize(W, 128);
        setPos((screen.width - W) / 2, (screen.height - 128) / 2);
        screen.pushModalPanel(this);
        refreshWidgets();
    }

    /** Shows the panel near the mouse, kept inside the screen. */
    public void openAtMouse() {
        int h = 128;
        setSize(W, h);
        int x = Math.min(screen.getMouseX(), screen.width - W - 5);
        int y = Math.min(screen.getMouseY(), screen.height - h - 5);
        setPos(Math.max(5, x), Math.max(5, y));
        screen.pushModalPanel(this);
        refreshWidgets();
    }

    @Override
    public void addWidgets() {
        add(nameBox);
        add(colorButton);
        add(dimensionBox);
        add(dimensionDropdown);
        add(xBox);
        add(yBox);
        add(zBox);
        add(acceptButton);
        add(cancelButton);
    }

    @Override
    public void alignWidgets() {
        int lh = screen.getTheme().getFontHeight() + 4;
        int y = 14 + lh / 2;
        nameBox.setPosAndSize(4, y, width - lh - 12, lh);
        colorButton.setPosAndSize(width - lh - 5, y, lh, lh);
        y += lh + lh / 2 + 4;
        dimensionBox.setPosAndSize(4, y, width - lh - 12, lh);
        dimensionDropdown.setPosAndSize(width - lh - 5, y, lh, lh);
        y += lh + lh / 2 + 4;
        int cw = (width - 8) / 3;
        xBox.setPosAndSize(4, y, cw - 2, lh);
        yBox.setPosAndSize(4 + cw, y, cw - 2, lh);
        zBox.setPosAndSize(4 + cw * 2, y, cw - 2, lh);
        y += lh + 6;
        int bw = (width - 12) / 2;
        acceptButton.setPosAndSize(4, y, bw, 18);
        cancelButton.setPosAndSize(8 + bw, y, bw, 18);
        setHeight(y + 22);
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        theme.drawContextMenuBackground(graphics, x, y, w, h);
        theme.drawString(graphics, title, x + 4, y + 4, Theme.SHADOW);
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        super.addMouseOverText(list);
        if (acceptButton.isMouseOver() && nameBox.getText().isBlank()) {
            list.add(Component.translatable("penguteams.claims.gui.waypoint.no_name"));
        }
    }

    @Override
    public boolean keyPressed(Key key) {
        if (key.enter() && (Screen.hasShiftDown() || !nameBox.isFocused())) {
            accept();
            return true;
        }
        return super.keyPressed(key);
    }

    @Override
    public boolean mousePressed(MouseButton button) {
        super.mousePressed(button);
        return true;
    }
}
