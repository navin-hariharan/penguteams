package dev.penguteams.claims.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.penguteams.claims.util.ClaimBoundaryHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.FireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** With fire_spread_protection on, fire may not spread across a protected claim border. */
@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/FireBlock;getIgniteOdds(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)I"))
    private int penguteams$igniteOdds(FireBlock self, LevelReader level, BlockPos target, Operation<Integer> original,
                                     @Local(argsOnly = true) BlockPos firePos) {
        if (ClaimBoundaryHelper.shouldPreventFireSpread(level, firePos, target)) {
            return 0;
        }
        return original.call(self, level, target);
    }
}
