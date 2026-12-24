package io.github.elvishan2008.redis.store;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class KeyspaceTest {

    private final Keyspace keyspace = new Keyspace();

    @Test
    void keysAreEqualByContentNotByArrayIdentity() {
        byte[] first = {'k', 0, (byte) 0xff};
        byte[] second = {'k', 0, (byte) 0xff};
        assertEquals(new Key(first), new Key(second));
        assertEquals(new Key(first).hashCode(), new Key(second).hashCode());
        assertNotEquals(new Key(first), Key.of("k"));
    }

    @Test
    void keysThatAreNotValidUtf8StayDistinct() {
        // Decoded as UTF-8 both become U+FFFD, so String keys would merge them.
        keyspace.set(new Key(new byte[] {(byte) 0xfe}), new byte[] {1});
        keyspace.set(new Key(new byte[] {(byte) 0xff}), new byte[] {2});
        assertArrayEquals(new byte[] {1}, keyspace.get(new Key(new byte[] {(byte) 0xfe})));
        assertArrayEquals(new byte[] {2}, keyspace.get(new Key(new byte[] {(byte) 0xff})));
    }

    @Test
    void setReplacesAndDeleteReportsWhetherTheKeyExisted() {
        keyspace.set(Key.of("k"), new byte[] {1});
        keyspace.set(Key.of("k"), new byte[] {2});
        assertArrayEquals(new byte[] {2}, keyspace.get(Key.of("k")));
        assertTrue(keyspace.delete(Key.of("k")));
        assertFalse(keyspace.delete(Key.of("k")));
        assertFalse(keyspace.exists(Key.of("k")));
        assertNull(keyspace.get(Key.of("k")));
    }

    @Test
    void aKeyIsStillThereInTheMillisecondItExpires() {
        keyspace.advanceTo(1_000);
        keyspace.set(Key.of("k"), new byte[] {1}, 1_500);
        keyspace.advanceTo(1_500);
        assertEquals(0, keyspace.timeToLive(Key.of("k")));
        keyspace.advanceTo(1_501);
        assertEquals(Keyspace.NO_KEY, keyspace.timeToLive(Key.of("k")));
    }

    @Test
    void anExpiredKeyLeavesMemoryOnlyWhenSomethingLooksItUp() {
        keyspace.set(Key.of("asked"), new byte[] {1}, 10);
        keyspace.set(Key.of("forgotten"), new byte[] {1}, 10);
        keyspace.advanceTo(11);
        assertEquals(2, keyspace.size());
        assertFalse(keyspace.exists(Key.of("asked")));
        assertEquals(1, keyspace.size());
    }

    @Test
    void deletingAnExpiredKeyReportsThatNothingWasThere() {
        keyspace.set(Key.of("k"), new byte[] {1}, 10);
        keyspace.advanceTo(11);
        assertFalse(keyspace.delete(Key.of("k")));
        assertEquals(0, keyspace.size());
    }
}
