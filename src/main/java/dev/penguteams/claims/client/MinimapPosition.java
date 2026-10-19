package dev.penguteams.claims.client;

import dev.penguteams.core.config.NameMap;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/** Screen corner / edge the minimap is anchored to. {@code column} 0 = left, 1 = right; {@code row} 0 = top, 1 = middle, 2 = bottom. */
public enum MinimapPosition {
    BOTTOM_LEFT(0, 2),
    LEFT(0, 1),
    TOP_LEFT(0, 0),
    TOP_RIGHT(1, 0),
    RIGHT(1, 1),
    BOTTOM_RIGHT(1, 2);

    public static final NameMap<MinimapPosition> NAME_MAP = NameMap.of(TOP_RIGHT, values()).baseNameKey("penguteams.claims.minimap.position").create();
    private static final int MARGIN = 5;

    public final int column;
    public final int row;

    MinimapPosition(int column, int row) {
        this.column = column;
        this.row = row;
    }

    public boolean isLeft() {
        return column == 0;
    }

    public boolean isBottom() {
        return row == 2;
    }

    public int getX(int screenWidth, int size) {
        return isLeft() ? MARGIN : screenWidth - size - MARGIN;
    }

    public int getY(int screenHeight, int size) {
        return switch (row) {
            case 0 -> MARGIN;
            case 1 -> (screenHeight - size) / 2;
            default -> screenHeight - size - MARGIN;
        };
    }

    /** Restricts the configured pixel offset to one position ({@link #NONE} = every position). */
    public enum OffsetCondition implements Predicate<MinimapPosition> {
        BOTTOM_LEFT(MinimapPosition.BOTTOM_LEFT),
        LEFT(MinimapPosition.LEFT),
        TOP_LEFT(MinimapPosition.TOP_LEFT),
        TOP_RIGHT(MinimapPosition.TOP_RIGHT),
        RIGHT(MinimapPosition.RIGHT),
        BOTTOM_RIGHT(MinimapPosition.BOTTOM_RIGHT),
        NONE(null);

        public static final NameMap<OffsetCondition> NAME_MAP = NameMap.of(NONE, values()).baseNameKey("penguteams.claims.minimap.position").create();

        @Nullable
        private final MinimapPosition only;

        OffsetCondition(@Nullable MinimapPosition only) {
            this.only = only;
        }

        @Override
        public boolean test(MinimapPosition position) {
            return only == null || only == position;
        }
    }
}
