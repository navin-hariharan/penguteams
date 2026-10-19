package dev.penguteams.core.snbt;

/**
 * Thrown when the parser runs out of input in the middle of a value.
 */
public class SNBTEOFException extends SNBTSyntaxException {
    public SNBTEOFException() {
        super("Reached the end of the input while a value was still open");
    }
}
