package io.github.elvishan2008.redis.store;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * A binary-safe key.
 *
 * <p>A bare {@code byte[]} cannot be a map key: arrays compare by identity, so two reads of the
 * same key name would never find each other. The array must not be modified once it is wrapped.
 */
public record Key(byte[] bytes) {

    public static Key of(String name) {
        return new Key(name.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Key other && Arrays.equals(bytes, other.bytes);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(bytes);
    }

    @Override
    public String toString() {
        return "Key[" + new String(bytes, StandardCharsets.UTF_8) + "]";
    }
}
