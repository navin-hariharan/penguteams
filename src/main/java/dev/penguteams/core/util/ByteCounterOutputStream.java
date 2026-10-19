package dev.penguteams.core.util;

import java.io.OutputStream;

/** Discards output and counts bytes written. */
public class ByteCounterOutputStream extends OutputStream {
    private long size = 0L;

    @Override
    public void write(int b) {
        size++;
    }

    @Override
    public void write(byte[] b, int off, int len) {
        size += len;
    }

    public long getSize() {
        return size;
    }
}
