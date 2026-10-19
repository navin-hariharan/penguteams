package dev.penguteams.teams.api;

import net.minecraft.network.chat.Component;

import java.util.UUID;

/** One line of team chat. A nil {@link #sender()} ({@code Util.NIL_UUID}) marks a system message. */
public interface TeamMessage {
    UUID sender();

    /** Epoch millis. */
    long date();

    Component text();
}
