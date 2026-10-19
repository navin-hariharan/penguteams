package dev.penguteams.core.client.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.penguteams.core.client.icon.Icon;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.util.StringRepresentable;

/**
 * Text component contents that stand for an inline image. Vanilla text rendering shows nothing for it;
 * GUI widgets that lay out rich text (e.g. {@code TextField}) can query it. Client-only: it is not
 * meant to be sent over the network.
 */
public class ImageComponent implements ComponentContents {
    public static final MapCodec<ImageComponent> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("image_id").forGetter(ImageComponent::imageStr),
            Codec.INT.optionalFieldOf("width", 100).forGetter(ImageComponent::getWidth),
            Codec.INT.optionalFieldOf("height", 100).forGetter(ImageComponent::getHeight),
            ImageAlign.CODEC.optionalFieldOf("align", ImageAlign.CENTER).forGetter(ImageComponent::getAlign),
            Codec.BOOL.optionalFieldOf("fit", false).forGetter(ImageComponent::isFit),
            Codec.STRING.optionalFieldOf("click_action", "").forGetter(ImageComponent::getClickAction)
    ).apply(i, ImageComponent::create));
    private static final ComponentContents.Type<ImageComponent> TYPE = new ComponentContents.Type<>(CODEC, "penguteams_image");

    private Icon image = Icon.empty();
    private int width = 100;
    private int height = 100;
    private ImageAlign align = ImageAlign.CENTER;
    private boolean fit = false;
    private String clickAction = "";

    public static ImageComponent create(String imageId, int width, int height, ImageAlign align, boolean fit, String clickAction) {
        ImageComponent c = new ImageComponent();
        c.image = Icon.getIcon(imageId);
        c.width = width;
        c.height = height;
        c.align = align;
        c.fit = fit;
        c.clickAction = clickAction;
        return c;
    }

    public String imageStr() {
        return image.toString();
    }

    public int getWidth() {
        return width;
    }

    public void setWidth(int width) {
        this.width = width;
    }

    public int getHeight() {
        return height;
    }

    public void setHeight(int height) {
        this.height = height;
    }

    public ImageAlign getAlign() {
        return align;
    }

    public boolean isFit() {
        return fit;
    }

    public String getClickAction() {
        return clickAction;
    }

    @Override
    public Type<?> type() {
        return TYPE;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("{image:").append(image)
                .append(" width:").append(width).append(" height:").append(height)
                .append(" align:").append(align.getSerializedName());
        if (fit) {
            sb.append(" fit:true");
        }
        if (!clickAction.isEmpty()) {
            sb.append(" click_action:").append(clickAction.replace(" ", "%20"));
        }
        return sb.append('}').toString();
    }

    public enum ImageAlign implements StringRepresentable {
        LEFT("left"),
        CENTER("center"),
        RIGHT("right");

        public static final Codec<ImageAlign> CODEC = StringRepresentable.fromEnum(ImageAlign::values);
        private final String name;

        ImageAlign(String name) {
            this.name = name;
        }

        public static ImageAlign byName(String name) {
            for (ImageAlign a : values()) {
                if (a.name.equalsIgnoreCase(name)) {
                    return a;
                }
            }
            return CENTER;
        }

        public String getName() {
            return name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}
