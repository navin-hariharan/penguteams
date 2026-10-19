package dev.penguteams.claims.api.event;

import dev.penguteams.claims.api.LevelMinYCalculator;
import net.neoforged.bus.api.Event;

/**
 * Posted once on {@code NeoForge.EVENT_BUS} during common setup. Register {@link LevelMinYCalculator}s here;
 * they are consulted in registration order (first non-empty answer wins) on both logical sides.
 */
public class CustomMinYEvent extends Event {
    private final CustomMinYRegistry registry;

    public CustomMinYEvent(CustomMinYRegistry registry) {
        this.registry = registry;
    }

    public CustomMinYRegistry getRegistry() {
        return registry;
    }

    public void register(LevelMinYCalculator calculator) {
        registry.register(calculator);
    }

    public interface CustomMinYRegistry {
        void register(LevelMinYCalculator calculator);
    }
}
