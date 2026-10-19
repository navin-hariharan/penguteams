package dev.penguteams.core.client.icon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.penguteams.core.client.ui.GuiHelper;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.gui.GuiGraphics;

/** A small bevelled square ("bullet point"). {@code inverse} swaps the light and dark edges. */
public class BulletIcon extends Icon {
    private static final Color4I DEFAULT_FILL = Color4I.rgb(0xE8E8E8);
    private static final Color4I DEFAULT_LIGHT = Color4I.rgb(0xFFFFFF);
    private static final Color4I DEFAULT_DARK = Color4I.rgb(0xC8C8C8);

    private Color4I color = Color4I.empty();
    private Color4I light = Color4I.empty();
    private Color4I dark = Color4I.empty();
    private boolean inverse = false;

    @Override
    public BulletIcon copy() {
        BulletIcon b = new BulletIcon();
        b.color = color;
        b.light = light;
        b.dark = dark;
        b.inverse = inverse;
        return b;
    }

    /** Mutates this icon; use {@link #withColor} for a copy. */
    public BulletIcon setColor(Color4I c) {
        color = c;
        if (!c.isEmpty()) {
            light = c.addBrightness(0.08F);
            dark = c.addBrightness(-0.08F);
        }
        return this;
    }

    @Override
    public BulletIcon withColor(Color4I c) {
        return copy().setColor(c);
    }

    @Override
    public BulletIcon withTint(Color4I c) {
        return withColor((color.isEmpty() ? DEFAULT_FILL : color).withTint(c));
    }

    @Override
    protected void setProperties(IconProperties p) {
        inverse = p.getBoolean("inverse", inverse);
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        if (w < 2 || h < 2) {
            return;
        }
        boolean def = color.isEmpty();
        Color4I fill = def ? DEFAULT_FILL : color;
        Color4I hi = def ? DEFAULT_LIGHT : light;
        Color4I lo = def ? DEFAULT_DARK : dark;
        Color4I tl = inverse ? lo : hi;
        Color4I br = inverse ? hi : lo;
        GuiHelper.fill(graphics, x + 1, y + 1, w - 2, h - 2, fill);
        GuiHelper.fill(graphics, x + 1, y, w - 2, 1, tl);
        GuiHelper.fill(graphics, x, y + 1, 1, h - 2, tl);
        GuiHelper.fill(graphics, x + 1, y + h - 1, w - 2, 1, br);
        GuiHelper.fill(graphics, x + w - 1, y + 1, 1, h - 2, br);
    }

    @Override
    public JsonElement getJson() {
        JsonObject o = new JsonObject();
        o.addProperty("id", "bullet");
        if (!color.isEmpty()) {
            o.add("color", color.getJson());
        }
        return o;
    }

    @Override
    public String toString() {
        return "bullet:" + color;
    }
}
