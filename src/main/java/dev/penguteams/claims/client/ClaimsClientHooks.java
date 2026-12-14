package dev.penguteams.claims.client;

import com.mojang.authlib.GameProfile;
import dev.penguteams.claims.data.ChunkSyncInfo;
import dev.penguteams.claims.net.RegionSyncKey;
import dev.penguteams.claims.net.SendGeneralDataPayload;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The only bridge from common code (payload handlers, height scanning) into the client half of the module.
 * <p>
 * Every method is called on the <b>physical client, on the main (render) thread</b> unless stated otherwise,
 * and only ever from code paths that run on the client. Signatures use common types only, so this class is
 * safe to reference from common code; bodies may freely use {@code net.minecraft.client.*}.
 * <p>
 * Bodies delegate to {@link ClientHooksImpl}, so this class itself never touches client-only types.
 */
public final class ClaimsClientHooks {
    private ClaimsClientHooks() {
    }

    /**
     * Login: the server's team-manager id. Use it to select the local map cache folder
     * ({@code local/penguteams/data/<serverId>/...}) and reset client-side map / claim state.
     */
    public static void onLoginData(UUID serverId) {
        ClientHooksImpl.onLoginData(serverId);
    }

    /** The local player's team claim counts and limits changed (claimed, force-loaded, max claims, max force-loads). */
    public static void onGeneralData(SendGeneralDataPayload.GeneralChunkData data) {
        ClientHooksImpl.onGeneralData(data);
    }

    /**
     * Claim state of chunks in one dimension. {@code teamId} is the owner, or {@code Util.NIL_UUID} when the chunks
     * are unclaimed (or the owner's claims are hidden from this player). Each {@link ChunkSyncInfo} carries chunk
     * x/z and relative times (use {@link ChunkSyncInfo#getDateInfo}). Should update the map and then post
     * {@code ClaimsUpdatedFromServerEvent}.
     */
    public static void onChunksUpdated(ResourceKey<Level> dimension, UUID teamId, List<ChunkSyncInfo> chunks) {
        ClientHooksImpl.onChunksUpdated(dimension, teamId, chunks);
    }

    /**
     * Admin loaded-chunk overlay for a dimension: packed chunk pos -> {@code LoadedChunkViewPayload.LOADED} (1)
     * or {@code FORCE_LOADED} (2). An empty map turns the overlay off for that dimension.
     */
    public static void onLoadedChunkView(ResourceKey<Level> dimension, Long2IntMap chunks) {
        ClientHooksImpl.onLoadedChunkView(dimension, chunks);
    }

    /** The local player respawned after dying at {@code pos}; {@code deathNumber} is their total death count. Create a death waypoint if enabled. */
    public static void onPlayerDeath(GlobalPos pos, int deathNumber) {
        ClientHooksImpl.onPlayerDeath(pos, deathNumber);
    }

    /** Full replacement of the set of players the local player may see on the map (long-range / heads). */
    public static void onPlayerVisibility(List<UUID> visiblePlayers) {
        ClientHooksImpl.onPlayerVisibility(visiblePlayers);
    }

    /** Long-range tracking: {@code pos} is the player's block position, or null to stop showing them. */
    public static void onTrackedPlayerPosition(GameProfile profile, @Nullable BlockPos pos) {
        ClientHooksImpl.onTrackedPlayerPosition(profile, pos);
    }

    /**
     * A complete shared map region from an ally (all {@code SyncRXPayload} parts reassembled). {@code data} is the
     * region blob as produced by the sender's client. Called on the client main thread.
     */
    public static void onRegionDataReceived(RegionSyncKey key, byte[] data) {
        ClientHooksImpl.onRegionDataReceived(key, data);
    }

    /**
     * {@code /penguteams claims waypoint add}: add a waypoint (RGB {@code color}) at {@code pos}; when {@code useGui} is
     * true open the "add waypoint" screen prefilled with the name and position instead.
     */
    public static void onAddWaypoint(String name, GlobalPos pos, int color, boolean useGui) {
        ClientHooksImpl.onAddWaypoint(name, pos, color, useGui);
    }

    /**
     * Answer to a claim-screen request: {@code changed} of {@code total} chunks were modified; {@code problems}
     * maps failure result ids (translation keys such as {@code penguteams.claims.claim_result.not_owner}) to counts.
     */
    public static void onChunkChangeResponse(int total, int changed, Map<String, Integer> problems) {
        ClientHooksImpl.onChunkChangeResponse(total, changed, problems);
    }

    /**
     * Open the claim screen acting as team {@code teamId} (admin command). If the client does not know that team,
     * show {@code penguteams.teams.team_not_found} in red.
     */
    public static void onOpenClaimGui(UUID teamId) {
        ClientHooksImpl.onOpenClaimGui(teamId);
    }

    /** Claim names and team relation from the server (JSON), for map integrations. */
    public static void onClaimMapInfo(String json) {
        ClaimMapInfoCache.receive(json);
    }

    /** In-game claim market data from the server (JSON); updates or opens {@code MarketScreen}. */
    public static void onMarketPanel(String json) {
        ClientHooksImpl.onMarketPanel(json);
    }

    /** In-game claim panel data from the server (JSON); updates or opens {@code ClaimPanelScreen}. */
    public static void onClaimPanel(String json) {
        ClientHooksImpl.onClaimPanel(json);
    }

    /**
     * Height scanning for the map (client level only): true if this block should be treated like air when finding
     * the surface (plants, glass panes, torches... i.e. blocks whose map colour is "ignored"). Air is already
     * skipped before this is called. May be called from the map worker thread.
     */
    public static boolean skipBlockForMapHeight(BlockState state) {
        return ClientHooksImpl.skipBlockForMapHeight(state);
    }
}
