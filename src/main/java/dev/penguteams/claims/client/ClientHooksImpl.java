package dev.penguteams.claims.client;

import com.mojang.authlib.GameProfile;
import dev.penguteams.claims.client.gui.ChunkScreen;
import dev.penguteams.claims.client.gui.WaypointAddScreen;
import dev.penguteams.claims.client.map.MapDimension;
import dev.penguteams.claims.client.map.MapManager;
import dev.penguteams.claims.client.map.SyncRXTask;
import dev.penguteams.claims.client.map.color.ColorMapLoader;
import dev.penguteams.claims.data.ChunkSyncInfo;
import dev.penguteams.claims.net.RegionSyncKey;
import dev.penguteams.claims.net.SendGeneralDataPayload;
import dev.penguteams.core.client.config.StringConfig;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.XZ;
import dev.penguteams.teams.api.Team;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Client implementations behind {@link ClaimsClientHooks}. */
final class ClientHooksImpl {
    private ClientHooksImpl() {
    }

    static void onLoginData(UUID serverId) {
        ClaimsClientImpl.INSTANCE.onLogin(serverId);
    }

    static void onGeneralData(SendGeneralDataPayload.GeneralChunkData data) {
        ClaimsClientImpl.INSTANCE.setGeneralData(data);
    }

    static void onChunksUpdated(ResourceKey<Level> dimension, UUID teamId, List<ChunkSyncInfo> chunks) {
        MapManager.getInstance().ifPresent(m -> {
            MapDimension dim = m.getDimension(dimension);
            long now = System.currentTimeMillis();
            List<ChunkSyncInfo> copy = List.copyOf(chunks);
            ClientTaskQueue.queue(() -> {
                for (ChunkSyncInfo info : copy) {
                    dim.getRegion(XZ.regionFromChunk(info.x(), info.z()))
                            .getChunkForAbsoluteChunkPos(XZ.of(info.x(), info.z()))
                            .updateFromServer(now, info, teamId);
                }
            });
        });
    }

    static void onLoadedChunkView(ResourceKey<Level> dimension, Long2IntMap chunks) {
        MapManager.getInstance().ifPresent(m -> m.getDimension(dimension).updateLoadedChunkView(new Long2IntOpenHashMap(chunks)));
    }

    static void onPlayerDeath(GlobalPos pos, int deathNumber) {
        ClaimsClientImpl.INSTANCE.handlePlayerDeath(pos, deathNumber);
    }

    static void onPlayerVisibility(List<UUID> players) {
        VisibleClientPlayers.update(players);
        ClaimsClientImpl.INSTANCE.refreshMinimapIcons();
    }

    static void onTrackedPlayerPosition(GameProfile profile, @Nullable BlockPos pos) {
        ClaimsClientImpl.INSTANCE.updateTrackedPlayerPos(profile, pos);
    }

    static void onRegionDataReceived(RegionSyncKey key, byte[] data) {
        ClientTaskQueue.queue(new SyncRXTask(key, data));
    }

    static void onAddWaypoint(String name, GlobalPos pos, int color, boolean useGui) {
        if (useGui) {
            StringConfig nameConfig = new StringConfig();
            nameConfig.setValue(name);
            new WaypointAddScreen(nameConfig, pos, Color4I.rgb(color), null).openGui();
        } else {
            ClaimsClientImpl.addWaypoint(name, pos, color);
        }
    }

    static void onChunkChangeResponse(int total, int changed, Map<String, Integer> problems) {
        ChunkScreen.notifyChunkUpdates(total, changed, problems);
    }

    static void onOpenClaimGui(UUID teamId) {
        Team team = ClientTeams.team(teamId).orElse(null);
        if (team == null) {
            if (Minecraft.getInstance().player != null) {
                Minecraft.getInstance().player.displayClientMessage(Component.translatable("penguteams.teams.team_not_found", teamId).withStyle(ChatFormatting.RED), false);
            }
            return;
        }
        ChunkScreen.openChunkScreen(team);
    }

    static void onMarketPanel(String json) {
        dev.penguteams.claims.client.gui.MarketScreen.receive(json);
    }

    static void onClaimPanel(String json) {
        dev.penguteams.claims.client.gui.ClaimPanelScreen.receive(json);
    }

    static boolean skipBlockForMapHeight(BlockState state) {
        return ColorMapLoader.isIgnored(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }
}
