package dev.penguteams.core.net;

import dev.penguteams.PenguTeams;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** S2C: mirror the player's entity-tag stages on the client. */
public record SyncGameStagesPayload(Collection<String> stages, Operation op) implements CustomPacketPayload {
    public static final Type<SyncGameStagesPayload> TYPE = new Type<>(PenguTeams.id("core/sync_game_stages"));
    public static final StreamCodec<FriendlyByteBuf, SyncGameStagesPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.collection(ArrayList::new)), SyncGameStagesPayload::stages,
            NetworkHelper.enumStreamCodec(Operation.class), SyncGameStagesPayload::op,
            SyncGameStagesPayload::new
    );

    public static SyncGameStagesPayload add(String stage) {
        return new SyncGameStagesPayload(List.of(stage), Operation.ADD);
    }

    public static SyncGameStagesPayload add(Collection<String> stages) {
        return new SyncGameStagesPayload(List.copyOf(stages), Operation.ADD);
    }

    public static SyncGameStagesPayload remove(String stage) {
        return new SyncGameStagesPayload(List.of(stage), Operation.REMOVE);
    }

    public static SyncGameStagesPayload fullSync(Player player) {
        return new SyncGameStagesPayload(List.copyOf(player.getTags()), Operation.REPLACE);
    }

    @Override
    public Type<SyncGameStagesPayload> type() {
        return TYPE;
    }

    public static void handle(SyncGameStagesPayload p, IPayloadContext ctx) {
        Player player = ctx.player();
        switch (p.op()) {
            case ADD -> p.stages().forEach(player::addTag);
            case REMOVE -> p.stages().forEach(player::removeTag);
            case REPLACE -> {
                for (String t : List.copyOf(player.getTags())) {
                    player.removeTag(t);
                }
                p.stages().forEach(player::addTag);
            }
        }
    }

    public enum Operation {
        ADD,
        REMOVE,
        REPLACE
    }
}
