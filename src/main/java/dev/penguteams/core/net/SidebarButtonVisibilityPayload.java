package dev.penguteams.core.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.client.ClientPayloadHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C: force a sidebar button hidden (visible=false) or release that override. */
public record SidebarButtonVisibilityPayload(ResourceLocation id, boolean visible) implements CustomPacketPayload {
    public static final Type<SidebarButtonVisibilityPayload> TYPE = new Type<>(PenguTeams.id("core/sidebar_button_visibility"));
    public static final StreamCodec<FriendlyByteBuf, SidebarButtonVisibilityPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, SidebarButtonVisibilityPayload::id,
            ByteBufCodecs.BOOL, SidebarButtonVisibilityPayload::visible,
            SidebarButtonVisibilityPayload::new
    );

    @Override
    public Type<SidebarButtonVisibilityPayload> type() {
        return TYPE;
    }

    public static void handle(SidebarButtonVisibilityPayload p, IPayloadContext ctx) {
        ClientPayloadHandler.sidebarVisibility(p.id(), p.visible());
    }
}
