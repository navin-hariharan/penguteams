package dev.penguteams.teams.config;

import dev.penguteams.core.snbt.config.BooleanValue;
import dev.penguteams.core.snbt.config.IntValue;
import dev.penguteams.core.snbt.config.SNBTConfig;

import java.util.OptionalInt;

/**
 * {@code penguteams-teams.snbt}: defaults in {@code config/}, per-world override in
 * {@code <world>/serverconfig/}. Synced to clients (the GUI needs both values).
 */
public final class TeamsServerConfig {
    public static final String KEY = "penguteams-teams";

    public static final SNBTConfig CONFIG = SNBTConfig.create(KEY)
            .comment("Pengu's Teams: team settings",
                    "Pack defaults belong in <instance>/config/" + KEY + ".snbt (replaced by modpack updates).",
                    "A per-world copy in <instance>/world/serverconfig/" + KEY + ".snbt overrides them (kept across updates).");

    public static final IntValue LIMITED_LIVES = CONFIG.addInt("limited_lives", 0, 0, Integer.MAX_VALUE)
            .comment("When above 0, every party gets this many shared lives.",
                    "Each death of a member costs the party one life.",
                    "Dying while the party has no lives left removes that member from the party.",
                    "If that member owned the party, ownership passes to another member first (officers preferred).",
                    "A party without lives cannot invite anyone.");

    public static final IntValue MAX_TEAM_SIZE = CONFIG.addInt("max_party_size", 0, 0, Integer.MAX_VALUE)
            .comment("When above 0, the most members a party may have; 0 means unlimited.",
                    "Parties that are already larger when this is lowered keep their members but cannot invite more.");

    public static final IntValue MAX_ALLIANCES = CONFIG.addInt("max_alliances", 3, 0, Integer.MAX_VALUE)
            .comment("When above 0, the most other parties a party may be allied with; 0 means unlimited.");

    public static final BooleanValue WARS_ENABLED = CONFIG.addBoolean("wars_enabled", true)
            .comment("Party wars: an officer declares war on another party, an officer of that party accepts, and for the chosen time",
                    "members of the two parties can break, place and open things in each other's claims.");
    public static final IntValue MIN_WAR_MINUTES = CONFIG.addInt("min_war_minutes", 30, 1, 10080)
            .comment("Shortest war a party may declare, in minutes.");
    public static final IntValue MAX_WAR_MINUTES = CONFIG.addInt("max_war_minutes", 120, 1, 10080)
            .comment("Longest war a party may declare, in minutes.");
    public static final IntValue WAR_COOLDOWN_HOURS = CONFIG.addInt("war_cooldown_hours", 24, 0, 8760)
            .comment("After a war, the same two parties can't start another war for this many hours (0: no wait).");

    private TeamsServerConfig() {
    }

    public static OptionalInt limitedLives() {
        int lives = LIMITED_LIVES.get();
        return lives > 0 ? OptionalInt.of(lives) : OptionalInt.empty();
    }

    public static boolean isPartyFull(int memberCount) {
        int max = MAX_TEAM_SIZE.get();
        return max != 0 && memberCount >= max;
    }
}
