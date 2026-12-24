package io.github.elvishan2008.redis.command;

import io.github.elvishan2008.redis.store.Keyspace;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * The options after the key and value of SET, in any order and letter case.
 *
 * @param ttl the word after EX or PX, or {@code null} when the value does not expire
 */
record SetOptions(boolean onlyIfMissing, boolean onlyIfPresent, byte[] ttl, long ttlUnitMillis) {

    static SetOptions parse(List<byte[]> words) {
        boolean nx = false;
        boolean xx = false;
        byte[] ttl = null;
        long unit = 0;
        for (int i = 0; i < words.size(); i++) {
            String option = new String(words.get(i), StandardCharsets.UTF_8).toUpperCase(Locale.ROOT);
            switch (option) {
                case "NX" -> nx = true;
                case "XX" -> xx = true;
                case "EX", "PX" -> {
                    long requested = option.equals("EX") ? Expiry.SECONDS : Expiry.MILLISECONDS;
                    boolean mixesUnits = ttl != null && unit != requested;
                    if (mixesUnits || i + 1 == words.size()) {
                        throw new CommandException(Replies.syntaxError());
                    }
                    unit = requested;
                    ttl = words.get(++i);
                }
                // KEEPTTL, EXAT, PXAT and GET land here. Refusing beats silently ignoring an expiry.
                default -> throw new CommandException(Replies.syntaxError());
            }
        }
        if (nx && xx) {
            throw new CommandException(Replies.syntaxError());
        }
        return new SetOptions(nx, xx, ttl, unit);
    }

    long expiresAt(long now) {
        if (ttl == null) {
            return Keyspace.NO_EXPIRY;
        }
        long amount = Expiry.parseInteger(ttl);
        if (amount <= 0) {
            throw new CommandException(Replies.invalidExpireTime("set"));
        }
        return Expiry.deadline(amount, ttlUnitMillis, now, "set");
    }

    boolean allows(boolean keyExists) {
        return keyExists ? !onlyIfMissing : !onlyIfPresent;
    }
}
