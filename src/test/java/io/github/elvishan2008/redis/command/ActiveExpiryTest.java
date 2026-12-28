package io.github.elvishan2008.redis.command;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.elvishan2008.redis.ManualClock;
import io.github.elvishan2008.redis.protocol.RespValue;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class ActiveExpiryTest {

    private final ManualClock clock = new ManualClock();
    private final CommandDispatcher dispatcher = new CommandDispatcher(clock);

    private final AtomicLong elapsed = new AtomicLong();

    /** A sample takes 1 us here: far from the time limit, but a cycle that never finds its end still stops. */
    private final ActiveExpiry expiry = new ActiveExpiry(dispatcher, () -> elapsed.getAndAdd(1_000));

    private RespValue call(String... words) {
        return dispatcher.dispatch(new RespValue.Array(
                Arrays.stream(words).map(w -> (RespValue) RespValue.BulkString.of(w)).toList()));
    }

    private void setMany(String prefix, int count, String... options) {
        for (int i = 0; i < count; i++) {
            String[] words = Arrays.copyOf(new String[] {"SET", prefix + i, "v"}, 3 + options.length);
            System.arraycopy(options, 0, words, 3, options.length);
            call(words);
        }
    }

    @Test
    void removesKeysNobodyAsksForAgain() {
        setMany("forgotten", 1_000, "PX", "10");
        setMany("permanent", 1_000);
        clock.advance(Duration.ofMillis(11));
        assertEquals(2_000, dispatcher.keysInMemory());

        assertEquals(1_000, expiry.runCycle());
        assertEquals(1_000, dispatcher.keysInMemory());
        assertEquals(RespValue.BulkString.of("v"), call("GET", "permanent0"));
    }

    @Test
    void leavesKeysWhoseTimeIsNotUp() {
        setMany("k", 100, "PX", "10");
        clock.advance(Duration.ofMillis(10));
        assertEquals(0, expiry.runCycle());
        assertEquals(100, dispatcher.keysInMemory());
    }

    @Test
    void hasNothingToDoWithoutKeys() {
        assertEquals(0, expiry.runCycle());
    }

    @Test
    void stopsAtTheTimeLimitAndTheNextCycleGoesOn() {
        // Each look at the clock is 10 ms after the last, so the third sample ends past the 25 ms limit.
        ActiveExpiry slow = new ActiveExpiry(dispatcher,
                () -> elapsed.getAndAdd(Duration.ofMillis(10).toNanos()));
        setMany("k", 1_000, "PX", "10");
        clock.advance(Duration.ofMillis(11));

        assertEquals(3 * ActiveExpiry.SAMPLE_SIZE, slow.runCycle());
        assertEquals(3 * ActiveExpiry.SAMPLE_SIZE, slow.runCycle());
        assertEquals(1_000 - 6 * ActiveExpiry.SAMPLE_SIZE, dispatcher.keysInMemory());
    }

    @Test
    void commandsCanRunInTheMiddleOfACycle() {
        // The clock is read between samples. Were the turn held for the whole cycle, this command would time out.
        ActiveExpiry interrupted = new ActiveExpiry(dispatcher, () -> {
            CompletableFuture.supplyAsync(() -> call("GET", "k")).orTimeout(5, TimeUnit.SECONDS).join();
            return 0;
        });
        setMany("k", 100, "PX", "10");
        clock.advance(Duration.ofMillis(11));
        assertEquals(100, interrupted.runCycle());
    }
}
