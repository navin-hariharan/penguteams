package dev.penguteams.core.client.icon;

import com.mojang.authlib.GameProfile;
import dev.penguteams.PenguTeams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.DefaultPlayerSkin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** A player's face (head + hat layer) from their skin; shows the default skin until it loads. Cached per UUID. */
public class FaceIcon extends Icon {
    private static final Map<UUID, FaceIcon> CACHE = new ConcurrentHashMap<>();

    public final GameProfile profile;
    public volatile Icon skin;
    public volatile Icon head;
    public volatile Icon hat;

    private FaceIcon(GameProfile profile) {
        this.profile = profile;
        setSkin(new ImageIcon(DefaultPlayerSkin.get(profile.getId()).texture()), false);
        Minecraft.getInstance().getSkinManager().getOrLoad(profile).whenComplete((playerSkin, error) -> {
            if (playerSkin != null) {
                setSkin(new ImageIcon(playerSkin.texture()), true);
            } else if (error != null) {
                PenguTeams.LOGGER.debug("Skin for {} could not be loaded: {}", profile.getName(), error.getMessage());
            }
        });
    }

    private void setSkin(Icon s, boolean withHat) {
        skin = s;
        head = s.withUV(8F, 8F, 8F, 8F, 64F, 64F);
        hat = withHat ? s.withUV(40F, 8F, 8F, 8F, 64F, 64F) : empty();
    }

    public static FaceIcon getFace(GameProfile profile) {
        return CACHE.computeIfAbsent(profile.getId(), id -> new FaceIcon(profile));
    }

    /** Forget cached faces (e.g. on disconnect). */
    public static void clearCache() {
        CACHE.clear();
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        head.draw(graphics, x, y, w, h);
        hat.draw(graphics, x, y, w, h);
    }

    @Override
    public String toString() {
        return "face:" + profile.getId();
    }
}
