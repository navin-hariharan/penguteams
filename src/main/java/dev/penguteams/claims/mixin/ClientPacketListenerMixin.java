package dev.penguteams.claims.mixin;

import dev.penguteams.claims.client.ClaimsClientImpl;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Feeds the client map: newly received chunks get scanned, changed blocks get their columns re-rendered.
 * TAIL is only reached on the main thread (the handlers first bounce themselves off the network thread).
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "handleLevelChunkWithLight", at = @At("TAIL"))
    private void penguteams$chunkReceived(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        ClaimsClientImpl.INSTANCE.onChunkLoaded(packet.getX(), packet.getZ());
    }

    @Inject(method = "handleBlockUpdate", at = @At("TAIL"))
    private void penguteams$blockChanged(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        ClaimsClientImpl.INSTANCE.rerender(packet.getPos());
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("TAIL"))
    private void penguteams$sectionChanged(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        packet.runUpdates((pos, state) -> ClaimsClientImpl.INSTANCE.rerender(pos));
    }
}
