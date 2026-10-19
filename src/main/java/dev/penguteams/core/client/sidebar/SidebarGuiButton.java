package dev.penguteams.core.client.sidebar;

/** A sidebar button's place in the user's layout (persisted in penguteams-client.snbt). */
public class SidebarGuiButton {
    private final RegisteredSidebarButton button;
    private GridLocation gridLocation;
    private boolean enabled;
    /** Last drawn screen position (updated while rendering). */
    public int x;
    public int y;

    public SidebarGuiButton(GridLocation location, boolean enabled, RegisteredSidebarButton button) {
        this.gridLocation = location;
        this.enabled = enabled;
        this.button = button;
    }

    public RegisteredSidebarButton getSidebarButton() {
        return button;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public GridLocation getGridLocation() {
        return gridLocation;
    }

    public void setGridLocation(GridLocation location) {
        gridLocation = location;
    }

    public void setGridLocation(int x, int y) {
        gridLocation = new GridLocation(x, y);
    }

    @Override
    public String toString() {
        return button.getId().toString();
    }
}
