package io.github.elvishan2008.redis.command;

import io.github.elvishan2008.redis.protocol.RespValue;
import io.github.elvishan2008.redis.store.Key;
import io.github.elvishan2008.redis.store.Keyspace;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Commands that read or change when a key expires. */
final class ExpiryCommands {

    private final Keyspace keyspace;

    private ExpiryCommands(Keyspace keyspace) {
        this.keyspace = keyspace;
    }

    static void register(CommandDispatcher dispatcher, Keyspace keyspace) {
        ExpiryCommands commands = new ExpiryCommands(keyspace);
        dispatcher.register("EXPIRE", commands::expire);
        dispatcher.register("TTL", commands::ttl);
        dispatcher.register("PTTL", commands::pttl);
        dispatcher.register("PERSIST", commands::persist);
    }

    /** Unlike SET, zero and negative times are fine here: they delete the key. */
    private RespValue expire(List<byte[]> args) {
        if (args.size() < 2) {
            return Replies.wrongArity("expire");
        }
        if (args.size() > 2) {
            return Replies.unsupportedOption(new String(args.get(2), StandardCharsets.UTF_8));
        }
        long seconds = Expiry.parseInteger(args.get(1));
        long expiresAt = Expiry.deadline(seconds, Expiry.SECONDS, keyspace.now(), "expire");
        return flag(keyspace.expireAt(new Key(args.getFirst()), expiresAt));
    }

    /** Rounds to the nearest second like Redis, so a key with 400 ms left already answers 0. */
    private RespValue ttl(List<byte[]> args) {
        if (args.size() != 1) {
            return Replies.wrongArity("ttl");
        }
        long millis = keyspace.timeToLive(new Key(args.getFirst()));
        return new RespValue.IntegerReply(millis < 0 ? millis : (millis + 500) / 1000);
    }

    private RespValue pttl(List<byte[]> args) {
        if (args.size() != 1) {
            return Replies.wrongArity("pttl");
        }
        return new RespValue.IntegerReply(keyspace.timeToLive(new Key(args.getFirst())));
    }

    private RespValue persist(List<byte[]> args) {
        if (args.size() != 1) {
            return Replies.wrongArity("persist");
        }
        return flag(keyspace.persist(new Key(args.getFirst())));
    }

    private static RespValue flag(boolean value) {
        return new RespValue.IntegerReply(value ? 1 : 0);
    }
}
