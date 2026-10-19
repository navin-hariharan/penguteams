package dev.penguteams.claims.client.mapicon;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.penguteams.claims.api.client.icon.MapType;
import dev.penguteams.claims.api.client.icon.WaypointIcon;
import dev.penguteams.claims.client.gui.LargeMapScreen;
import dev.penguteams.claims.client.gui.WaypointAddScreen;
import dev.penguteams.claims.client.gui.WaypointShareMenu;
import dev.penguteams.claims.client.map.WaypointImpl;
import dev.penguteams.claims.net.TeleportFromMapPayload;
import dev.penguteams.core.client.config.ColorConfig;
import dev.penguteams.core.client.config.StringConfig;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.icon.ImageIcon;
import dev.penguteams.core.client.icon.ItemIcon;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.ColorSelectorPanel;
import dev.penguteams.core.client.ui.ContextMenuItem;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.Commands;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Map / in-world icon of a waypoint, with the large map's right-click menu. */
public class WaypointMapIcon extends StaticMapIcon implements WaypointIcon {
    private static final Color4I LABEL_BG = Color4I.DARK_GRAY.withAlpha(200);

    private final WaypointImpl waypoint;
    private Icon outsideIcon = Icon.empty();
    private int alpha = 255;

    public WaypointMapIcon(WaypointImpl waypoint) {
        super(waypoint.getPos());
        this.waypoint = waypoint;
        this.icon = Icon.empty();
    }

    @Override
    public int getAlpha() {
        return alpha;
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = alpha;
    }

    @Override
    public Color4I getColor() {
        return Color4I.rgb(waypoint.getColor());
    }

    @Override
    public boolean isVisible(MapType mapType, double distanceToPlayer, boolean outsideVisibleArea) {
        if (outsideVisibleArea || distanceToPlayer > waypoint.getDrawDistance(mapType.isMinimap())) {
            return false;
        }
        return !mapType.isWorldIcon() || distanceToPlayer >= 0.5D;
    }

    @Override
    public boolean isIconOnEdge(MapType mapType, boolean outsideVisibleArea) {
        return !outsideVisibleArea;
    }

    @Override
    public int getPriority() {
        return 1000;
    }

    @Override
    public void addTooltip(TooltipList list) {
        list.add(waypoint.getDisplayName());
        super.addTooltip(list);
    }

    private void resetIcons() {
        icon = Icon.empty();
        outsideIcon = Icon.empty();
    }

    private void checkIcon() {
        if (icon.isEmpty() || outsideIcon.isEmpty()) {
            Color4I tint = Color4I.rgb(waypoint.getColor()).withAlpha(waypoint.isHidden() ? 130 : 255);
            icon = waypoint.getType().getIcon().withTint(tint);
            outsideIcon = waypoint.getType().getOutsideIcon().withTint(tint);
        }
    }

    @Override
    public boolean onMousePressed(BaseScreen screen, MouseButton button) {
        if (button.isRight() && screen instanceof LargeMapScreen map) {
            openContextMenu(map);
            return true;
        }
        return false;
    }

    private void openContextMenu(LargeMapScreen screen) {
        checkIcon();
        LocalPlayer player = Minecraft.getInstance().player;
        List<ContextMenuItem> items = new ArrayList<>();
        items.add(new ContextMenuItem(waypoint.getDisplayName(), icon, null));
        items.add(ContextMenuItem.SEPARATOR);
        if (player != null) {
            WaypointShareMenu.makeShareMenu(player, waypoint).ifPresent(items::add);
        }
        items.add(new ContextMenuItem(Component.translatable("gui.rename"), Icons.CHAT, b -> {
            StringConfig name = new StringConfig();
            name.setValue(waypoint.getName());
            name.onClicked(b, MouseButton.LEFT, accepted -> {
                if (accepted) {
                    waypoint.setName(name.getValue());
                }
                screen.openGui();
            });
        }));
        if (waypoint.getType().canChangeColor()) {
            items.add(new ContextMenuItem(Component.translatable("penguteams.claims.gui.change_color"), Icons.COLOR_RGB, b -> {
                ColorConfig col = new ColorConfig();
                col.setValue(Color4I.rgb(waypoint.getColor()));
                ColorSelectorPanel.popupAtMouse(b.getGui(), col, accepted -> {
                    if (accepted) {
                        waypoint.setColor(col.getValue().rgb());
                        resetIcons();
                        screen.refreshIcons();
                    }
                });
            }));
        }
        items.add(new ContextMenuItem(Component.translatable("penguteams.claims.label." + (waypoint.isHidden() ? "show" : "hide")), Icons.BEACON, b -> {
            waypoint.setHidden(!waypoint.isHidden());
            resetIcons();
            screen.refreshIcons();
        }));
        if (player != null && player.hasPermissions(Commands.LEVEL_GAMEMASTERS)) {
            items.add(new ContextMenuItem(Component.translatable("penguteams.claims.gui.teleport"), ItemIcon.getItemIcon(Items.ENDER_PEARL), b -> {
                NetworkHelper.sendToServer(new TeleportFromMapPayload(waypoint.getPos().above(), false, waypoint.getDimension()));
                screen.closeGui(false);
            }));
        }
        items.add(new ContextMenuItem(Component.translatable("penguteams.claims.gui.edit"), Icons.SETTINGS, b -> {
            StringConfig name = new StringConfig();
            name.setValue(waypoint.getName());
            new WaypointAddScreen(name, GlobalPos.of(waypoint.getDimension(), waypoint.getPos()), Color4I.rgb(waypoint.getColor()), waypoint).openGui();
        }));
        items.add(new ContextMenuItem(Component.translatable("gui.remove"), Icons.REMOVE, b -> {
            waypoint.removeFromManager();
            screen.refreshIcons();
        }));
        screen.openContextMenu(items);
    }

    @Override
    public boolean onKeyPressed(BaseScreen screen, Key key) {
        if (super.onKeyPressed(screen, key)) {
            return true;
        }
        if (key.is(GLFW.GLFW_KEY_DELETE) && screen instanceof LargeMapScreen map) {
            waypoint.removeFromManager();
            map.refreshIcons();
            return true;
        }
        return false;
    }

    @Override
    public void draw(MapType mapType, GuiGraphics graphics, int x, int y, int w, int h, boolean outsideVisibleArea, int iconAlpha) {
        checkIcon();
        Icon toDraw = outsideVisibleArea || mapType.isWorldIcon() ? outsideIcon : icon;
        if (iconAlpha < 255 && toDraw instanceof ImageIcon img) {
            img.withColor(img.color.withAlpha(Mth.clamp(iconAlpha * img.color.alphai() / 255, 0, 255))).draw(graphics, x, y, w, h);
        } else {
            toDraw.draw(graphics, x, y, w, h);
        }
        if (!outsideVisibleArea && mapType.isWorldIcon()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) {
                return;
            }
            Font font = mc.font;
            Component name = waypoint.getDisplayName();
            String dist = Mth.ceil(Math.sqrt(mc.player.distanceToSqr(pos))) + " m";
            int nw = font.width(name);
            int dw = font.width(dist);
            LABEL_BG.draw(graphics, x + (w - nw) / 2 - 2, y - 14, nw + 4, 12);
            LABEL_BG.draw(graphics, x + (w - dw) / 2 - 2, y + h + 2, dw + 4, 12);
            graphics.drawString(font, name, x + (w - nw) / 2, y - 12, 0xFFFFFFFF, true);
            graphics.drawString(font, dist, x + (w - dw) / 2, y + h + 4, 0xFFFFFFFF, true);
            RenderSystem.enableBlend();
        }
    }
}
