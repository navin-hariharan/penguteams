package dev.penguteams.core.mixin.client;

import net.minecraft.client.gui.components.MultilineTextField;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Allows moving the selection anchor of a multi-line text field independently of the cursor. */
@Mixin(MultilineTextField.class)
public interface MultilineTextFieldAccessor {
    @Accessor("selectCursor")
    void penguteams$setSelectCursor(int pos);

    @Accessor("selectCursor")
    int penguteams$getSelectCursor();
}
