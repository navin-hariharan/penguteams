package dev.penguteams.core.client.ui;

public enum ThemeManager {
    INSTANCE;

    public Theme getActiveTheme() {
        return NordTheme.THEME;
    }
}
