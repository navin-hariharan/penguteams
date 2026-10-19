package dev.penguteams.core.client.icon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.penguteams.core.client.ui.GuiHelper;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.gui.GuiGraphics;

/** Draws its parent inset by 1px and a 1px outline around it. */
public class IconWithBorder extends IconWithParent {
    public static final Icon BUTTON_GRAY = ColorIcon.of(Color4I.rgb(0x2A2A2A)).withBorder(Color4I.rgb(0x111111), false);
    public static final Icon BUTTON_RED = ColorIcon.of(Color4I.rgb(0xC0392B)).withBorder(Color4I.rgb(0x7A1F16), false);
    public static final Icon BUTTON_GREEN = ColorIcon.of(Color4I.rgb(0x6FAE2E)).withBorder(Color4I.rgb(0x3D6B12), false);
    public static final Icon BUTTON_BLUE = ColorIcon.of(Color4I.rgb(0x5DADE2)).withBorder(Color4I.rgb(0x1F6A99), false);
    public static final Icon BUTTON_ROUND_GRAY = ColorIcon.of(Color4I.rgb(0x2A2A2A)).withBorder(Color4I.rgb(0x111111), true);
    public static final Icon BUTTON_ROUND_RED = ColorIcon.of(Color4I.rgb(0xC0392B)).withBorder(Color4I.rgb(0x7A1F16), true);
    public static final Icon BUTTON_ROUND_GREEN = ColorIcon.of(Color4I.rgb(0x6FAE2E)).withBorder(Color4I.rgb(0x3D6B12), true);
    public static final Icon BUTTON_ROUND_BLUE = ColorIcon.of(Color4I.rgb(0x5DADE2)).withBorder(Color4I.rgb(0x1F6A99), true);

    public final Color4I color;
    public final boolean roundEdges;

    IconWithBorder(Icon parent, Color4I color, boolean roundEdges) {
        super(parent);
        this.color = color;
        this.roundEdges = roundEdges;
    }

    @Override
    public boolean isEmpty() {
        return false;
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        parent.draw(graphics, x + 1, y + 1, w - 2, h - 2);
        GuiHelper.setupDrawing();
        GuiHelper.drawHollowRect(graphics, x, y, w, h, color, roundEdges);
    }

    @Override
    public JsonElement getJson() {
        JsonObject o = new JsonObject();
        o.addProperty("id", "border");
        o.add("icon", parent.getJson());
        o.add("color", color.getJson());
        if (roundEdges) {
            o.addProperty("round_edges", true);
        }
        return o;
    }

    @Override
    public IconWithBorder copy() {
        return new IconWithBorder(parent.copy(), color, roundEdges);
    }

    @Override
    public IconWithBorder withColor(Color4I c) {
        return new IconWithBorder(parent, c, roundEdges);
    }

    @Override
    public IconWithBorder withTint(Color4I c) {
        return new IconWithBorder(parent, color.withTint(c), roundEdges);
    }

    @Override
    public String toString() {
        return getJson().toString();
    }
}
