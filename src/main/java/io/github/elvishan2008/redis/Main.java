package io.github.elvishan2008.redis;

import io.github.elvishan2008.redis.command.CommandDispatcher;
import io.github.elvishan2008.redis.server.RedisServer;
import java.io.IOException;

public final class Main {

    /** 6380 rather than 6379, so it does not collide with a real Redis running on the same machine. */
    static final int DEFAULT_PORT = 6380;

    private Main() {
    }

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_PORT;
        RedisServer server = new RedisServer(port, new CommandDispatcher());
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                server.close();
            } catch (IOException e) {
                System.err.println("shutdown failed: " + e.getMessage());
            }
        }));
        server.start();
        System.out.println("redis-from-scratch listening on port " + server.port());
    }
}
