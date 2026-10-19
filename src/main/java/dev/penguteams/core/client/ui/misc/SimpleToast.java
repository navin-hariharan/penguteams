package dev.penguteams.core.client.ui.misc;

import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.GuiHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * A 160x32 toast with an icon, a title and a (wrapped) subtitle. Long subtitles replace the title
 * after a short delay. Override the getters or use {@link #info} / {@link #error}.
 */
public class SimpleToast implements Toast {
    private static final ResourceLocation BACKGROUND = ResourceLocation.withDefaultNamespace("toast/advancement");
    private static final long DISPLAY_MS = 5000L;
    private static final long SWAP_MS = 1500L;

    private boolean soundPlayed = false;

    public static void info(Component title, Component subtitle) {
        show(title, subtitle, Icons.INFO);
    }

    public static void error(Component title, Component subtitle) {
        show(title, subtitle, Icons.BARRIER);
    }

    private static void show(Component title, Component subtitle, Icon icon) {
        Minecraft.getInstance().getToasts().addToast(new SimpleToast() {
            @Override
            public Component getTitle() {
                return title;
            }

            @Override
            public Component getSubtitle() {
                return subtitle;
            }

            @Override
            public Icon getIcon() {
                return icon;
            }
        });
    }

    @Override
    public Visibility render(GuiGraphics graphics, ToastComponent gui, long elapsed) {
        GuiHelper.setupDrawing();
        Font font = gui.getMinecraft().font;
        graphics.blitSprite(BACKGROUND, 0, 0, width(), height());
        int titleColor = isImportant() ? 0xFFFF88FF : 0xFFFFFF00;
        List<FormattedCharSequence> sub = font.split(getSubtitle(), 125);
        if (sub.size() <= 1) {
            graphics.drawString(font, getTitle(), 30, 7, titleColor, true);
            if (!sub.isEmpty()) {
                graphics.drawString(font, sub.get(0), 30, 18, 0xFFFFFFFF);
            }
        } else if (elapsed < SWAP_MS) {
            graphics.drawString(font, getTitle(), 30, 11, fade(titleColor, (SWAP_MS - elapsed) / 300F), true);
        } else {
            int alphaColor = fade(0xFFFFFFFF, (elapsed - SWAP_MS) / 300F);
            int y = 16 - sub.size() * font.lineHeight / 2;
            for (FormattedCharSequence line : sub) {
                graphics.drawString(font, line, 30, y, alphaColor, true);
                y += font.lineHeight;
            }
        }
        if (!soundPlayed && elapsed > 0L) {
            soundPlayed = true;
            playSound(gui.getMinecraft().getSoundManager());
        }
        getIcon().draw(graphics, 8, 8, 16, 16);
        return elapsed >= DISPLAY_MS * gui.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
    }

    /** Applies alpha (0..1, clamped; never fully transparent so text never vanishes mid-fade). */
    private static int fade(int rgb, float f) {
        int a = Math.max(4, Math.min(255, (int) (Math.max(0F, Math.min(1F, f)) * 255F)));
        return (rgb & 0x00FFFFFF) | (a << 24);
    }

    public Component getTitle() {
        return Component.literal("<no title>");
    }

    public Component getSubtitle() {
        return Component.empty();
    }

    public boolean isImportant() {
        return false;
    }

    public Icon getIcon() {
        return Icons.INFO;
    }

    public void playSound(SoundManager manager) {
    }
}
