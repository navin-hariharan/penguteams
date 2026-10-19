package dev.penguteams.teams.api.event;

import com.mojang.authlib.GameProfile;
import dev.penguteams.teams.api.Team;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** Party ownership moved. {@code from} is null when done from the console; {@code to} null when the new owner is offline. */
public class PlayerTransferredTeamOwnershipEvent extends TeamEvent {
    @Nullable
    private final ServerPlayer from;
    @Nullable
    private final ServerPlayer to;
    @Nullable
    private final GameProfile toProfile;

    public PlayerTransferredTeamOwnershipEvent(Team team, @Nullable ServerPlayer prevOwner, ServerPlayer newOwner) {
        super(team);
        from = prevOwner;
        to = newOwner;
        toProfile = null;
    }

    public PlayerTransferredTeamOwnershipEvent(Team team, @Nullable ServerPlayer prevOwner, GameProfile newOwnerProfile) {
        super(team);
        from = prevOwner;
        to = null;
        toProfile = newOwnerProfile;
    }

    @Nullable
    public ServerPlayer getFrom() {
        return from;
    }

    @Nullable
    public ServerPlayer getTo() {
        return to;
    }

    public GameProfile getToProfile() {
        return to != null ? to.getGameProfile() : toProfile;
    }
}
