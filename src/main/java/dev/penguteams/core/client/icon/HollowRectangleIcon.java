package dev.penguteams.core.client.icon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.penguteams.core.client.ui.GuiHelper;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.gui.GuiGraphics;

/** A 1px outline. */
public class HollowRectangleIcon extends Icon {
    public final Color4I color;
    public boolean roundEdges;

    public HollowRectangleIcon(Color4I color, boolean roundEdges) {
        this.color = color;
        this.roundEdges = roundEdges;
    }

    @Override
    public boolean isEmpty() {
        return color.isEmpty();
    }

    @Override
    public HollowRectangleIcon copy() {
        return new HollowRectangleIcon(color, roundEdges);
    }

    @Override
    public HollowRectangleIcon withColor(Color4I c) {
        return new HollowRectangleIcon(c, roundEdges);
    }

    @Override
    public HollowRectangleIcon withTint(Color4I c) {
        return new HollowRectangleIcon(color.withTint(c), roundEdges);
    }

    @Override
    protected void setProperties(IconProperties p) {
        roundEdges = p.getBoolean("round_edges", roundEdges);
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        GuiHelper.drawHollowRect(graphics, x, y, w, h, color, roundEdges);
    }

    @Override
    public JsonElement getJson() {
        JsonObject o = new JsonObject();
        o.addProperty("id", "hollow_rectangle");
        o.add("color", color.getJson());
        if (roundEdges) {
            o.addProperty("round_edges", true);
        }
        return o;
    }

    @Override
    public String toString() {
        return "hollow_rectangle:" + color + (roundEdges ? "; round_edges=1" : "");
    }
}
