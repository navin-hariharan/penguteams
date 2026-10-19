package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.client.ClaimsClientHooks;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C: add a waypoint on the client (from {@code /penguteams claims waypoint add}); with {@code useGui} the add screen opens instead. */
public record AddWaypointPayload(String name, GlobalPos position, int color, boolean useGui) implements CustomPacketPayload {
    public static final Type<AddWaypointPayload> TYPE = new Type<>(PenguTeams.id("claims/add_waypoint"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AddWaypointPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, AddWaypointPayload::name,
            GlobalPos.STREAM_CODEC, AddWaypointPayload::position,
            ByteBufCodecs.INT, AddWaypointPayload::color,
            ByteBufCodecs.BOOL, AddWaypointPayload::useGui,
            AddWaypointPayload::new
    );

    @Override
    public Type<AddWaypointPayload> type() {
        return TYPE;
    }

    public static void handle(AddWaypointPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onAddWaypoint(msg.name, msg.position, msg.color, msg.useGui));
    }
}
