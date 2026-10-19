package dev.penguteams.claims.client;

import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.client.map.MapTask;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Main-thread queue of map tasks, drained a batch at a time every few ticks. */
public final class ClientTaskQueue {
    private static final ArrayDeque<MapTask> QUEUE = new ArrayDeque<>();

    private ClientTaskQueue() {
    }

    public static synchronized void queue(MapTask task) {
        QUEUE.addLast(task);
    }

    public static synchronized int queueSize() {
        return QUEUE.size();
    }

    /** Runs up to {@code task_queue_max} tasks; stops early after a task that asks for it. */
    public static void runQueuedTasks() {
        List<MapTask> batch = new ArrayList<>();
        synchronized (ClientTaskQueue.class) {
            int max = Math.min(QUEUE.size(), ClaimsClientConfig.TASK_QUEUE_MAX.get());
            for (int i = 0; i < max; i++) {
                MapTask t = QUEUE.pollFirst();
                if (t == null) {
                    break;
                }
                batch.add(t);
                if (t.cancelOtherTasks()) {
                    break;
                }
            }
        }
        batch.forEach(ClientTaskQueue::runSafely);
    }

    /** Runs everything still queued (used on logout so nothing is lost). */
    public static void flushTasks() {
        while (true) {
            MapTask t;
            synchronized (ClientTaskQueue.class) {
                t = QUEUE.pollFirst();
            }
            if (t == null) {
                return;
            }
            runSafely(t);
        }
    }

    public static synchronized void clear() {
        QUEUE.clear();
    }

    private static void runSafely(MapTask task) {
        try {
            task.runMapTask();
        } catch (Exception ex) {
            ClaimsModule.LOGGER.error("Queued map task {} failed", task, ex);
        }
    }
}
