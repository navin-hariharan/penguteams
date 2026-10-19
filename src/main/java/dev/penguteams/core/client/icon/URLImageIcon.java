package dev.penguteams.core.client.icon;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.penguteams.PenguTeams;
import dev.penguteams.core.math.PixelBuffer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Image loaded from an {@code http(s)://} or {@code file:} URI. Downloaded asynchronously; the missing
 * image is shown until it arrives (or if it fails).
 */
public class URLImageIcon extends ImageIcon {
    private static final Map<ResourceLocation, Boolean> REQUESTED = new ConcurrentHashMap<>();

    public final URI uri;
    private final String url;

    public URLImageIcon(ResourceLocation texture, URI uri) {
        super(texture);
        this.uri = uri;
        this.url = uri.toString();
    }

    public URLImageIcon(URI uri) {
        this(PenguTeams.id("remote_image/" + UUID.nameUUIDFromBytes(uri.toString().getBytes(StandardCharsets.UTF_8)).toString().replace("-", "")), uri);
    }

    @Override
    public URLImageIcon copy() {
        URLImageIcon icon = new URLImageIcon(texture, uri);
        copyInto(icon);
        return icon;
    }

    private byte[] fetch() throws Exception {
        if ("file".equals(uri.getScheme())) {
            return Files.readAllBytes(Path.of(uri));
        }
        try (InputStream in = uri.toURL().openConnection(Minecraft.getInstance().getProxy()).getInputStream()) {
            return in.readAllBytes();
        }
    }

    @Override
    public void bindTexture() {
        TextureManager tm = Minecraft.getInstance().getTextureManager();
        AbstractTexture tex = tm.getTexture(texture, null);
        if (tex != null) {
            RenderSystem.setShaderTexture(0, tex.getId());
            return;
        }
        if (REQUESTED.putIfAbsent(texture, Boolean.TRUE) == null) {
            Util.backgroundExecutor().execute(() -> {
                try {
                    byte[] bytes = fetch();
                    byte[] png = toPng(bytes);
                    NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
                    Minecraft.getInstance().execute(() -> tm.register(texture, new DynamicTexture(image)));
                } catch (Exception ex) {
                    PenguTeams.LOGGER.warn("Could not load image {}: {}", url, ex.toString());
                }
            });
        }
        new ImageIcon(MISSING_IMAGE).bindTexture();
    }

    /** NativeImage only reads PNG; convert JPEG and friends through ImageIO. */
    private static byte[] toPng(byte[] bytes) throws Exception {
        if (bytes.length > 4 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G') {
            return bytes;
        }
        var img = ImageIO.read(new ByteArrayInputStream(bytes));
        if (img == null) {
            throw new IllegalArgumentException("unsupported image format");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Override
    @Nullable
    public PixelBuffer createPixelBuffer() {
        try {
            return PixelBuffer.from(ImageIO.read(new ByteArrayInputStream(fetch())));
        } catch (Exception ex) {
            return null;
        }
    }

    @Override
    public String toString() {
        return url;
    }
}
