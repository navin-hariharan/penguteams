package dev.penguteams.core.client.ui;

import java.util.function.BiConsumer;
import java.util.function.ToIntFunction;

/**
 * Positions a panel's widgets along one axis. {@link Panel#align(WidgetLayout)} returns the total
 * length used (pre + sizes + spacings + post).
 */
@FunctionalInterface
public interface WidgetLayout {
    Padding NO_PADDING = new Padding(0, 0);
    WidgetLayout NONE = panel -> 0;
    WidgetLayout VERTICAL = new Vertical(0, 0, 0);
    WidgetLayout HORIZONTAL = new Horizontal(0, 0, 0);

    int align(Panel panel);

    /** Extra space (pre + post) added to the panel's content size by the last {@link #align}. */
    default Padding getLayoutPadding() {
        return NO_PADDING;
    }

    abstract class _Simple implements WidgetLayout {
        protected final int pre;
        protected final int spacing;
        protected final int post;
        protected int padding;
        private final ToIntFunction<Widget> size;
        private final BiConsumer<Widget, Integer> place;

        protected _Simple(int pre, int spacing, int post, ToIntFunction<Widget> size, BiConsumer<Widget, Integer> place) {
            this.pre = pre;
            this.spacing = spacing;
            this.post = post;
            this.size = size;
            this.place = place;
        }

        @Override
        public int align(Panel panel) {
            int pos = pre;
            boolean any = false;
            for (Widget w : panel.widgets) {
                place.accept(w, pos);
                pos += size.applyAsInt(w) + spacing;
                any = true;
            }
            if (any) {
                pos -= spacing;
            }
            padding = pre + post;
            return pos + post;
        }
    }

    class Vertical extends _Simple {
        public Vertical(int pre, int spacing, int post) {
            super(pre, spacing, post, Widget::getHeight, Widget::setY);
        }

        @Override
        public Padding getLayoutPadding() {
            return new Padding(padding, 0);
        }
    }

    class Horizontal extends _Simple {
        public Horizontal(int pre, int spacing, int post) {
            super(pre, spacing, post, Widget::getWidth, Widget::setX);
        }

        @Override
        public Padding getLayoutPadding() {
            return new Padding(0, padding);
        }
    }

    record Padding(int vertical, int horizontal) {
    }
}
