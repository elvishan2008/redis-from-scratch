package io.github.elvishan2008.redis.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elvishan2008.redis.command.CommandDispatcher;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.InstantSource;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(10)
class RedisServerTest {

    private CommandDispatcher dispatcher;
    private RedisServer server;

    @BeforeEach
    void start() throws IOException {
        start(new CommandDispatcher());
    }

    private void start(CommandDispatcher dispatcher) throws IOException {
        this.dispatcher = dispatcher;
        server = new RedisServer(0, dispatcher);
        server.start();
    }

    @AfterEach
    void stop() throws IOException {
        server.close();
    }

    private Socket connect() throws IOException {
        Socket socket = new Socket("127.0.0.1", server.port());
        socket.setSoTimeout(5_000);
        return socket;
    }

    private static void send(Socket socket, String wire) throws IOException {
        socket.getOutputStream().write(wire.getBytes(StandardCharsets.UTF_8));
        socket.getOutputStream().flush();
    }

    private static String receive(Socket socket, int bytes) throws IOException {
        InputStream in = socket.getInputStream();
        return new String(in.readNBytes(bytes), StandardCharsets.UTF_8);
    }

    @Test
    void answersPingSentAsRespArray() throws IOException {
        try (Socket socket = connect()) {
            send(socket, "*1\r\n$4\r\nPING\r\n");
            assertEquals("+PONG\r\n", receive(socket, 7));
        }
    }

    @Test
    void answersInlineCommandsLikeNetcatWould() throws IOException {
        try (Socket socket = connect()) {
            send(socket, "ECHO hello\n");
            assertEquals("$5\r\nhello\r\n", receive(socket, 11));
        }
    }

    @Test
    void answersPipelinedCommandsInOrder() throws IOException {
        try (Socket socket = connect()) {
            send(socket, "*1\r\n$4\r\nPING\r\n*2\r\n$4\r\nECHO\r\n$1\r\nx\r\nPING\r\n");
            assertEquals("+PONG\r\n$1\r\nx\r\n+PONG\r\n", receive(socket, 7 + 7 + 7));
        }
    }

    @Test
    void servesClientsConcurrently() throws IOException {
        try (Socket first = connect(); Socket second = connect()) {
            send(second, "PING\r\n");
            assertEquals("+PONG\r\n", receive(second, 7));
            send(first, "PING\r\n");
            assertEquals("+PONG\r\n", receive(first, 7));
        }
    }

    @Test
    void clientsShareOneKeyspace() throws IOException {
        try (Socket first = connect(); Socket second = connect()) {
            send(first, "*3\r\n$3\r\nSET\r\n$1\r\nk\r\n$5\r\na\r\nb!\r\n");
            assertEquals("+OK\r\n", receive(first, 5));
            send(second, "GET k\r\nGET missing\r\nDEL k\r\n");
            assertEquals("$5\r\na\r\nb!\r\n$-1\r\n:1\r\n", receive(second, 11 + 5 + 4));
        }
    }

    @Test
    void anExpiredKeyLeavesMemoryWithoutBeingAskedFor() throws Exception {
        setThenWaitUntilItLeavesMemory();
    }

    @Test
    void activeExpiryGoesOnAfterACycleFails() throws Exception {
        server.close();
        AtomicInteger cycles = new AtomicInteger();
        InstantSource failsOnce = () -> {
            if (Thread.currentThread().getName().equals("redis-expiry") && cycles.getAndIncrement() == 0) {
                throw new IllegalStateException("clock failed on purpose");
            }
            return Instant.now();
        };
        start(new CommandDispatcher(failsOnce));
        setThenWaitUntilItLeavesMemory();
        assertTrue(cycles.get() > 1);
    }

    /** The class timeout fails the test if the key never leaves. */
    private void setThenWaitUntilItLeavesMemory() throws Exception {
        try (Socket socket = connect()) {
            send(socket, "SET k v PX 200\r\n");
            assertEquals("+OK\r\n", receive(socket, 5));
        }
        assertEquals(1, dispatcher.keysInMemory());
        while (dispatcher.keysInMemory() > 0) {
            Thread.sleep(10);
        }
    }

    @Test
    void reportsProtocolErrorThenClosesTheConnection() throws IOException {
        try (Socket socket = connect()) {
            send(socket, "$abc\r\n");
            String reply = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertEquals("-ERR Protocol error: invalid number 'abc'\r\n", reply);
        }
    }
}
