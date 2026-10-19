import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.penguteams.web.map.ChunkSample;
import dev.penguteams.web.map.RegionData;
import dev.penguteams.web.map.TileStore;
import dev.penguteams.web.server.ApiException;
import dev.penguteams.web.server.ApiResponse;
import dev.penguteams.web.server.EventHub;
import dev.penguteams.web.server.Json;
import dev.penguteams.web.server.RateLimiter;
import dev.penguteams.web.server.Router;
import dev.penguteams.web.server.SessionManager;
import dev.penguteams.web.server.StaticFiles;
import dev.penguteams.web.server.WebServer;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/**
 * Stand-alone tests for the Minecraft-free part of the web module (HTTP core, sessions, CSRF, SSE, static files,
 * tiles). Run with tools/webtest/run.sh – it compiles the classes against Gson only and talks real HTTP.
 */
public final class WebTest {
    static int passed = 0;
    static int failed = 0;
    static String base;
    static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(5)).build();

    public static void main(String[] args) throws Exception {
        Path webRoot = Path.of(args.length > 0 ? args[0] : "src/main/resources/web");
        Path tmp = Files.createTempDirectory("pengu-webtest");
        AtomicLong clock = new AtomicLong(System.currentTimeMillis());

        SessionManager sessions = new SessionManager(3_600_000L, clock::get);
        sessions.load(tmp.resolve("sessions.json"));
        EventHub hub = new EventHub(8, 2, 50L);
        RateLimiter limiter = new RateLimiter(10, 60_000L, clock::get);
        WebServer server = new WebServer(sessions, hub, StaticFiles.directory(webRoot), limiter);
        TileStore tiles = new TileStore(tmp.resolve("webmap"), 4, 1);

        Router r = server.router();
        r.get("/api/session", Router.Access.SESSION, req -> Json.obj("player", Json.obj("uuid", req.session().playerId(), "name", req.session().playerName()),
                "admin", req.session().admin(), "csrf", req.session().csrf()));
        r.post("/api/echo", Router.Access.SESSION, req -> Json.obj("ok", true, "body", req.body()));
        r.post("/api/refuse", Router.Access.SESSION, req -> Json.refused("nope"));
        r.get("/api/admin/secret", Router.Access.ADMIN, req -> Json.obj("secret", 42));
        r.get("/api/teams/{id}/messages", Router.Access.SESSION, req -> Json.obj("id", req.param("id"), "since", req.queryLong("since", 0)));
        r.get("/api/boom", Router.Access.SESSION, req -> {
            throw new IllegalStateException("kaboom");
        });
        r.get("/api/map/tile/{tile*}", Router.Access.SESSION, req -> {
            String t = req.param("tile");
            var m = Pattern.compile("^([^/]+)/(-?\\d+)/(-?\\d+)\\.png$").matcher(t);
            if (!m.matches()) {
                throw ApiException.badRequest("bad tile path");
            }
            String dim = m.group(1).replaceFirst("~", ":");
            byte[] png = tiles.getTile(dim, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            if (png == null) {
                throw ApiException.notFound("no map data");
            }
            return ApiResponse.png(png).header("Cache-Control", "max-age=30");
        });

        server.start("127.0.0.1", 0);
        base = "http://127.0.0.1:" + server.address().getPort();
        System.out.println("Test server on " + base);
        try {
            // ------------------------------------------------ static files
            var res = get("/", null);
            check("static index 200", res.statusCode() == 200 && res.body().toLowerCase().contains("<!doctype html"));
            check("static index html type", res.headers().firstValue("Content-Type").orElse("").startsWith("text/html"));
            res = get("/app.js", null);
            check("static js type", res.statusCode() == 200 && res.headers().firstValue("Content-Type").orElse("").startsWith("text/javascript"));
            check("nosniff header", res.headers().firstValue("X-Content-Type-Options").orElse("").equals("nosniff"));
            check("traversal blocked", get("/../build.gradle", null).statusCode() == 404);
            check("encoded traversal blocked", get("/%2e%2e/build.gradle", null).statusCode() == 404);
            check("hidden blocked", get("/.git/config", null).statusCode() == 404);
            check("missing static 404", get("/nope.js", null).statusCode() == 404);
            check("static POST 405", post("/index.html", null, null, "{}").statusCode() == 405);

            // ------------------------------------------------ auth flow
            res = get("/api/session", null);
            check("no cookie -> 401", res.statusCode() == 401 && json(res).get("error").getAsString().equals("unauthorized"));
            check("unknown session cookie -> 401", get("/api/session", "bogus").statusCode() == 401);
            res = get("/auth?token=nope", null);
            check("bad token -> 403 html", res.statusCode() == 403 && res.body().contains("/penguteams web"));

            UUID alice = UUID.randomUUID();
            String token = sessions.issueToken(alice, "Alice", false, 600_000L);
            res = get("/auth?token=" + token, null);
            String setCookie = res.headers().firstValue("Set-Cookie").orElse("");
            check("login -> 302 /", res.statusCode() == 302 && res.headers().firstValue("Location").orElse("").equals("/"));
            check("cookie flags", setCookie.startsWith("pengu_session=") && setCookie.contains("HttpOnly") && setCookie.contains("SameSite=Lax") && setCookie.contains("Path=/"));
            String cookie = setCookie.substring("pengu_session=".length(), setCookie.indexOf(';'));
            check("token is single use", get("/auth?token=" + token, null).statusCode() == 403);
            check("session hash != cookie", sessions.find(cookie) != null && !sessions.find(cookie).key().equals(cookie));

            res = get("/api/session", cookie);
            JsonObject sess = json(res);
            check("session 200", res.statusCode() == 200 && sess.getAsJsonObject("player").get("name").getAsString().equals("Alice"));
            check("session no-store", res.headers().firstValue("Cache-Control").orElse("").equals("no-store"));
            String csrf = sess.get("csrf").getAsString();

            // token replacement and expiry
            String t1 = sessions.issueToken(alice, "Alice", false, 600_000L);
            String t2 = sessions.issueToken(alice, "Alice", false, 600_000L);
            check("older token replaced", sessions.redeem(t1).isEmpty() && sessions.redeem(t2).isPresent());
            String t3 = sessions.issueToken(alice, "Alice", false, 1000L);
            clock.addAndGet(2000L);
            check("expired token refused", sessions.redeem(t3).isEmpty());

            // ------------------------------------------------ CSRF / JSON
            res = post("/api/echo", cookie, null, "{\"a\":1}");
            check("POST without csrf -> 403 csrf", res.statusCode() == 403 && json(res).get("error").getAsString().contains("csrf"));
            res = post("/api/echo", cookie, "wrong", "{\"a\":1}");
            check("POST wrong csrf -> 403", res.statusCode() == 403);
            res = post("/api/echo", cookie, csrf, "{\"a\":1}");
            check("POST with csrf -> 200", res.statusCode() == 200 && json(res).getAsJsonObject("body").get("a").getAsInt() == 1);
            check("invalid json -> 400", post("/api/echo", cookie, csrf, "{nope").statusCode() == 400);
            check("non-object json -> 400", post("/api/echo", cookie, csrf, "[1,2]").statusCode() == 400);
            check("empty body ok", post("/api/echo", cookie, csrf, "").statusCode() == 200);
            res = post("/api/refuse", cookie, csrf, "{}");
            check("refusal shape", res.statusCode() == 200 && !json(res).get("ok").getAsBoolean() && json(res).get("message").getAsString().equals("nope"));
            check("body too large -> 413", post("/api/echo", cookie, csrf, "{\"x\":\"" + "a".repeat(300_000) + "\"}").statusCode() == 413);

            // ------------------------------------------------ routing
            res = get("/api/teams/abc-123/messages?since=17", cookie);
            check("path param + query", res.statusCode() == 200 && json(res).get("id").getAsString().equals("abc-123") && json(res).get("since").getAsLong() == 17);
            check("unknown endpoint 404", get("/api/nothing", cookie).statusCode() == 404);
            check("wrong method 405", post("/api/session", cookie, csrf, "{}").statusCode() == 405);
            res = get("/api/boom", cookie);
            check("handler exception -> 500 json", res.statusCode() == 500 && json(res).get("error").getAsString().equals("internal error"));

            // ------------------------------------------------ admin
            check("admin route as non-admin -> 403", get("/api/admin/secret", cookie).statusCode() == 403);
            UUID bob = UUID.randomUUID();
            String adminCookie = login(sessions.issueToken(bob, "Bob", true, 600_000L));
            res = get("/api/admin/secret", adminCookie);
            check("admin route as admin -> 200", res.statusCode() == 200 && json(res).get("secret").getAsInt() == 42);
            server.setSessionRefresher(s -> s.setAdmin(false));
            check("refresher can revoke admin", get("/api/admin/secret", adminCookie).statusCode() == 403);
            server.setSessionRefresher(s -> {
            });

            // ------------------------------------------------ SSE
            CompletableFuture<String> sse = readSse(cookie, "event: team");
            Thread.sleep(300);
            check("one subscriber", hub.subscriberCount() == 1);
            hub.publish("team", Json.obj("teamId", "t1"));
            hub.publish("team", Json.obj("teamId", "t1"));
            String got = sse.get(5, TimeUnit.SECONDS);
            check("SSE delivers event", got.contains("event: team") && got.contains("{\"teamId\":\"t1\"}"));
            check("SSE needs session", get("/api/events", null).statusCode() == 401);

            // SSE closes when the player's sessions are revoked
            CompletableFuture<String> sse2 = readSse(cookie, "never-sent");
            Thread.sleep(300);
            var removed = sessions.revokeAll(alice);
            hub.closeSessions(removed);
            String closedOutput = sse2.get(5, TimeUnit.SECONDS);
            check("SSE closed on revoke", closedOutput.contains(": connected") && !closedOutput.contains("never-sent"));
            check("revoked session -> 401", get("/api/session", cookie).statusCode() == 401);

            // ------------------------------------------------ logout
            String c2 = login(sessions.issueToken(alice, "Alice", false, 600_000L));
            String csrf2 = json(get("/api/session", c2)).get("csrf").getAsString();
            res = post("/api/logout", c2, csrf2, "{}");
            check("logout ok + clears cookie", res.statusCode() == 200 && res.headers().firstValue("Set-Cookie").orElse("").contains("Max-Age=0"));
            check("after logout -> 401", get("/api/session", c2).statusCode() == 401);

            // ------------------------------------------------ persistence
            SessionManager reloaded = new SessionManager(3_600_000L, clock::get);
            reloaded.load(tmp.resolve("sessions.json"));
            check("sessions persisted (hash only)", reloaded.find(adminCookie) != null && !Files.readString(tmp.resolve("sessions.json")).contains(adminCookie));
            clock.addAndGet(3_700_000L);
            check("session expiry", sessions.find(adminCookie) == null);
            clock.addAndGet(-3_700_000L);

            // ------------------------------------------------ tiles
            String tc = login(sessions.issueToken(alice, "Alice", false, 600_000L));
            check("unknown tile 404", get("/api/map/tile/minecraft~overworld/0/0.png?v=3", tc).statusCode() == 404);
            ChunkSample s = ChunkSample.empty(3, -2);
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    s.set(x, z, x < 8 ? 0x7FB238 : 0x4040FF, 64 + x, x < 8 ? 0 : 3);
                }
            }
            tiles.submit("minecraft:overworld", s);
            Thread.sleep(300);
            HttpResponse<byte[]> img = HTTP.send(HttpRequest.newBuilder(URI.create(base + "/api/map/tile/minecraft~overworld/0/-1.png?v=9")).header("Cookie", "pengu_session=" + tc).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            check("tile png", img.statusCode() == 200 && img.headers().firstValue("Content-Type").orElse("").equals("image/png")
                    && img.body().length > 8 && (img.body()[1] & 0xFF) == 'P' && (img.body()[2] & 0xFF) == 'N');
            Thread.sleep(1500);
            check("tile flushed to disk", Files.isRegularFile(tmp.resolve("webmap/minecraft~overworld/0,-1.png"))
                    && Files.isRegularFile(tmp.resolve("webmap/minecraft~overworld/0,-1.dat")));
            RegionData rd = RegionData.deserialize(Files.readAllBytes(tmp.resolve("webmap/minecraft~overworld/0,-1.dat")));
            int[] px = rd.render();
            int land = px[(30 * 16 + 4) * 512 + 3 * 16 + 4];
            int unknown = px[0];
            check("region roundtrip + shading", rd.knownChunks() == 1 && (land >>> 24) == 0xFF && unknown == 0);
            boolean ok = verifyPng(img.body());
            check("png decodes (ImageIO)", ok);

            // ------------------------------------------------ rate limit
            int last = 0;
            for (int i = 0; i < 12; i++) {
                last = get("/auth?token=x" + i, null).statusCode();
            }
            check("auth rate limited -> 429", last == 429);
        } finally {
            server.stop();
            tiles.shutdown();
        }
        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    static boolean verifyPng(byte[] data) {
        try {
            var image = ImageIO.read(new ByteArrayInputStream(data));
            if (image == null || image.getWidth() != 512 || image.getHeight() != 512) {
                return false;
            }
            int argb = image.getRGB(3 * 16 + 4, 30 * 16 + 4);
            int water = image.getRGB(3 * 16 + 12, 30 * 16 + 4);
            return (argb >>> 24) == 0xFF && (image.getRGB(0, 0) >>> 24) == 0 && (water & 0xFF) > (water >> 16 & 0xFF);
        } catch (Exception ex) {
            System.out.println("  png decode failed: " + ex);
            return false;
        }
    }

    static String login(String token) throws Exception {
        var res = get("/auth?token=" + token, null);
        String sc = res.headers().firstValue("Set-Cookie").orElseThrow();
        return sc.substring("pengu_session=".length(), sc.indexOf(';'));
    }

    static CompletableFuture<String> readSse(String cookie, String until) {
        return CompletableFuture.supplyAsync(() -> {
            StringBuilder sb = new StringBuilder();
            try {
                HttpResponse<InputStream> res = HTTP.send(HttpRequest.newBuilder(URI.create(base + "/api/events")).header("Cookie", "pengu_session=" + cookie).build(),
                        HttpResponse.BodyHandlers.ofInputStream());
                try (BufferedReader br = new BufferedReader(new InputStreamReader(res.body(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line).append('\n');
                        if (sb.toString().contains(until) && line.isEmpty()) {
                            break;
                        }
                    }
                }
            } catch (Exception ex) {
                sb.append("!").append(ex);
            }
            return sb.toString();
        });
    }

    static HttpResponse<String> get(String path, String cookie) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(10));
        if (cookie != null) {
            b.header("Cookie", "pengu_session=" + cookie);
        }
        return HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    static HttpResponse<String> post(String path, String cookie, String csrf, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        if (cookie != null) {
            b.header("Cookie", "pengu_session=" + cookie);
        }
        if (csrf != null) {
            b.header("X-Pengu-CSRF", csrf);
        }
        return HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    static JsonObject json(HttpResponse<String> res) {
        JsonElement e = JsonParser.parseString(res.body());
        return e.getAsJsonObject();
    }

    static void check(String name, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  PASS " + name);
        } else {
            failed++;
            System.out.println("  FAIL " + name);
        }
    }
}
