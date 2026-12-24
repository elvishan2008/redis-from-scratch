package io.github.elvishan2008.redis.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elvishan2008.redis.protocol.RespValue;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class CommandDispatcherTest {

    private final CommandDispatcher dispatcher = new CommandDispatcher();

    private RespValue call(String... words) {
        return dispatcher.dispatch(new RespValue.Array(
                Arrays.stream(words).map(w -> (RespValue) RespValue.BulkString.of(w)).toList()));
    }

    @Test
    void pingRepliesPongOrEchoesItsArgument() {
        assertEquals(RespValue.SimpleString.PONG, call("PING"));
        assertEquals(RespValue.BulkString.of("hello"), call("ping", "hello"));
        assertEquals(new RespValue.ErrorReply("ERR wrong number of arguments for 'ping' command"),
                call("PING", "a", "b"));
    }

    @Test
    void echoReturnsItsArgument() {
        assertEquals(RespValue.BulkString.of("hi there"), call("Echo", "hi there"));
        assertEquals(new RespValue.ErrorReply("ERR wrong number of arguments for 'echo' command"), call("ECHO"));
    }

    @Test
    void setStoresAValueThatGetReturns() {
        assertEquals(RespValue.BulkString.NIL, call("GET", "k"));
        assertEquals(RespValue.SimpleString.OK, call("SET", "k", "v1"));
        assertEquals(RespValue.SimpleString.OK, call("SET", "k", "v2"));
        assertEquals(RespValue.BulkString.of("v2"), call("GET", "k"));
    }

    @Test
    void anEmptyValueIsNotTheSameAsAMissingKey() {
        call("SET", "k", "");
        assertEquals(RespValue.BulkString.of(""), call("GET", "k"));
        assertEquals(new RespValue.IntegerReply(1), call("EXISTS", "k"));
    }

    @Test
    void delCountsOnlyKeysItRemoved() {
        call("SET", "a", "1");
        call("SET", "b", "2");
        assertEquals(new RespValue.IntegerReply(2), call("DEL", "a", "b", "missing", "a"));
        assertEquals(RespValue.BulkString.NIL, call("GET", "a"));
    }

    @Test
    void existsCountsARepeatedKeyEachTime() {
        call("SET", "a", "1");
        assertEquals(new RespValue.IntegerReply(2), call("EXISTS", "a", "missing", "a"));
    }

    @Test
    void keyspaceCommandsCheckTheirArguments() {
        assertEquals(new RespValue.ErrorReply("ERR wrong number of arguments for 'set' command"), call("SET", "k"));
        assertEquals(new RespValue.ErrorReply("ERR wrong number of arguments for 'get' command"), call("GET"));
        assertEquals(new RespValue.ErrorReply("ERR wrong number of arguments for 'del' command"), call("DEL"));
        assertEquals(new RespValue.ErrorReply("ERR wrong number of arguments for 'exists' command"), call("EXISTS"));
    }

    @Test
    void setRefusesOptionsItDoesNotSupportYet() {
        assertEquals(new RespValue.ErrorReply("ERR syntax error"), call("SET", "k", "v", "KEEPTTL"));
        assertEquals(new RespValue.ErrorReply("ERR syntax error"), call("SET", "k", "v", "EXAT", "1"));
        assertEquals(RespValue.BulkString.NIL, call("GET", "k"));
    }

    @Test
    @Timeout(10)
    void aCommandNeverSeesAnotherOneHalfway() throws InterruptedException {
        AtomicBoolean done = new AtomicBoolean();
        Thread writer = Thread.ofPlatform().start(() -> {
            while (!done.get()) {
                call("SET", "k", "v");
                call("DEL", "k");
            }
        });
        Set<RespValue> seen = new HashSet<>();
        try {
            for (int i = 0; i < 200_000; i++) {
                seen.add(call("EXISTS", "k", "k"));
            }
        } finally {
            done.set(true);
            writer.join();
        }
        // Both lookups belong to one command, so they agree: 0 or 2, never 1.
        assertTrue(Set.<RespValue>of(new RespValue.IntegerReply(0), new RespValue.IntegerReply(2)).containsAll(seen),
                () -> "saw " + seen);
    }

    @Test
    void unknownCommandIsReportedLikeRedis() {
        assertEquals(
                new RespValue.ErrorReply("ERR unknown command 'FOO', with args beginning with: 'a' 'b' "),
                call("FOO", "a", "b"));
    }

    @Test
    void emptyRequestGetsNoReply() {
        assertNull(dispatcher.dispatch(RespValue.Array.EMPTY));
    }

    @Test
    void nonArrayRequestIsAProtocolError() {
        assertEquals(new RespValue.ErrorReply("ERR Protocol error: expected an array of bulk strings"),
                dispatcher.dispatch(new RespValue.IntegerReply(1)));
    }
}
