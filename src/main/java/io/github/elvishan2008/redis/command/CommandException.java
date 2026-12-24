package io.github.elvishan2008.redis.command;

import io.github.elvishan2008.redis.protocol.RespValue;

/** Stops a command and sends the client an error reply instead. */
final class CommandException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient RespValue.ErrorReply reply;

    CommandException(RespValue.ErrorReply reply) {
        // No stack trace: this is an answer to the client, not a fault in the server.
        super(reply.message(), null, false, false);
        this.reply = reply;
    }

    RespValue.ErrorReply reply() {
        return reply;
    }
}
