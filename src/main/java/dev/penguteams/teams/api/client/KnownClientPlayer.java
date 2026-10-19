package dev.penguteams.teams.api.client;

import com.mojang.authlib.GameProfile;
import net.minecraft.nbt.CompoundTag;

import java.util.Objects;
import java.util.UUID;

/**
 * A player known to the client: everyone who ever joined the server. {@code teamId} is the player's
 * effective team (equal to {@code id} when not in a party). Equality is by {@code id} only.
 */
public record KnownClientPlayer(UUID id, String name, boolean online, UUID teamId, GameProfile profile, CompoundTag extraData)
        implements Comparable<KnownClientPlayer> {

    /** True if the player is in their own player team (not in a party). */
    public boolean isInternalTeam() {
        return teamId.equals(id);
    }

    public boolean isOnlineAndNotInParty() {
        return online && isInternalTeam();
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof KnownClientPlayer other && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    /** Online players first, then by name (case-insensitive). */
    @Override
    public int compareTo(KnownClientPlayer o) {
        if (online != o.online) {
            return online ? -1 : 1;
        }
        return name.compareToIgnoreCase(o.name);
    }
}
