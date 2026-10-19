package dev.penguteams.core.client.config;

/** Notified when an edit finishes; {@code accepted} is false when the user cancelled (or nothing changed). */
@FunctionalInterface
public interface ConfigCallback {
    void save(boolean accepted);
}
