package io.github.elvishan2008.redis.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class RespReaderTest {

    private static RespReader reader(String wire) {
        return new RespReader(new ByteArrayInputStream(wire.getBytes(StandardCharsets.UTF_8)));
    }

    private static RespValue readOne(String wire) throws IOException {
        return reader(wire).read();
    }

    @Test
    void readsScalarTypes() throws IOException {
        assertEquals(new RespValue.SimpleString("OK"), readOne("+OK\r\n"));
        assertEquals(new RespValue.ErrorReply("ERR boom"), readOne("-ERR boom\r\n"));
        assertEquals(new RespValue.IntegerReply(-42), readOne(":-42\r\n"));
    }

    @Test
    void readsBulkStringsIncludingEmptyAndNil() throws IOException {
        assertEquals(RespValue.BulkString.of("hello"), readOne("$5\r\nhello\r\n"));
        assertEquals(RespValue.BulkString.of(""), readOne("$0\r\n\r\n"));
        assertEquals(RespValue.BulkString.NIL, readOne("$-1\r\n"));
    }

    @Test
    void bulkStringsAreBinarySafe() throws IOException {
        RespValue value = readOne("$4\r\na\r\nb\r\n");
        assertEquals(RespValue.BulkString.of("a\r\nb"), value);
    }

    @Test
    void readsNestedArrays() throws IOException {
        RespValue value = readOne("*2\r\n$3\r\nfoo\r\n*1\r\n:1\r\n");
        assertEquals(
                RespValue.Array.of(RespValue.BulkString.of("foo"), RespValue.Array.of(new RespValue.IntegerReply(1))),
                value);
        assertEquals(RespValue.Array.NIL, readOne("*-1\r\n"));
        assertEquals(RespValue.Array.EMPTY, readOne("*0\r\n"));
    }

    @Test
    void readsInlineCommands() throws IOException {
        assertEquals(
                RespValue.Array.of(RespValue.BulkString.of("ECHO"), RespValue.BulkString.of("hi")),
                readOne("ECHO   hi\r\n"));
        assertEquals(RespValue.Array.of(RespValue.BulkString.of("PING")), readOne("PING\n"));
        assertEquals(new RespValue.Array(List.of()), readOne("\r\n"));
    }

    @Test
    void readsPipelinedValuesInOrderAndReturnsNullAtEnd() throws IOException {
        RespReader reader = reader("*1\r\n$4\r\nPING\r\nPING\r\n");
        assertEquals(RespValue.Array.of(RespValue.BulkString.of("PING")), reader.read());
        assertEquals(RespValue.Array.of(RespValue.BulkString.of("PING")), reader.read());
        assertNull(reader.read());
    }

    @Test
    void rejectsMalformedInput() {
        assertThrows(RespProtocolException.class, () -> readOne("$abc\r\n"));
        assertThrows(RespProtocolException.class, () -> readOne("$-2\r\n"));
        assertThrows(RespProtocolException.class, () -> readOne("$5\r\nhi\r\n"));
        assertThrows(RespProtocolException.class, () -> readOne("$2\r\nhiXX"));
        assertThrows(RespProtocolException.class, () -> readOne("*2\r\n$1\r\na\r\n"));
        assertThrows(RespProtocolException.class, () -> readOne("+OK"));
    }
}
