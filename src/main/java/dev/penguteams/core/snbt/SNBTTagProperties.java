package dev.penguteams.core.snbt;

/**
 * Per-key formatting metadata kept by {@link SNBTCompoundTag}: comment text, whether a byte value
 * should be written as a boolean literal, and whether the value is written on one line.
 */
final class SNBTTagProperties {
    static final SNBTTagProperties DEFAULT = new SNBTTagProperties();
    static final int PLAIN = 0;
    static final int BOOL_FALSE = 1;
    static final int BOOL_TRUE = 2;

    int valueType = PLAIN;
    String comment = "";
    boolean singleLine = false;

    SNBTTagProperties copy() {
        SNBTTagProperties p = new SNBTTagProperties();
        p.valueType = valueType;
        p.comment = comment;
        p.singleLine = singleLine;
        return p;
    }
}
