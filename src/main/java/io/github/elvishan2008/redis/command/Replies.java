package io.github.elvishan2008.redis.command;

import io.github.elvishan2008.redis.protocol.RespValue;
import java.util.Locale;

/** Error replies worded the way Redis words them, so clients and tests see familiar messages. */
public final class Replies {

    private Replies() {
    }

    public static RespValue.ErrorReply wrongArity(String command) {
        return new RespValue.ErrorReply(
                "ERR wrong number of arguments for '" + command.toLowerCase(Locale.ROOT) + "' command");
    }

    public static RespValue.ErrorReply syntaxError() {
        return new RespValue.ErrorReply("ERR syntax error");
    }

    public static RespValue.ErrorReply notAnInteger() {
        return new RespValue.ErrorReply("ERR value is not an integer or out of range");
    }

    public static RespValue.ErrorReply invalidExpireTime(String command) {
        return new RespValue.ErrorReply(
                "ERR invalid expire time in '" + command.toLowerCase(Locale.ROOT) + "' command");
    }

    public static RespValue.ErrorReply unsupportedOption(String option) {
        return new RespValue.ErrorReply("ERR Unsupported option " + option);
    }
}
