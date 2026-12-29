package io.github.elvishan2008.redis.command;

import io.github.elvishan2008.redis.protocol.RespValue;
import io.github.elvishan2008.redis.store.ExpirySample;
import io.github.elvishan2008.redis.store.Keyspace;
import java.nio.charset.StandardCharsets;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Turns a request (an array of bulk strings) into a reply by looking up the command by name.
 *
 * <p>Every connection has its own thread, but commands run one at a time, as they do in Redis. That
 * makes each command atomic, including those that touch several keys.
 *
 * <p>The clock is read once per command. Otherwise a key could expire between the two lookups of
 * {@code EXISTS k k}, and the reply would be 1.
 */
public final class CommandDispatcher {

    private final Map<String, Command> commands = new HashMap<>();

    /** A lock rather than {@code synchronized}, which pins virtual threads to their carrier on Java 21. */
    private final ReentrantLock turn = new ReentrantLock();

    private final Keyspace keyspace = new Keyspace();
    private final InstantSource clock;

    public CommandDispatcher() {
        this(InstantSource.system());
    }

    public CommandDispatcher(InstantSource clock) {
        this.clock = clock;
        register("PING", args -> switch (args.size()) {
            case 0 -> RespValue.SimpleString.PONG;
            case 1 -> new RespValue.BulkString(args.getFirst());
            default -> Replies.wrongArity("ping");
        });
        register("ECHO", args -> args.size() == 1
                ? new RespValue.BulkString(args.getFirst())
                : Replies.wrongArity("echo"));
        // redis-cli sends "COMMAND DOCS" on connect to power its hints. An empty answer is enough.
        register("COMMAND", args -> RespValue.Array.EMPTY);
        KeyspaceCommands.register(this, keyspace);
        StringCommands.register(this, keyspace);
        ExpiryCommands.register(this, keyspace);
    }

    public void register(String name, Command command) {
        commands.put(name.toUpperCase(Locale.ROOT), command);
    }

    /** Returns the reply, or {@code null} when the request asks for none (an empty inline line). */
    public RespValue dispatch(RespValue request) {
        if (!(request instanceof RespValue.Array array) || array.isNil()) {
            return new RespValue.ErrorReply("ERR Protocol error: expected an array of bulk strings");
        }
        if (array.elements().isEmpty()) {
            return null;
        }
        List<byte[]> words = new ArrayList<>(array.elements().size());
        for (RespValue element : array.elements()) {
            if (!(element instanceof RespValue.BulkString bulk) || bulk.isNil()) {
                return new RespValue.ErrorReply("ERR Protocol error: expected an array of bulk strings");
            }
            words.add(bulk.bytes());
        }
        String name = new String(words.getFirst(), StandardCharsets.UTF_8);
        List<byte[]> args = words.subList(1, words.size());
        Command command = commands.get(name.toUpperCase(Locale.ROOT));
        if (command == null) {
            return unknownCommand(name, args);
        }
        turn.lock();
        try {
            keyspace.advanceTo(clock.millis());
            return command.execute(args);
        } catch (CommandException e) {
            return e.reply();
        } finally {
            turn.unlock();
        }
    }

    /** Removes the expired ones among a few random keys. Takes a turn, as a command does. */
    ExpirySample removeExpiredSample(int limit) {
        turn.lock();
        try {
            keyspace.advanceTo(clock.millis());
            return keyspace.removeExpiredSample(limit);
        } finally {
            turn.unlock();
        }
    }

    /** Keys held in memory, including expired ones that have not been removed yet. */
    public int keysInMemory() {
        turn.lock();
        try {
            return keyspace.size();
        } finally {
            turn.unlock();
        }
    }

    private static RespValue unknownCommand(String name, List<byte[]> args) {
        StringBuilder message = new StringBuilder("ERR unknown command '")
                .append(name)
                .append("', with args beginning with: ");
        for (byte[] arg : args) {
            message.append('\'').append(new String(arg, StandardCharsets.UTF_8)).append("' ");
        }
        return new RespValue.ErrorReply(message.toString());
    }
}
