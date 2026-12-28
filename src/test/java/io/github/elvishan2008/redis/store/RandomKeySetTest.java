package io.github.elvishan2008.redis.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RandomKeySetTest {

    private final RandomKeySet keys = new RandomKeySet();
    private final Random random = new Random(4);

    @Test
    void holdsTheSameKeysAsAnOrdinarySetAfterManyChanges() {
        Set<Key> expected = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            Key key = Key.of("k" + random.nextInt(50));
            if (random.nextBoolean()) {
                keys.add(key);
                expected.add(key);
            } else {
                keys.remove(key);
                expected.remove(key);
            }
            assertEquals(expected.size(), keys.size());
            if (!keys.isEmpty()) {
                assertTrue(expected.contains(keys.pick(random)));
            }
        }
        assertEquals(expected, drain());
    }

    @Test
    void everyMemberCanBePicked() {
        for (int i = 0; i < 10; i++) {
            keys.add(Key.of("k" + i));
        }
        Set<Key> picked = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            picked.add(keys.pick(random));
        }
        assertEquals(10, picked.size());
    }

    private Set<Key> drain() {
        Set<Key> drained = new HashSet<>();
        while (!keys.isEmpty()) {
            Key key = keys.pick(random);
            assertTrue(drained.add(key), "picked again after it was removed: " + key);
            keys.remove(key);
        }
        return drained;
    }
}
