package dev.penguteams.claims.client.gui;

import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.client.waypoint.Waypoint;
import dev.penguteams.claims.client.map.MapManager;
import dev.penguteams.claims.client.map.WaypointImpl;
import dev.penguteams.core.client.config.StringConfig;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ThreadLocalRandom;

/** Stand-alone "new / change waypoint" dialog (hotkey, waypoint manager, {@code /penguteams claims waypoint add ... gui}). */
public class WaypointAddScreen extends BaseScreen {
    private final StringConfig name;
    private final GlobalPos location;
    private final Color4I color;
    @Nullable
    private final WaypointImpl editing;

    /** @param editing the waypoint being changed (it is replaced on accept), or null to create a new one */
    public WaypointAddScreen(StringConfig name, GlobalPos location, Color4I color, @Nullable WaypointImpl editing) {
        this.name = name;
        this.location = location;
        this.color = color;
        this.editing = editing;
    }

    public WaypointAddScreen(StringConfig name, Player player) {
        this(name, GlobalPos.of(player.level().dimension(), player.blockPosition()),
                Color4I.hsb(ThreadLocalRandom.current().nextFloat(), 1F, 1F), null);
    }

    @Override
    public boolean onInit() {
        return setFullscreen();
    }

    @Override
    public void addWidgets() {
    }

    @Override
    public void onPostInit() {
        if (anyModalPanelOpen()) {
            return;
        }
        Component title = Component.translatable(editing != null ? "penguteams.claims.gui.edit_waypoint" : "penguteams.claims.gui.add_waypoint");
        String initial = name.getValue() == null ? "" : name.getValue();
        new WaypointEditPanel(this, title, location, initial, color, this::save).onClose(() -> closeGui(true)).openCentered();
    }

    private void save(String newName, Color4I newColor, GlobalPos pos) {
        if (MapManager.getInstance().isEmpty()) {
            return;
        }
        if (editing != null) {
            editing.removeFromManager();
        }
        name.setValue(newName);
        Waypoint w = ClaimsAPI.clientApi().getWaypointManager(pos.dimension()).map(m -> {
            Waypoint wp = m.addWaypointAt(pos.pos(), newName);
            wp.setColor(newColor.rgb());
            if (editing != null) {
                wp.setHidden(editing.isHidden());
            }
            return wp;
        }).orElse(null);
        if (w != null && Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.displayClientMessage(Component.translatable("penguteams.claims.waypoint_added",
                    w.getDisplayName().copy().withStyle(ChatFormatting.YELLOW)), true);
        }
        LargeMapScreen.refreshIconsIfOpen();
    }

    @Override
    public boolean drawDefaultBackground(GuiGraphics graphics) {
        return false;
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
    }
}
