package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.api.ChunkProperties;
import dev.penguteams.claims.client.ClaimsClientHooks;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.core.net.NetworkHelper;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** S2C: ids of the players the recipient is allowed to see on the map (team "location visibility"). */
public record PlayerVisibilityPayload(List<UUID> uuids) implements CustomPacketPayload {
    public static final Type<PlayerVisibilityPayload> TYPE = new Type<>(PenguTeams.id("claims/player_visibility"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerVisibilityPayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list()), PlayerVisibilityPayload::uuids,
            PlayerVisibilityPayload::new
    );

    @Override
    public Type<PlayerVisibilityPayload> type() {
        return TYPE;
    }

    public static void handle(PlayerVisibilityPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClaimsClientHooks.onPlayerVisibility(msg.uuids));
    }

    public static void syncToLevel(Level level) {
        if (level instanceof ServerLevel sl) {
            syncToPlayers(sl.players());
        }
    }

    public static void syncToAll() {
        syncToPlayers(null);
    }

    /** Recomputes and sends the visible-player list to each of {@code players} (null = everyone online). */
    public static void syncToPlayers(@Nullable Collection<ServerPlayer> players) {
        ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
        if (mgr == null) {
            return;
        }
        Collection<ServerPlayer> list = players == null ? mgr.getOnlinePlayers() : players;
        boolean override = ClaimsWorldConfig.LOCATION_MODE_OVERRIDE.get();
        List<ServerPlayer> others = new ArrayList<>(list);
        // team data of each listed player, looked up once instead of once per recipient
        List<ChunkTeamDataImpl> otherData = new ArrayList<>(others.size());
        for (ServerPlayer other : others) {
            otherData.add(mgr.getOrCreateData(other));
        }
        for (ServerPlayer recipient : list) {
            List<UUID> visible = new ArrayList<>();
            for (int i = 0; i < others.size(); i++) {
                ServerPlayer other = others.get(i);
                ChunkTeamDataImpl data = otherData.get(i);
                if (override || recipient.hasPermissions(2) || data != null && data.canPlayerUse(recipient, ChunkProperties.LOCATION_MODE)) {
                    visible.add(other.getUUID());
                }
            }
            NetworkHelper.sendTo(recipient, new PlayerVisibilityPayload(visible));
        }
    }
}
