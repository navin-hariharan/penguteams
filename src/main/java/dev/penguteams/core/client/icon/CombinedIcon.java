package dev.penguteams.core.client.icon;

import com.google.gson.JsonElement;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/** Several icons drawn on top of each other, first to last. */
public class CombinedIcon extends Icon {
    public final List<Icon> list;

    CombinedIcon(Collection<Icon> icons) {
        List<Icon> l = new ArrayList<>(icons.size());
        for (Icon i : icons) {
            if (!i.isEmpty()) {
                l.add(i);
            }
        }
        list = List.copyOf(l);
    }

    /** Drops empties; returns empty / the single icon / a combination as appropriate. */
    public static Icon getCombined(Collection<Icon> icons) {
        List<Icon> l = new ArrayList<>(icons.size());
        for (Icon i : icons) {
            if (!i.isEmpty()) {
                l.add(i);
            }
        }
        return switch (l.size()) {
            case 0 -> empty();
            case 1 -> l.get(0);
            default -> new CombinedIcon(l);
        };
    }

    @Override
    public boolean isEmpty() {
        return list.isEmpty();
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        for (Icon i : list) {
            i.draw(graphics, x, y, w, h);
        }
    }

    @Override
    public void drawStatic(GuiGraphics graphics, int x, int y, int w, int h) {
        for (Icon i : list) {
            i.drawStatic(graphics, x, y, w, h);
        }
    }

    @Override
    public void draw3D(GuiGraphics graphics) {
        for (Icon i : list) {
            i.draw3D(graphics);
        }
    }

    @Override
    public Icon withTint(Color4I color) {
        return new CombinedIcon(list.stream().map(i -> i.withTint(color)).toList());
    }

    @Override
    @Nullable
    public Object getIngredient() {
        for (Icon i : list) {
            Object o = i.getIngredient();
            if (o != null) {
                return o;
            }
        }
        return null;
    }

    @Override
    public JsonElement getJson() {
        return toJsonArray(list);
    }

    @Override
    public String toString() {
        return list.stream().map(Object::toString).collect(Collectors.joining(" + "));
    }

    @Override
    public int hashCode() {
        return list.hashCode();
    }

    @Override
    public boolean equals(Object o) {
        return o == this || (o instanceof CombinedIcon c && list.equals(c.list));
    }
}
