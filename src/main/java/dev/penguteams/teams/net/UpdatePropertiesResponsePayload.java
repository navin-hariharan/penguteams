package dev.penguteams.teams.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.teams.api.property.TeamProperty;
import dev.penguteams.teams.api.property.TeamPropertyCollection;
import dev.penguteams.teams.client.TeamsClientHandlers;
import dev.penguteams.teams.data.TeamPropertyCollectionImpl;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** S2C: new values for some properties of a team. */
public record UpdatePropertiesResponsePayload(UUID teamId, TeamPropertyCollection properties) implements CustomPacketPayload {
    public static final Type<UpdatePropertiesResponsePayload> TYPE = new Type<>(PenguTeams.id("teams/update_properties_response"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UpdatePropertiesResponsePayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, UpdatePropertiesResponsePayload::teamId,
            TeamPropertyCollectionImpl.STREAM_CODEC, UpdatePropertiesResponsePayload::properties,
            UpdatePropertiesResponsePayload::new
    );

    public static <T> UpdatePropertiesResponsePayload oneProperty(UUID teamId, TeamProperty<T> property, T value) {
        TeamPropertyCollectionImpl c = new TeamPropertyCollectionImpl();
        c.set(property, property.copyValue(value));
        return new UpdatePropertiesResponsePayload(teamId, c);
    }

    @Override
    public Type<UpdatePropertiesResponsePayload> type() {
        return TYPE;
    }

    public static void handle(UpdatePropertiesResponsePayload p, IPayloadContext ctx) {
        TeamsClientHandlers.updateSettings(p.teamId(), p.properties());
    }
}
