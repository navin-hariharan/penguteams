package dev.penguteams.claims.mixin;

import dev.penguteams.claims.util.ClaimsUtils;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Item frames in claims can't be knocked out by explosions or unauthorised players. */
@Mixin(ItemFrame.class)
public abstract class ItemFrameMixin {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void penguteams$protectFrame(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (ClaimsUtils.shouldProtectNonLivingEntity((Entity) (Object) this, source)) {
            cir.setReturnValue(false);
        }
    }
}
