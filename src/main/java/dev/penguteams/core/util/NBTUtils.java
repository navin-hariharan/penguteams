package dev.penguteams.core.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;

import java.io.DataOutputStream;

public final class NBTUtils {
    private NBTUtils() {
    }

    /** Serialized size of the tag (optionally gzip-compressed), or -1 on error. */
    public static long getSizeInBytes(CompoundTag tag, boolean compressed) {
        try {
            ByteCounterOutputStream out = new ByteCounterOutputStream();
            if (compressed) {
                NbtIo.writeCompressed(tag, out);
            } else {
                NbtIo.write(tag, new DataOutputStream(out));
            }
            return out.getSize();
        } catch (Exception ex) {
            return -1L;
        }
    }
}
