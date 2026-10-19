package dev.penguteams.core.icon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import dev.penguteams.core.client.icon.ColorIcon;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.math.PixelBuffer;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * An immutable ARGB colour, usable on both sides.
 * <p>
 * A colour is not itself an {@code Icon} (icons are client-only here).
 * For drawing use {@link #draw(GuiGraphics, int, int, int, int)} (client only) or {@link #toIcon()}
 * to get an {@link Icon} that fills its area with this colour.
 * <p>
 * Fully transparent colours collapse to {@link #empty()}, whose {@code toString()} is {@code ""}.
 */
public class Color4I {
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    static final Color4I EMPTY = new Color4I(255, 255, 255, 255) {
        @Override
        public boolean isEmpty() {
            return true;
        }

        @Override
        public MutableColor4I mutable() {
            return new MutableColor4I.None();
        }

        @Override
        public Color4I withAlpha(int a) {
            return this;
        }

        @Override
        public int hashCode() {
            return 0;
        }

        @Override
        public boolean equals(Object o) {
            return o == this;
        }

        @Override
        public String toString() {
            return "";
        }
    };

    private static final Color4I[] BLACK_ALPHA = new Color4I[256];
    private static final Color4I[] WHITE_ALPHA = new Color4I[256];
    private static final Color4I[] CHAT_COLORS = new Color4I[16];
    private static final Color4I[] PALETTE_256 = new Color4I[256];

    static {
        for (int i = 0; i < 256; i++) {
            BLACK_ALPHA[i] = new Color4I(0, 0, 0, i);
            WHITE_ALPHA[i] = new Color4I(255, 255, 255, i);
        }
        for (ChatFormatting f : ChatFormatting.values()) {
            if (f.isColor() && f.getColor() != null && f.getId() >= 0 && f.getId() < 16) {
                int c = f.getColor();
                CHAT_COLORS[f.getId()] = new Color4I((c >> 16) & 255, (c >> 8) & 255, c & 255, 255);
            }
        }
        // 16 greys followed by 15 hue ramps of 16 steps (dark → light)
        for (int i = 0; i < 16; i++) {
            int v = Math.round(i * 255F / 15F);
            PALETTE_256[i] = new Color4I(v, v, v, 255);
        }
        for (int hue = 0; hue < 15; hue++) {
            for (int step = 0; step < 16; step++) {
                float h = hue / 15F;
                float s = step < 8 ? 1F : 1F - (step - 8) / 10F;
                float b = step < 8 ? 0.25F + step * 0.1F : 1F;
                int rgb = HSBtoRGB(h, s, b);
                PALETTE_256[16 + hue * 16 + step] = new Color4I((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, 255);
            }
        }
    }

    public static final Color4I BLACK = rgb(0x000000);
    public static final Color4I DARK_GRAY = rgb(0x212121);
    public static final Color4I GRAY = rgb(0x999999);
    public static final Color4I WHITE = rgb(0xFFFFFF);
    public static final Color4I RED = rgb(0xFF0000);
    public static final Color4I GREEN = rgb(0x00FF00);
    public static final Color4I BLUE = rgb(0x0000FF);
    public static final Color4I LIGHT_RED = rgb(0xFF5656);
    public static final Color4I LIGHT_GREEN = rgb(0x56FF56);
    public static final Color4I LIGHT_BLUE = rgb(0x5656FF);

    /** "#RRGGBB" / "#AARRGGBB" / colour name; invalid strings fail. */
    public static final Codec<Color4I> CODEC = Codec.STRING.comapFlatMap(s -> {
        Color4I c = fromString(s);
        return c.isEmpty() && !s.isEmpty() && !s.equalsIgnoreCase("transparent") ? DataResult.error(() -> "Invalid colour: " + s) : DataResult.success(c);
    }, Color4I::toString);

    public static final StreamCodec<ByteBuf, Color4I> STREAM_CODEC = ByteBufCodecs.INT.map(Color4I::rgba, Color4I::rgba);

    int red;
    int green;
    int blue;
    int alpha;

    Color4I(int r, int g, int b, int a) {
        red = r;
        green = g;
        blue = b;
        alpha = a;
    }

    public static Color4I empty() {
        return EMPTY;
    }

    public static Color4I getChatFormattingColor(int id) {
        Color4I c = CHAT_COLORS[id & 15];
        return c == null ? WHITE : c;
    }

    public static Color4I getChatFormattingColor(@Nullable ChatFormatting formatting) {
        return formatting == null || !formatting.isColor() ? WHITE : getChatFormattingColor(formatting.getId());
    }

    public static Color4I fromString(@Nullable String s) {
        if (s == null || s.isEmpty()) {
            return EMPTY;
        }
        if (s.charAt(0) == '#' && (s.length() == 7 || s.length() == 9)) {
            try {
                long v = Long.parseLong(s.substring(1), 16);
                return s.length() == 9 ? rgba((int) v) : rgb((int) v);
            } catch (NumberFormatException ex) {
                return EMPTY;
            }
        }
        return switch (s.toLowerCase(Locale.ROOT)) {
            case "transparent" -> WHITE.withAlpha(0);
            case "black" -> BLACK;
            case "dark_gray" -> DARK_GRAY;
            case "gray" -> GRAY;
            case "white" -> WHITE;
            case "red" -> RED;
            case "green" -> GREEN;
            case "blue" -> BLUE;
            case "light_red" -> LIGHT_RED;
            case "light_green" -> LIGHT_GREEN;
            case "light_blue" -> LIGHT_BLUE;
            default -> EMPTY;
        };
    }

    /** Accepts a string, an [r, g, b(, a)] array or an object with red/green/blue(/alpha). */
    public static Color4I fromJson(@Nullable JsonElement json) {
        if (json == null || json.isJsonNull()) {
            return EMPTY;
        }
        if (json.isJsonPrimitive()) {
            return fromString(json.getAsString());
        }
        if (json instanceof JsonArray arr) {
            if (arr.size() < 3) {
                return EMPTY;
            }
            int a = arr.size() >= 4 ? arr.get(3).getAsInt() : 255;
            return rgba(arr.get(0).getAsInt(), arr.get(1).getAsInt(), arr.get(2).getAsInt(), a);
        }
        JsonObject o = json.getAsJsonObject();
        if (o.has("red") && o.has("green") && o.has("blue")) {
            int a = o.has("alpha") ? o.get("alpha").getAsInt() : 255;
            return rgba(o.get("red").getAsInt(), o.get("green").getAsInt(), o.get("blue").getAsInt(), a);
        }
        return EMPTY;
    }

    public static Color4I rgba(int r, int g, int b, int a) {
        r &= 255;
        g &= 255;
        b &= 255;
        a &= 255;
        if (a == 0) {
            return EMPTY;
        }
        if ((r | g | b) == 0) {
            return BLACK_ALPHA[a];
        }
        if ((r & g & b) == 255) {
            return WHITE_ALPHA[a];
        }
        return new Color4I(r, g, b, a);
    }

    public static Color4I rgb(int r, int g, int b) {
        return rgba(r, g, b, 255);
    }

    public static Color4I rgba(int argb) {
        return rgba(argb >> 16, argb >> 8, argb, argb >>> 24);
    }

    public static Color4I rgb(int rgb) {
        return rgb(rgb >> 16, rgb >> 8, rgb);
    }

    public static Color4I rgb(Vec3 v) {
        return rgb((int) (v.x * 255D), (int) (v.y * 255D), (int) (v.z * 255D));
    }

    public static Color4I hsb(float h, float s, float b) {
        return rgb(HSBtoRGB(h, s, b));
    }

    /** Same contract as {@link java.awt.Color#RGBtoHSB}. */
    public static float[] RGBtoHSB(int r, int g, int b, @Nullable float[] out) {
        float[] hsb = out == null ? new float[3] : out;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        float bright = max / 255F;
        float sat = max == 0 ? 0F : (max - min) / (float) max;
        float hue = 0F;
        if (sat != 0F) {
            float range = max - min;
            float rc = (max - r) / range;
            float gc = (max - g) / range;
            float bc = (max - b) / range;
            if (r == max) {
                hue = bc - gc;
            } else if (g == max) {
                hue = 2F + rc - bc;
            } else {
                hue = 4F + gc - rc;
            }
            hue /= 6F;
            if (hue < 0F) {
                hue += 1F;
            }
        }
        hsb[0] = hue;
        hsb[1] = sat;
        hsb[2] = bright;
        return hsb;
    }

    /** Same contract as {@link java.awt.Color#HSBtoRGB}: returns 0xFFRRGGBB. */
    public static int HSBtoRGB(float hue, float sat, float bright) {
        int r, g, b;
        if (sat == 0F) {
            r = g = b = (int) (bright * 255F + 0.5F);
        } else {
            float h = (hue - (float) Math.floor(hue)) * 6F;
            float f = h - (float) Math.floor(h);
            float p = bright * (1F - sat);
            float q = bright * (1F - sat * f);
            float t = bright * (1F - sat * (1F - f));
            float rf, gf, bf;
            switch ((int) h) {
                case 0 -> { rf = bright; gf = t; bf = p; }
                case 1 -> { rf = q; gf = bright; bf = p; }
                case 2 -> { rf = p; gf = bright; bf = t; }
                case 3 -> { rf = p; gf = q; bf = bright; }
                case 4 -> { rf = t; gf = p; bf = bright; }
                default -> { rf = bright; gf = p; bf = q; }
            }
            r = (int) (rf * 255F + 0.5F);
            g = (int) (gf * 255F + 0.5F);
            b = (int) (bf * 255F + 0.5F);
        }
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public boolean isEmpty() {
        return false;
    }

    public Color4I copy() {
        return this;
    }

    public boolean isMutable() {
        return false;
    }

    public MutableColor4I mutable() {
        return new MutableColor4I(redi(), greeni(), bluei(), alphai());
    }

    public int redi() {
        return red;
    }

    public int greeni() {
        return green;
    }

    public int bluei() {
        return blue;
    }

    public int alphai() {
        return alpha;
    }

    public float redf() {
        return redi() / 255F;
    }

    public float greenf() {
        return greeni() / 255F;
    }

    public float bluef() {
        return bluei() / 255F;
    }

    public float alphaf() {
        return alphai() / 255F;
    }

    /** 0xAARRGGBB */
    public int rgba() {
        return (alphai() << 24) | (redi() << 16) | (greeni() << 8) | bluei();
    }

    /** 0xRRGGBB */
    public int rgb() {
        return (redi() << 16) | (greeni() << 8) | bluei();
    }

    public Color4I withAlpha(int a) {
        return alphai() == a ? this : rgba(redi(), greeni(), bluei(), a);
    }

    /** Blends towards {@code tint} by the tint's alpha; alpha of this colour is kept. */
    public Color4I withTint(Color4I tint) {
        if (isEmpty()) {
            return this;
        }
        if (tint.isEmpty()) {
            return EMPTY;
        }
        if (tint.rgb() == 0xFFFFFF) {
            return this;
        }
        float t = tint.alphaf();
        return rgba((int) (redi() + (tint.redi() - redi()) * t), (int) (greeni() + (tint.greeni() - greeni()) * t),
                (int) (bluei() + (tint.bluei() - bluei()) * t), alphai());
    }

    public Color4I lerp(Color4I other, float m) {
        float t = Math.max(0F, Math.min(1F, m));
        return rgba((int) ((redf() + (other.redf() - redf()) * t) * 255F),
                (int) ((greenf() + (other.greenf() - greenf()) * t) * 255F),
                (int) ((bluef() + (other.bluef() - bluef()) * t) * 255F),
                (int) ((alphaf() + (other.alphaf() - alphaf()) * t) * 255F));
    }

    /** Shifts HSB brightness by {@code percent} (−1..1). */
    public Color4I addBrightness(float percent) {
        float[] hsb = RGBtoHSB(redi(), greeni(), bluei(), null);
        float b = Math.max(0F, Math.min(1F, hsb[2] + percent));
        return rgb(HSBtoRGB(hsb[0], hsb[1], b)).withAlpha(alphai());
    }

    public Style toStyle() {
        return Style.EMPTY.withColor(TextColor.fromRgb(rgb()));
    }

    public JsonElement getJson() {
        return isEmpty() ? JsonNull.INSTANCE : new JsonPrimitive(toString());
    }

    public PixelBuffer createPixelBuffer() {
        PixelBuffer b = new PixelBuffer(1, 1);
        b.setRGB(0, 0, rgba());
        return b;
    }

    /** Client only: an icon that fills its rectangle with this colour. */
    public Icon toIcon() {
        return ColorIcon.of(this);
    }

    /** Client only: fill a rectangle with this colour. */
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        ColorIcon.fill(graphics, this, x, y, w, h);
    }

    @Override
    public int hashCode() {
        return rgba();
    }

    @Override
    public boolean equals(Object o) {
        return o == this || (o instanceof Color4I c && !c.isEmpty() && !isEmpty() && c.rgba() == rgba());
    }

    @Override
    public String toString() {
        int a = alphai();
        StringBuilder sb = new StringBuilder(9).append('#');
        if (a < 255) {
            hex(sb, a);
        }
        hex(sb, redi());
        hex(sb, greeni());
        hex(sb, bluei());
        return sb.toString();
    }

    private static void hex(StringBuilder sb, int v) {
        sb.append(HEX[(v >> 4) & 15]).append(HEX[v & 15]);
    }
}
