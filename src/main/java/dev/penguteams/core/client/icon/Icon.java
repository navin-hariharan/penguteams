package dev.penguteams.core.client.icon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.PixelBuffer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Base of every drawable icon. Icons are (mostly) immutable: {@code with*} methods return new instances.
 * <p>
 * String syntax understood by {@link #getIcon(String)}:
 * <ul>
 *   <li>{@code ""} / {@code "none"}: empty</li>
 *   <li>{@code "#RRGGBB"}, {@code "#AARRGGBB"}, {@code "color:<c>"}: solid colour</li>
 *   <li>{@code "item:<id> [count] [damage] [components-snbt]"}: item</li>
 *   <li>{@code "http(s)://..."}, {@code "file:..."}: remote / local image</li>
 *   <li>{@code "bullet:<c>"}, {@code "hollow_rectangle:<c>"}, {@code "part:<icon>"}</li>
 *   <li>{@code "ns:path.png"}: texture; any other {@code "ns:path"}: block-atlas sprite</li>
 *   <li>{@code "a + b"} combines icons; {@code "; key=value"} suffixes (semicolon followed by a space) set properties
 *       ({@code padding}, {@code border}, {@code border_round_edges}, {@code color}, {@code tint}, plus icon-specific ones)</li>
 * </ul>
 */
public abstract class Icon implements Drawable {
    public static final Codec<Icon> CODEC = ExtraCodecs.JSON.xmap(Icon::getIcon, Icon::getJson);
    public static final StreamCodec<FriendlyByteBuf, Icon> STREAM_CODEC = StreamCodec.of(
            (buf, icon) -> buf.writeUtf(icon.toString()),
            buf -> getIcon(buf.readUtf()));

    public static Icon empty() {
        return ColorIcon.EMPTY;
    }

    public static Icon getIcon(@Nullable ResourceLocation id) {
        return id == null ? empty() : getIcon(id.toString());
    }

    public static Icon getIcon(@Nullable JsonElement json) {
        if (json == null || json.isJsonNull()) {
            return empty();
        }
        if (json.isJsonArray()) {
            List<Icon> list = new ArrayList<>();
            for (JsonElement e : json.getAsJsonArray()) {
                list.add(getIcon(e));
            }
            return CombinedIcon.getCombined(list);
        }
        if (json.isJsonObject()) {
            return fromJsonObject(json.getAsJsonObject());
        }
        String s = json.getAsString();
        if (isNone(s)) {
            return empty();
        }
        Icon preset = IconPresets.MAP.get(s);
        return preset != null ? preset : getIcon(s);
    }

    private static Icon fromJsonObject(JsonObject o) {
        String id = o.has("id") ? o.get("id").getAsString() : "";
        switch (id) {
            case "color":
                return ColorIcon.of(Color4I.fromJson(o.get("color")));
            case "padding":
                return getIcon(o.get("parent")).withPadding(o.has("padding") ? o.get("padding").getAsInt() : 0);
            case "tint":
                return getIcon(o.get("parent")).withTint(Color4I.fromJson(o.get("color")));
            case "animation": {
                List<Icon> frames = new ArrayList<>();
                if (o.has("icons")) {
                    for (JsonElement e : o.getAsJsonArray("icons")) {
                        frames.add(getIcon(e));
                    }
                }
                return IconAnimation.fromList(frames, true);
            }
            case "border": {
                Icon inner = o.has("icon") ? getIcon(o.get("icon")) : empty();
                Color4I color = o.has("color") ? Color4I.fromJson(o.get("color")) : Color4I.empty();
                boolean round = o.has("round_edges") && o.get("round_edges").getAsBoolean();
                return inner.withBorder(color, round);
            }
            case "bullet":
                return new BulletIcon().setColor(o.has("color") ? Color4I.fromJson(o.get("color")) : Color4I.empty());
            case "hollow_rectangle":
                return new HollowRectangleIcon(Color4I.fromJson(o.get("color")), o.has("round_edges") && o.get("round_edges").getAsBoolean());
            case "part":
                return new PartIcon(getIcon(o.get("parent")),
                        intOr(o, "x", 0), intOr(o, "y", 0), intOr(o, "width", 256), intOr(o, "height", 256),
                        intOr(o, "corner", 6), intOr(o, "texture_width", 256), intOr(o, "texture_height", 256));
            default:
                return empty();
        }
    }

    private static int intOr(JsonObject o, String key, int def) {
        return o.has(key) ? o.get(key).getAsInt() : def;
    }

    public static Icon getIcon(@Nullable String id) {
        if (id == null || isNone(id)) {
            return empty();
        }
        String[] parts = id.split(" \\+ ");
        if (parts.length > 1) {
            List<Icon> list = new ArrayList<>(parts.length);
            for (String p : parts) {
                list.add(getIcon(p));
            }
            return CombinedIcon.getCombined(list);
        }
        // "; " (with the space) so SNBT like "[I;1,2]" inside item specs is not split
        String[] segs = id.split("; ");
        Icon icon = parseSingle(segs[0].trim());
        if (segs.length == 1 || icon.isEmpty()) {
            return icon;
        }
        IconProperties props = new IconProperties();
        for (int i = 1; i < segs.length; i++) {
            String seg = segs[i].trim();
            if (seg.isEmpty()) {
                continue;
            }
            int eq = seg.indexOf('=');
            if (eq < 0) {
                props.set(seg, "1");
            } else {
                props.set(seg.substring(0, eq).trim(), seg.substring(eq + 1).trim());
            }
        }
        icon.setProperties(props);
        int padding = props.getInt("padding", 0);
        if (padding != 0) {
            icon = icon.withPadding(padding);
        }
        Color4I border = props.getColor("border");
        if (border != null) {
            icon = icon.withBorder(border, props.getBoolean("border_round_edges", false));
        }
        Color4I color = props.getColor("color");
        if (color != null) {
            icon = icon.withColor(color);
        }
        Color4I tint = props.getColor("tint");
        if (tint != null) {
            icon = icon.withTint(tint);
        }
        return icon;
    }

    private static Icon parseSingle(String id) {
        if (isNone(id)) {
            return empty();
        }
        Color4I col = Color4I.fromString(id);
        if (!col.isEmpty()) {
            return ColorIcon.of(col);
        }
        int colon = id.indexOf(':');
        if (colon > 0) {
            String scheme = id.substring(0, colon);
            String rest = id.substring(colon + 1);
            switch (scheme) {
                case "color":
                    return ColorIcon.of(Color4I.fromString(rest));
                case "item":
                    return ItemIcon.getItemIcon(rest);
                case "bullet":
                    return new BulletIcon().setColor(Color4I.fromString(rest));
                case "hollow_rectangle":
                    return new HollowRectangleIcon(Color4I.fromString(rest), false);
                case "part":
                    return new PartIcon(getIcon(rest));
                case "http":
                case "https":
                case "file":
                    try {
                        return new URLImageIcon(new URI(id));
                    } catch (Exception ex) {
                        return new ImageIcon(ImageIcon.MISSING_IMAGE);
                    }
                default:
                    break;
            }
        }
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            return empty();
        }
        return id.endsWith(".png") || id.endsWith(".jpg") ? new ImageIcon(rl) : new AtlasSpriteIcon(rl);
    }

    static boolean isNone(String id) {
        return id.isEmpty() || id.equals("none") || id.equals("minecraft:none");
    }

    public boolean isEmpty() {
        return false;
    }

    public Icon copy() {
        return this;
    }

    public JsonElement getJson() {
        return new JsonPrimitive(toString());
    }

    public final Icon combineWith(Icon icon) {
        if (icon.isEmpty()) {
            return this;
        }
        return isEmpty() ? icon : new CombinedIcon(List.of(this, icon));
    }

    public final Icon combineWith(Icon... icons) {
        if (icons.length == 0) {
            return this;
        }
        if (icons.length == 1) {
            return combineWith(icons[0]);
        }
        List<Icon> list = new ArrayList<>(icons.length + 1);
        list.add(this);
        list.addAll(Arrays.asList(icons));
        return CombinedIcon.getCombined(list);
    }

    /** Replaces the icon's colour where that makes sense (solid colours, textures' vertex colour). */
    public Icon withColor(Color4I color) {
        return copy();
    }

    /** Multiplies the icon's colour. */
    public Icon withTint(Color4I color) {
        return this;
    }

    /** 1px outline drawn around the (shrunk) icon; an empty colour just adds 1px padding. */
    public final Icon withBorder(Color4I color, boolean roundEdges) {
        return color.isEmpty() ? withPadding(1) : new IconWithBorder(this, color, roundEdges);
    }

    public final Icon withPadding(int padding) {
        return padding == 0 ? this : new IconWithPadding(this, padding);
    }

    /** Sub-region in normalised texture coordinates (textures/sprites only). */
    public Icon withUV(float u0, float v0, float u1, float v1) {
        return this;
    }

    /** Sub-region in pixels of a {@code tw}x{@code th} texture. */
    public Icon withUV(float x, float y, float w, float h, float tw, float th) {
        return withUV(x / tw, y / th, (x + w) / tw, (y + h) / th);
    }

    public boolean hasPixelBuffer() {
        return false;
    }

    @Nullable
    public PixelBuffer createPixelBuffer() {
        return null;
    }

    public int getPixelBufferFrameCount() {
        return 1;
    }

    /** Width / height of the natural image. */
    public double aspectRatio() {
        return 1D;
    }

    /** An object recipe viewers understand (ItemStack, FluidStack), or null. */
    @Nullable
    public Object getIngredient() {
        return null;
    }

    protected void setProperties(IconProperties properties) {
    }

    @Override
    public int hashCode() {
        return getJson().hashCode();
    }

    @Override
    public boolean equals(Object o) {
        return o == this || (o instanceof Icon i && getClass() == i.getClass() && getJson().equals(i.getJson()));
    }

    /** Builds an icon that is a JSON array of children (used by {@link CombinedIcon}). */
    static JsonArray toJsonArray(List<Icon> icons) {
        JsonArray a = new JsonArray();
        for (Icon i : icons) {
            a.add(i.getJson());
        }
        return a;
    }
}
