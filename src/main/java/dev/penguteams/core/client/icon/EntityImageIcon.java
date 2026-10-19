package dev.penguteams.core.client.icon;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.penguteams.PenguTeams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;

/**
 * An entity face assembled from slices of a texture: a main slice scaled to the target rectangle and
 * optional child slices (from the same or other textures) drawn on top at pixel offsets.
 */
public class EntityImageIcon extends Icon {
    @Nullable
    private final Slice mainSlice;
    private final List<ChildIconData> children;
    @Nullable
    private final EntityIconLoader.WidthHeight defaultImageSize;
    private final Icon mainIcon;
    private final List<Icon> childIcons;

    public EntityImageIcon(ResourceLocation texture, @Nullable Slice mainSlice, List<ChildIconData> children, @Nullable EntityIconLoader.WidthHeight defaultImageSize) {
        this.mainSlice = mainSlice;
        this.children = List.copyOf(children);
        this.defaultImageSize = defaultImageSize;
        this.mainIcon = sliced(texture, mainSlice);
        this.childIcons = this.children.stream().<Icon>map(c -> sliced(c.texture().orElse(texture), c.slice())).toList();
    }

    /** Reads only the image header-sized data needed for UV maths; falls back to the slice as the whole image. */
    private static int[] imageSize(ResourceLocation texture) {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(texture); NativeImage img = NativeImage.read(in)) {
            return new int[]{img.getWidth(), img.getHeight()};
        } catch (Exception ex) {
            PenguTeams.LOGGER.warn("Entity face texture {} could not be read: {}", texture, ex.getMessage());
            return null;
        }
    }

    private Icon sliced(ResourceLocation texture, @Nullable Slice slice) {
        ImageIcon icon = new ImageIcon(texture);
        if (slice == null) {
            return icon;
        }
        int[] size = imageSize(texture);
        if (size == null) {
            return icon;
        }
        float sx = 1F;
        float sy = 1F;
        if (defaultImageSize != null && defaultImageSize.width() > 0 && defaultImageSize.height() > 0) {
            sx = size[0] / (float) defaultImageSize.width();
            sy = size[1] / (float) defaultImageSize.height();
        }
        return icon.withUV(slice.x() * sx, slice.y() * sy, slice.width() * sx, slice.height() * sy, size[0], size[1]);
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        float baseW = mainSlice == null ? w : mainSlice.width();
        float baseH = mainSlice == null ? h : mainSlice.height();
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0F);
        pose.scale(w / baseW, h / baseH, 1F);
        mainIcon.draw(graphics, 0, 0, (int) baseW, (int) baseH);
        for (int i = 0; i < children.size(); i++) {
            ChildIconData child = children.get(i);
            pose.pushPose();
            child.offset().ifPresent(o -> pose.translate(o.x(), o.y(), 0F));
            childIcons.get(i).draw(graphics, 0, 0, child.slice().width(), child.slice().height());
            pose.popPose();
        }
        pose.popPose();
    }

    public record Offset(int x, int y) {
        public static final Codec<Offset> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Offset::x),
                Codec.INT.fieldOf("y").forGetter(Offset::y)
        ).apply(i, Offset::new));
    }

    public record Slice(int x, int y, int width, int height) {
        public static final Codec<Slice> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Slice::x),
                Codec.INT.fieldOf("y").forGetter(Slice::y),
                Codec.INT.fieldOf("width").forGetter(Slice::width),
                Codec.INT.fieldOf("height").forGetter(Slice::height)
        ).apply(i, Slice::new));
    }

    public record ChildIconData(Optional<ResourceLocation> texture, Slice slice, Optional<Offset> offset) {
        public static final Codec<ChildIconData> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("texture").forGetter(ChildIconData::texture),
                Slice.CODEC.fieldOf("slice").forGetter(ChildIconData::slice),
                Offset.CODEC.optionalFieldOf("offset").forGetter(ChildIconData::offset)
        ).apply(i, ChildIconData::new));
    }
}
