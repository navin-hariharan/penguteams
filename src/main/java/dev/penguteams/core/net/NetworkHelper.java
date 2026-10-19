package dev.penguteams.core.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;

/**
 * Convenience layer over NeoForge payload networking.
 * <p>
 * {@link #registerC2S} / {@link #registerS2C} may be called any time before
 * {@code RegisterPayloadHandlersEvent} fires (i.e. during mod construction); the core module registers the
 * queued payloads with protocol version "1". S2C handlers are registered on both sides, so their
 * code must only touch client classes indirectly (delegate to a class in a {@code client} package).
 * Handlers run on the main thread.
 */
public final class NetworkHelper {
    private static final List<Pending<?>> PENDING = new ArrayList<>();
    private static boolean registered = false;

    private record Pending<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type,
                                                          StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
                                                          IPayloadHandler<T> handler, boolean toServer) {
        void apply(PayloadRegistrar r) {
            if (toServer) {
                r.playToServer(type, codec, handler);
            } else {
                r.playToClient(type, codec, handler);
            }
        }
    }

    private NetworkHelper() {
    }

    /** Hooked up by CoreModule. */
    public static void init(IEventBus modBus) {
        modBus.addListener(NetworkHelper::onRegister);
    }

    private static void onRegister(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        synchronized (PENDING) {
            for (Pending<?> p : PENDING) {
                p.apply(r);
            }
            PENDING.clear();
            registered = true;
        }
    }

    public static <T extends CustomPacketPayload> void registerC2S(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> handler) {
        queue(new Pending<>(type, codec, handler, true));
    }

    public static <T extends CustomPacketPayload> void registerS2C(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> handler) {
        queue(new Pending<>(type, codec, handler, false));
    }

    private static void queue(Pending<?> p) {
        synchronized (PENDING) {
            if (registered) {
                throw new IllegalStateException("Payload " + p.type().id() + " registered after RegisterPayloadHandlersEvent");
            }
            PENDING.add(p);
        }
    }

    /** Sends to one player, silently skipping players whose connection doesn't know the payload. */
    public static <T extends CustomPacketPayload> void sendTo(ServerPlayer player, T payload) {
        if (player.connection != null && player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    public static <T extends CustomPacketPayload> void sendToAll(MinecraftServer server, T payload) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            sendTo(p, payload);
        }
    }

    /** Client → server. Only call on the client. */
    public static <T extends CustomPacketPayload> void sendToServer(T payload) {
        PacketDistributor.sendToServer(payload);
    }

    /** Encodes an enum by ordinal (varint). */
    public static <B extends FriendlyByteBuf, V extends Enum<V>> StreamCodec<B, V> enumStreamCodec(Class<V> enumClass) {
        return new StreamCodec<>() {
            @Override
            public V decode(B buf) {
                return buf.readEnum(enumClass);
            }

            @Override
            public void encode(B buf, V value) {
                buf.writeEnum(value);
            }
        };
    }
}
