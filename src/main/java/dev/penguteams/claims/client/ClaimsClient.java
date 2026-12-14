package dev.penguteams.claims.client;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.client.ClaimsClientAPI;
import dev.penguteams.claims.api.client.event.MapIconEvent;
import dev.penguteams.claims.client.map.color.ColorMapLoader;
import dev.penguteams.claims.client.minimap.components.BiomeComponent;
import dev.penguteams.claims.client.minimap.components.DebugComponent;
import dev.penguteams.claims.client.minimap.components.FPSComponent;
import dev.penguteams.claims.client.minimap.components.GameTimeComponent;
import dev.penguteams.claims.client.minimap.components.PlayerPosInfoComponent;
import dev.penguteams.claims.client.minimap.components.RealTimeComponent;
import dev.penguteams.claims.client.minimap.components.ZoneInfoComponent;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/** Client half of the claims module (map, minimap, claim GUI). Called from {@code ClaimsModule.init} on the client. */
public final class ClaimsClient {
    public static final ResourceLocation MINIMAP_LAYER = PenguTeams.id("claims/minimap");

    private ClaimsClient() {
    }

    public static void init(IEventBus modBus) {
        ClaimsClientConfig.register();
        ClaimsClientAPI api = new ClaimsClientAPIImpl();
        ClaimsAPI._initClient(api);
        ClaimsClientImpl client = ClaimsClientImpl.INSTANCE;

        api.registerMinimapComponent(new PlayerPosInfoComponent());
        api.registerMinimapComponent(new ZoneInfoComponent());
        api.registerMinimapComponent(new BiomeComponent());
        api.registerMinimapComponent(new GameTimeComponent());
        api.registerMinimapComponent(new RealTimeComponent());
        api.registerMinimapComponent(new FPSComponent());
        api.registerMinimapComponent(new DebugComponent());

        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener(new ColorMapLoader()));
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAboveAll(MINIMAP_LAYER, MinimapRenderer.INSTANCE::render));

        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener(client::onClientTickPre);
        bus.addListener(client::onClientTickPost);
        bus.addListener(client::onLoggedOut);
        bus.addListener(client::onScreenInit);
        bus.addListener(client::onCustomClick);
        bus.addListener(client::onSidebarButtonCreated);
        bus.addListener(client::onTeamPropertiesChanged);
        ClaimMapInfoCache.addColorListener(() -> dev.penguteams.claims.client.map.MapManager.getInstance().ifPresent(m -> m.updateAllRegions(false)));
        bus.addListener((MapIconEvent.Minimap e) -> client.collectMapIcons(e));
        bus.addListener((MapIconEvent.LargeMap e) -> client.collectMapIcons(e));
        bus.addListener(InWorldRenderer.INSTANCE::onRenderLevel);
        bus.addListener(EventPriority.LOWEST, ClaimsClient::beforeGuiLayer);
        bus.addListener(ClaimsClient::afterGuiLayer);
    }

    // vanilla draws status effect icons in the top right corner; shift them left of a top-right minimap

    private static void beforeGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.EFFECTS)) {
            double dx = MinimapRenderer.INSTANCE.getEffectsOffsetX();
            event.getGuiGraphics().pose().pushPose();
            event.getGuiGraphics().pose().translate(dx, 0D, 0D);
        }
    }

    private static void afterGuiLayer(RenderGuiLayerEvent.Post event) {
        if (event.getName().equals(VanillaGuiLayers.EFFECTS)) {
            event.getGuiGraphics().pose().popPose();
        }
    }
}
