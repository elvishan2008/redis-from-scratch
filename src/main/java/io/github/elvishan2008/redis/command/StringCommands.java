package io.github.elvishan2008.redis.command;

import io.github.elvishan2008.redis.protocol.RespReader;
import io.github.elvishan2008.redis.protocol.RespValue;
import io.github.elvishan2008.redis.store.Key;
import io.github.elvishan2008.redis.store.Keyspace;
import java.util.Arrays;
import java.util.List;

/**
 * Commands that read a value and store one made from it.
 *
 * <p>None of them locks anything. The dispatcher runs one command at a time, so nothing can change
 * the value between the read and the write. They keep the key's expiry, which SET drops.
 */
final class StringCommands {

    private final Keyspace keyspace;

    private StringCommands(Keyspace keyspace) {
        this.keyspace = keyspace;
    }

    static void register(CommandDispatcher dispatcher, Keyspace keyspace) {
        StringCommands commands = new StringCommands(keyspace);
        dispatcher.register("INCR", commands::incr);
        dispatcher.register("DECR", commands::decr);
        dispatcher.register("INCRBY", commands::incrBy);
        dispatcher.register("DECRBY", commands::decrBy);
        dispatcher.register("APPEND", commands::append);
        dispatcher.register("STRLEN", commands::strlen);
    }

    private RespValue incr(List<byte[]> args) {
        return args.size() == 1 ? add(args.getFirst(), 1) : Replies.wrongArity("incr");
    }

    private RespValue decr(List<byte[]> args) {
        return args.size() == 1 ? add(args.getFirst(), -1) : Replies.wrongArity("decr");
    }

    private RespValue incrBy(List<byte[]> args) {
        if (args.size() != 2) {
            return Replies.wrongArity("incrby");
        }
        return add(args.getFirst(), Integers.parse(args.get(1)));
    }

    private RespValue decrBy(List<byte[]> args) {
        if (args.size() != 2) {
            return Replies.wrongArity("decrby");
        }
        long amount = Integers.parse(args.get(1));
        if (amount == Long.MIN_VALUE) {
            // Negating it gives Long.MIN_VALUE again, and the key would move the wrong way.
            return Replies.decrementOverflow();
        }
        return add(args.getFirst(), -amount);
    }

    private RespValue add(byte[] name, long amount) {
        Key key = new Key(name);
        byte[] stored = keyspace.get(key);
        long sum;
        try {
            sum = Math.addExact(stored == null ? 0 : Integers.parse(stored), amount);
        } catch (ArithmeticException e) {
            return Replies.incrementOverflow();
        }
        keyspace.update(key, Integers.format(sum));
        return new RespValue.IntegerReply(sum);
    }

    /** Creates the key when it is missing, even to append nothing. */
    private RespValue append(List<byte[]> args) {
        if (args.size() != 2) {
            return Replies.wrongArity("append");
        }
        Key key = new Key(args.getFirst());
        byte[] stored = keyspace.get(key);
        byte[] value = stored == null ? args.get(1) : join(stored, args.get(1), RespReader.MAX_BULK_LENGTH);
        keyspace.update(key, value);
        return new RespValue.IntegerReply(value.length);
    }

    /** Always a new array: a GET reply may still be writing the old one to its socket. */
    static byte[] join(byte[] head, byte[] tail, int maxLength) {
        if ((long) head.length + tail.length > maxLength) {
            throw new CommandException(Replies.stringTooLong());
        }
        byte[] joined = Arrays.copyOf(head, head.length + tail.length);
        System.arraycopy(tail, 0, joined, head.length, tail.length);
        return joined;
    }

    private RespValue strlen(List<byte[]> args) {
        if (args.size() != 1) {
            return Replies.wrongArity("strlen");
        }
        byte[] stored = keyspace.get(new Key(args.getFirst()));
        return new RespValue.IntegerReply(stored == null ? 0 : stored.length);
    }
}
