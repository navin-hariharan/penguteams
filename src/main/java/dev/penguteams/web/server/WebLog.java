package dev.penguteams.web.server;

import java.util.function.BiConsumer;

/**
 * Logging indirection so the HTTP core has no dependency on the game's logger. The mod installs an SLF4J
 * backed sink; stand-alone tests print to stderr. Never pass tokens or cookie values to these methods.
 */
public final class WebLog {
    public enum Level { DEBUG, INFO, WARN, ERROR }

    private static volatile BiConsumer<Level, String> sink = (level, msg) -> {
        if (level != Level.DEBUG) {
            System.err.println("[web/" + level + "] " + msg);
        }
    };

    private WebLog() {
    }

    public static void setSink(BiConsumer<Level, String> newSink) {
        sink = newSink;
    }

    public static void info(String msg) {
        sink.accept(Level.INFO, msg);
    }

    public static void warn(String msg) {
        sink.accept(Level.WARN, msg);
    }

    public static void error(String msg, Throwable t) {
        sink.accept(Level.ERROR, msg + ": " + t);
    }
}
