package dev.penguteams.core.math;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * A chunk position within a specific dimension.
 */
public record ChunkDimPos(ResourceKey<Level> dimension, ChunkPos chunkPos) implements Comparable<ChunkDimPos> {
    private static final StreamCodec<ByteBuf, ChunkPos> CHUNK_POS_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, p -> p.x,
            ByteBufCodecs.INT, p -> p.z,
            ChunkPos::new
    );

    public static final StreamCodec<FriendlyByteBuf, ChunkDimPos> STREAM_CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION), ChunkDimPos::dimension,
            CHUNK_POS_CODEC, ChunkDimPos::chunkPos,
            ChunkDimPos::new
    );

    public ChunkDimPos(ResourceKey<Level> dimension, int x, int z) {
        this(dimension, new ChunkPos(x, z));
    }

    public ChunkDimPos(Level level, BlockPos pos) {
        this(level.dimension(), pos.getX() >> 4, pos.getZ() >> 4);
    }

    public ChunkDimPos(Entity entity) {
        this(entity.level(), entity.blockPosition());
    }

    public int x() {
        return chunkPos.x;
    }

    public int z() {
        return chunkPos.z;
    }

    public ChunkDimPos offset(int ox, int oz) {
        return new ChunkDimPos(dimension, x() + ox, z() + oz);
    }

    @Override
    public int compareTo(ChunkDimPos o) {
        int c = dimension.location().compareTo(o.dimension.location());
        return c != 0 ? c : Long.compare(chunkPos.toLong(), o.chunkPos.toLong());
    }

    @Override
    public String toString() {
        return "[" + dimension.location() + ":" + x() + ":" + z() + "]";
    }
}
