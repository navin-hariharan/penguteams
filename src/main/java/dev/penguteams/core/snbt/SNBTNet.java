package dev.penguteams.core.snbt;

import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.EndTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.Nullable;

/**
 * Compact network encoding for SNBT compounds that keeps the "boolean literal" hints (comments are
 * not transmitted). Both ends must use this class; it is not vanilla NBT wire format.
 */
public final class SNBTNet {
    private static final int MAX_STRING = Short.MAX_VALUE;

    private SNBTNet() {
    }

    public static void writeCompound(FriendlyByteBuf buf, @Nullable CompoundTag tag) {
        if (tag == null) {
            buf.writeVarInt(-1);
            return;
        }
        SNBTCompoundTag snbt = tag instanceof SNBTCompoundTag s ? s : null;
        buf.writeVarInt(tag.size());
        for (String key : tag.getAllKeys()) {
            Tag value = tag.get(key);
            buf.writeUtf(key, MAX_STRING);
            buf.writeByte(value == null ? Tag.TAG_END : value.getId());
            if (value instanceof ByteTag) {
                buf.writeByte(snbt == null ? SNBTTagProperties.PLAIN : snbt.getProperties(key).valueType);
            }
            writePayload(buf, value);
        }
    }

    @Nullable
    public static SNBTCompoundTag readCompound(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0) {
            return null;
        }
        SNBTCompoundTag tag = new SNBTCompoundTag();
        for (int i = 0; i < size; i++) {
            String key = buf.readUtf(MAX_STRING);
            byte type = buf.readByte();
            if (type == Tag.TAG_BYTE) {
                int hint = buf.readByte();
                byte b = buf.readByte();
                if (hint == SNBTTagProperties.BOOL_TRUE || hint == SNBTTagProperties.BOOL_FALSE) {
                    tag.putBoolean(key, b != 0);
                } else {
                    tag.putByte(key, b);
                }
            } else {
                tag.put(key, readPayload(buf, type));
            }
        }
        return tag;
    }

    private static void writePayload(FriendlyByteBuf buf, @Nullable Tag tag) {
        if (tag == null || tag instanceof EndTag) {
            return;
        }
        if (tag instanceof ByteTag t) {
            buf.writeByte(t.getAsByte());
        } else if (tag instanceof ShortTag t) {
            buf.writeShort(t.getAsShort());
        } else if (tag instanceof IntTag t) {
            buf.writeInt(t.getAsInt());
        } else if (tag instanceof LongTag t) {
            buf.writeLong(t.getAsLong());
        } else if (tag instanceof FloatTag t) {
            buf.writeFloat(t.getAsFloat());
        } else if (tag instanceof DoubleTag t) {
            buf.writeDouble(t.getAsDouble());
        } else if (tag instanceof StringTag t) {
            buf.writeUtf(t.getAsString(), MAX_STRING);
        } else if (tag instanceof ByteArrayTag t) {
            buf.writeByteArray(t.getAsByteArray());
        } else if (tag instanceof IntArrayTag t) {
            buf.writeVarIntArray(t.getAsIntArray());
        } else if (tag instanceof LongArrayTag t) {
            buf.writeLongArray(t.getAsLongArray());
        } else if (tag instanceof ListTag t) {
            buf.writeVarInt(t.size());
            if (!t.isEmpty()) {
                buf.writeByte(t.getElementType());
                for (Tag e : t) {
                    writePayload(buf, e);
                }
            }
        } else if (tag instanceof CompoundTag t) {
            writeCompound(buf, t);
        } else {
            throw new IllegalArgumentException("Unsupported tag type " + tag.getId());
        }
    }

    private static Tag readPayload(FriendlyByteBuf buf, byte type) {
        switch (type) {
            case Tag.TAG_END:
                return EndTag.INSTANCE;
            case Tag.TAG_BYTE:
                return ByteTag.valueOf(buf.readByte());
            case Tag.TAG_SHORT:
                return ShortTag.valueOf(buf.readShort());
            case Tag.TAG_INT:
                return IntTag.valueOf(buf.readInt());
            case Tag.TAG_LONG:
                return LongTag.valueOf(buf.readLong());
            case Tag.TAG_FLOAT:
                return FloatTag.valueOf(buf.readFloat());
            case Tag.TAG_DOUBLE:
                return DoubleTag.valueOf(buf.readDouble());
            case Tag.TAG_STRING:
                return StringTag.valueOf(buf.readUtf(MAX_STRING));
            case Tag.TAG_BYTE_ARRAY:
                return new ByteArrayTag(buf.readByteArray());
            case Tag.TAG_INT_ARRAY:
                return new IntArrayTag(buf.readVarIntArray());
            case Tag.TAG_LONG_ARRAY:
                return new LongArrayTag(buf.readLongArray());
            case Tag.TAG_LIST: {
                int n = buf.readVarInt();
                ListTag list = new ListTag();
                if (n > 0) {
                    byte et = buf.readByte();
                    for (int i = 0; i < n; i++) {
                        list.add(readPayload(buf, et));
                    }
                }
                return list;
            }
            case Tag.TAG_COMPOUND: {
                SNBTCompoundTag c = readCompound(buf);
                return c == null ? new SNBTCompoundTag() : c;
            }
            default:
                throw new IllegalArgumentException("Unsupported tag type " + type);
        }
    }
}
