package io.github.elvishan2008.redis.command;

import io.github.elvishan2008.redis.protocol.RespValue;
import java.util.Locale;

/** Error replies worded the way Redis words them, so clients and tests see familiar messages. */
public final class Replies {

    private Replies() {
    }

    public static RespValue wrongArity(String command) {
        return new RespValue.ErrorReply(
                "ERR wrong number of arguments for '" + command.toLowerCase(Locale.ROOT) + "' command");
    }

    public static RespValue syntaxError() {
        return new RespValue.ErrorReply("ERR syntax error");
    }
}
