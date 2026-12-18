package io.github.elvishan2008.redis.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.elvishan2008.redis.protocol.RespValue;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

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
