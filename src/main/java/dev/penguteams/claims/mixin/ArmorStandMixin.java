package dev.penguteams.claims.mixin;

import dev.penguteams.claims.api.Protection;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Taking or placing armor stand equipment goes through {@code interactAt}; check entity-interact rights at the
 * stand's own position (the interact-specific event only covers the player's position).
 */
@Mixin(ArmorStand.class)
public abstract class ArmorStandMixin {
    @Inject(method = "interactAt", at = @At("HEAD"), cancellable = true)
    private void penguteams$protectStand(Player player, Vec3 vec, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (player.level().isClientSide()) {
            return;
        }
        ArmorStand self = (ArmorStand) (Object) this;
        ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
        if (mgr != null && mgr.shouldPreventInteraction(player, hand, self.blockPosition(), Protection.INTERACT_ENTITY, self)) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
