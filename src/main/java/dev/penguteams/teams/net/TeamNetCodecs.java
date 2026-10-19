package dev.penguteams.teams.net;

import com.mojang.authlib.GameProfile;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.UUID;

/** Codecs for API types that cannot carry their own codec. */
public final class TeamNetCodecs {
    /** id, name, online, team id, extra data (the profile is rebuilt from id + name). */
    public static final StreamCodec<FriendlyByteBuf, KnownClientPlayer> KNOWN_PLAYER = StreamCodec.of(
            (buf, p) -> {
                UUIDUtil.STREAM_CODEC.encode(buf, p.id());
                buf.writeUtf(p.name(), Short.MAX_VALUE);
                buf.writeBoolean(p.online());
                UUIDUtil.STREAM_CODEC.encode(buf, p.teamId());
                buf.writeNbt(p.extraData());
            },
            buf -> {
                UUID id = UUIDUtil.STREAM_CODEC.decode(buf);
                String name = buf.readUtf(Short.MAX_VALUE);
                boolean online = buf.readBoolean();
                UUID teamId = UUIDUtil.STREAM_CODEC.decode(buf);
                CompoundTag extra = buf.readNbt();
                return new KnownClientPlayer(id, name, online, teamId, new GameProfile(id, name), extra == null ? new CompoundTag() : extra);
            }
    );

    private TeamNetCodecs() {
    }
}
