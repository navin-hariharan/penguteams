package dev.penguteams.claims.client.integration.journeymap;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.api.client.event.ClaimsUpdatedFromServerEvent;
import dev.penguteams.teams.api.event.ClientTeamPropertiesChangedEvent;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.common.JourneyMapPlugin;
import journeymap.api.v2.common.event.ClientEventRegistry;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * JourneyMap client plugin: shows Pengu's Teams team claims as polygon overlays on JourneyMap's fullscreen map and
 * minimap, and lets players claim, release and force-load chunks from the fullscreen map ({@link ClaimModeHandler}).
 * <p>
 * JourneyMap finds this class through the {@link JourneyMapPlugin} annotation and is the only thing that ever
 * instantiates it, so no JourneyMap class is loaded when JourneyMap is not installed. Nothing else in the mod may
 * reference this package.
 */
@JourneyMapPlugin(apiVersion = "2.0.0")
public final class PenguJourneyMapPlugin implements IClientPlugin {
    @Override
    public String getModId() {
        return PenguTeams.MOD_ID;
    }

    @Override
    public void initialize(IClientAPI api) {
        ClaimOverlayManager manager = new ClaimOverlayManager(api, getModId());
        NeoForge.EVENT_BUS.addListener(ClaimsUpdatedFromServerEvent.class, manager::onChunksUpdated);
        NeoForge.EVENT_BUS.addListener(ClientTeamPropertiesChangedEvent.class, manager::onTeamPropertiesChanged);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, manager::onClientTick);
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, manager::onLoggingOut);
        ClientEventRegistry.MAPPING_EVENT.subscribe(getModId(), manager::onMappingEvent);

        ClaimModeHandler claimMode = new ClaimModeHandler(api, getModId());
        ClientEventRegistry.ADDON_BUTTON_DISPLAY_EVENT.subscribe(getModId(), claimMode::onAddonButtons);
        ClientEventRegistry.FULLSCREEN_MAP_CLICK_EVENT.subscribe(getModId(), claimMode::onClick);
        ClientEventRegistry.FULLSCREEN_MAP_DRAG_EVENT.subscribe(getModId(), claimMode::onDrag);
        ClientEventRegistry.FULLSCREEN_MAP_MOVE_EVENT.subscribe(getModId(), claimMode::onMove);
        ClientEventRegistry.FULLSCREEN_POPUP_MENU_EVENT.subscribe(getModId(), claimMode::onPopupMenu);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, claimMode::onScreenRender);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, claimMode::onClientTick);
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, claimMode::onLoggingOut);
        PenguTeams.LOGGER.info("JourneyMap integration enabled: team claims are drawn on JourneyMap maps and can be changed from its fullscreen map");
    }
}
