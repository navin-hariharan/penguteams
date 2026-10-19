package dev.penguteams.claims;

import dev.penguteams.claims.api.ChunkTeamData;
import dev.penguteams.claims.api.ProtectionPolicy;
import dev.penguteams.claims.data.AllyMode;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.data.ForceLoadMode;
import dev.penguteams.claims.data.PartyLimitMode;
import dev.penguteams.claims.data.PvPMode;
import dev.penguteams.claims.integration.PermissionsHelper;
import dev.penguteams.claims.util.DimensionFilter;
import dev.penguteams.core.config.NameMap;
import dev.penguteams.core.integration.stages.StageHelper;
import dev.penguteams.core.snbt.config.BooleanValue;
import dev.penguteams.core.snbt.config.DoubleValue;
import dev.penguteams.core.snbt.config.EnumValue;
import dev.penguteams.core.snbt.config.IntValue;
import dev.penguteams.core.snbt.config.SNBTConfig;
import dev.penguteams.core.snbt.config.StringListValue;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.property.PrivacyMode;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;

/**
 * Server config {@code penguteams-claims.snbt} (world/serverconfig, synced to clients).
 */
public final class ClaimsWorldConfig {
    public static final String KEY = "penguteams-claims";

    public static final SNBTConfig CONFIG = SNBTConfig.create(KEY).comment(
            "Pengu's Teams: claim settings.",
            "A modpack can ship defaults in <instance>/config/" + KEY + ".snbt (replaced when the pack updates).",
            "Per-world overrides go in <instance>/world/serverconfig/" + KEY + ".snbt (never replaced by pack updates).");

    public static final BooleanValue DISABLE_PROTECTION = CONFIG.addBoolean("disable_protection", false)
            .comment("Turn off every kind of claim protection. Claims then only serve for force-loading and map display.");
    public static final EnumValue<AllyMode> ALLY_MODE = CONFIG.addEnum("ally_mode", AllyMode.NAME_MAP)
            .comment("DEFAULT uses the team ally lists; FORCED_ALL treats everybody as allied; FORCED_NONE treats nobody as allied.");
    public static final EnumValue<PvPMode> PVP_MODE = CONFIG.addEnum("pvp_mode", PvPMode.NAME_MAP)
            .comment("PvP inside claimed chunks: ALWAYS allowed, NEVER allowed, or PER_TEAM (each team's 'Allow PvP' setting decides).");
    public static final BooleanValue NO_WILDERNESS = CONFIG.addBoolean("no_wilderness", false)
            .comment("When true, blocks can only be edited or used inside claimed chunks.");
    public static final StringListValue NO_WILDERNESS_DIMENSIONS = CONFIG.addStringList("no_wilderness_dimensions", Collections.emptyList())
            .comment("Dimensions where the no-wilderness rule always applies (building only inside claims). Takes priority over 'no_wilderness'.");
    public static final BooleanValue FORCE_DISABLE_MINIMAP = CONFIG.addBoolean("force_disable_minimap", false)
            .comment("Turn the minimap off for every client on this server.");
    public static final IntValue LONG_RANGE_TRACKER_INTERVAL = CONFIG.addInt("long_range_tracker_interval", 20, 0, Integer.MAX_VALUE)
            .comment("How often (in ticks) far-away player positions are sent to clients for the map.",
                    "Smaller numbers mean fresher positions but more traffic and server work - be careful on large servers.",
                    "0 turns long-range tracking off.");
    public static final BooleanValue PROTECT_UNKNOWN_EXPLOSIONS = CONFIG.addBoolean("protect_unknown_explosions", true)
            .comment("Also protect claims from explosions whose cause is unknown",
                    "(for example Ghast fireballs, which have no source entity in vanilla).");
    public static final BooleanValue REQUIRE_GAME_STAGE = CONFIG.addBoolean("require_game_stage", false)
            .comment("When true, players need the 'penguteams_mapping' game stage to use the map and minimap.\nNeeds KubeJS and/or Game Stages.");
    public static final BooleanValue LOCATION_MODE_OVERRIDE = CONFIG.addBoolean("location_mode_override", false)
            .comment("When true, every player is shown to everyone on the map, whatever their team's \"Location Visibility\" setting.");
    public static final BooleanValue PISTON_PROTECTION = CONFIG.addBoolean("piston_protection", true)
            .comment("Stop pistons moving blocks into or out of a claim of a different team, unless that claim's block edit mode is public.",
                    "Ignored when 'disable_protection' is true.");
    public static final BooleanValue FLOWING_FLUID_PROTECTION = CONFIG.addBoolean("flowing_fluid_protection", false)
            .comment("Stop fluids flowing sideways into a claim of a different team, unless that claim's block edit mode is public.",
                    "Off by default: fluid ticks are very frequent, so this check can cost noticeable performance with lots of flowing fluid.",
                    "Ignored when 'disable_protection' is true.");
    public static final BooleanValue FIRE_SPREAD_PROTECTION = CONFIG.addBoolean("fire_spread_protection", false)
            .comment("Stop fire spreading into a claim of a different team,",
                    "unless that claim's block edit mode is public.",
                    "Off by default: with many burning blocks this check can cost noticeable performance.",
                    "Ignored when 'disable_protection' is true.");
    public static final BooleanValue SHORT_COMMANDS = CONFIG.addBoolean("short_commands", true)
            .comment("Also offer the short claim and trust commands (/trust, /untrust, /trustlist, /containertrust, /accesstrust,",
                    "/permissiontrust, /claim, /abandonclaim, /abandonallclaims, /claimslist, /ignoreclaims).",
                    "When false only the /penguteams claims ... forms are available. A short command whose name another mod",
                    "already registered is left to that mod.");

    public static final SNBTConfig FAKE_PLAYERS = CONFIG.addGroup("fake_players");
    public static final EnumValue<ProtectionPolicy> ALLOW_FAKE_PLAYERS = FAKE_PLAYERS.addEnum("fake_players", NameMap.of(ProtectionPolicy.CHECK, ProtectionPolicy.values()).create())
            .comment("Global rule for fake players (block breakers, deployers, auto-clickers...).",
                    "CHECK applies each team's own fake-player settings; DENY always blocks them; ALLOW always lets them through.");
    public static final IntValue MAX_PREVENTED_LOG_AGE = FAKE_PLAYERS.addInt("max_prevented_log_age", 7, 1, Integer.MAX_VALUE)
            .comment("Days to remember blocked fake-player access attempts in a team's claims.");

    public static final SNBTConfig CLAIMING = CONFIG.addGroup("claiming");
    public static final IntValue MAX_CLAIMED_CHUNKS = CLAIMING.addInt("max_claimed_chunks", 500)
            .comment("Default number of chunks each player may claim.", "Per-player override: permission node 'penguteams.claims.max_claimed'.");
    public static final StringListValue CLAIM_DIMENSION_BLACKLIST = CLAIMING.addStringList("claim_dimension_blacklist", Collections.emptyList())
            .comment("Dimensions where claiming is not allowed, e.g. \"minecraft:the_end\". \"somemod:*\" matches every dimension of that mod.");
    public static final StringListValue CLAIM_DIMENSION_WHITELIST = CLAIMING.addStringList("claim_dimension_whitelist", Collections.emptyList())
            .comment("If not empty, claiming is only allowed in these dimensions (still subject to the blacklist). Same syntax as the blacklist.");
    public static final DoubleValue MAX_IDLE_DAYS_BEFORE_UNCLAIM = CLAIMING.addDouble("max_idle_days_before_unclaim", 0D, 0D, 3650D)
            .comment("If nobody from a team has logged in for this many real-world days, the team's claims are released.",
                    "Keeps abandoned bases from holding land forever.", "0 disables this.");
    public static final IntValue HARD_TEAM_CLAIM_LIMIT = CLAIMING.addInt("hard_team_claim_limit", 0, 0, Integer.MAX_VALUE)
            .comment("Absolute cap on claimed chunks per team, however many members it has. 0 means no cap.");
    public static final EnumValue<PartyLimitMode> PARTY_LIMIT_MODE = CLAIMING.addEnum("party_limit_mode", PartyLimitMode.NAME_MAP)
            .comment("How a party's claim and force-load limits are worked out:",
                    "LARGEST: the biggest limit of any member", "SUM: all members' limits added together",
                    "OWNER: only the owner's limits", "AVERAGE: the mean of the members' limits");

    public static final SNBTConfig FORCE_LOADING = CONFIG.addGroup("force_loading");
    public static final EnumValue<ForceLoadMode> FORCE_LOAD_MODE = FORCE_LOADING.addEnum("force_load_mode", ForceLoadMode.NAME_MAP)
            .comment("When force-loaded chunks actually stay loaded:",
                    "NEVER: only while at least one team member is online",
                    "ALWAYS: all the time, even with nobody online",
                    "DEFAULT: while offline only if some member has the 'penguteams.claims.chunk_load_offline' permission");
    public static final IntValue MAX_FORCE_LOADED_CHUNKS = FORCE_LOADING.addInt("max_force_loaded_chunks", 25)
            .comment("Default number of chunks each player may force-load.", "Per-player override: permission node 'penguteams.claims.max_force_loaded'.");
    public static final DoubleValue MAX_IDLE_DAYS_BEFORE_UNFORCE = FORCE_LOADING.addDouble("max_idle_days_before_unforce", 0D, 0D, 3650D)
            .comment("If nobody from a team has logged in for this many real-world days, the team's chunks stop being force-loaded.",
                    "Keeps abandoned bases from loading chunks forever.", "0 disables this.");
    public static final IntValue HARD_TEAM_FORCE_LIMIT = FORCE_LOADING.addInt("hard_team_force_limit", 0, 0, Integer.MAX_VALUE)
            .comment("Absolute cap on force-loaded chunks per team, however many members it has. 0 means no cap.");

    public static final SNBTConfig WAYPOINT_SHARING = CONFIG.addGroup("waypoint_sharing");
    public static final BooleanValue WAYPOINT_SHARING_SERVER = WAYPOINT_SHARING.addBoolean("waypoint_sharing_server", true)
            .comment("Let players share a waypoint with everybody online.");
    public static final BooleanValue WAYPOINT_SHARING_PARTY = WAYPOINT_SHARING.addBoolean("waypoint_sharing_party", true)
            .comment("Let players share a waypoint with their party.");
    public static final BooleanValue WAYPOINT_SHARING_PLAYERS = WAYPOINT_SHARING.addBoolean("waypoint_sharing_players", true)
            .comment("Let players share a waypoint with chosen players.");

    public static final SNBTConfig TEAM_PROP_DEFAULTS = CONFIG.addGroup("team_prop_defaults");
    public static final BooleanValue DEF_ALLOW_FAKE_PLAYERS = TEAM_PROP_DEFAULTS.addBoolean("def_fake_players", false)
            .comment("Initial value of the team setting 'Allow All Fake Players'.");
    public static final BooleanValue DEF_ALLOW_FAKE_PLAYER_IDS = TEAM_PROP_DEFAULTS.addBoolean("def_fake_player_ids", true)
            .comment("Initial value of the team setting that admits fake players carrying the UUID of a permitted real player.");
    public static final StringListValue DEF_ALLOW_NAMED_FAKE_PLAYERS = TEAM_PROP_DEFAULTS.addStringList("def_named_fake_players", Collections.emptyList())
            .comment("Initial list of fake player names/ids that teams treat as allies.");
    public static final EnumValue<PrivacyMode> DEF_ENTITY_INTERACT = TEAM_PROP_DEFAULTS.addEnum("def_entity_interact", PrivacyMode.NAME_MAP, PrivacyMode.ALLIES)
            .comment("Initial entity interaction mode for claims.");
    public static final EnumValue<PrivacyMode> DEF_BLOCK_INTERACT = TEAM_PROP_DEFAULTS.addEnum("def_block_interact", PrivacyMode.NAME_MAP, PrivacyMode.ALLIES)
            .comment("Initial block interaction (right-click) mode for claims.");
    public static final EnumValue<PrivacyMode> DEF_BLOCK_EDIT = TEAM_PROP_DEFAULTS.addEnum("def_block_edit", PrivacyMode.NAME_MAP, PrivacyMode.ALLIES)
            .comment("Initial block break/place mode for claims.");
    public static final EnumValue<PrivacyMode> DEF_NONLIVING_ENTITY_ATTACK = TEAM_PROP_DEFAULTS.addEnum("def_entity_attack", PrivacyMode.NAME_MAP, PrivacyMode.ALLIES)
            .comment("Initial mode for hitting non-living entities (armor stands, item frames, paintings...) in claims.");
    public static final BooleanValue DEF_ALLOW_EXPLOSIONS = TEAM_PROP_DEFAULTS.addBoolean("def_allow_explosions", false)
            .comment("Initial value of the team setting 'Allow Explosion Damage'.");
    public static final BooleanValue DEF_MOB_GRIEFING = TEAM_PROP_DEFAULTS.addBoolean("def_mob_griefing", false)
            .comment("Initial value of the team setting 'Allow Mob Griefing'.");
    public static final EnumValue<PrivacyMode> DEF_CLAIM_VISIBILITY = TEAM_PROP_DEFAULTS.addEnum("def_claim_visibility", PrivacyMode.NAME_MAP, PrivacyMode.PUBLIC)
            .comment("Initial claim visibility on the map.");
    public static final EnumValue<PrivacyMode> DEF_PLAYER_VISIBILITY = TEAM_PROP_DEFAULTS.addEnum("def_player_visibility", PrivacyMode.NAME_MAP, PrivacyMode.ALLIES)
            .comment("Initial long-range location visibility on the map.");
    public static final BooleanValue DEF_PVP = TEAM_PROP_DEFAULTS.addBoolean("def_pvp", true)
            .comment("Initial value of the team setting 'Allow PvP'.");

    private ClaimsWorldConfig() {
    }

    /** Forces class initialisation (registration of the values above). */
    static void bootstrap() {
    }

    public static int getMaxClaimedChunks(ChunkTeamData playerData, @Nullable ServerPlayer player) {
        int base = player != null ? PermissionsHelper.getMaxClaimedChunks(player, MAX_CLAIMED_CHUNKS.get()) : MAX_CLAIMED_CHUNKS.get();
        return base + playerData.getExtraClaimChunks();
    }

    public static int getMaxForceLoadedChunks(ChunkTeamData playerData, @Nullable ServerPlayer player) {
        int base = player != null ? PermissionsHelper.getMaxForceLoadedChunks(player, MAX_FORCE_LOADED_CHUNKS.get()) : MAX_FORCE_LOADED_CHUNKS.get();
        return base + playerData.getExtraForceLoadChunks();
    }

    /** The player's own offline force-load permission (ignores server mode and party). */
    public static boolean canPlayerOfflineForceload(@Nullable ServerPlayer player) {
        return player != null && PermissionsHelper.getChunkLoadOffline(player, false);
    }

    public static boolean noWilderness(@Nullable ServerPlayer player) {
        if (player == null) {
            return NO_WILDERNESS.get();
        }
        return DimensionFilter.isNoWildernessDimension(player.level().dimension()) || PermissionsHelper.getNoWilderness(player, NO_WILDERNESS.get());
    }

    public static boolean playerHasMapStage(Player player) {
        return !REQUIRE_GAME_STAGE.get() || StageHelper.getInstance().getProvider().has(player, "penguteams_mapping");
    }

    public static boolean shouldShowMinimap(Player player) {
        return !FORCE_DISABLE_MINIMAP.get() && playerHasMapStage(player);
    }

    /** Callback of the config manager; {@code serverSide} is true when an op edited the config on the server. */
    static void onConfigChanged(boolean serverSide) {
        if (serverSide) {
            DimensionFilter.clearMatcherCaches();
            ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
            if (mgr != null && TeamsAPI.api().isManagerLoaded()) {
                TeamsAPI.api().getManager().getTeams().forEach(team -> mgr.getOrCreateData(team).updateLimits());
            }
            if (mgr != null) {
                // short commands are gated by a requirement: resend command trees so clients see the change
                MinecraftServer server = mgr.getMinecraftServer();
                server.getPlayerList().getPlayers().forEach(p -> server.getCommands().sendCommands(p));
            }
        }
    }
}
