package dev.penguteams.core.client.ui;

public enum WidgetType {
    NORMAL,
    MOUSE_OVER,
    DISABLED;

    public static WidgetType mouseOver(boolean over) {
        return over ? MOUSE_OVER : NORMAL;
    }
}
