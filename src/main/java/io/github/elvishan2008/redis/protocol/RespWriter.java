package io.github.elvishan2008.redis.protocol;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Encodes {@link RespValue}s as RESP2. The caller decides when to flush. */
public final class RespWriter {

    private static final byte[] CRLF = {'\r', '\n'};

    private final OutputStream out;

    public RespWriter(OutputStream out) {
        this.out = out;
    }

    public void write(RespValue value) throws IOException {
        switch (value) {
            case RespValue.SimpleString s -> line('+', s.value());
            case RespValue.ErrorReply e -> line('-', e.message());
            case RespValue.IntegerReply i -> line(':', Long.toString(i.value()));
            case RespValue.BulkString b -> {
                if (b.isNil()) {
                    line('$', "-1");
                } else {
                    line('$', Integer.toString(b.bytes().length));
                    out.write(b.bytes());
                    out.write(CRLF);
                }
            }
            case RespValue.Array a -> {
                if (a.isNil()) {
                    line('*', "-1");
                } else {
                    line('*', Integer.toString(a.elements().size()));
                    for (RespValue element : a.elements()) {
                        write(element);
                    }
                }
            }
        }
    }

    public void flush() throws IOException {
        out.flush();
    }

    private void line(char prefix, String text) throws IOException {
        out.write(prefix);
        // Simple strings and errors must not contain CR or LF, or the peer would mis-frame the reply.
        out.write(text.replace('\r', ' ').replace('\n', ' ').getBytes(StandardCharsets.UTF_8));
        out.write(CRLF);
    }
}
