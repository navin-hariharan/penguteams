package dev.penguteams.web.server;

import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Server-sent events for {@code /api/events}. Publishers may call {@link #publish} from any thread; identical
 * events published within one flush interval are coalesced (the client just refetches what changed). Each
 * subscriber holds one HTTP worker thread while connected and gets a comment line every 15 s as keep-alive.
 */
public final class EventHub {
    private static final String CLOSE = "\u0000close";

    private final int maxSubscribers;
    private final int maxPerSession;
    private final long flushMillis;
    private final Set<Subscriber> subscribers = ConcurrentHashMap.newKeySet();
    private final Map<String, String> pending = new LinkedHashMap<>();
    private volatile ScheduledExecutorService timer;

    private static final class Subscriber {
        final String sessionKey;
        final BlockingQueue<String> queue = new LinkedBlockingQueue<>(512);
        final long since = System.nanoTime();

        Subscriber(String sessionKey) {
            this.sessionKey = sessionKey;
        }
    }

    public EventHub(int maxSubscribers, int maxPerSession, long flushMillis) {
        this.maxSubscribers = maxSubscribers;
        this.maxPerSession = maxPerSession;
        this.flushMillis = flushMillis;
    }

    public EventHub() {
        this(64, 6, 250L);
    }

    public synchronized void start() {
        if (timer != null) {
            return;
        }
        timer = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "PenguTeams Web Events");
            t.setDaemon(true);
            return t;
        });
        timer.scheduleWithFixedDelay(this::flush, flushMillis, flushMillis, TimeUnit.MILLISECONDS);
    }

    public synchronized void stop() {
        if (timer != null) {
            timer.shutdownNow();
            timer = null;
        }
        for (Subscriber s : subscribers) {
            s.queue.offer(CLOSE);
        }
        synchronized (pending) {
            pending.clear();
        }
    }

    /** Queues an event for all subscribers. */
    public void publish(String event, JsonObject data) {
        String frame = "event: " + event + "\ndata: " + Json.string(data) + "\n\n";
        synchronized (pending) {
            pending.putIfAbsent(frame, frame);
        }
        if (timer == null) {
            flush();
        }
    }

    /** Sends all queued events now (normally done by the timer). */
    public void flush() {
        List<String> frames;
        synchronized (pending) {
            if (pending.isEmpty()) {
                return;
            }
            frames = new ArrayList<>(pending.values());
            pending.clear();
        }
        for (Subscriber s : subscribers) {
            for (String f : frames) {
                if (!s.queue.offer(f)) {
                    break;
                }
            }
        }
    }

    /** Disconnects every stream that belongs to one of the given sessions. */
    public void closeSessions(List<String> sessionKeys) {
        for (Subscriber s : subscribers) {
            if (sessionKeys.contains(s.sessionKey)) {
                s.queue.clear();
                s.queue.offer(CLOSE);
            }
        }
    }

    public int subscriberCount() {
        return subscribers.size();
    }

    /** Serves one event stream; blocks until the client goes away, the session is closed or the hub stops. */
    public void serve(HttpExchange ex, Session session) throws IOException {
        // A reloaded or closed tab is only noticed on the next write (up to 15 s later). Instead of refusing the new
        // stream, close the oldest streams of the same session: the newest tab is the one the player is looking at.
        List<Subscriber> mine = subscribers.stream().filter(s -> s.sessionKey.equals(session.key()))
                .sorted(java.util.Comparator.comparingLong(s -> s.since)).toList();
        for (int i = 0; i <= mine.size() - maxPerSession; i++) {
            Subscriber old = mine.get(i);
            old.queue.clear();
            old.queue.offer(CLOSE);
            subscribers.remove(old);
        }
        if (subscribers.size() >= maxSubscribers) {
            throw new ApiException(503, "too many event streams");
        }
        Subscriber sub = new Subscriber(session.key());
        subscribers.add(sub);
        try {
            ex.getResponseHeaders().set("Content-Type", "text/event-stream; charset=utf-8");
            ex.getResponseHeaders().set("Cache-Control", "no-cache");
            ex.getResponseHeaders().set("X-Accel-Buffering", "no");
            ex.sendResponseHeaders(200, 0);
            OutputStream out = ex.getResponseBody();
            write(out, "retry: 5000\n: connected\n\n");
            while (true) {
                String frame;
                try {
                    frame = sub.queue.poll(15, TimeUnit.SECONDS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
                if (CLOSE.equals(frame) || session.isExpired(System.currentTimeMillis())) {
                    break;
                }
                write(out, frame == null ? ": ping\n\n" : frame);
            }
        } catch (IOException ignored) {
            // client disconnected
        } finally {
            subscribers.remove(sub);
        }
    }

    private static void write(OutputStream out, String s) throws IOException {
        out.write(s.getBytes(StandardCharsets.UTF_8));
        out.flush();
    }
}
