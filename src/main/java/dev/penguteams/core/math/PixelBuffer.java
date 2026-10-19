package dev.penguteams.core.math;

import org.jetbrains.annotations.Nullable;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Arrays;

/**
 * A simple mutable ARGB pixel grid.
 */
public class PixelBuffer {
    private final int width;
    private final int height;
    private final int[] pixels;

    public PixelBuffer(int w, int h) {
        width = w;
        height = h;
        pixels = new int[w * h];
    }

    public static PixelBuffer from(BufferedImage img) {
        PixelBuffer b = new PixelBuffer(img.getWidth(), img.getHeight());
        img.getRGB(0, 0, b.width, b.height, b.pixels, 0, b.width);
        return b;
    }

    public static PixelBuffer from(InputStream stream) throws Exception {
        try (InputStream in = stream) {
            BufferedImage img = ImageIO.read(in);
            if (img == null) {
                throw new IllegalArgumentException("Not a readable image");
            }
            return from(img);
        }
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public void setRGB(int x, int y, int col) {
        pixels[x + y * width] = col;
    }

    public int getRGB(int x, int y) {
        return pixels[x + y * width];
    }

    public void setRGB(int startX, int startY, int w, int h, int[] rgb) {
        for (int y = 0; y < h; y++) {
            System.arraycopy(rgb, y * w, pixels, (startY + y) * width + startX, w);
        }
    }

    public void setRGB(int startX, int startY, PixelBuffer buffer) {
        setRGB(startX, startY, buffer.width, buffer.height, buffer.pixels);
    }

    public int[] getRGB(int startX, int startY, int w, int h, @Nullable int[] out) {
        int[] r = out == null || out.length < w * h ? new int[w * h] : out;
        for (int y = 0; y < h; y++) {
            System.arraycopy(pixels, (startY + y) * width + startX, r, y * w, w);
        }
        return r;
    }

    public void fill(int col) {
        Arrays.fill(pixels, col);
    }

    public void fill(int startX, int startY, int w, int h, int col) {
        for (int y = startY; y < startY + h; y++) {
            Arrays.fill(pixels, y * width + startX, y * width + startX + w, col);
        }
    }

    public PixelBuffer copy() {
        PixelBuffer b = new PixelBuffer(width, height);
        System.arraycopy(pixels, 0, b.pixels, 0, pixels.length);
        return b;
    }

    @Override
    public boolean equals(Object o) {
        return o == this || (o instanceof PixelBuffer b && b.width == width && b.height == height && Arrays.equals(b.pixels, pixels));
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(pixels) * 31 + width;
    }
}
