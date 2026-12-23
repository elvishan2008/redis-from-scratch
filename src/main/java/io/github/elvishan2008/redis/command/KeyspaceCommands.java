package io.github.elvishan2008.redis.command;

import io.github.elvishan2008.redis.protocol.RespValue;
import io.github.elvishan2008.redis.store.Key;
import io.github.elvishan2008.redis.store.Keyspace;
import java.util.List;

/** Commands that read or change the keyspace. */
final class KeyspaceCommands {

    private final Keyspace keyspace;

    private KeyspaceCommands(Keyspace keyspace) {
        this.keyspace = keyspace;
    }

    static void register(CommandDispatcher dispatcher, Keyspace keyspace) {
        KeyspaceCommands commands = new KeyspaceCommands(keyspace);
        dispatcher.register("SET", commands::set);
        dispatcher.register("GET", commands::get);
        dispatcher.register("DEL", commands::del);
        dispatcher.register("EXISTS", commands::exists);
    }

    private RespValue set(List<byte[]> args) {
        if (args.size() < 2) {
            return Replies.wrongArity("set");
        }
        if (args.size() > 2) {
            // EX, PX, NX and XX arrive on day 3. Refusing beats silently ignoring an expiry.
            return Replies.syntaxError();
        }
        keyspace.set(new Key(args.get(0)), args.get(1));
        return RespValue.SimpleString.OK;
    }

    private RespValue get(List<byte[]> args) {
        if (args.size() != 1) {
            return Replies.wrongArity("get");
        }
        byte[] value = keyspace.get(new Key(args.getFirst()));
        return value == null ? RespValue.BulkString.NIL : new RespValue.BulkString(value);
    }

    private RespValue del(List<byte[]> args) {
        if (args.isEmpty()) {
            return Replies.wrongArity("del");
        }
        return new RespValue.IntegerReply(
                args.stream().filter(name -> keyspace.delete(new Key(name))).count());
    }

    /** A key named twice counts twice, as in Redis. */
    private RespValue exists(List<byte[]> args) {
        if (args.isEmpty()) {
            return Replies.wrongArity("exists");
        }
        return new RespValue.IntegerReply(
                args.stream().filter(name -> keyspace.exists(new Key(name))).count());
    }
}
