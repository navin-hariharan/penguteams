package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.client.ClaimsClientHooks;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * S2C: admin "view loaded chunks" overlay. {@code chunks} maps packed chunk positions to {@link #LOADED} or
 * {@link #FORCE_LOADED}; an empty map clears the overlay for that dimension.
 */
public record LoadedChunkViewPayload(ResourceKey<Level> dimension, Long2IntMap chunks) implements CustomPacketPayload {
    public static final int LOADED = 1;
    public static final int FORCE_LOADED = 2;

    public static final Type<LoadedChunkViewPayload> TYPE = new Type<>(PenguTeams.id("claims/loaded_chunk_view"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LoadedChunkViewPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION), LoadedChunkViewPayload::dimension,
            ByteBufCodecs.map(Long2IntOpenHashMap::new, ByteBufCodecs.VAR_LONG, ByteBufCodecs.INT), LoadedChunkViewPayload::chunks,
            LoadedChunkViewPayload::new
    );

    @Override
    public Type<LoadedChunkViewPayload> type() {
        return TYPE;
    }

    public static void handle(LoadedChunkViewPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onLoadedChunkView(msg.dimension, msg.chunks));
    }
}
