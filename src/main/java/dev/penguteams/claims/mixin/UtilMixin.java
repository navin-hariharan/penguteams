package dev.penguteams.claims.mixin;

import dev.penguteams.claims.client.ClaimsClientImpl;
import net.minecraft.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets pending map writes finish when the game shuts its worker pools down. Client only. */
@Mixin(Util.class)
public abstract class UtilMixin {
    @Inject(method = "shutdownExecutors", at = @At("HEAD"))
    private static void penguteams$shutdownMapExecutor(CallbackInfo ci) {
        ClaimsClientImpl.shutdownMapExecutor();
    }
}
