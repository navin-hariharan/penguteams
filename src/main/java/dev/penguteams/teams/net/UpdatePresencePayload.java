package dev.penguteams.teams.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import dev.penguteams.teams.client.TeamsClientHandlers;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C: a player's name / online state / effective team changed. */
public record UpdatePresencePayload(KnownClientPlayer update) implements CustomPacketPayload {
    public static final Type<UpdatePresencePayload> TYPE = new Type<>(PenguTeams.id("teams/update_presence"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UpdatePresencePayload> STREAM_CODEC = StreamCodec.composite(
            TeamNetCodecs.KNOWN_PLAYER, UpdatePresencePayload::update,
            UpdatePresencePayload::new
    );

    @Override
    public Type<UpdatePresencePayload> type() {
        return TYPE;
    }

    public static void handle(UpdatePresencePayload p, IPayloadContext ctx) {
        TeamsClientHandlers.updatePresence(p.update());
    }
}
