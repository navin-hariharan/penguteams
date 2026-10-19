package dev.penguteams.web.map;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/** Minimal PNG writer (8-bit RGBA, no interlacing) so tile rendering needs neither AWT nor native image code. */
public final class PngCodec {
    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private PngCodec() {
    }

    /** Encodes {@code width*height} pixels given as {@code 0xAARRGGBB}, row by row. */
    public static byte[] encode(int width, int height, int[] argb) {
        if (argb.length < width * height) {
            throw new IllegalArgumentException("pixel array too small");
        }
        try {
            ByteArrayOutputStream raw = new ByteArrayOutputStream(width * height + height);
            Deflater deflater = new Deflater(6);
            try (DeflaterOutputStream z = new DeflaterOutputStream(raw, deflater, 1 << 16)) {
                byte[] row = new byte[1 + width * 4];
                byte[] prev = new byte[row.length];
                byte[] filtered = new byte[row.length];
                for (int y = 0; y < height; y++) {
                    int o = 1;
                    for (int x = 0; x < width; x++) {
                        int c = argb[y * width + x];
                        row[o++] = (byte) (c >> 16);
                        row[o++] = (byte) (c >> 8);
                        row[o++] = (byte) c;
                        row[o++] = (byte) (c >>> 24);
                    }
                    // "Up" filter: map rows are similar to the row above, which compresses well
                    filtered[0] = 2;
                    for (int i = 1; i < row.length; i++) {
                        filtered[i] = (byte) (row[i] - (y == 0 ? 0 : prev[i]));
                    }
                    z.write(filtered);
                    byte[] t = prev;
                    prev = row;
                    row = t;
                }
            } finally {
                deflater.end();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream(raw.size() + 64);
            out.write(SIGNATURE);
            ByteArrayOutputStream ihdr = new ByteArrayOutputStream(13);
            DataOutputStream d = new DataOutputStream(ihdr);
            d.writeInt(width);
            d.writeInt(height);
            d.writeByte(8);
            d.writeByte(6);
            d.writeByte(0);
            d.writeByte(0);
            d.writeByte(0);
            chunk(out, "IHDR", ihdr.toByteArray());
            chunk(out, "IDAT", raw.toByteArray());
            chunk(out, "IEND", new byte[0]);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) throws IOException {
        DataOutputStream d = new DataOutputStream(out);
        byte[] t = type.getBytes(StandardCharsets.US_ASCII);
        d.writeInt(data.length);
        d.write(t);
        d.write(data);
        CRC32 crc = new CRC32();
        crc.update(t);
        crc.update(data);
        d.writeInt((int) crc.getValue());
    }
}
