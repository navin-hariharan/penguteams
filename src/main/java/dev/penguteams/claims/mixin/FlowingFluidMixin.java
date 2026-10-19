package dev.penguteams.claims.mixin;

import dev.penguteams.claims.util.ClaimBoundaryHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/** With flowing_fluid_protection on, removes spread targets that would cross into a protected claim. */
@Mixin(FlowingFluid.class)
public abstract class FlowingFluidMixin {
    @Inject(method = "getSpread", at = @At("RETURN"))
    private void penguteams$restrictSpread(Level level, BlockPos pos, BlockState state, CallbackInfoReturnable<Map<Direction, FluidState>> cir) {
        Map<Direction, FluidState> spread = cir.getReturnValue();
        if (spread != null && !spread.isEmpty()) {
            ClaimBoundaryHelper.applyFluidSpreadRestrictions(level, pos, spread);
        }
    }
}
