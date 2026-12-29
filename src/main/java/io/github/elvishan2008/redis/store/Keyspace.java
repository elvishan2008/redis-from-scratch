package io.github.elvishan2008.redis.store;

import java.util.HashMap;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

/**
 * The in-memory keys, their values and their expiry times.
 *
 * <p>Not thread safe on purpose. {@code CommandDispatcher} runs one command at a time, which makes a
 * whole command atomic, not just each map access.
 *
 * <p>The keyspace never reads a clock. Time stands still until {@link #advanceTo} is called, so every
 * lookup within one command agrees on whether a key has expired.
 *
 * <p>An expired key is removed when something looks it up (lazy expiry). {@link #removeExpiredSample}
 * finds the ones nobody asks for again (active expiry).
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

    /** The keys in {@code entries} that have an expiry, so active expiry never looks at the others. */
    private final RandomKeySet expiring = new RandomKeySet();

    private final RandomGenerator random;
    private long now;

    public Keyspace() {
        this(new SplittableRandom());
    }

    Keyspace(RandomGenerator random) {
        this.random = random;
    }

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
        if (expiresAt == NO_EXPIRY) {
            expiring.remove(key);
        } else {
            expiring.add(key);
        }
    }

    /** Stores a new value and keeps the expiry the key had, if any. */
    public void update(Key key, byte[] value) {
        Entry entry = live(key);
        set(key, value, entry == null ? NO_EXPIRY : entry.expiresAt());
    }

    /** Returns whether the key existed. */
    public boolean delete(Key key) {
        if (live(key) == null) {
            return false;
        }
        remove(key);
        return true;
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
            remove(key);
        } else {
            set(key, entry.value(), expiresAt);
        }
        return true;
    }

    /** Removes the expiry. Returns whether there was one to remove. */
    public boolean persist(Key key) {
        Entry entry = live(key);
        if (entry == null || entry.expiresAt() == NO_EXPIRY) {
            return false;
        }
        set(key, entry.value(), NO_EXPIRY);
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

    /** Checks up to {@code limit} random keys that have an expiry and removes the expired ones. */
    public ExpirySample removeExpiredSample(int limit) {
        int checked = 0;
        int expired = 0;
        while (checked < limit && !expiring.isEmpty()) {
            checked++;
            if (live(expiring.pick(random)) == null) {
                expired++;
            }
        }
        return new ExpirySample(checked, expired);
    }

    /** Entries held in memory, including expired ones that have not been removed yet. */
    public int size() {
        return entries.size();
    }

    private void remove(Key key) {
        entries.remove(key);
        expiring.remove(key);
    }

    private Entry live(Key key) {
        Entry entry = entries.get(key);
        if (entry != null && entry.expiredAt(now)) {
            remove(key);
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
