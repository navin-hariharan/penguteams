package dev.penguteams.claims.client.map;

import dev.penguteams.claims.ClaimsModule;

/** A unit of map work, run either on the map worker thread or from the client task queue. */
@FunctionalInterface
public interface MapTask extends Runnable {
    void runMapTask() throws Exception;

    @Override
    default void run() {
        try {
            runMapTask();
        } catch (Exception ex) {
            ClaimsModule.LOGGER.error("Map task {} failed", this, ex);
        }
    }

    /** When true, the queue stops taking further tasks in the same batch after this one (used for big network jobs). */
    default boolean cancelOtherTasks() {
        return false;
    }
}
