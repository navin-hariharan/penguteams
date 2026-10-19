package dev.penguteams.web.api;

import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/** Registry for optional integrations used by the web panel. */
public final class WebIntegrations {
    @Nullable
    private static volatile WebMapIntegration mapIntegration;

    private WebIntegrations() {
    }

    public static void setMapIntegration(@Nullable WebMapIntegration integration) {
        mapIntegration = integration;
    }

    public static Optional<WebMapIntegration> mapIntegration() {
        return Optional.ofNullable(mapIntegration);
    }
}
