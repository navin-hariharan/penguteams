package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.client.ClaimsClientHooks;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C, after respawn: where the player died and their total death count (for a death waypoint). */
public record PlayerDeathPayload(GlobalPos pos, int number) implements CustomPacketPayload {
    public static final Type<PlayerDeathPayload> TYPE = new Type<>(PenguTeams.id("claims/player_death"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerDeathPayload> STREAM_CODEC = StreamCodec.composite(
            GlobalPos.STREAM_CODEC, PlayerDeathPayload::pos,
            ByteBufCodecs.INT, PlayerDeathPayload::number,
            PlayerDeathPayload::new
    );

    @Override
    public Type<PlayerDeathPayload> type() {
        return TYPE;
    }

    public static void handle(PlayerDeathPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onPlayerDeath(msg.pos, msg.number));
    }
}
