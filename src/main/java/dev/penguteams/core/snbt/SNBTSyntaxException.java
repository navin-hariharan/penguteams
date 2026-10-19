package dev.penguteams.core.snbt;

/**
 * Thrown when an SNBT document cannot be parsed. The message carries a "row:column" hint.
 */
public class SNBTSyntaxException extends IllegalStateException {
    public SNBTSyntaxException(String message) {
        super(message);
    }
}
