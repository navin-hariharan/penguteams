package dev.penguteams.claims.net;

import dev.penguteams.core.net.NetworkHelper;

/**
 * Registers every claims payload with the core module's network helper (must run during mod construction).
 * Client-bound handlers only forward to {@code ClaimsClientHooks}, which is only reached on the client.
 */
public final class ClaimsNet {
    private ClaimsNet() {
    }

    public static void register() {
        // client -> server
        NetworkHelper.registerC2S(RequestChunkChangePayload.TYPE, RequestChunkChangePayload.STREAM_CODEC, RequestChunkChangePayload::handle);
        NetworkHelper.registerC2S(TeleportFromMapPayload.TYPE, TeleportFromMapPayload.STREAM_CODEC, TeleportFromMapPayload::handle);
        NetworkHelper.registerC2S(UpdateForceLoadExpiryPayload.TYPE, UpdateForceLoadExpiryPayload.STREAM_CODEC, UpdateForceLoadExpiryPayload::handle);
        NetworkHelper.registerC2S(SyncTXPayload.TYPE, SyncTXPayload.STREAM_CODEC, SyncTXPayload::handle);
        NetworkHelper.registerC2S(ClaimPanelRequestPayload.TYPE, ClaimPanelRequestPayload.STREAM_CODEC, ClaimPanelRequestPayload::handle);
        NetworkHelper.registerC2S(MarketRequestPayload.TYPE, MarketRequestPayload.STREAM_CODEC, MarketRequestPayload::handle);
        NetworkHelper.registerC2S(ShareWaypointPayload.TYPE, ShareWaypointPayload.STREAM_CODEC, ShareWaypointPayload::handle);

        // server -> client
        NetworkHelper.registerS2C(AddWaypointPayload.TYPE, AddWaypointPayload.STREAM_CODEC, AddWaypointPayload::handle);
        NetworkHelper.registerS2C(ChunkChangeResponsePayload.TYPE, ChunkChangeResponsePayload.STREAM_CODEC, ChunkChangeResponsePayload::handle);
        NetworkHelper.registerS2C(LoadedChunkViewPayload.TYPE, LoadedChunkViewPayload.STREAM_CODEC, LoadedChunkViewPayload::handle);
        NetworkHelper.registerS2C(LoginDataPayload.TYPE, LoginDataPayload.STREAM_CODEC, LoginDataPayload::handle);
        NetworkHelper.registerS2C(PlayerDeathPayload.TYPE, PlayerDeathPayload.STREAM_CODEC, PlayerDeathPayload::handle);
        NetworkHelper.registerS2C(PlayerVisibilityPayload.TYPE, PlayerVisibilityPayload.STREAM_CODEC, PlayerVisibilityPayload::handle);
        NetworkHelper.registerS2C(SendChunkPayload.TYPE, SendChunkPayload.STREAM_CODEC, SendChunkPayload::handle);
        NetworkHelper.registerS2C(SendGeneralDataPayload.TYPE, SendGeneralDataPayload.STREAM_CODEC, SendGeneralDataPayload::handle);
        NetworkHelper.registerS2C(SendManyChunksPayload.TYPE, SendManyChunksPayload.STREAM_CODEC, SendManyChunksPayload::handle);
        NetworkHelper.registerS2C(SendPlayerPositionPayload.TYPE, SendPlayerPositionPayload.STREAM_CODEC, SendPlayerPositionPayload::handle);
        NetworkHelper.registerS2C(SyncRXPayload.TYPE, SyncRXPayload.STREAM_CODEC, SyncRXPayload::handle);
        NetworkHelper.registerS2C(ClaimPanelPayload.TYPE, ClaimPanelPayload.STREAM_CODEC, ClaimPanelPayload::handle);
        NetworkHelper.registerS2C(ClaimMapInfoPayload.TYPE, ClaimMapInfoPayload.STREAM_CODEC, ClaimMapInfoPayload::handle);
        NetworkHelper.registerS2C(MarketPanelPayload.TYPE, MarketPanelPayload.STREAM_CODEC, MarketPanelPayload::handle);
        NetworkHelper.registerS2C(OpenClaimGuiPayload.TYPE, OpenClaimGuiPayload.STREAM_CODEC, OpenClaimGuiPayload::handle);
    }
}
