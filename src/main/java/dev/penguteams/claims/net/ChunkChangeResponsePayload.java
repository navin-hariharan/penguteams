package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.client.ClaimsClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

/** S2C: result of a {@link RequestChunkChangePayload}; {@code problems} maps result ids (translation keys) to counts. */
public record ChunkChangeResponsePayload(int totalChunks, int changedChunks, Map<String, Integer> problems) implements CustomPacketPayload {
    public static final Type<ChunkChangeResponsePayload> TYPE = new Type<>(PenguTeams.id("claims/chunk_change_response"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChunkChangeResponsePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ChunkChangeResponsePayload::totalChunks,
            ByteBufCodecs.VAR_INT, ChunkChangeResponsePayload::changedChunks,
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT), ChunkChangeResponsePayload::problems,
            ChunkChangeResponsePayload::new
    );

    @Override
    public Type<ChunkChangeResponsePayload> type() {
        return TYPE;
    }

    public static void handle(ChunkChangeResponsePayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onChunkChangeResponse(msg.totalChunks, msg.changedChunks, msg.problems));
    }
}
