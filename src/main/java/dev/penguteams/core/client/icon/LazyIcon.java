package dev.penguteams.core.client.icon;

import com.google.gson.JsonElement;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.PixelBuffer;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/** Resolves the real icon on first use (e.g. items whose registry isn't ready when the string is parsed). */
public class LazyIcon extends Icon {
    public final Supplier<Icon> iconSupplier;
    @Nullable
    private Icon resolved;

    public LazyIcon(Supplier<Icon> supplier) {
        iconSupplier = supplier;
    }

    public Icon getIcon() {
        if (resolved == null) {
            Icon i;
            try {
                i = iconSupplier.get();
            } catch (RuntimeException ex) {
                i = null;
            }
            resolved = i == null ? empty() : i;
        }
        return resolved;
    }

    @Override
    public boolean isEmpty() {
        return getIcon().isEmpty();
    }

    @Override
    public Icon copy() {
        return new LazyIcon(() -> getIcon().copy());
    }

    @Override
    public JsonElement getJson() {
        return getIcon().getJson();
    }

    @Override
    public Icon withColor(Color4I color) {
        return getIcon().withColor(color);
    }

    @Override
    public Icon withTint(Color4I color) {
        return getIcon().withTint(color);
    }

    @Override
    public Icon withUV(float u0, float v0, float u1, float v1) {
        return getIcon().withUV(u0, v0, u1, v1);
    }

    @Override
    public boolean hasPixelBuffer() {
        return getIcon().hasPixelBuffer();
    }

    @Override
    @Nullable
    public PixelBuffer createPixelBuffer() {
        return getIcon().createPixelBuffer();
    }

    @Override
    @Nullable
    public Object getIngredient() {
        return getIcon().getIngredient();
    }

    @Override
    protected void setProperties(IconProperties properties) {
        getIcon().setProperties(properties);
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        getIcon().draw(graphics, x, y, w, h);
    }

    @Override
    public void drawStatic(GuiGraphics graphics, int x, int y, int w, int h) {
        getIcon().drawStatic(graphics, x, y, w, h);
    }

    @Override
    public void draw3D(GuiGraphics graphics) {
        getIcon().draw3D(graphics);
    }

    @Override
    public String toString() {
        return getIcon().toString();
    }

    @Override
    public int hashCode() {
        return getIcon().hashCode();
    }

    @Override
    public boolean equals(Object o) {
        return o == this || getIcon().equals(o instanceof LazyIcon l ? l.getIcon() : o);
    }
}
