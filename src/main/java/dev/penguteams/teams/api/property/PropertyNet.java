package dev.penguteams.teams.api.property;

import net.minecraft.network.FriendlyByteBuf;

import java.util.Collection;

/** Small wire helpers shared by the built-in property classes. */
final class PropertyNet {
    private PropertyNet() {
    }

    static void writeStrings(FriendlyByteBuf buf, Collection<String> values) {
        buf.writeVarInt(values.size());
        for (String s : values) {
            buf.writeUtf(s, Short.MAX_VALUE);
        }
    }

    static <C extends Collection<String>> C readStrings(FriendlyByteBuf buf, C into) {
        int n = buf.readVarInt();
        for (int i = 0; i < n; i++) {
            into.add(buf.readUtf(Short.MAX_VALUE));
        }
        return into;
    }
}
