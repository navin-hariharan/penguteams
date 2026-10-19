package dev.penguteams.core.client.icon;

import com.google.gson.JsonElement;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.PixelBuffer;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

/** Fills its rectangle with a solid colour. The client-side face of {@link Color4I}. */
public class ColorIcon extends Icon {
    static final ColorIcon EMPTY = new ColorIcon(Color4I.empty());

    private final Color4I color;

    protected ColorIcon(Color4I color) {
        this.color = color;
    }

    public static ColorIcon of(Color4I color) {
        return color.isEmpty() ? EMPTY : new ColorIcon(color);
    }

    /** Immediate fill; no-op for empty colours or non-positive sizes. */
    public static void fill(GuiGraphics graphics, Color4I color, int x, int y, int w, int h) {
        if (w > 0 && h > 0 && !color.isEmpty()) {
            graphics.fill(x, y, x + w, y + h, color.rgba());
        }
    }

    public Color4I getColor() {
        return color;
    }

    @Override
    public boolean isEmpty() {
        return color.isEmpty();
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        fill(graphics, color, x, y, w, h);
    }

    @Override
    public ColorIcon withColor(Color4I c) {
        return of(c);
    }

    @Override
    public ColorIcon withTint(Color4I tint) {
        return of(color.withTint(tint));
    }

    @Override
    public JsonElement getJson() {
        return color.getJson();
    }

    @Override
    public boolean hasPixelBuffer() {
        return !isEmpty();
    }

    @Override
    @Nullable
    public PixelBuffer createPixelBuffer() {
        return isEmpty() ? null : color.createPixelBuffer();
    }

    @Override
    public String toString() {
        return color.toString();
    }

    @Override
    public int hashCode() {
        return color.hashCode();
    }

    @Override
    public boolean equals(Object o) {
        return o == this || (o instanceof ColorIcon c && color.equals(c.color));
    }
}
