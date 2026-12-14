package dev.penguteams.bluemap;

import dev.penguteams.claims.api.event.ClaimedChunkEvent;
import dev.penguteams.core.config.manager.ConfigManager;
import dev.penguteams.teams.api.event.PlayerChangedTeamEvent;
import dev.penguteams.teams.api.event.TeamEvent;
import dev.penguteams.teams.api.event.TeamPropertiesChangedEvent;
import dev.penguteams.web.api.WebIntegrations;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.function.Consumer;

/**
 * Draws claimed chunks on BlueMap. Only initialised when the {@code bluemap} mod is loaded, so BlueMap classes
 * are never touched otherwise. Markers: set {@code penguteams.claims.claims.3d} (extruded, shown) and
 * {@code penguteams.claims.claims.2d} (flat, hidden by default) on every map, one marker per connected claim area.
 */
public final class BlueMapModule {
    private BlueMapModule() {
    }

    public static void init(IEventBus modBus, ModContainer container, Dist dist) {
        ConfigManager.getInstance().registerServerConfig(BlueMapConfig.CONFIG, BlueMapConfig.GROUP_PREFIX, false);
        WebIntegrations.setMapIntegration(new BlueMapWebIntegration());

        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> BlueMapService.start(e.getServer()));
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, e -> BlueMapService.stop());
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> with(BlueMapService::tick));

        Consumer<ClaimedChunkEvent> claim = e -> with(s -> s.claimChanged(e.getChunk().getPos(), e.getChunk().getTeamData().getTeam().getId()));
        NeoForge.EVENT_BUS.addListener(ClaimedChunkEvent.AfterClaim.class, claim::accept);
        NeoForge.EVENT_BUS.addListener(ClaimedChunkEvent.AfterUnclaim.class, claim::accept);
        NeoForge.EVENT_BUS.addListener(ClaimedChunkEvent.AfterLoad.class, claim::accept);
        NeoForge.EVENT_BUS.addListener(ClaimedChunkEvent.AfterUnload.class, claim::accept);

        // names, colours, members and online status are part of the marker texts
        Consumer<Event> refresh = e -> with(BlueMapService::markAllDirty);
        NeoForge.EVENT_BUS.addListener(TeamEvent.Updated.class, refresh::accept);
        NeoForge.EVENT_BUS.addListener(TeamEvent.Deleted.class, refresh::accept);
        NeoForge.EVENT_BUS.addListener(TeamPropertiesChangedEvent.class, refresh::accept);
        NeoForge.EVENT_BUS.addListener(PlayerChangedTeamEvent.class, refresh::accept);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, refresh::accept);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, refresh::accept);
        NeoForge.EVENT_BUS.addListener(dev.penguteams.claims.api.event.ClaimRegionChangedEvent.class, refresh::accept);
    }

    private static void with(Consumer<BlueMapService> action) {
        BlueMapService s = BlueMapService.get();
        if (s != null) {
            action.accept(s);
        }
    }
}
