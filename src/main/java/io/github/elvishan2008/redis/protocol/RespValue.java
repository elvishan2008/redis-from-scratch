package io.github.elvishan2008.redis.protocol;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/**
 * A value in the Redis Serialization Protocol (RESP2).
 *
 * <p>Bulk strings carry raw bytes because Redis keys and values are binary safe.
 * A {@code null} payload in {@link BulkString} or {@link Array} is the RESP "nil".
 */
public sealed interface RespValue {

    record SimpleString(String value) implements RespValue {
        public static final SimpleString OK = new SimpleString("OK");
        public static final SimpleString PONG = new SimpleString("PONG");
    }

    record ErrorReply(String message) implements RespValue {
    }

    record IntegerReply(long value) implements RespValue {
    }

    record BulkString(byte[] bytes) implements RespValue {
        public static final BulkString NIL = new BulkString(null);

        public static BulkString of(String value) {
            return new BulkString(value.getBytes(StandardCharsets.UTF_8));
        }

        public boolean isNil() {
            return bytes == null;
        }

        public String asString() {
            return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof BulkString other && Arrays.equals(bytes, other.bytes);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(bytes);
        }

        @Override
        public String toString() {
            return isNil() ? "BulkString[nil]" : "BulkString[" + asString() + "]";
        }
    }

    record Array(List<RespValue> elements) implements RespValue {
        public static final Array NIL = new Array(null);
        public static final Array EMPTY = new Array(List.of());

        public static Array of(RespValue... elements) {
            return new Array(List.of(elements));
        }

        public boolean isNil() {
            return elements == null;
        }
    }
}
