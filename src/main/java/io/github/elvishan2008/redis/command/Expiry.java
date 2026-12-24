package io.github.elvishan2008.redis.command;

import java.nio.charset.StandardCharsets;

/** Turns the relative times clients send into the absolute times the keyspace stores. */
final class Expiry {

    static final long SECONDS = 1000;
    static final long MILLISECONDS = 1;

    private Expiry() {
    }

    /** Returns {@code now} plus the amount, refusing a result that does not fit in a long. */
    static long deadline(long amount, long unitMillis, long now, String command) {
        try {
            return Math.addExact(Math.multiplyExact(amount, unitMillis), now);
        } catch (ArithmeticException e) {
            throw new CommandException(Replies.invalidExpireTime(command));
        }
    }

    /**
     * Parses an integer as strictly as Redis does. {@code Long.parseLong} also accepts {@code +5},
     * {@code 007} and digits of other scripts, so the text has to match the number written back out.
     */
    static long parseInteger(byte[] word) {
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
}
