package io.github.elvishan2008.redis.protocol;

import java.io.IOException;

/** The peer sent bytes that are not valid RESP. The connection cannot be resynchronised. */
public class RespProtocolException extends IOException {

    public RespProtocolException(String message) {
        super(message);
    }
}
