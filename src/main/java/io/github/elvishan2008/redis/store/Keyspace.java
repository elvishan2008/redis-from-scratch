package io.github.elvishan2008.redis.store;

import java.util.HashMap;
import java.util.Map;

/**
 * The in-memory keys, their values and their expiry times.
 *
 * <p>Not thread safe on purpose. {@code CommandDispatcher} runs one command at a time, which makes a
 * whole command atomic, not just each map access.
 *
 * <p>The keyspace never reads a clock. Time stands still until {@link #advanceTo} is called, so every
 * lookup within one command agrees on whether a key has expired.
 *
 * <p>Expiry is lazy: an expired key is removed when something looks it up. A key nobody asks for again
 * stays in memory until active expiry arrives on day 4.
 *
 * <p>Stored arrays are replaced, never modified in place, because a reply may still be writing one
 * to a socket after its command has finished.
 */
public final class Keyspace {

    /** The key exists and never expires. The same number TTL replies with in Redis. */
    public static final long NO_EXPIRY = -1;

    /** The key does not exist. The same number TTL replies with in Redis. */
    public static final long NO_KEY = -2;

    private final Map<Key, Entry> entries = new HashMap<>();
    private long now;

    /** Moves the keyspace to the given time, in milliseconds since the epoch. */
    public void advanceTo(long epochMillis) {
        now = epochMillis;
    }

    public long now() {
        return now;
    }

    /** Returns the value, or {@code null} when the key does not exist. */
    public byte[] get(Key key) {
        Entry entry = live(key);
        return entry == null ? null : entry.value();
    }

    /** Stores a value that never expires, dropping any expiry the key had. */
    public void set(Key key, byte[] value) {
        set(key, value, NO_EXPIRY);
    }

    public void set(Key key, byte[] value, long expiresAt) {
        entries.put(key, new Entry(value, expiresAt));
    }

    /** Returns whether the key existed. */
    public boolean delete(Key key) {
        return live(key) != null && entries.remove(key) != null;
    }

    public boolean exists(Key key) {
        return live(key) != null;
    }

    /** Sets when the key expires; a time that is not in the future deletes it. Returns whether the key existed. */
    public boolean expireAt(Key key, long expiresAt) {
        Entry entry = live(key);
        if (entry == null) {
            return false;
        }
        if (expiresAt <= now) {
            entries.remove(key);
        } else {
            entries.put(key, new Entry(entry.value(), expiresAt));
        }
        return true;
    }

    /** Removes the expiry. Returns whether there was one to remove. */
    public boolean persist(Key key) {
        Entry entry = live(key);
        if (entry == null || entry.expiresAt() == NO_EXPIRY) {
            return false;
        }
        entries.put(key, new Entry(entry.value(), NO_EXPIRY));
        return true;
    }

    /** Returns the milliseconds left, {@link #NO_EXPIRY} or {@link #NO_KEY}. */
    public long timeToLive(Key key) {
        Entry entry = live(key);
        if (entry == null) {
            return NO_KEY;
        }
        return entry.expiresAt() == NO_EXPIRY ? NO_EXPIRY : entry.expiresAt() - now;
    }

    /** Entries held in memory, including expired ones nobody has looked up yet. */
    int size() {
        return entries.size();
    }

    private Entry live(Key key) {
        Entry entry = entries.get(key);
        if (entry != null && entry.expiredAt(now)) {
            entries.remove(key);
            return null;
        }
        return entry;
    }

    private record Entry(byte[] value, long expiresAt) {

        /** Like Redis, a key is still there in the very millisecond it expires. */
        boolean expiredAt(long now) {
            return expiresAt != NO_EXPIRY && now > expiresAt;
        }
    }
}
