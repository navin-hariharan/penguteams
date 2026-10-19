package dev.penguteams.web.server;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Maps {@code METHOD /path/{param}} patterns to handlers. {@code {name}} matches one path segment,
 * {@code {name*}} matches the rest of the path (one or more segments). Query strings never take part in routing.
 */
public final class Router {
    public enum Access {
        /** No session needed. */
        PUBLIC,
        /** A valid session cookie is required. */
        SESSION,
        /** A session whose player has admin rights is required. */
        ADMIN
    }

    @FunctionalInterface
    public interface Handler {
        /** Returns a {@code JsonElement}, an {@link ApiResponse}, or null for {@code {"ok":true}}. */
        @Nullable
        Object handle(ApiRequest request) throws Exception;
    }

    public record Route(String method, String template, Pattern pattern, List<String> names, Access access, Handler handler) {
    }

    public record Match(Route route, Map<String, String> params) {
    }

    private static final Pattern PARAM = Pattern.compile("\\{(\\w+)(\\*?)}");

    private final List<Route> routes = new CopyOnWriteArrayList<>();

    public Router get(String template, Access access, Handler handler) {
        return add("GET", template, access, handler);
    }

    public Router post(String template, Access access, Handler handler) {
        return add("POST", template, access, handler);
    }

    public Router add(String method, String template, Access access, Handler handler) {
        List<String> names = new ArrayList<>();
        StringBuilder regex = new StringBuilder("^");
        Matcher m = PARAM.matcher(template);
        int last = 0;
        while (m.find()) {
            regex.append(Pattern.quote(template.substring(last, m.start())));
            names.add(m.group(1));
            regex.append(m.group(2).isEmpty() ? "([^/]+)" : "(.+)");
            last = m.end();
        }
        regex.append(Pattern.quote(template.substring(last))).append('$');
        routes.add(new Route(method, template, Pattern.compile(regex.toString()), names, access, handler));
        return this;
    }

    /** Finds the route; {@code GET} routes also answer {@code HEAD}. Returns null if nothing matches. */
    @Nullable
    public Match match(String method, String path) {
        String m = method.equals("HEAD") ? "GET" : method;
        for (Route r : routes) {
            if (!r.method.equals(m)) {
                continue;
            }
            Matcher matcher = r.pattern.matcher(path);
            if (matcher.matches()) {
                Map<String, String> params = new HashMap<>();
                for (int i = 0; i < r.names.size(); i++) {
                    params.put(r.names.get(i), matcher.group(i + 1));
                }
                return new Match(r, params);
            }
        }
        return null;
    }

    /** True if some route matches the path with a different method (→ 405 instead of 404). */
    public boolean pathExists(String path) {
        for (Route r : routes) {
            if (r.pattern.matcher(path).matches()) {
                return true;
            }
        }
        return false;
    }

    public List<Route> routes() {
        return List.copyOf(routes);
    }
}
