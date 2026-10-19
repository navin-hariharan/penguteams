package dev.penguteams.claims.api.client.minimap;

import dev.penguteams.core.math.XZ;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * What a {@link MinimapInfoComponent} gets to render with.
 *
 * @param mapChunksPos chunk coordinates of the player
 * @param infoSettings raw per-component setting strings, keyed by component id
 */
public record MinimapContext(Minecraft minecraft, LocalPlayer player, MapDimensionView mapDimension, XZ mapChunksPos,
                             Vec3 playerPos, Map<String, String> infoSettings) {
    public String getSetting(MinimapInfoComponent component) {
        return infoSettings.getOrDefault(component.id().toString(), "");
    }
}
