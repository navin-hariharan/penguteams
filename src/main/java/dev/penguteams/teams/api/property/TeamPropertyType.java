package dev.penguteams.teams.api.property;

import dev.penguteams.core.icon.Color4I;
import dev.penguteams.teams.api.TeamsAPI;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Network type of a property: lets the client rebuild a property definition it doesn't know about.
 * Custom property classes register their own type with {@link #register(ResourceLocation, FromNet)}.
 */
public final class TeamPropertyType<T> {
    private static final Map<ResourceLocation, TeamPropertyType<?>> TYPES = new ConcurrentHashMap<>();

    public static final TeamPropertyType<Boolean> BOOLEAN = register("boolean", BooleanProperty::fromNetwork);
    public static final TeamPropertyType<String> STRING = register("string", StringProperty::fromNetwork);
    public static final TeamPropertyType<List<String>> STRING_LIST = register("string_list", StringListProperty::fromNetwork);
    public static final TeamPropertyType<Set<String>> STRING_SET = register("string_set", StringSetProperty::fromNetwork);
    public static final TeamPropertyType<Integer> INT = register("int", IntProperty::fromNetwork);
    public static final TeamPropertyType<Double> DOUBLE = register("double", DoubleProperty::fromNetwork);
    public static final TeamPropertyType<Color4I> COLOR = register("color", ColorProperty::fromNetwork);
    public static final TeamPropertyType<String> ENUM = register("enum", EnumProperty::fromNetwork);
    public static final TeamPropertyType<PrivacyMode> PRIVACY_MODE = register("privacy_mode", PrivacyProperty::fromNetwork);
    public static final TeamPropertyType<BigInteger> BIG_INTEGER = register("big_integer", BigIntegerProperty::fromNetwork);
    public static final TeamPropertyType<Map<String, Integer>> INT_MAP = register("int_map", StringMapProperty.ToInteger::fromNetwork);
    public static final TeamPropertyType<Map<String, Boolean>> BOOL_MAP = register("bool_map", StringMapProperty.ToBoolean::fromNetwork);
    public static final TeamPropertyType<Map<String, String>> STRING_MAP = register("string_map", StringMapProperty.ToString::fromNetwork);

    private final ResourceLocation id;
    private final FromNet<T> deserializer;

    private TeamPropertyType(ResourceLocation id, FromNet<T> deserializer) {
        this.id = id;
        this.deserializer = deserializer;
    }

    public ResourceLocation getId() {
        return id;
    }

    private static <Y> TeamPropertyType<Y> register(String path, FromNet<Y> deserializer) {
        return register(TeamsAPI.rl(path), deserializer);
    }

    public static <Y> TeamPropertyType<Y> register(ResourceLocation id, FromNet<Y> deserializer) {
        TeamPropertyType<Y> type = new TeamPropertyType<>(id, deserializer);
        if (TYPES.putIfAbsent(id, type) != null) {
            throw new IllegalStateException("Team property type " + id + " registered twice");
        }
        return type;
    }

    /** Reads a property definition written by {@link #write}. */
    public static TeamProperty<?> read(RegistryFriendlyByteBuf buf) {
        ResourceLocation typeId = buf.readResourceLocation();
        ResourceLocation propId = buf.readResourceLocation();
        boolean editable = buf.readBoolean();
        boolean hidden = buf.readBoolean();
        boolean syncToAll = buf.readBoolean();
        TeamPropertyType<?> type = TYPES.get(typeId);
        if (type == null) {
            throw new IllegalStateException("Unknown team property type " + typeId + " for property " + propId);
        }
        TeamProperty<?> prop = type.deserializer.apply(propId, buf);
        if (!editable) {
            prop.notPlayerEditable();
        }
        if (hidden) {
            prop.hidden();
        }
        if (syncToAll) {
            prop.syncToAll();
        }
        return prop;
    }

    public static void write(RegistryFriendlyByteBuf buf, TeamProperty<?> prop) {
        buf.writeResourceLocation(prop.getType().id);
        buf.writeResourceLocation(prop.getId());
        buf.writeBoolean(prop.isPlayerEditable());
        buf.writeBoolean(prop.isHidden());
        buf.writeBoolean(prop.shouldSyncToAll());
        prop.write(buf);
    }

    @FunctionalInterface
    public interface FromNet<Y> {
        TeamProperty<Y> apply(ResourceLocation id, RegistryFriendlyByteBuf buf);
    }
}
