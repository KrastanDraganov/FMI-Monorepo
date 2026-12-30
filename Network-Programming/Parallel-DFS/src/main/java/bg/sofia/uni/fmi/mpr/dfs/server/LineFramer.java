package bg.sofia.uni.fmi.mpr.dfs.server;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Reassembles '\n'-terminated request lines from arbitrary TCP chunks. Lines are decoded only
 * when complete, so multi-byte UTF-8 characters split between reads are handled correctly.
 * The buffer never grows past {@code maxLineBytes} plus one read chunk.
 */
final class LineFramer {

    private static final int INITIAL_CAPACITY = 1024;
    private static final int SHRINK_THRESHOLD = 64 * 1024;

    private final int maxLineBytes;

    private byte[] buffer = new byte[INITIAL_CAPACITY];
    private int size;
    private int scanned;

    LineFramer(int maxLineBytes) {
        this.maxLineBytes = maxLineBytes;
    }

    List<String> feed(ByteBuffer input) throws FrameTooLongException {
        append(input);

        List<String> lines = new ArrayList<>();
        int lineStart = 0;

        for (int i = scanned; i < size; i++) {
            if (buffer[i] != '\n') {
                continue;
            }

            int end = i > lineStart && buffer[i - 1] == '\r' ? i - 1 : i;

            if (end - lineStart > maxLineBytes) {
                throw new FrameTooLongException(maxLineBytes);
            }

            lines.add(new String(buffer, lineStart, end - lineStart, StandardCharsets.UTF_8));
            lineStart = i + 1;
        }

        compact(lineStart);

        if (size > maxLineBytes) {
            throw new FrameTooLongException(maxLineBytes);
        }

        return lines;
    }

    int bufferedBytes() {
        return size;
    }

    private void append(ByteBuffer input) {
        int required = size + input.remaining();

        if (required > buffer.length) {
            int grown = (int) Math.min(buffer.length * 2L, maxLineBytes + 1L);
            byte[] larger = new byte[Math.max(required, grown)];

            System.arraycopy(buffer, 0, larger, 0, size);
            buffer = larger;
        }

        int count = input.remaining();
        input.get(buffer, size, count);
        size += count;
    }

    private void compact(int consumed) {
        if (consumed > 0) {
            System.arraycopy(buffer, consumed, buffer, 0, size - consumed);
            size -= consumed;
        }

        scanned = size;

        if (size == 0 && buffer.length > SHRINK_THRESHOLD) {
            buffer = new byte[INITIAL_CAPACITY];
        }
    }
}
