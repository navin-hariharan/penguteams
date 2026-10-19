package dev.penguteams.core.mixin;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.Lifecycle;
import dev.penguteams.core.util.text.ExtendableTextColor;
import net.minecraft.network.chat.TextColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets colour names registered through {@code RegisterCustomColorEvent} be parsed like vanilla named colours.
 */
@Mixin(TextColor.class)
public abstract class TextColorMixin {
    @Inject(method = "parseColor", at = @At("HEAD"), cancellable = true)
    private static void penguteams$parseCustomColor(String name, CallbackInfoReturnable<DataResult<TextColor>> cir) {
        TextColor custom = ExtendableTextColor.getCustomColors().get(name);
        if (custom != null) {
            cir.setReturnValue(DataResult.success(custom, Lifecycle.stable()));
        }
    }
}
