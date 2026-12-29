package io.github.elvishan2008.redis.command;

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
}
