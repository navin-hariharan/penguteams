package dev.penguteams.core.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.config.manager.ConfigManager;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import dev.penguteams.core.snbt.config.SNBTConfig;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C: current values of a synced server config. */
public record SyncConfigFromServerPayload(String configName, SNBTCompoundTag config) implements CustomPacketPayload {
    public static final Type<SyncConfigFromServerPayload> TYPE = new Type<>(PenguTeams.id("core/sync_config_from_server"));
    public static final StreamCodec<FriendlyByteBuf, SyncConfigFromServerPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, SyncConfigFromServerPayload::configName,
            SNBTCompoundTag.STREAM_CODEC, SyncConfigFromServerPayload::config,
            SyncConfigFromServerPayload::new
    );

    public static SyncConfigFromServerPayload create(SNBTConfig config) {
        return new SyncConfigFromServerPayload(config.getKey(), config.toTag());
    }

    @Override
    public Type<SyncConfigFromServerPayload> type() {
        return TYPE;
    }

    public static void handle(SyncConfigFromServerPayload p, IPayloadContext ctx) {
        ConfigManager.getInstance().syncFromServer(p.configName(), p.config());
    }
}
