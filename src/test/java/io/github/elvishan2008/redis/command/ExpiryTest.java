package io.github.elvishan2008.redis.command;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.elvishan2008.redis.ManualClock;
import io.github.elvishan2008.redis.protocol.RespValue;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Expiry seen through commands. Time comes from a {@link ManualClock}; nothing here sleeps. */
class ExpiryTest {

    private static final RespValue OK = RespValue.SimpleString.OK;
    private static final RespValue NIL = RespValue.BulkString.NIL;
    private static final RespValue SYNTAX_ERROR = new RespValue.ErrorReply("ERR syntax error");
    private static final RespValue NOT_AN_INTEGER =
            new RespValue.ErrorReply("ERR value is not an integer or out of range");

    private final ManualClock clock = new ManualClock();
    private final CommandDispatcher dispatcher = new CommandDispatcher(clock);

    private RespValue call(String... words) {
        return call(dispatcher, words);
    }

    private static RespValue call(CommandDispatcher dispatcher, String... words) {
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
    void setWithExpiryDisappearsWhenItsTimeIsUp() {
        assertEquals(OK, call("SET", "seconds", "v", "EX", "10"));
        assertEquals(OK, call("SET", "millis", "v", "px", "1500"));
        clock.advance(Duration.ofMillis(1501));
        assertEquals(NIL, call("GET", "millis"));
        assertEquals(text("v"), call("GET", "seconds"));
        clock.advance(Duration.ofSeconds(9));
        assertEquals(NIL, call("GET", "seconds"));
        assertEquals(number(0), call("EXISTS", "seconds"));
        assertEquals(number(0), call("DEL", "seconds"));
    }

    @Test
    void plainSetDropsAnEarlierExpiry() {
        call("SET", "k", "v1", "EX", "10");
        call("SET", "k", "v2");
        assertEquals(number(-1), call("TTL", "k"));
        clock.advance(Duration.ofSeconds(11));
        assertEquals(text("v2"), call("GET", "k"));
    }

    @Test
    void nxWritesOnlyMissingKeysAndXxOnlyExistingOnes() {
        assertEquals(NIL, call("SET", "k", "v", "XX"));
        assertEquals(OK, call("SET", "k", "first", "NX"));
        assertEquals(NIL, call("SET", "k", "second", "NX"));
        assertEquals(text("first"), call("GET", "k"));
        assertEquals(OK, call("SET", "k", "third", "XX"));
        assertEquals(text("third"), call("GET", "k"));
    }

    @Test
    void anExpiredKeyCountsAsMissingForNx() {
        // The usual lock recipe: SET lock owner NX PX ttl.
        assertEquals(OK, call("SET", "lock", "a", "NX", "PX", "100"));
        assertEquals(NIL, call("SET", "lock", "b", "NX", "PX", "100"));
        clock.advance(Duration.ofMillis(101));
        assertEquals(OK, call("SET", "lock", "b", "PX", "100", "NX"));
        assertEquals(text("b"), call("GET", "lock"));
    }

    @Test
    void aSkippedSetLeavesTheExpiryAlone() {
        call("SET", "k", "v", "EX", "10");
        assertEquals(NIL, call("SET", "k", "other", "EX", "99", "NX"));
        assertEquals(number(10), call("TTL", "k"));
    }

    @Test
    void setRejectsOptionsThatContradictOrMissAValue() {
        assertEquals(SYNTAX_ERROR, call("SET", "k", "v", "NX", "XX"));
        assertEquals(SYNTAX_ERROR, call("SET", "k", "v", "EX", "1", "PX", "1"));
        assertEquals(SYNTAX_ERROR, call("SET", "k", "v", "EX"));
        assertEquals(NIL, call("GET", "k"));
    }

    @Test
    void setRejectsTimesThatAreNotPositiveOrDoNotFit() {
        RespValue invalid = new RespValue.ErrorReply("ERR invalid expire time in 'set' command");
        assertEquals(invalid, call("SET", "k", "v", "EX", "0"));
        assertEquals(invalid, call("SET", "k", "v", "PX", "-1"));
        assertEquals(invalid, call("SET", "k", "v", "EX", Long.toString(Long.MAX_VALUE / 1000 + 1)));
        assertEquals(invalid, call("SET", "k", "v", "PX", Long.toString(Long.MAX_VALUE)));
        assertEquals(NIL, call("GET", "k"));
    }

    @Test
    void aBadExpiryIsAnErrorEvenWhenNxWouldSkipTheWrite() {
        call("SET", "k", "v");
        assertEquals(NOT_AN_INTEGER, call("SET", "k", "v", "NX", "EX", "soon"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " 5", "+5", "05", "-0", "5.0", "٥", "9223372036854775808"})
    void integersAreReadAsStrictlyAsRedisReadsThem(String word) {
        call("SET", "k", "v");
        assertEquals(NOT_AN_INTEGER, call("EXPIRE", "k", word));
        assertEquals(number(-1), call("TTL", "k"));
    }

    @Test
    void expireSetsATimeAndPersistTakesItAway() {
        assertEquals(number(0), call("EXPIRE", "missing", "10"));
        call("SET", "k", "v");
        assertEquals(number(0), call("PERSIST", "k"));
        assertEquals(number(1), call("EXPIRE", "k", "10"));
        assertEquals(number(10_000), call("PTTL", "k"));
        assertEquals(number(1), call("PERSIST", "k"));
        clock.advance(Duration.ofSeconds(11));
        assertEquals(text("v"), call("GET", "k"));
    }

    @Test
    void expireWithATimeInThePastDeletesTheKey() {
        for (String seconds : new String[] {"0", "-1"}) {
            call("SET", "k", "v");
            assertEquals(number(1), call("EXPIRE", "k", seconds));
            assertEquals(number(-2), call("TTL", "k"));
        }
    }

    @Test
    void expireRejectsTimesThatOverflowAndOptionsItDoesNotKnow() {
        RespValue invalid = new RespValue.ErrorReply("ERR invalid expire time in 'expire' command");
        call("SET", "k", "v");
        assertEquals(invalid, call("EXPIRE", "k", Long.toString(Long.MAX_VALUE)));
        assertEquals(invalid, call("EXPIRE", "k", Long.toString(Long.MIN_VALUE)));
        assertEquals(new RespValue.ErrorReply("ERR Unsupported option GT"), call("EXPIRE", "k", "10", "GT"));
        assertEquals(number(-1), call("TTL", "k"));
    }

    @Test
    void ttlTellsMissingKeysFromKeysThatNeverExpire() {
        call("SET", "k", "v");
        assertEquals(number(-1), call("TTL", "k"));
        assertEquals(number(-1), call("PTTL", "k"));
        assertEquals(number(-2), call("TTL", "missing"));
        assertEquals(number(-2), call("PTTL", "missing"));
    }

    @Test
    void ttlRoundsToTheNearestSecond() {
        call("SET", "k", "v", "PX", "1500");
        assertEquals(number(2), call("TTL", "k"));
        clock.advance(Duration.ofMillis(1));
        assertEquals(number(1), call("TTL", "k"));
        clock.advance(Duration.ofMillis(1100));
        assertEquals(number(399), call("PTTL", "k"));
        assertEquals(number(0), call("TTL", "k"));
        assertEquals(text("v"), call("GET", "k"));
    }

    @Test
    void expiryCommandsCheckTheirArguments() {
        for (String command : new String[] {"expire", "ttl", "pttl", "persist"}) {
            assertEquals(new RespValue.ErrorReply("ERR wrong number of arguments for '" + command + "' command"),
                    call(command));
        }
    }

    @Test
    void aKeyCannotExpireInTheMiddleOfACommand() {
        // Every look at this clock moves it by 1 ms, so reading it once per key would split the pair.
        ManualClock restless = new ManualClock() {
            @Override
            public Instant instant() {
                advance(Duration.ofMillis(1));
                return super.instant();
            }
        };
        CommandDispatcher dispatcher = new CommandDispatcher(restless);
        call(dispatcher, "SET", "k", "v", "PX", "3");
        for (long expected : new long[] {2, 2, 2, 0}) {
            assertEquals(number(expected), call(dispatcher, "EXISTS", "k", "k"));
        }
    }
}
