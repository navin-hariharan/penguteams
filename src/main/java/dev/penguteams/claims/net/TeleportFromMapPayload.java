package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.util.HeightUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * C2S: an operator (permission level 2) teleports by clicking the large map. With {@code unknownY} the server
 * finds a safe height itself (top of the column, above any water).
 */
public record TeleportFromMapPayload(BlockPos pos, boolean unknownY, ResourceKey<Level> dimension) implements CustomPacketPayload {
    public static final Type<TeleportFromMapPayload> TYPE = new Type<>(PenguTeams.id("claims/teleport_from_map"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TeleportFromMapPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, TeleportFromMapPayload::pos,
            ByteBufCodecs.BOOL, TeleportFromMapPayload::unknownY,
            ResourceKey.streamCodec(Registries.DIMENSION), TeleportFromMapPayload::dimension,
            TeleportFromMapPayload::new
    );

    @Override
    public Type<TeleportFromMapPayload> type() {
        return TYPE;
    }

    public static void handle(TeleportFromMapPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer p) || !p.hasPermissions(2)) {
                return;
            }
            ServerLevel level = p.server.getLevel(msg.dimension);
            if (level == null) {
                return;
            }
            int x = msg.pos.getX();
            int y = msg.pos.getY();
            int z = msg.pos.getZ();
            if (msg.unknownY) {
                ChunkAccess chunk = level.getChunkAt(msg.pos);
                int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (top == chunk.getMinBuildHeight() - 1) {
                    return;
                }
                BlockPos.MutableBlockPos scan = new BlockPos.MutableBlockPos(x, top + 2, z);
                int water = HeightUtils.getHeight(level, chunk, scan);
                if (scan.getY() == HeightUtils.UNKNOWN) {
                    scan.setY(70);
                } else if (water != HeightUtils.UNKNOWN) {
                    scan.setY(Math.max(scan.getY(), water));
                }
                y = scan.getY() + 1;
            }
            p.teleportTo(level, x + 0.5D, y + 0.1D, z + 0.5D, p.getYRot(), p.getXRot());
        });
    }
}
