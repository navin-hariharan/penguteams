package dev.penguteams.core.client.util;

import dev.penguteams.core.client.ui.Widget;
import net.minecraft.client.renderer.Rect2i;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/** An ingredient (ItemStack / FluidStack) shown by a widget, with its screen area, for recipe viewers. */
public record PositionedIngredient(Object ingredient, Rect2i area, boolean tooltip) {
    public static Optional<PositionedIngredient> of(@Nullable Object ingredient, Widget widget, boolean tooltip) {
        if (ingredient == null) {
            return Optional.empty();
        }
        return Optional.of(new PositionedIngredient(ingredient, new Rect2i(widget.getX(), widget.getY(), widget.width, widget.height), tooltip));
    }

    public static Optional<PositionedIngredient> of(@Nullable Object ingredient, Widget widget) {
        return of(ingredient, widget, false);
    }
}
