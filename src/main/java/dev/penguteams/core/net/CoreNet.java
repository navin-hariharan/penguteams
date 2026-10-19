package dev.penguteams.core.net;

/**
 * Registers the core module's own payloads.
 */
public final class CoreNet {
    private CoreNet() {
    }

    public static void register() {
        NetworkHelper.registerS2C(SyncKnownServerRegistriesPayload.TYPE, SyncKnownServerRegistriesPayload.STREAM_CODEC, SyncKnownServerRegistriesPayload::handle);
        NetworkHelper.registerS2C(SyncConfigFromServerPayload.TYPE, SyncConfigFromServerPayload.STREAM_CODEC, SyncConfigFromServerPayload::handle);
        NetworkHelper.registerS2C(SidebarButtonVisibilityPayload.TYPE, SidebarButtonVisibilityPayload.STREAM_CODEC, SidebarButtonVisibilityPayload::handle);
        NetworkHelper.registerS2C(SyncGameStagesPayload.TYPE, SyncGameStagesPayload.STREAM_CODEC, SyncGameStagesPayload::handle);
        NetworkHelper.registerC2S(SyncConfigToServerPayload.TYPE, SyncConfigToServerPayload.STREAM_CODEC, SyncConfigToServerPayload::handle);
    }
}
