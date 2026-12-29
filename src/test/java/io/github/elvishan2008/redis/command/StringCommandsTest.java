package io.github.elvishan2008.redis.command;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.elvishan2008.redis.ManualClock;
import io.github.elvishan2008.redis.protocol.RespValue;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** INCR and its relatives, APPEND and STRLEN: commands that build on the value already there. */
class StringCommandsTest {

    private static final RespValue NIL = RespValue.BulkString.NIL;
    private static final RespValue NOT_AN_INTEGER =
            new RespValue.ErrorReply("ERR value is not an integer or out of range");
    private static final RespValue WOULD_OVERFLOW =
            new RespValue.ErrorReply("ERR increment or decrement would overflow");
    private static final String MAX = Long.toString(Long.MAX_VALUE);
    private static final String MIN = Long.toString(Long.MIN_VALUE);

    private final ManualClock clock = new ManualClock();
    private final CommandDispatcher dispatcher = new CommandDispatcher(clock);

    private RespValue call(String... words) {
        return dispatcher.dispatch(new RespValue.Array(
                Arrays.stream(words).map(w -> (RespValue) RespValue.BulkString.of(w)).toList()));
    }

    private static RespValue number(long value) {
        return new RespValue.IntegerReply(value);
    }

    private static RespValue text(String value) {
        return RespValue.BulkString.of(value);
    }

    @Test
    void aMissingKeyCountsFromZero() {
        assertEquals(number(1), call("INCR", "up"));
        assertEquals(number(-1), call("DECR", "down"));
        assertEquals(number(5), call("INCRBY", "up5", "5"));
        assertEquals(number(-5), call("DECRBY", "down5", "5"));
    }

    @Test
    void countersAreOrdinaryStrings() {
        call("SET", "k", "10");
        assertEquals(number(11), call("INCR", "k"));
        assertEquals(text("11"), call("GET", "k"));
        assertEquals(number(8), call("INCRBY", "k", "-3"));
        assertEquals(number(10), call("DECRBY", "k", "-2"));
        assertEquals(number(9), call("DECR", "k"));
        assertEquals(number(2), call("APPEND", "k", "0"));
        assertEquals(number(91), call("INCR", "k"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ten", " 5", "+5", "05", "-0", "5.0", "٥", "9223372036854775808"})
    void aValueThatIsNotAnIntegerIsLeftAlone(String value) {
        call("SET", "k", value);
        assertEquals(NOT_AN_INTEGER, call("INCR", "k"));
        assertEquals(text(value), call("GET", "k"));
    }

    @Test
    void anAmountThatIsNotAnIntegerDoesNotCreateTheKey() {
        assertEquals(NOT_AN_INTEGER, call("INCRBY", "k", "1.5"));
        assertEquals(NOT_AN_INTEGER, call("DECRBY", "k", "one"));
        assertEquals(NIL, call("GET", "k"));
    }

    @ParameterizedTest
    @CsvSource({
        "INCRBY, 9223372036854775807, 1",
        "INCRBY, -9223372036854775808, -1",
        "DECRBY, -9223372036854775808, 1",
        "DECRBY, 9223372036854775807, -1",
    })
    void aResultThatDoesNotFitIsRefusedAndTheValueStays(String command, String value, String amount) {
        call("SET", "k", value);
        assertEquals(WOULD_OVERFLOW, call(command, "k", amount));
        assertEquals(text(value), call("GET", "k"));
    }

    @Test
    void countersReachBothEndsOfTheRange() {
        assertEquals(number(Long.MAX_VALUE), call("INCRBY", "k", MAX));
        assertEquals(number(-1), call("INCRBY", "k", MIN));
        assertEquals(number(Long.MIN_VALUE), call("DECRBY", "k", MAX));
    }

    @Test
    void theSmallestAmountCannotBeNegated() {
        // Redis refuses this before it looks at the key, even when the result itself would fit.
        call("SET", "k", "-1");
        assertEquals(new RespValue.ErrorReply("ERR decrement would overflow"), call("DECRBY", "k", MIN));
        assertEquals(text("-1"), call("GET", "k"));
    }

    @Test
    void changingAValueKeepsItsExpiry() {
        // A rate limiter relies on this: INCR must not turn a one minute window into a permanent key.
        call("SET", "hits", "1", "EX", "60");
        clock.advance(Duration.ofSeconds(20));
        assertEquals(number(2), call("INCR", "hits"));
        assertEquals(number(40), call("TTL", "hits"));
        assertEquals(number(2), call("APPEND", "hits", "0"));
        assertEquals(number(40), call("TTL", "hits"));
        clock.advance(Duration.ofMillis(40_001));
        assertEquals(NIL, call("GET", "hits"));
    }

    @Test
    void anExpiredKeyStartsOver() {
        call("SET", "hits", "41", "PX", "100");
        call("SET", "log", "old", "PX", "100");
        clock.advance(Duration.ofMillis(101));
        assertEquals(number(1), call("INCR", "hits"));
        assertEquals(number(-1), call("TTL", "hits"));
        assertEquals(number(3), call("APPEND", "log", "new"));
        assertEquals(text("new"), call("GET", "log"));
        assertEquals(number(-1), call("TTL", "log"));
    }

    @Test
    void appendCreatesTheKeyThenAddsToTheEnd() {
        assertEquals(number(5), call("APPEND", "k", "Hello"));
        assertEquals(number(11), call("APPEND", "k", " World"));
        assertEquals(text("Hello World"), call("GET", "k"));
    }

    @Test
    void appendingNothingStillCreatesTheKey() {
        assertEquals(number(0), call("APPEND", "k", ""));
        assertEquals(number(1), call("EXISTS", "k"));
    }

    @Test
    void lengthsAreCountedInBytes() {
        assertEquals(number(0), call("STRLEN", "missing"));
        call("SET", "k", "가나");
        assertEquals(number(6), call("STRLEN", "k"));
        assertEquals(number(9), call("APPEND", "k", "다"));
        assertEquals(text("가나다"), call("GET", "k"));
    }

    @Test
    void aReplyAlreadyReturnedDoesNotChangeWhenTheKeyDoes() {
        call("SET", "k", "before");
        RespValue reply = call("GET", "k");
        call("APPEND", "k", " after");
        assertEquals(text("before"), reply);
    }

    @Test
    void joinRefusesAValueOverTheLimit() {
        byte[] three = {1, 2, 3};
        assertArrayEquals(new byte[] {1, 2, 3, 1, 2, 3}, StringCommands.join(three, three, 6));
        CommandException tooLong =
                assertThrows(CommandException.class, () -> StringCommands.join(three, three, 5));
        assertEquals(
                new RespValue.ErrorReply("ERR string exceeds maximum allowed size (proto-max-bulk-len)"),
                tooLong.reply());
    }

    @Test
    void commandsCheckTheirArguments() {
        for (String command : new String[] {"incr", "decr", "strlen"}) {
            assertEquals(wrongArity(command), call(command));
            assertEquals(wrongArity(command), call(command, "k", "1"));
        }
        for (String command : new String[] {"incrby", "decrby", "append"}) {
            assertEquals(wrongArity(command), call(command, "k"));
            assertEquals(wrongArity(command), call(command, "k", "1", "2"));
        }
        assertEquals(NIL, call("GET", "k"));
    }

    private static RespValue wrongArity(String command) {
        return new RespValue.ErrorReply("ERR wrong number of arguments for '" + command + "' command");
    }

    @Test
    @Timeout(30)
    void concurrentIncrementsAreNotLost() throws InterruptedException {
        int clients = 8;
        int each = 20_000;
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < clients; i++) {
            threads.add(Thread.ofPlatform().start(() -> {
                for (int n = 0; n < each; n++) {
                    call("INCR", "k");
                }
            }));
        }
        for (Thread thread : threads) {
            thread.join();
        }
        assertEquals(text(Integer.toString(clients * each)), call("GET", "k"));
    }
}
