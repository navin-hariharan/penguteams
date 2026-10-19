package dev.penguteams.core.client.icon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Nine-slice scaling of a region of a texture: corners stay at {@code corner} pixels, edges and the
 * centre stretch.
 */
public class PartIcon extends IconWithParent {
    public int textureWidth;
    public int textureHeight;
    public int textureU;
    public int textureV;
    public int corner;
    public int subWidth;
    public int subHeight;
    private Icon whole;
    private Icon top, bottom, left, right, topLeft, topRight, bottomLeft, bottomRight, centre;

    public PartIcon(Icon icon, int u, int v, int subWidth, int subHeight, int corner, int textureWidth, int textureHeight) {
        super(icon);
        this.textureU = u;
        this.textureV = v;
        this.subWidth = subWidth;
        this.subHeight = subHeight;
        this.corner = corner;
        this.textureWidth = textureWidth;
        this.textureHeight = textureHeight;
        updateParts();
    }

    public PartIcon(Icon icon, int u, int v, int w, int h, int corner) {
        this(icon, u, v, w, h, corner, 256, 256);
    }

    public PartIcon(String iconId, int u, int v, int w, int h, int corner, int textureWidth, int textureHeight) {
        this(Icon.getIcon(iconId), u, v, w, h, corner, textureWidth, textureHeight);
    }

    public PartIcon(Icon icon) {
        this(icon, 0, 0, 256, 256, 6);
    }

    /** The whole texture, nine-sliced. */
    public static PartIcon wholeTexture(String textureId, int textureWidth, int textureHeight, int corner) {
        return new PartIcon(textureId, 0, 0, textureWidth, textureHeight, corner, textureWidth, textureHeight);
    }

    private Icon slice(int x, int y, int w, int h) {
        return parent.withUV(textureU + x, textureV + y, w, h, textureWidth, textureHeight);
    }

    public void updateParts() {
        int c = corner;
        int mw = subWidth - c * 2;
        int mh = subHeight - c * 2;
        whole = slice(0, 0, subWidth, subHeight);
        topLeft = slice(0, 0, c, c);
        top = slice(c, 0, mw, c);
        topRight = slice(subWidth - c, 0, c, c);
        left = slice(0, c, c, mh);
        centre = slice(c, c, mw, mh);
        right = slice(subWidth - c, c, c, mh);
        bottomLeft = slice(0, subHeight - c, c, c);
        bottom = slice(c, subHeight - c, mw, c);
        bottomRight = slice(subWidth - c, subHeight - c, c, c);
    }

    @Override
    public PartIcon copy() {
        return new PartIcon(parent.copy(), textureU, textureV, subWidth, subHeight, corner, textureWidth, textureHeight);
    }

    @Override
    public PartIcon withColor(Color4I color) {
        return new PartIcon(parent.withColor(color), textureU, textureV, subWidth, subHeight, corner, textureWidth, textureHeight);
    }

    @Override
    public PartIcon withTint(Color4I color) {
        return new PartIcon(parent.withTint(color), textureU, textureV, subWidth, subHeight, corner, textureWidth, textureHeight);
    }

    @Override
    protected void setProperties(IconProperties p) {
        textureU = p.getInt("x", textureU);
        textureV = p.getInt("y", textureV);
        subWidth = p.getInt("width", subWidth);
        subHeight = p.getInt("height", subHeight);
        corner = p.getInt("corner", corner);
        textureWidth = p.getInt("texture_w", textureWidth);
        textureHeight = p.getInt("texture_h", textureHeight);
        String pos = p.getString("pos", "");
        if (!pos.isEmpty()) {
            String[] s = pos.split(",");
            if (s.length == 4) {
                try {
                    textureU = Integer.parseInt(s[0].trim());
                    textureV = Integer.parseInt(s[1].trim());
                    subWidth = Integer.parseInt(s[2].trim());
                    subHeight = Integer.parseInt(s[3].trim());
                } catch (NumberFormatException ignored) {
                    // keep previous values
                }
            }
        }
        updateParts();
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        if (w == subWidth && h == subHeight) {
            whole.draw(graphics, x, y, w, h);
            return;
        }
        int c = Math.min(corner, Math.min(w, h) / 2);
        int mw = w - c * 2;
        int mh = h - c * 2;
        topLeft.draw(graphics, x, y, c, c);
        top.draw(graphics, x + c, y, mw, c);
        topRight.draw(graphics, x + w - c, y, c, c);
        left.draw(graphics, x, y + c, c, mh);
        centre.draw(graphics, x + c, y + c, mw, mh);
        right.draw(graphics, x + w - c, y + c, c, mh);
        bottomLeft.draw(graphics, x, y + h - c, c, c);
        bottom.draw(graphics, x + c, y + h - c, mw, c);
        bottomRight.draw(graphics, x + w - c, y + h - c, c, c);
    }

    @Override
    public JsonElement getJson() {
        JsonObject o = new JsonObject();
        o.addProperty("id", "part");
        o.add("parent", parent.getJson());
        o.addProperty("x", textureU);
        o.addProperty("y", textureV);
        o.addProperty("width", subWidth);
        o.addProperty("height", subHeight);
        o.addProperty("corner", corner);
        o.addProperty("texture_width", textureWidth);
        o.addProperty("texture_height", textureHeight);
        return o;
    }

    @Override
    public String toString() {
        return getJson().toString();
    }
}
