package dev.penguteams.core.client.ui.input;

/**
 * Mouse button identifiers (GLFW button ids). Instances are interned, so {@code ==} comparison works.
 */
public final class MouseButton {
    private static final MouseButton[] ALL = new MouseButton[16];

    static {
        for (int i = 0; i < ALL.length; i++) {
            ALL[i] = new MouseButton(i);
        }
    }

    public static final MouseButton LEFT = ALL[0];
    public static final MouseButton RIGHT = ALL[1];
    public static final MouseButton MIDDLE = ALL[2];
    public static final MouseButton BACK = ALL[3];
    public static final MouseButton NEXT = ALL[4];

    public final int id;

    private MouseButton(int id) {
        this.id = id;
    }

    public static MouseButton get(int id) {
        return id >= 0 && id < ALL.length ? ALL[id] : ALL[ALL.length - 1];
    }

    public boolean isLeft() {
        return id == 0;
    }

    public boolean isRight() {
        return id == 1;
    }

    public int getId() {
        return id;
    }

    @Override
    public int hashCode() {
        return id;
    }

    @Override
    public String toString() {
        return "MouseButton[" + id + "]";
    }
}
