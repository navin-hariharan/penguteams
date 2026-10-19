package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.client.ClaimsClientHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.component.ResolvableProfile;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Optional;

/** S2C: long-range position of another player; an empty position means "stop tracking them". */
public record SendPlayerPositionPayload(ResolvableProfile profile, Optional<BlockPos> pos) implements CustomPacketPayload {
    public static final Type<SendPlayerPositionPayload> TYPE = new Type<>(PenguTeams.id("claims/send_player_position"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SendPlayerPositionPayload> STREAM_CODEC = StreamCodec.composite(
            ResolvableProfile.STREAM_CODEC, SendPlayerPositionPayload::profile,
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), SendPlayerPositionPayload::pos,
            SendPlayerPositionPayload::new
    );

    public static SendPlayerPositionPayload startTracking(ServerPlayer player) {
        return new SendPlayerPositionPayload(new ResolvableProfile(player.getGameProfile()), Optional.of(player.blockPosition()));
    }

    public static SendPlayerPositionPayload stopTracking(ServerPlayer player) {
        return new SendPlayerPositionPayload(new ResolvableProfile(player.getGameProfile()), Optional.empty());
    }

    @Override
    public Type<SendPlayerPositionPayload> type() {
        return TYPE;
    }

    public static void handle(SendPlayerPositionPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onTrackedPlayerPosition(msg.profile.gameProfile(), msg.pos.orElse(null)));
    }
}
