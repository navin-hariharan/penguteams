package dev.penguteams.claims.client.gui;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.client.ClaimsClientConfig;
import dev.penguteams.claims.client.ClaimsClientImpl;
import dev.penguteams.core.client.config.ConfigManagerClient;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.Button;
import dev.penguteams.core.client.ui.DropDownMenu;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.SimpleButton;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.ui.misc.KeyReferenceScreen;
import dev.penguteams.core.client.ui.misc.SimpleToast;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TextComponentUtils;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** The vertical button strip on the left of the large map. */
class MapScreenButtonPanel extends Panel {
    static final Icon MINIMAP_INFO = Icon.getIcon(PenguTeams.id("textures/claims/minimap_info.png"));

    private final LargeMapScreen map;
    private final Button claimButton, waypointsButton, infoButton, dimensionButton, deathpointsButton;
    private final Button syncButton, infoSortButton, settingsButton, serverSettingsButton;

    MapScreenButtonPanel(LargeMapScreen map) {
        super(map);
        this.map = map;
        claimButton = new TooltipButton(this, Component.translatable("penguteams.claims.gui.claimed_chunks"), Icons.MAP,
                (b, mb) -> ChunkScreen.openChunkScreen(), TextComponentUtils.hotkeyTooltip("C"));
        Component wpKey = Component.literal("[").append(ClaimsClientImpl.INSTANCE.waypointManagerKey.getTranslatedKeyMessage()).append("]").withStyle(ChatFormatting.GRAY);
        waypointsButton = new TooltipButton(this, Component.translatable("penguteams.claims.gui.waypoints"), Icons.COMPASS,
                (b, mb) -> new WaypointEditorScreen().openGui(), wpKey);
        infoButton = new SimpleButton(this, Component.translatable("penguteams.claims.gui.large_map_info"), Icons.INFO,
                (b, mb) -> new ControlsScreen().openGui());
        dimensionButton = new SimpleButton(this, List.of(Component.empty()), Icons.GLOBE, (b, mb) -> {
            DropDownMenu menu = getGui().openDropdownMenu(WaypointEditPanel.dimensionMenuItems(map::switchToDimension));
            menu.setPos(b.getX() + b.width, b.getY() + b.height - menu.height);
        }) {
            @Override
            public void addMouseOverText(TooltipList list) {
                list.add(Component.translatable("penguteams.claims.gui.label.dimension"));
                list.add(TextComponentUtils.translatedDimension(map.currentDimension()).copy().withStyle(ChatFormatting.GRAY));
            }
        };
        deathpointsButton = new SimpleButton(this, Component.translatable("penguteams.claims.gui.clear_deathpoints"), Icons.CANCEL, (b, mb) -> {
            if (map.getWaypointManager().removeIf(w -> w.isDeathpoint())) {
                map.refreshIcons();
            }
        }) {
            @Override
            public boolean shouldDraw() {
                return super.shouldDraw() && map.getWaypointManager().hasDeathpoint();
            }

            @Override
            public boolean isEnabled() {
                return shouldDraw();
            }
        };
        syncButton = new SimpleButton(this, Component.translatable("penguteams.claims.gui.sync"), Icons.FRIENDS_GROUP, (b, mb) -> {
            map.getDimension().sync();
            SimpleToast.info(Component.translatable("penguteams.claims.gui.sync"), Component.translatable("penguteams.claims.gui.sync.started"));
        });
        infoSortButton = new SimpleButton(this, Component.translatable("penguteams.claims.gui.sort_minimap_info"), MINIMAP_INFO,
                (b, mb) -> new MinimapInfoSortScreen().openGui());
        settingsButton = new TooltipButton(this, Component.translatable("penguteams.claims.config.client"), Icons.SETTINGS,
                (b, mb) -> ConfigManagerClient.editConfig(ClaimsClientConfig.KEY), TextComponentUtils.hotkeyTooltip("S"));
        serverSettingsButton = new TooltipButton(this, Component.translatable("penguteams.claims.config.server"),
                Icons.SETTINGS.withTint(Color4I.rgb(0xA040FF)),
                (b, mb) -> ConfigManagerClient.editConfig(ClaimsWorldConfig.KEY, !ChunkScreen.isOp()), TextComponentUtils.hotkeyTooltip("Ctrl + S"));
    }

    @Override
    public void addWidgets() {
        add(claimButton);
        add(waypointsButton);
        add(infoButton);
        add(dimensionButton);
        add(deathpointsButton);
        add(syncButton);
        add(infoSortButton);
        add(settingsButton);
        if (ChunkScreen.isOp()) {
            add(serverSettingsButton);
        }
    }

    @Override
    public void alignWidgets() {
        claimButton.setPosAndSize(1, 1, 16, 16);
        waypointsButton.setPosAndSize(1, 19, 16, 16);
        infoButton.setPosAndSize(1, 37, 16, 16);
        dimensionButton.setPosAndSize(1, 55, 16, 16);
        deathpointsButton.setPosAndSize(1, 73, 16, 16);
        int bottom = ChunkScreen.isOp() ? 18 : 0;
        syncButton.setPosAndSize(1, height - 54 - bottom, 16, 16);
        infoSortButton.setPosAndSize(1, height - 36 - bottom, 16, 16);
        settingsButton.setPosAndSize(1, height - 18 - bottom, 16, 16);
        serverSettingsButton.setPosAndSize(1, height - 18, 16, 16);
    }

    @Override
    public boolean keyPressed(Key key) {
        if (super.keyPressed(key)) {
            return true;
        }
        if (key.is(GLFW.GLFW_KEY_C)) {
            claimButton.onClicked(MouseButton.LEFT);
            return true;
        } else if (key.is(GLFW.GLFW_KEY_S)) {
            if (Screen.hasControlDown()) {
                if (ChunkScreen.isOp()) {
                    serverSettingsButton.onClicked(MouseButton.LEFT);
                }
            } else {
                settingsButton.onClicked(MouseButton.LEFT);
            }
            return true;
        } else if (key.matches(ClaimsClientImpl.INSTANCE.waypointManagerKey)) {
            waypointsButton.onClicked(MouseButton.LEFT);
            return true;
        }
        return false;
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        graphics.fill(x, y, x + w, y + h, 0x30000000);
        graphics.vLine(x + w, y - 1, y + h, 0x50000000);
    }

    static class TooltipButton extends SimpleButton {
        private final Component extra;

        TooltipButton(Panel panel, Component title, Icon icon, Callback callback, Component extra) {
            super(panel, title, icon, callback);
            this.extra = extra;
        }

        @Override
        public void addMouseOverText(TooltipList list) {
            super.addMouseOverText(list);
            list.add(extra);
        }
    }

    private static class ControlsScreen extends KeyReferenceScreen {
        ControlsScreen() {
            super("penguteams.claims.gui.large_map_info.text");
        }

        @Override
        public Component getTitle() {
            return Component.translatable("penguteams.claims.gui.large_map_info");
        }
    }
}
