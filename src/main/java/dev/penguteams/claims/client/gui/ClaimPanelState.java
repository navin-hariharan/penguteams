package dev.penguteams.claims.client.gui;

import com.google.gson.JsonObject;

/** The last claim mode the server reported to this client ("personal", "team" or "none"); used by toolbar toggles. */
public final class ClaimPanelState {
    private static String mode = "none";

    private ClaimPanelState() {
    }

    static void update(JsonObject o) {
        if (o.has("mode")) {
            mode = o.get("mode").getAsString();
        }
    }

    public static String mode() {
        return mode;
    }

    public static boolean personal() {
        return "personal".equals(mode);
    }

    public static void reset() {
        mode = "none";
    }
}
