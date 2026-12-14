package dev.penguteams.claims;

import dev.penguteams.core.icon.Color4I;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.property.TeamProperties;
import dev.penguteams.teams.data.AbstractTeam;
import dev.penguteams.teams.data.TeamUtils;
import dev.penguteams.teams.net.UpdatePropertiesRequestPayload;
import dev.penguteams.teams.data.TeamPropertyCollectionImpl;
import net.minecraft.world.item.DyeColor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Claim colours: the colour a team's (or a player's personal) claims are drawn with on every map
 * (the mod's map, JourneyMap, BlueMap and the web panel). It is the team's {@code color} property.
 */
public final class ClaimColors {
    private ClaimColors() {
    }

    /** Names accepted by {@link #parse}: the 16 dye colours plus "random". */
    public static List<String> names() {
        List<String> list = new ArrayList<>();
        for (DyeColor d : DyeColor.values()) {
            list.add(d.getName());
        }
        list.add("random");
        return list;
    }

    /** {@code #RRGGBB}, {@code RRGGBB}, a dye colour name (red, light_blue, ...) or "random"; null if not a colour. */
    @Nullable
    public static Color4I parse(String s) {
        if (s == null) {
            return null;
        }
        String v = s.trim().toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        if (v.equals("random")) {
            return TeamUtils.randomColor();
        }
        if (v.matches("#?[0-9a-f]{6}")) {
            return Color4I.rgb(Integer.parseInt(v.startsWith("#") ? v.substring(1) : v, 16));
        }
        if (v.equals("grey")) {
            v = "gray";
        } else if (v.equals("light_grey")) {
            v = "light_gray";
        }
        DyeColor dye = DyeColor.byName(v, null);
        return dye == null ? null : Color4I.rgb(dye.getTextureDiffuseColor() & 0xFFFFFF);
    }

    public static String hex(Color4I c) {
        return String.format(Locale.ROOT, "#%06X", c.rgb() & 0xFFFFFF);
    }

    /** Sets a team's claim colour, fires the change event (maps redraw) and syncs it to every client. */
    public static void set(Team team, Color4I color) {
        if (!(team instanceof AbstractTeam at)) {
            return;
        }
        TeamPropertyCollectionImpl update = new TeamPropertyCollectionImpl();
        update.set(TeamProperties.COLOR, Color4I.rgb(color.rgb() & 0xFFFFFF));
        at.updatePropertiesFrom(update);
        UpdatePropertiesRequestPayload.broadcast(at);
    }
}
