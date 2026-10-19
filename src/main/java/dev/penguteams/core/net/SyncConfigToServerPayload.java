package dev.penguteams.core.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.config.manager.ConfigManager;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import dev.penguteams.core.snbt.config.SNBTConfig;
import net.minecraft.commands.Commands;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * C2S: an operator (permission level 4) edited a server config in the GUI. The server applies and
 * saves it, then forwards the new values to every other player.
 */
public record SyncConfigToServerPayload(String configName, SNBTCompoundTag config) implements CustomPacketPayload {
    public static final Type<SyncConfigToServerPayload> TYPE = new Type<>(PenguTeams.id("core/sync_config_to_server"));
    public static final StreamCodec<FriendlyByteBuf, SyncConfigToServerPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, SyncConfigToServerPayload::configName,
            SNBTCompoundTag.STREAM_CODEC, SyncConfigToServerPayload::config,
            SyncConfigToServerPayload::new
    );

    public static SyncConfigToServerPayload create(SNBTConfig config) {
        return new SyncConfigToServerPayload(config.getKey(), config.toTag());
    }

    @Override
    public Type<SyncConfigToServerPayload> type() {
        return TYPE;
    }

    public static void handle(SyncConfigToServerPayload p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp) || !sp.hasPermissions(Commands.LEVEL_OWNERS)) {
            return;
        }
        // configs that are not mirrored to clients (e.g. the web panel's) stay on the server
        if (ConfigManager.getInstance().syncFromClient(p.configName(), p.config(), sp.getGameProfile().getName())
                && ConfigManager.getInstance().isSynced(p.configName())) {
            SyncConfigFromServerPayload fwd = new SyncConfigFromServerPayload(p.configName(), p.config());
            for (ServerPlayer other : sp.server.getPlayerList().getPlayers()) {
                if (!other.getUUID().equals(sp.getUUID())) {
                    NetworkHelper.sendTo(other, fwd);
                }
            }
        }
    }
}
