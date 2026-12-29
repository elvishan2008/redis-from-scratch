package io.github.elvishan2008.redis.command;

import java.nio.charset.StandardCharsets;

/** Reads the integers clients send as text, and the ones stored as text in the keyspace. */
final class Integers {

    private Integers() {
    }

    /**
     * Parses an integer as strictly as Redis does. {@code Long.parseLong} also accepts {@code +5},
     * {@code 007} and digits of other scripts, so the text has to match the number written back out.
     */
    static long parse(byte[] word) {
        String text = new String(word, StandardCharsets.UTF_8);
        try {
            long value = Long.parseLong(text);
            if (Long.toString(value).equals(text)) {
                return value;
            }
        } catch (NumberFormatException e) {
            // Falls through: both cases get the same reply.
        }
        throw new CommandException(Replies.notAnInteger());
    }

    static byte[] format(long value) {
        return Long.toString(value).getBytes(StandardCharsets.US_ASCII);
    }
}
