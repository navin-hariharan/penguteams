package dev.penguteams.teams.api.property;

import dev.penguteams.core.icon.Color4I;
import dev.penguteams.teams.api.TeamsAPI;

import java.util.LinkedHashSet;
import java.util.regex.Pattern;

/** The built-in properties every team has (ids in the {@code penguteams} namespace). */
public final class TeamProperties {
    private TeamProperties() {
    }

    /** At least 3 characters; synced to everyone. */
    public static final StringProperty DISPLAY_NAME = (StringProperty) new StringProperty(TeamsAPI.rl("display_name"), "", Pattern.compile(".{3,}"))
            .syncToAll();

    public static final StringProperty DESCRIPTION = new StringProperty(TeamsAPI.rl("description"), "");

    /** Synced to everyone. */
    public static final ColorProperty COLOR = (ColorProperty) new ColorProperty(TeamsAPI.rl("color"), Color4I.WHITE)
            .syncToAll();

    /** Anyone without an explicit rank counts as INVITED. */
    public static final BooleanProperty FREE_TO_JOIN = new BooleanProperty(TeamsAPI.rl("free_to_join"), false);

    public static final IntProperty MAX_MSG_HISTORY_SIZE = new IntProperty(TeamsAPI.rl("max_msg_history_size"), 1000);

    /** Hidden, not player editable; manipulated via TeamStagesHelper / {@code /penguteams team teamstage}. */
    public static final StringSetProperty TEAM_STAGES = (StringSetProperty) new StringSetProperty(TeamsAPI.rl("team_stages"), LinkedHashSet::new)
            .hidden()
            .notPlayerEditable();

    /** Hidden, not player editable; only meaningful when the server config {@code limited_lives} &gt; 0. */
    public static final IntProperty LIVES_REMAINING = (IntProperty) new IntProperty(TeamsAPI.rl("lives_remaining"), 0, 0, Integer.MAX_VALUE)
            .hidden()
            .notPlayerEditable();
}
