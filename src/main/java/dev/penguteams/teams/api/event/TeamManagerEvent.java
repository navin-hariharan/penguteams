package dev.penguteams.teams.api.event;

import dev.penguteams.teams.api.TeamManager;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.bus.api.Event;

/** Lifecycle of the server team manager. Abstract: listen to {@link Created}, {@link Loaded}, {@link Saved} or {@link Destroyed}. */
public abstract class TeamManagerEvent extends Event {
    private final TeamManager manager;

    protected TeamManagerEvent(TeamManager manager) {
        this.manager = manager;
    }

    public TeamManager getManager() {
        return manager;
    }

    public CompoundTag getExtraData() {
        return manager.getExtraData();
    }

    /** The manager was constructed (server about to start), before any data is loaded. */
    public static class Created extends TeamManagerEvent {
        public Created(TeamManager manager) {
            super(manager);
        }
    }

    /** {@code teams.snbt} was read (teams themselves are loaded right after). */
    public static class Loaded extends TeamManagerEvent {
        public Loaded(TeamManager manager) {
            super(manager);
        }
    }

    /** {@code teams.snbt} is about to be written. */
    public static class Saved extends TeamManagerEvent {
        public Saved(TeamManager manager) {
            super(manager);
        }
    }

    /** The server stopped; the manager is discarded right after. */
    public static class Destroyed extends TeamManagerEvent {
        public Destroyed(TeamManager manager) {
            super(manager);
        }
    }
}
