package dev.penguteams.teams.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.property.TeamProperty;
import dev.penguteams.teams.api.property.TeamPropertyCollection;
import dev.penguteams.teams.data.AbstractTeam;
import dev.penguteams.teams.data.TeamPropertyCollectionImpl;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

/**
 * C2S: settings edited in the GUI. Officers or better only; hidden and non-player-editable properties
 * are dropped. Members get all new values, everyone else the syncToAll ones.
 */
public record UpdatePropertiesRequestPayload(TeamPropertyCollection properties) implements CustomPacketPayload {
    public static final Type<UpdatePropertiesRequestPayload> TYPE = new Type<>(PenguTeams.id("teams/update_properties_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UpdatePropertiesRequestPayload> STREAM_CODEC = StreamCodec.composite(
            TeamPropertyCollectionImpl.STREAM_CODEC, UpdatePropertiesRequestPayload::properties,
            UpdatePropertiesRequestPayload::new
    );

    @Override
    public Type<UpdatePropertiesRequestPayload> type() {
        return TYPE;
    }

    public static void handle(UpdatePropertiesRequestPayload p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player) || !TeamsAPI.api().isManagerLoaded()) {
            return;
        }
        TeamsAPI.api().getManager().getTeamForPlayer(player).ifPresent(team -> {
            if (team instanceof AbstractTeam at && at.isOfficerOrBetter(player.getUUID())) {
                // judge by the server's own definitions: the flags and types sent by the client can't be trusted
                Map<ResourceLocation, TeamProperty<?>> own = new HashMap<>();
                at.getProperties().forEach((prop, value) -> own.put(prop.getId(), prop));
                at.updatePropertiesFrom(p.properties().copyIf(prop -> {
                    TeamProperty<?> def = own.get(prop.getId());
                    return def != null && def.getType() == prop.getType() && def.isPlayerEditable() && !def.isHidden();
                }));
                broadcast(at);
            }
        });
    }

    /** Sends a team's properties: everything to members, syncToAll-only to everyone else. */
    public static void broadcast(AbstractTeam team) {
        TeamPropertyCollection all = team.getProperties().copy();
        TeamPropertyCollection shared = team.getProperties().copyIf(prop -> prop.shouldSyncToAll());
        for (ServerPlayer sp : team.getManager().getServer().getPlayerList().getPlayers()) {
            boolean member = team.getMembers().contains(sp.getUUID());
            NetworkHelper.sendTo(sp, new UpdatePropertiesResponsePayload(team.getId(), member ? all : shared));
        }
    }
}
