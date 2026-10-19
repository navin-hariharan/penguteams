package dev.penguteams.claims.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.penguteams.claims.client.map.MapDimension;
import dev.penguteams.claims.client.map.MapManager;
import dev.penguteams.claims.client.map.WaypointImpl;
import dev.penguteams.claims.net.TeleportFromMapPayload;
import dev.penguteams.core.client.config.ColorConfig;
import dev.penguteams.core.client.config.StringConfig;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.icon.ItemIcon;
import dev.penguteams.core.client.ui.ColorSelectorPanel;
import dev.penguteams.core.client.ui.ContextMenuItem;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.SimpleButton;
import dev.penguteams.core.client.ui.TextField;
import dev.penguteams.core.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import dev.penguteams.core.client.ui.ToggleableButton;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.ui.misc.AbstractGroupedButtonListScreen;
import dev.penguteams.core.client.util.ClientTextComponentUtils;
import dev.penguteams.core.client.util.ClientUtils;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.core.util.TextComponentUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Waypoint manager: every known waypoint, grouped by dimension and sorted by distance. */
public class WaypointEditorScreen extends AbstractGroupedButtonListScreen<ResourceKey<Level>, WaypointImpl> {
    private static final Component DELETE = Component.translatable("penguteams.claims.gui.delete");
    private static final Component QUICK_DELETE = Component.translatable("penguteams.claims.gui.quick_delete");

    public WaypointEditorScreen() {
        super(Component.translatable("penguteams.claims.gui.waypoints"));
    }

    /** Rebuilds the list on the next tick if the screen is showing (called whenever waypoints change). */
    public static void refreshIfOpen() {
        ClientUtils.runLater(() -> {
            WaypointEditorScreen screen = ClientUtils.getCurrentGuiAs(WaypointEditorScreen.class);
            if (screen != null) {
                screen.reloadGroups();
            }
        });
    }

    @Override
    protected List<GroupData<ResourceKey<Level>, WaypointImpl>> getGroups() {
        Player player = Minecraft.getInstance().player;
        List<GroupData<ResourceKey<Level>, WaypointImpl>> out = new ArrayList<>();
        MapManager.getInstance().ifPresent(manager -> manager.getDimensions().values().stream()
                .filter(d -> !d.getWaypointManager().isEmpty())
                .sorted()
                .forEach(d -> out.add(groupFor(d, player))));
        return out;
    }

    private static GroupData<ResourceKey<Level>, WaypointImpl> groupFor(MapDimension dim, Player player) {
        List<WaypointImpl> list = new ArrayList<>(dim.getWaypointManager().getWaypointList());
        if (player != null) {
            list.sort(Comparator.comparingDouble(w -> w.getDistanceSq(player)));
        }
        Component name = TextComponentUtils.translatedDimension(dim.dimension).copy().withStyle(s ->
                s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(dim.dimension.location().toString()))));
        return new GroupData<>(dim.dimension, false, name, list);
    }

    private void reloadGroups() {
        groups.clear();
        groups.addAll(getGroups());
        refreshWidgets();
    }

    @Override
    protected AbstractGroupedButtonListScreen<ResourceKey<Level>, WaypointImpl>.RowPanel createRowPanel(Panel panel, WaypointImpl value) {
        return new WaypointRow(panel, value);
    }

    @Override
    public boolean onInit() {
        int widest = 0;
        for (GroupData<ResourceKey<Level>, WaypointImpl> g : groups) {
            for (WaypointImpl w : g.values()) {
                widest = Math.max(widest, getTheme().getStringWidth(w.getDisplayName()));
            }
        }
        int maxW = getWindow().getGuiScaledWidth() * 4 / 5;
        setWidth(Mth.clamp(widest + 80, Math.min(220, maxW), Math.max(220, maxW)));
        setHeight(getWindow().getGuiScaledHeight() * 4 / 5);
        return true;
    }

    @Override
    protected Panel createTopPanel() {
        return new TopBar();
    }

    @Override
    public void alignWidgets() {
        super.alignWidgets();
        for (var w : mainPanel.getWidgets()) {
            if (w instanceof WaypointRow row) {
                row.alignWidgets();
            }
        }
    }

    private class WaypointRow extends AbstractGroupedButtonListScreen<ResourceKey<Level>, WaypointImpl>.RowPanel {
        private final ToggleableButton visibleToggle;
        private final TextField nameLabel;
        private final TextField distanceLabel;
        private final SimpleButton binButton;

        WaypointRow(Panel parent, WaypointImpl waypoint) {
            super(parent, waypoint);
            visibleToggle = new ToggleableButton(this, !waypoint.isHidden(), (b, shown) -> {
                waypoint.setHidden(!shown);
                LargeMapScreen.refreshIconsIfOpen();
            });
            nameLabel = new TextField(this).setTrim().setColor(Color4I.rgb(waypoint.getColor())).addFlags(Theme.SHADOW);
            distanceLabel = new TextField(this).setText(distanceText()).setColor(Color4I.WHITE);
            binButton = new SimpleButton(this, DELETE, Icons.BIN, (b, mb) -> delete(!isShiftKeyDown())) {
                @Override
                public Component getTitle() {
                    return isShiftKeyDown() ? QUICK_DELETE : DELETE;
                }
            };
        }

        private String distanceText() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null || !mc.level.dimension().equals(value.getDimension())) {
                return "";
            }
            return String.format("%.1fm", Math.sqrt(value.getDistanceSq(mc.player)));
        }

        @Override
        public void addWidgets() {
            add(visibleToggle);
            add(nameLabel);
            add(distanceLabel);
            add(binButton);
        }

        @Override
        public void alignWidgets() {
            int right = width - 8;
            int textY = (height - getTheme().getFontHeight()) / 2 + 1;
            binButton.setPosAndSize(right - 8, 3, 12, 12);
            visibleToggle.setPosAndSize(right - 24, 3, 12, 12);
            distanceLabel.setPos(visibleToggle.getPosX() - 5 - distanceLabel.width, textY);
            nameLabel.setPos(5, textY);
            int room = Math.max(10, distanceLabel.getPosX() - 10);
            nameLabel.setText(Component.literal(ClientTextComponentUtils.ellipsize(getTheme().getFont(), value.getDisplayName(), room).getString()));
            nameLabel.setHeight(getTheme().getFontHeight() + 2);
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            super.draw(graphics, theme, x, y, w, h);
            // highlight the hovered row (but not while the pointer is over the header area)
            if (getMouseY() >= 20 && isMouseOver()) {
                Color4I.WHITE.withAlpha(33).draw(graphics, x, y, w, h);
            }
        }

        @Override
        public boolean mouseDoubleClicked(MouseButton button) {
            if (!isMouseOver()) {
                return false;
            }
            edit();
            return true;
        }

        @Override
        public boolean mousePressed(MouseButton button) {
            if (!isMouseOver() || !button.isRight()) {
                return super.mousePressed(button);
            }
            List<ContextMenuItem> menu = new ArrayList<>();
            menu.add(new ContextMenuItem(value.getDisplayName(), Icon.empty(), null) {
                @Override
                public Icon getIcon() {
                    return value.getType().getIcon().withTint(Color4I.rgb(value.getColor()));
                }
            });
            menu.add(ContextMenuItem.SEPARATOR);
            menu.add(new ContextMenuItem(Component.translatable("penguteams.claims.gui.edit"), Icons.SETTINGS, b -> edit()));
            Player player = Minecraft.getInstance().player;
            if (player != null) {
                WaypointShareMenu.makeShareMenu(player, value).ifPresent(menu::add);
            }
            menu.add(new ContextMenuItem(Component.translatable("gui.rename"), ItemIcon.getItemIcon(Items.WRITABLE_BOOK), b -> {
                StringConfig cfg = new StringConfig();
                cfg.setDefaultValue("");
                cfg.setValue(value.getName());
                cfg.onClicked(b, MouseButton.LEFT, ok -> {
                    if (ok) {
                        value.setName(cfg.getValue());
                    }
                    openGui();
                });
            }));
            if (value.getType().canChangeColor()) {
                menu.add(new ContextMenuItem(Component.translatable("penguteams.claims.gui.change_color"), Icons.COLOR_RGB, b -> {
                    ColorConfig cfg = new ColorConfig();
                    cfg.setValue(Color4I.rgb(value.getColor()));
                    ColorSelectorPanel.popupAtMouse(b.getGui(), cfg, ok -> {
                        if (ok) {
                            value.setColor(cfg.getValue().rgba());
                            value.refreshIcon();
                            nameLabel.setColor(Color4I.rgb(value.getColor()));
                        }
                    });
                }));
            }
            if (player != null && player.hasPermissions(2)) {
                menu.add(new ContextMenuItem(Component.translatable("penguteams.claims.gui.teleport"), ItemIcon.getItemIcon(Items.ENDER_PEARL), b -> {
                    NetworkHelper.sendToServer(new TeleportFromMapPayload(value.getPos().above(), false, value.getDimension()));
                    closeGui(false);
                }));
            }
            menu.add(new ContextMenuItem(DELETE, Icons.BIN, b -> delete(true)));
            getGui().openContextMenu(menu);
            return true;
        }

        @Override
        public boolean keyPressed(Key key) {
            if (key.is(InputConstants.KEY_DELETE) && isMouseOver()) {
                delete(!isShiftKeyDown());
                return true;
            }
            return super.keyPressed(key);
        }

        private void edit() {
            StringConfig cfg = new StringConfig();
            cfg.setValue(value.getName());
            new WaypointAddScreen(cfg, GlobalPos.of(value.getDimension(), value.getPos()), Color4I.rgb(value.getColor()), value).openGui();
        }

        private void delete(boolean ask) {
            Runnable doIt = () -> {
                value.removeFromManager();
                reloadGroups();
                LargeMapScreen.refreshIconsIfOpen();
            };
            if (ask) {
                getGui().openYesNo(Component.translatable("penguteams.claims.gui.delete_waypoint",
                        value.getDisplayName().copy().withStyle(Style.EMPTY.withColor(value.getColor()))), Component.empty(), doIt);
            } else {
                doIt.run();
            }
        }
    }

    private class TopBar extends CustomTopPanel {
        private final SimpleButton addButton = new SimpleButton(this, Component.translatable("penguteams.claims.gui.add_waypoint"), Icons.ADD, (b, mb) -> {
            Player player = Minecraft.getInstance().player;
            if (player != null) {
                new WaypointAddScreen(new StringConfig(), player).openGui();
            }
        });

        @Override
        public void addWidgets() {
            super.addWidgets();
            add(addButton);
        }

        @Override
        public void alignWidgets() {
            super.alignWidgets();
            addButton.setPosAndSize(groups.size() > 1 ? width - 58 : width - 18, 3, 16, 16);
        }
    }
}
