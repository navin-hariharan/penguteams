package dev.penguteams.claims.client;

import com.google.common.collect.ImmutableList;
import dev.penguteams.claims.api.client.ClaimsClientAPI;
import dev.penguteams.claims.api.client.minimap.MinimapInfoComponent;
import dev.penguteams.claims.api.client.waypoint.WaypointManager;
import dev.penguteams.claims.client.map.MapDimension;
import dev.penguteams.claims.client.map.MapManager;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

final class ClaimsClientAPIImpl implements ClaimsClientAPI {
    private final List<MinimapInfoComponent> components = new CopyOnWriteArrayList<>();

    @Override
    public Optional<WaypointManager> getWaypointManager() {
        return MapDimension.getCurrent().map(MapDimension::getWaypointManager);
    }

    @Override
    public Optional<WaypointManager> getWaypointManager(ResourceKey<Level> dimension) {
        return MapManager.getInstance().map(m -> m.getDimension(dimension).getWaypointManager());
    }

    @Override
    public void requestMinimapIconRefresh() {
        ClaimsClientImpl.INSTANCE.refreshMinimapIcons();
    }

    @Override
    public void registerMinimapComponent(MinimapInfoComponent component) {
        for (MinimapInfoComponent c : components) {
            if (c == component || c.id().equals(component.id())) {
                throw new IllegalStateException("Minimap component " + component.id() + " is already registered");
            }
        }
        components.add(component);
        if (MapManager.getInstance().isPresent()) {
            // registered late (after login); otherwise the list is built when the map starts
            ClaimsClientImpl.INSTANCE.setupComponents();
        }
    }

    @Override
    public boolean isMinimapComponentEnabled(MinimapInfoComponent component) {
        return !ClaimsClientConfig.MINIMAP_INFO_HIDDEN.get().contains(component.id().toString());
    }

    @Override
    public void setMinimapComponentEnabled(MinimapInfoComponent component, boolean enabled) {
        List<String> hidden = new ArrayList<>(ClaimsClientConfig.MINIMAP_INFO_HIDDEN.get());
        String id = component.id().toString();
        hidden.remove(id);
        if (!enabled) {
            hidden.add(id);
        }
        ClaimsClientConfig.MINIMAP_INFO_HIDDEN.set(hidden);
        ClaimsClientConfig.save();
        ClaimsClientImpl.INSTANCE.setupComponents();
    }

    @Override
    public ImmutableList<MinimapInfoComponent> getMinimapComponents() {
        return ImmutableList.copyOf(components);
    }

    @Override
    public float getMinimapFontScale() {
        return ClaimsClientConfig.MINIMAP_FONT_SCALE.get().floatValue();
    }
}
