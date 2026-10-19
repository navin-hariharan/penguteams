package dev.penguteams.claims.mixin;

import dev.penguteams.claims.util.ClaimsUtils;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Boats and minecarts in claims can't be broken by explosions or unauthorised players. */
@Mixin(VehicleEntity.class)
public abstract class VehicleEntityMixin {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void penguteams$protectVehicle(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (ClaimsUtils.shouldProtectNonLivingEntity((Entity) (Object) this, source)) {
            cir.setReturnValue(false);
        }
    }
}
