package io.github.elvishan2008.redis.store;

import java.util.HashMap;
import java.util.Map;

/**
 * The in-memory keys and their values.
 *
 * <p>Not thread safe on purpose. {@code CommandDispatcher} runs one command at a time, which makes a
 * whole command atomic, not just each map access.
 *
 * <p>Stored arrays are replaced, never modified in place, because a reply may still be writing one
 * to a socket after its command has finished.
 */
public final class Keyspace {

    private final Map<Key, byte[]> entries = new HashMap<>();

    /** Returns the value, or {@code null} when the key does not exist. */
    public byte[] get(Key key) {
        return entries.get(key);
    }

    public void set(Key key, byte[] value) {
        entries.put(key, value);
    }

    /** Returns whether the key existed. */
    public boolean delete(Key key) {
        return entries.remove(key) != null;
    }

    public boolean exists(Key key) {
        return entries.containsKey(key);
    }
}
