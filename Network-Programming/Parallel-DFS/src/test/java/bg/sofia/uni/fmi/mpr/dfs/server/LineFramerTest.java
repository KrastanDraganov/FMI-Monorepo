package bg.sofia.uni.fmi.mpr.dfs.server;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LineFramerTest {

    @Test
    void joinsLinesSplitAcrossChunks() throws FrameTooLongException {
        LineFramer framer = new LineFramer(100);

        assertTrue(framer.feed(bytes("PI")).isEmpty());
        assertEquals(List.of("PING"), framer.feed(bytes("NG\nLI")));
        assertEquals(List.of("LIST", "QUIT"), framer.feed(bytes("ST\r\nQUIT\n")));
        assertEquals(0, framer.bufferedBytes());
    }

    @Test
    void decodesMultiByteCharactersSplitBetweenReads() throws FrameTooLongException {
        byte[] encoded = "граф\n".getBytes(StandardCharsets.UTF_8);
        LineFramer framer = new LineFramer(100);

        assertTrue(framer.feed(ByteBuffer.wrap(Arrays.copyOfRange(encoded, 0, 3))).isEmpty());
        assertEquals(List.of("граф"), framer.feed(ByteBuffer.wrap(Arrays.copyOfRange(encoded, 3, encoded.length))));
    }

    @Test
    void rejectsLinesLongerThanTheLimit() throws FrameTooLongException {
        LineFramer framer = new LineFramer(8);

        framer.feed(bytes("12345678"));

        assertThrows(FrameTooLongException.class, () -> framer.feed(bytes("9")));
        assertThrows(FrameTooLongException.class, () -> new LineFramer(8).feed(bytes("123456789\n")));
    }

    @Test
    void acceptsLineExactlyAtTheLimit() throws FrameTooLongException {
        assertEquals(List.of("12345678"), new LineFramer(8).feed(bytes("12345678\n")));
    }

    private static ByteBuffer bytes(String text) {
        return ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
    }
}
