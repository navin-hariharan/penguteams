package dev.penguteams.core.client.icon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.gui.GuiGraphics;

/** Draws its parent shrunk by {@code padding} pixels on every side. */
public class IconWithPadding extends IconWithParent {
    public final int padding;

    IconWithPadding(Icon parent, int padding) {
        super(parent);
        this.padding = padding;
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        parent.draw(graphics, x + padding, y + padding, w - padding * 2, h - padding * 2);
    }

    @Override
    public void drawStatic(GuiGraphics graphics, int x, int y, int w, int h) {
        parent.drawStatic(graphics, x + padding, y + padding, w - padding * 2, h - padding * 2);
    }

    @Override
    public JsonElement getJson() {
        JsonObject o = new JsonObject();
        o.addProperty("id", "padding");
        o.addProperty("padding", padding);
        o.add("parent", parent.getJson());
        return o;
    }

    @Override
    public IconWithPadding copy() {
        return new IconWithPadding(parent.copy(), padding);
    }

    @Override
    public IconWithPadding withColor(Color4I c) {
        return new IconWithPadding(parent.withColor(c), padding);
    }

    @Override
    public IconWithPadding withTint(Color4I c) {
        return new IconWithPadding(parent.withTint(c), padding);
    }

    @Override
    public String toString() {
        return parent + "; padding=" + padding;
    }
}
