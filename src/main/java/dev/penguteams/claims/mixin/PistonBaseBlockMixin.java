package dev.penguteams.claims.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.penguteams.claims.util.ClaimBoundaryHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** With piston_protection on, pistons can't push or pull blocks across a protected claim border. */
@Mixin(PistonBaseBlock.class)
public abstract class PistonBaseBlockMixin {
    @Inject(method = "moveBlocks", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;getToPush()Ljava/util/List;"))
    private void penguteams$checkClaims(Level level, BlockPos pos, Direction direction, boolean extending,
                                       CallbackInfoReturnable<Boolean> cir, @Local PistonStructureResolver resolver) {
        if (ClaimBoundaryHelper.shouldPreventPistonMovement(level, pos, resolver)) {
            cir.setReturnValue(false);
        }
    }
}
