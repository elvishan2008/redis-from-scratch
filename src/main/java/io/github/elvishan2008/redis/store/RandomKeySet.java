package io.github.elvishan2008.redis.store;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * A set of keys that can return a random member in constant time.
 *
 * <p>{@code HashMap} cannot: reaching its n-th key means walking past the ones before it. Here the keys
 * also sit in a list, and the map remembers where. Removing a key moves the last one into its place, so
 * the list never has gaps.
 */
final class RandomKeySet {

    private final List<Key> keys = new ArrayList<>();
    private final Map<Key, Integer> positions = new HashMap<>();

    void add(Key key) {
        if (positions.putIfAbsent(key, keys.size()) == null) {
            keys.add(key);
        }
    }

    void remove(Key key) {
        Integer position = positions.remove(key);
        if (position == null) {
            return;
        }
        Key last = keys.removeLast();
        if (position < keys.size()) {
            keys.set(position, last);
            positions.put(last, position);
        }
    }

    /** Returns a random member. The set must not be empty. */
    Key pick(RandomGenerator random) {
        return keys.get(random.nextInt(keys.size()));
    }

    boolean isEmpty() {
        return keys.isEmpty();
    }

    int size() {
        return keys.size();
    }
}
