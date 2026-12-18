package io.github.elvishan2008.redis.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class RespWriterTest {

    private static String encode(RespValue value) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new RespWriter(out).write(value);
        return out.toString(StandardCharsets.UTF_8);
    }

    @Test
    void encodesEveryType() throws IOException {
        assertEquals("+PONG\r\n", encode(RespValue.SimpleString.PONG));
        assertEquals("-ERR x\r\n", encode(new RespValue.ErrorReply("ERR x")));
        assertEquals(":7\r\n", encode(new RespValue.IntegerReply(7)));
        assertEquals("$3\r\nfoo\r\n", encode(RespValue.BulkString.of("foo")));
        assertEquals("$-1\r\n", encode(RespValue.BulkString.NIL));
        assertEquals("*-1\r\n", encode(RespValue.Array.NIL));
        assertEquals("*2\r\n:1\r\n$1\r\na\r\n",
                encode(RespValue.Array.of(new RespValue.IntegerReply(1), RespValue.BulkString.of("a"))));
    }

    @Test
    void bulkLengthCountsBytesNotCharacters() throws IOException {
        assertEquals("$6\r\n한글\r\n", encode(RespValue.BulkString.of("한글")));
    }

    @Test
    void simpleStringsCannotBreakFraming() throws IOException {
        assertEquals("-ERR a b\r\n", encode(new RespValue.ErrorReply("ERR a\r\nb".replace("\r\n", "\n"))));
    }

    @Test
    void roundTripsThroughTheReader() throws IOException {
        RespValue original = RespValue.Array.of(
                RespValue.BulkString.of("SET"), RespValue.BulkString.of("k"), RespValue.BulkString.of("v\r\n"));
        String wire = encode(original);
        RespValue decoded = new RespReader(new ByteArrayInputStream(wire.getBytes(StandardCharsets.UTF_8))).read();
        assertEquals(original, decoded);
    }
}
