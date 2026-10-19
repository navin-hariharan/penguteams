package dev.penguteams.bluemap.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** One connected claim area of a team in a dimension, with its outline and marker texts. */
public final class Region {
    public static final int CHUNK = 16;

    private final TeamSnapshot team;
    private final String dimensionId;
    private final int number;
    private final Set<Long> cells;
    private final OutlineTracer.Outline outline;

    public Region(TeamSnapshot team, String dimensionId, int number, Set<Long> cells) {
        this.team = team;
        this.dimensionId = dimensionId;
        this.number = number;
        this.cells = cells;
        this.outline = OutlineTracer.trace(cells, CHUNK);
    }

    public static String markerId(UUID teamId, String dimensionId, int number) {
        return "region_" + teamId + "_" + dimensionId + "_" + number;
    }

    public String markerId() {
        return markerId(team.teamId(), dimensionId, number);
    }

    public TeamSnapshot team() {
        return team;
    }

    public int number() {
        return number;
    }

    public Set<Long> cells() {
        return cells;
    }

    public OutlineTracer.Outline outline() {
        return outline;
    }

    public int color() {
        return team.color() & 0xFFFFFF;
    }

    public int forceLoadedCount() {
        int n = 0;
        for (long c : cells) {
            if (team.forceLoaded().contains(c)) {
                n++;
            }
        }
        return n;
    }

    /** Block position of the middle of the region (average of the chunk centres). */
    public int[] centre() {
        double sx = 0;
        double sz = 0;
        for (long c : cells) {
            sx += Cells.x(c) * CHUNK + CHUNK / 2.0;
            sz += Cells.z(c) * CHUNK + CHUNK / 2.0;
        }
        int n = Math.max(1, cells.size());
        return new int[]{(int) Math.floor(sx / n), (int) Math.floor(sz / n)};
    }

    /** {@code Team • Region N • Dim (x, z)}. */
    public String label() {
        int[] c = centre();
        return team.name() + " • Region " + number + " • " + dimensionName(dimensionId) + " (" + c[0] + ", " + c[1] + ")";
    }

    /** HTML shown when the marker is clicked. */
    public String detail() {
        int[] c = centre();
        StringBuilder b = new StringBuilder(512);
        b.append("<div style=\"font-family:sans-serif;min-width:220px;line-height:1.45\">");
        b.append("<div style=\"display:flex;align-items:center;gap:8px;margin-bottom:6px\">")
                .append("<span style=\"display:inline-block;width:14px;height:14px;border-radius:3px;background:")
                .append(hex(color())).append("\"></span>")
                .append("<b style=\"font-size:1.1em\">").append(escape(team.name())).append("</b></div>");
        b.append("<table style=\"border-collapse:collapse;font-size:.9em\">");
        row(b, "Region", "#" + number);
        row(b, "Dimension", escape(dimensionName(dimensionId)));
        row(b, "Chunks", String.format(Locale.ROOT, "%,d", cells.size()));
        row(b, "Centre", String.format(Locale.ROOT, "%,d, %,d", c[0], c[1]));
        row(b, "Area", String.format(Locale.ROOT, "%,d blocks²", (long) cells.size() * CHUNK * CHUNK));
        int loaded = forceLoadedCount();
        row(b, "Force-loaded", loaded == 0 ? "none" : String.format(Locale.ROOT, "%,d chunk%s", loaded, loaded == 1 ? "" : "s"));
        b.append("</table>");

        List<TeamSnapshot.Member> members = new ArrayList<>(team.members());
        members.sort((a, m) -> a.online() != m.online() ? (a.online() ? -1 : 1) : a.name().compareToIgnoreCase(m.name()));
        long online = members.stream().filter(TeamSnapshot.Member::online).count();
        b.append("<div style=\"margin-top:8px;padding-top:6px;border-top:1px solid rgba(128,128,128,.4)\">")
                .append("<b>Members</b> <span style=\"opacity:.7;font-size:.85em\">(").append(online).append(" of ")
                .append(members.size()).append(" online)</span>");
        if (members.isEmpty()) {
            b.append("<div style=\"opacity:.7;font-style:italic\">none</div>");
        } else {
            b.append("<ul style=\"list-style:none;margin:4px 0 0;padding:0;max-height:240px;overflow-y:auto\">");
            for (TeamSnapshot.Member m : members) {
                b.append("<li title=\"").append(m.online() ? "online" : "offline").append("\">")
                        .append("<span style=\"color:").append(m.online() ? "#3fbf6f" : "#8a8f98").append("\">●</span> ")
                        .append("<span style=\"").append(m.online() ? "" : "opacity:.75").append("\">")
                        .append(escape(m.name())).append("</span></li>");
            }
            b.append("</ul>");
        }
        b.append("</div></div>");
        return b.toString();
    }

    private static void row(StringBuilder b, String key, String value) {
        b.append("<tr><td style=\"opacity:.7;padding:1px 10px 1px 0\">").append(key).append("</td><td>")
                .append(value).append("</td></tr>");
    }

    /** {@code minecraft:the_nether} → {@code The Nether}; other namespaces are kept as a prefix word. */
    public static String dimensionName(String id) {
        String s = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
        StringBuilder out = new StringBuilder();
        for (String w : s.split("[_:/]+")) {
            if (w.isEmpty()) {
                continue;
            }
            if (!out.isEmpty()) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return out.toString();
    }

    public static String hex(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
    }

    public static String escape(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '&' -> b.append("&amp;");
                case '<' -> b.append("&lt;");
                case '>' -> b.append("&gt;");
                case '"' -> b.append("&quot;");
                case '\'' -> b.append("&#39;");
                default -> b.append(ch);
            }
        }
        return b.toString();
    }

    /** Fingerprint of everything shown, to skip updates that would change nothing. */
    public int contentHash() {
        int h = label().hashCode();
        h = 31 * h + detail().hashCode();
        h = 31 * h + color();
        h = 31 * h + Arrays.hashCode(outline.outer());
        h = 31 * h + outline.holeSignature().hashCode();
        return h;
    }
}
