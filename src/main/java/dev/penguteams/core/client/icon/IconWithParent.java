package dev.penguteams.core.client.icon;

import org.jetbrains.annotations.Nullable;

/** Decorator base: wraps another icon. */
public abstract class IconWithParent extends Icon {
    public final Icon parent;

    protected IconWithParent(Icon parent) {
        this.parent = parent;
    }

    @Override
    public boolean isEmpty() {
        return parent.isEmpty();
    }

    @Override
    @Nullable
    public Object getIngredient() {
        return parent.getIngredient();
    }

    @Override
    public double aspectRatio() {
        return parent.aspectRatio();
    }
}
