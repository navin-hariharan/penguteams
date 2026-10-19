package dev.penguteams.teams.net;

import dev.penguteams.core.net.NetworkHelper;

/** Registers all teams payloads with the core module's queue (must run during mod construction). */
public final class TeamsNet {
    private TeamsNet() {
    }

    public static void register() {
        NetworkHelper.registerS2C(SyncTeamsPayload.TYPE, SyncTeamsPayload.STREAM_CODEC, SyncTeamsPayload::handle);
        NetworkHelper.registerS2C(SyncMessageHistoryPayload.TYPE, SyncMessageHistoryPayload.STREAM_CODEC, SyncMessageHistoryPayload::handle);
        NetworkHelper.registerS2C(OpenMyTeamGuiPayload.TYPE, OpenMyTeamGuiPayload.STREAM_CODEC, OpenMyTeamGuiPayload::handle);
        NetworkHelper.registerS2C(UpdatePropertiesResponsePayload.TYPE, UpdatePropertiesResponsePayload.STREAM_CODEC, UpdatePropertiesResponsePayload::handle);
        NetworkHelper.registerS2C(SendMessageResponsePayload.TYPE, SendMessageResponsePayload.STREAM_CODEC, SendMessageResponsePayload::handle);
        NetworkHelper.registerS2C(UpdatePresencePayload.TYPE, UpdatePresencePayload.STREAM_CODEC, UpdatePresencePayload::handle);
        NetworkHelper.registerS2C(ToggleChatResponsePayload.TYPE, ToggleChatResponsePayload.STREAM_CODEC, ToggleChatResponsePayload::handle);

        NetworkHelper.registerC2S(OpenGuiPayload.TYPE, OpenGuiPayload.STREAM_CODEC, OpenGuiPayload::handle);
        NetworkHelper.registerC2S(UpdatePropertiesRequestPayload.TYPE, UpdatePropertiesRequestPayload.STREAM_CODEC, UpdatePropertiesRequestPayload::handle);
        NetworkHelper.registerC2S(SendMessagePayload.TYPE, SendMessagePayload.STREAM_CODEC, SendMessagePayload::handle);
        NetworkHelper.registerC2S(CreatePartyPayload.TYPE, CreatePartyPayload.STREAM_CODEC, CreatePartyPayload::handle);
        NetworkHelper.registerC2S(PlayerGuiOperationPayload.TYPE, PlayerGuiOperationPayload.STREAM_CODEC, PlayerGuiOperationPayload::handle);
        NetworkHelper.registerC2S(ToggleChatRedirectionPayload.TYPE, ToggleChatRedirectionPayload.STREAM_CODEC, ToggleChatRedirectionPayload::handle);
    }
}
