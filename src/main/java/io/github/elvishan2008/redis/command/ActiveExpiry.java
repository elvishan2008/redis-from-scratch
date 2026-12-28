package io.github.elvishan2008.redis.command;

import io.github.elvishan2008.redis.store.ExpirySample;
import java.time.Duration;
import java.util.function.LongSupplier;

/**
 * Removes expired keys that nobody asks for again.
 *
 * <p>Checking every key takes longer the more keys there are. Like Redis, a cycle checks a few keys
 * instead, and goes on only while enough of them turn out to be expired. The numbers are the defaults of
 * Redis 7.2 ({@code expire.c}).
 *
 * <p>Each sample takes its own turn, so commands can run in the middle of a cycle.
 */
public final class ActiveExpiry {

    /** Ten cycles a second, the default {@code hz}. */
    public static final Duration INTERVAL = Duration.ofMillis(100);

    /** A quarter of the interval, so expiry never uses more than 25% of one CPU. */
    static final Duration TIME_LIMIT = Duration.ofMillis(25);

    static final int SAMPLE_SIZE = 20;

    /** A cycle stops once a sample has no more expired keys than this. */
    static final int ACCEPTABLE_STALE_PERCENT = 10;

    private final CommandDispatcher dispatcher;
    private final LongSupplier nanoTime;

    public ActiveExpiry(CommandDispatcher dispatcher) {
        this(dispatcher, System::nanoTime);
    }

    ActiveExpiry(CommandDispatcher dispatcher, LongSupplier nanoTime) {
        this.dispatcher = dispatcher;
        this.nanoTime = nanoTime;
    }

    /** Runs one cycle and returns how many keys it removed. */
    public int runCycle() {
        long start = nanoTime.getAsLong();
        int removed = 0;
        ExpirySample sample;
        do {
            sample = dispatcher.removeExpiredSample(SAMPLE_SIZE);
            removed += sample.expired();
        } while (sample.expired() * 100 > sample.checked() * ACCEPTABLE_STALE_PERCENT
                && nanoTime.getAsLong() - start < TIME_LIMIT.toNanos());
        return removed;
    }
}
