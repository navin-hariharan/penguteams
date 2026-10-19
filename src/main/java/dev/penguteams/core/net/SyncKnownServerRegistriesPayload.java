package dev.penguteams.core.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.util.KnownServerRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C: dimension and advancement lists (see {@link KnownServerRegistries}). */
public record SyncKnownServerRegistriesPayload(KnownServerRegistries registries) implements CustomPacketPayload {
    public static final Type<SyncKnownServerRegistriesPayload> TYPE = new Type<>(PenguTeams.id("core/sync_known_server_registries"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SyncKnownServerRegistriesPayload> STREAM_CODEC = StreamCodec.composite(
            KnownServerRegistries.STREAM_CODEC, SyncKnownServerRegistriesPayload::registries,
            SyncKnownServerRegistriesPayload::new
    );

    @Override
    public Type<SyncKnownServerRegistriesPayload> type() {
        return TYPE;
    }

    public static void handle(SyncKnownServerRegistriesPayload p, IPayloadContext ctx) {
        KnownServerRegistries.client = p.registries();
    }
}
