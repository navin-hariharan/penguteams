package dev.penguteams.core.config;

import dev.penguteams.core.icon.Color4I;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;

/**
 * Three-valued boolean: true, false, or "use the default". Stored in NBT as an absent key for DEFAULT.
 */
public enum Tristate {
    FALSE("false", "false", InteractionResult.FAIL, 0xD52834),
    TRUE("true", "true", InteractionResult.SUCCESS, 0x33AA33),
    DEFAULT("default", "Default", InteractionResult.PASS, 0x0094FF);

    public static final Tristate[] VALUES = values();
    public static final NameMap<Tristate> NAME_MAP = NameMap.of(DEFAULT, VALUES)
            .id(t -> t.name)
            .name(t -> Component.literal(t.displayName))
            .color(t -> t.color)
            .create();

    public final String name;
    public final String displayName;
    public final InteractionResult result;
    public final Color4I color;

    Tristate(String name, String displayName, InteractionResult result, int color) {
        this.name = name;
        this.displayName = displayName;
        this.result = result;
        this.color = Color4I.rgb(color);
    }

    public boolean get(boolean def) {
        return this == DEFAULT ? def : this == TRUE;
    }

    public void write(CompoundTag tag, String key) {
        if (this != DEFAULT) {
            tag.putBoolean(key, this == TRUE);
        }
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeByte(ordinal());
    }

    @Override
    public String toString() {
        return name;
    }
}
