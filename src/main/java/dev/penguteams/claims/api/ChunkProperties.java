package dev.penguteams.claims.api;

import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.teams.api.property.BooleanProperty;
import dev.penguteams.teams.api.property.PrivacyProperty;
import dev.penguteams.teams.api.property.StringListProperty;

import java.util.ArrayList;

/**
 * Team properties added by the claims module (ids {@code penguteams:*}). Defaults come from
 * the {@code team_prop_defaults} group of {@code penguteams-claims.snbt}. They are registered through
 * {@code TeamCollectPropertiesEvent} by the module.
 */
public final class ChunkProperties {
    private ChunkProperties() {
    }

    public static final BooleanProperty ALLOW_ALL_FAKE_PLAYERS = new BooleanProperty(ClaimsAPI.rl("allow_fake_players"), () -> ClaimsWorldConfig.DEF_ALLOW_FAKE_PLAYERS.get());
    public static final StringListProperty ALLOW_NAMED_FAKE_PLAYERS = new StringListProperty(ClaimsAPI.rl("allow_named_fake_players"), () -> new ArrayList<>(ClaimsWorldConfig.DEF_ALLOW_NAMED_FAKE_PLAYERS.get()));
    public static final BooleanProperty ALLOW_FAKE_PLAYERS_BY_ID = new BooleanProperty(ClaimsAPI.rl("allow_fake_players_by_id"), () -> ClaimsWorldConfig.DEF_ALLOW_FAKE_PLAYER_IDS.get());
    public static final PrivacyProperty ENTITY_INTERACT_MODE = new PrivacyProperty(ClaimsAPI.rl("entity_interact_mode"), () -> ClaimsWorldConfig.DEF_ENTITY_INTERACT.get());
    public static final PrivacyProperty NONLIVING_ENTITY_ATTACK_MODE = new PrivacyProperty(ClaimsAPI.rl("nonliving_entity_attack_mode"), () -> ClaimsWorldConfig.DEF_NONLIVING_ENTITY_ATTACK.get());
    public static final BooleanProperty ALLOW_EXPLOSIONS = new BooleanProperty(ClaimsAPI.rl("allow_explosions"), () -> ClaimsWorldConfig.DEF_ALLOW_EXPLOSIONS.get());
    public static final BooleanProperty ALLOW_MOB_GRIEFING = new BooleanProperty(ClaimsAPI.rl("allow_mob_griefing"), () -> ClaimsWorldConfig.DEF_MOB_GRIEFING.get());
    public static final PrivacyProperty CLAIM_VISIBILITY = new PrivacyProperty(ClaimsAPI.rl("claim_visibility"), () -> ClaimsWorldConfig.DEF_CLAIM_VISIBILITY.get());
    public static final PrivacyProperty LOCATION_MODE = new PrivacyProperty(ClaimsAPI.rl("location_mode"), () -> ClaimsWorldConfig.DEF_PLAYER_VISIBILITY.get());
    public static final BooleanProperty ALLOW_PVP = new BooleanProperty(ClaimsAPI.rl("allow_pvp"), () -> ClaimsWorldConfig.DEF_PVP.get());
    /** Breaking and placing blocks. */
    public static final PrivacyProperty BLOCK_EDIT_MODE = new PrivacyProperty(ClaimsAPI.rl("block_edit_mode"), () -> ClaimsWorldConfig.DEF_BLOCK_EDIT.get());
    /** Right-clicking blocks. */
    public static final PrivacyProperty BLOCK_INTERACT_MODE = new PrivacyProperty(ClaimsAPI.rl("block_interact_mode"), () -> ClaimsWorldConfig.DEF_BLOCK_INTERACT.get());
}
