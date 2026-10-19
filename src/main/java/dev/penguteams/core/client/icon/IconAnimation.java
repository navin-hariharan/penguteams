package dev.penguteams.core.client.icon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Cycles through its frames, one per second. */
public class IconAnimation extends Icon {
    public final List<Icon> list;

    private IconAnimation(List<Icon> frames) {
        list = List.copyOf(frames);
    }

    /** Nested animations are flattened. */
    public static Icon fromList(List<Icon> icons, boolean includeEmpty) {
        List<Icon> frames = new ArrayList<>(icons.size());
        for (Icon icon : icons) {
            if (icon instanceof IconAnimation anim) {
                for (Icon f : anim.list) {
                    if (includeEmpty || !f.isEmpty()) {
                        frames.add(f);
                    }
                }
            } else if (includeEmpty || !icon.isEmpty()) {
                frames.add(icon);
            }
        }
        return switch (frames.size()) {
            case 0 -> empty();
            case 1 -> frames.get(0);
            default -> new IconAnimation(frames);
        };
    }

    private Icon current() {
        return list.get((int) ((System.currentTimeMillis() / 1000L) % list.size()));
    }

    @Override
    public boolean isEmpty() {
        return list.isEmpty();
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        if (!list.isEmpty()) {
            current().draw(graphics, x, y, w, h);
        }
    }

    @Override
    public void drawStatic(GuiGraphics graphics, int x, int y, int w, int h) {
        if (!list.isEmpty()) {
            list.get(0).drawStatic(graphics, x, y, w, h);
        }
    }

    @Override
    public void draw3D(GuiGraphics graphics) {
        if (!list.isEmpty()) {
            current().draw3D(graphics);
        }
    }

    @Override
    @Nullable
    public Object getIngredient() {
        return list.isEmpty() ? null : current().getIngredient();
    }

    @Override
    public JsonElement getJson() {
        JsonObject o = new JsonObject();
        o.addProperty("id", "animation");
        o.add("icons", toJsonArray(list));
        return o;
    }

    @Override
    public String toString() {
        return getJson().toString();
    }

    @Override
    public int hashCode() {
        return list.hashCode();
    }

    @Override
    public boolean equals(Object o) {
        return o == this || (o instanceof IconAnimation a && list.equals(a.list));
    }
}
