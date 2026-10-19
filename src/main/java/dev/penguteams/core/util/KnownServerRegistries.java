package dev.penguteams.core.util;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Server registry data clients cannot see on their own (dimension ids, advancement titles/icons),
 * sent to each player on login. {@link #client} is set on the client when received; {@link #server}
 * is computed when the server starts.
 */
public record KnownServerRegistries(List<ResourceLocation> dimension, Map<ResourceLocation, AdvancementInfo> advancements) {
    @Nullable
    public static KnownServerRegistries client;
    @Nullable
    public static KnownServerRegistries server;

    public static final StreamCodec<RegistryFriendlyByteBuf, KnownServerRegistries> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()), KnownServerRegistries::dimension,
            ByteBufCodecs.map(LinkedHashMap::new, ResourceLocation.STREAM_CODEC, AdvancementInfo.STREAM_CODEC), KnownServerRegistries::advancements,
            KnownServerRegistries::new
    );

    public static KnownServerRegistries create(MinecraftServer server) {
        List<ResourceLocation> dims = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            dims.add(level.dimension().location());
        }
        dims.sort(null);
        List<AdvancementInfo> infos = new ArrayList<>();
        server.getAdvancements().getAllAdvancements().forEach(holder -> holder.value().display()
                .ifPresent(d -> infos.add(new AdvancementInfo(holder.id(), d.getTitle(), d.getIcon()))));
        infos.sort(Comparator.comparing(AdvancementInfo::id));
        Map<ResourceLocation, AdvancementInfo> map = new LinkedHashMap<>();
        for (AdvancementInfo info : infos) {
            map.put(info.id(), info);
        }
        return new KnownServerRegistries(dims, map);
    }

    public record AdvancementInfo(ResourceLocation id, Component name, ItemStack icon) {
        public static final StreamCodec<RegistryFriendlyByteBuf, AdvancementInfo> STREAM_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, AdvancementInfo::id,
                ComponentSerialization.STREAM_CODEC, AdvancementInfo::name,
                ItemStack.OPTIONAL_STREAM_CODEC, AdvancementInfo::icon,
                AdvancementInfo::new
        );
    }
}
