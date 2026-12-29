package io.github.elvishan2008.redis.protocol;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads RESP2 values from a stream.
 *
 * <p>Besides the typed protocol, it accepts "inline" commands ({@code PING\r\n}),
 * which is what you send when talking to the server with {@code nc} or telnet.
 */
public final class RespReader {

    /** Same limit as Redis' default {@code proto-max-bulk-len}. */
    public static final int MAX_BULK_LENGTH = 512 * 1024 * 1024;
    static final int MAX_ARRAY_LENGTH = 1024 * 1024;
    static final int MAX_LINE_LENGTH = 64 * 1024;

    private final InputStream in;

    public RespReader(InputStream in) {
        this.in = in;
    }

    /** Returns the next value, or {@code null} when the stream ends cleanly between values. */
    public RespValue read() throws IOException {
        int prefix = in.read();
        if (prefix == -1) {
            return null;
        }
        return switch (prefix) {
            case '+' -> new RespValue.SimpleString(readLine());
            case '-' -> new RespValue.ErrorReply(readLine());
            case ':' -> new RespValue.IntegerReply(parseLong(readLine()));
            case '$' -> readBulkString();
            case '*' -> readArray();
            default -> readInline(prefix);
        };
    }

    private RespValue readBulkString() throws IOException {
        long length = parseLong(readLine());
        if (length == -1) {
            return RespValue.BulkString.NIL;
        }
        if (length < 0 || length > MAX_BULK_LENGTH) {
            throw new RespProtocolException("invalid bulk length " + length);
        }
        byte[] bytes = in.readNBytes((int) length);
        if (bytes.length != length) {
            throw new RespProtocolException("stream ended inside a bulk string");
        }
        expectCrlf();
        return new RespValue.BulkString(bytes);
    }

    private RespValue readArray() throws IOException {
        long count = parseLong(readLine());
        if (count == -1) {
            return RespValue.Array.NIL;
        }
        if (count < 0 || count > MAX_ARRAY_LENGTH) {
            throw new RespProtocolException("invalid multibulk length " + count);
        }
        List<RespValue> elements = new ArrayList<>((int) count);
        for (int i = 0; i < count; i++) {
            RespValue element = read();
            if (element == null) {
                throw new RespProtocolException("stream ended inside an array");
            }
            elements.add(element);
        }
        return new RespValue.Array(elements);
    }

    /** An inline command: space separated words on a single line. An empty line yields an empty array. */
    private RespValue readInline(int firstByte) throws IOException {
        String line = firstByte == '\n' ? "" : readLine(firstByte);
        List<RespValue> words = new ArrayList<>();
        for (String word : line.trim().split("\\s+")) {
            if (!word.isEmpty()) {
                words.add(RespValue.BulkString.of(word));
            }
        }
        return new RespValue.Array(words);
    }

    private String readLine() throws IOException {
        return readLine(-1);
    }

    /** Reads up to {@code \n} and drops a trailing {@code \r}. {@code firstByte} is an already consumed byte, or -1. */
    private String readLine(int firstByte) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        if (firstByte >= 0) {
            buffer.write(firstByte);
        }
        while (true) {
            int b = in.read();
            if (b == -1) {
                throw new RespProtocolException("stream ended inside a line");
            }
            if (b == '\n') {
                break;
            }
            if (buffer.size() >= MAX_LINE_LENGTH) {
                throw new RespProtocolException("line too long");
            }
            buffer.write(b);
        }
        byte[] bytes = buffer.toByteArray();
        int length = bytes.length;
        if (length > 0 && bytes[length - 1] == '\r') {
            length--;
        }
        return new String(bytes, 0, length, StandardCharsets.UTF_8);
    }

    private void expectCrlf() throws IOException {
        if (in.read() != '\r' || in.read() != '\n') {
            throw new RespProtocolException("expected CRLF after bulk data");
        }
    }

    private static long parseLong(String text) throws RespProtocolException {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw new RespProtocolException("invalid number '" + text + "'");
        }
    }
}
