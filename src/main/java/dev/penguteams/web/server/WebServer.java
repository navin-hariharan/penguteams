package dev.penguteams.web.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The embedded HTTP server ({@code com.sun.net.httpserver}). Knows nothing about Minecraft: game endpoints are
 * registered on {@link #router()} by the mod, and tests register their own.
 * <p>
 * Request pipeline: {@code /auth} (token login) → {@code /api/*} (session cookie, CSRF header for POST,
 * admin check, JSON body, routing) → static files for everything else.
 */
public final class WebServer {
    public static final String COOKIE = "pengu_session";
    public static final String CSRF_HEADER = "X-Pengu-CSRF";
    private static final int MAX_BODY = 256 * 1024;

    /** Called before every API request with a session; may update it or throw {@link ApiException} (e.g. 401). */
    @FunctionalInterface
    public interface SessionRefresher {
        void refresh(Session session);
    }

    private final Router router = new Router();
    private final SessionManager sessions;
    private final EventHub events;
    private final StaticFiles statics;
    private final RateLimiter authLimiter;
    private volatile boolean secureCookies = false;
    private volatile SessionRefresher refresher = s -> {
    };
    @Nullable
    private HttpServer http;
    @Nullable
    private ExecutorService executor;
    private volatile InetSocketAddress boundAddress;

    public WebServer(SessionManager sessions, EventHub events, StaticFiles statics, RateLimiter authLimiter) {
        this.sessions = sessions;
        this.events = events;
        this.statics = statics;
        this.authLimiter = authLimiter;
        router.post("/api/logout", Router.Access.SESSION, this::logout);
    }

    public Router router() {
        return router;
    }

    public SessionManager sessions() {
        return sessions;
    }

    public EventHub events() {
        return events;
    }

    public void setSecureCookies(boolean secure) {
        this.secureCookies = secure;
    }

    public void setSessionRefresher(SessionRefresher refresher) {
        this.refresher = refresher;
    }

    public synchronized boolean isRunning() {
        return http != null;
    }

    /** The address actually bound (useful when port 0 was requested). */
    public InetSocketAddress address() {
        return boundAddress;
    }

    public synchronized void start(String bindAddress, int port) throws IOException {
        if (http != null) {
            throw new IllegalStateException("already running");
        }
        InetAddress addr = bindAddress == null || bindAddress.isBlank() ? null : InetAddress.getByName(bindAddress.trim());
        HttpServer server = HttpServer.create(addr == null ? new InetSocketAddress(port) : new InetSocketAddress(addr, port), 64);
        AtomicInteger n = new AtomicInteger();
        ExecutorService ex = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "PenguTeams Web #" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
        server.setExecutor(ex);
        server.createContext("/", this::handle);
        server.start();
        events.start();
        http = server;
        executor = ex;
        boundAddress = server.getAddress();
    }

    public synchronized void stop() {
        events.stop();
        if (http != null) {
            http.stop(1);
            http = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            try {
                executor.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            executor = null;
        }
    }

    // ---------------------------------------------------------------- pipeline

    private void handle(HttpExchange ex) {
        String path = ex.getRequestURI().getPath();
        try {
            securityHeaders(ex.getResponseHeaders());
            if (path == null) {
                throw ApiException.badRequest("bad path");
            }
            if (path.equals("/auth")) {
                auth(ex);
            } else if (path.startsWith("/api/")) {
                api(ex, path);
            } else {
                staticFile(ex, path);
            }
        } catch (ApiException ae) {
            sendSafely(ex, ApiResponse.json(ae.status(), Json.obj("error", ae.getMessage())));
        } catch (Throwable t) {
            WebLog.error("Web request " + ex.getRequestMethod() + " " + path + " failed", t);
            sendSafely(ex, ApiResponse.json(500, Json.obj("error", "internal error")));
        } finally {
            ex.close();
        }
    }

    private void api(HttpExchange ex, String path) throws Exception {
        String method = ex.getRequestMethod().toUpperCase(Locale.ROOT);
        Session session = sessions.find(cookie(ex.getRequestHeaders(), COOKIE));
        Router.Match match = router.match(method, path);
        boolean events = path.equals("/api/events") && (method.equals("GET") || method.equals("HEAD"));
        if (match == null && !events) {
            throw new ApiException(router.pathExists(path) ? 405 : 404, router.pathExists(path) ? "method not allowed" : "unknown endpoint");
        }
        Router.Access access = events ? Router.Access.SESSION : match.route().access();
        if (access != Router.Access.PUBLIC || session != null) {
            if (session == null) {
                throw new ApiException(401, "unauthorized");
            }
            refresher.refresh(session);
        }
        if (events) {
            this.events.serve(ex, session);
            return;
        }
        JsonObject body = new JsonObject();
        if (method.equals("POST")) {
            if (session != null && !SessionManager.secretEquals(ex.getRequestHeaders().getFirst(CSRF_HEADER), session.csrf())) {
                throw new ApiException(403, "invalid csrf token");
            }
            body = Json.parseObject(readBody(ex.getRequestBody()));
        }
        if (access == Router.Access.ADMIN && !session.admin()) {
            throw new ApiException(403, "forbidden");
        }
        ApiRequest req = new ApiRequest(method, path, parseQuery(ex.getRequestURI().getRawQuery()), match.params(), body, session,
                headerOr(ex.getRequestHeaders(), "Host", ""), remote(ex));
        Object result = match.route().handler().handle(req);
        ApiResponse resp;
        if (result instanceof ApiResponse r) {
            resp = r;
        } else if (result instanceof JsonElement je) {
            resp = ApiResponse.json(200, je);
        } else if (result == null) {
            resp = ApiResponse.json(200, Json.ok());
        } else {
            resp = ApiResponse.json(200, Json.of(result));
        }
        if (!resp.headers.containsKey("Cache-Control")) {
            resp.header("Cache-Control", "no-store");
        }
        send(ex, resp);
    }

    private Object logout(ApiRequest req) {
        Session s = req.session();
        sessions.revoke(s);
        events.closeSessions(List.of(s.key()));
        return ApiResponse.json(200, Json.ok()).header("Set-Cookie", clearCookie());
    }

    private void auth(HttpExchange ex) throws IOException {
        String ip = remote(ex);
        if (!authLimiter.tryAcquire(ip)) {
            WebLog.warn("Too many web login attempts from " + ip);
            send(ex, html(429, "Too many attempts", "Too many login attempts from your address. Please wait a few minutes and try again."));
            return;
        }
        String token = parseQuery(ex.getRequestURI().getRawQuery()).get("token");
        var created = sessions.redeem(token);
        if (created.isEmpty()) {
            send(ex, html(403, "Link expired", "This login link is invalid, has already been used or has expired. "
                    + "Run <code>/penguteams web</code> in game to get a new one."));
            return;
        }
        Session s = created.get().session();
        WebLog.info("Web panel login: " + s.playerName() + (s.admin() ? " (admin)" : "") + " from " + ip);
        long maxAge = Math.max(60, (s.expiresAt() - System.currentTimeMillis()) / 1000L);
        ApiResponse r = new ApiResponse(302, "text/plain; charset=utf-8", new byte[0])
                .header("Location", "/")
                .header("Cache-Control", "no-store")
                .header("Set-Cookie", COOKIE + "=" + created.get().cookieValue() + "; Max-Age=" + maxAge
                        + "; Path=/; HttpOnly; SameSite=Lax" + (secureCookies ? "; Secure" : ""));
        send(ex, r);
    }

    private void staticFile(HttpExchange ex, String path) throws IOException {
        String method = ex.getRequestMethod().toUpperCase(Locale.ROOT);
        if (!method.equals("GET") && !method.equals("HEAD")) {
            throw new ApiException(405, "method not allowed");
        }
        StaticFiles.File f = statics.get(path);
        if (f == null) {
            throw ApiException.notFound("not found");
        }
        send(ex, new ApiResponse(200, f.contentType(), f.data()).header("Cache-Control", "no-cache"));
    }

    // ---------------------------------------------------------------- helpers

    private String clearCookie() {
        return COOKIE + "=; Max-Age=0; Path=/; HttpOnly; SameSite=Lax" + (secureCookies ? "; Secure" : "");
    }

    private static void securityHeaders(Headers h) {
        h.set("X-Content-Type-Options", "nosniff");
        h.set("Referrer-Policy", "no-referrer");
        h.set("X-Frame-Options", "SAMEORIGIN");
    }

    private static void send(HttpExchange ex, ApiResponse r) throws IOException {
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", r.contentType);
        r.headers.forEach(h::add);
        boolean head = ex.getRequestMethod().equalsIgnoreCase("HEAD");
        if (head || r.status == 302 || r.status == 304 || r.body.length == 0) {
            ex.sendResponseHeaders(r.status, -1);
            return;
        }
        ex.sendResponseHeaders(r.status, r.body.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(r.body);
        }
    }

    private static void sendSafely(HttpExchange ex, ApiResponse r) {
        try {
            if (ex.getResponseCode() == -1) {
                send(ex, r);
            }
        } catch (IOException ignored) {
            // client went away
        }
    }

    static ApiResponse html(int status, String title, String messageHtml) {
        String page = "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>" + title + "</title><style>body{margin:0;min-height:100vh;display:grid;place-items:center;background:#16181d;color:#e6e8ee;"
                + "font:16px/1.5 system-ui,sans-serif}main{max-width:32rem;padding:2rem;border-radius:12px;background:#1f232b}h1{font-size:1.3rem;margin:0 0 .5rem}"
                + "code{background:#2b303a;padding:.1rem .35rem;border-radius:4px}</style></head><body><main><h1>" + title + "</h1><p>" + messageHtml
                + "</p></main></body></html>";
        return new ApiResponse(status, "text/html; charset=utf-8", page.getBytes(StandardCharsets.UTF_8)).header("Cache-Control", "no-store");
    }

    private static byte[] readBody(InputStream in) throws IOException {
        byte[] data = in.readNBytes(MAX_BODY + 1);
        if (data.length > MAX_BODY) {
            throw new ApiException(413, "request body too large");
        }
        return data;
    }

    static Map<String, String> parseQuery(@Nullable String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isEmpty()) {
            return map;
        }
        for (String part : raw.split("&")) {
            if (part.isEmpty()) {
                continue;
            }
            int eq = part.indexOf('=');
            try {
                String k = URLDecoder.decode(eq < 0 ? part : part.substring(0, eq), StandardCharsets.UTF_8);
                String v = eq < 0 ? "" : URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8);
                map.putIfAbsent(k, v);
            } catch (IllegalArgumentException ignored) {
                // malformed escape: skip
            }
        }
        return map;
    }

    @Nullable
    static String cookie(Headers headers, String name) {
        List<String> values = headers.get("Cookie");
        if (values == null) {
            return null;
        }
        for (String line : values) {
            for (String part : line.split(";")) {
                String p = part.trim();
                if (p.startsWith(name + "=")) {
                    return p.substring(name.length() + 1).trim();
                }
            }
        }
        return null;
    }

    private static String headerOr(Headers h, String name, String def) {
        String v = h.getFirst(name);
        return v == null ? def : v;
    }

    private static String remote(HttpExchange ex) {
        InetSocketAddress a = ex.getRemoteAddress();
        return a == null || a.getAddress() == null ? "unknown" : a.getAddress().getHostAddress();
    }
}
