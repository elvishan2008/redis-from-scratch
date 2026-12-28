package io.github.elvishan2008.redis.server;

import io.github.elvishan2008.redis.command.ActiveExpiry;
import io.github.elvishan2008.redis.command.CommandDispatcher;
import io.github.elvishan2008.redis.protocol.RespProtocolException;
import io.github.elvishan2008.redis.protocol.RespReader;
import io.github.elvishan2008.redis.protocol.RespValue;
import io.github.elvishan2008.redis.protocol.RespWriter;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Blocking TCP server: one virtual thread per client connection.
 *
 * <p>Day 1 starts with the simplest model that works. A single-threaded event loop,
 * which is how Redis itself runs commands, comes later as a comparison.
 */
public final class RedisServer implements AutoCloseable {

    private static final System.Logger LOG = System.getLogger(RedisServer.class.getName());

    private final ServerSocket serverSocket;
    private final CommandDispatcher dispatcher;
    private final ActiveExpiry activeExpiry;
    private final ScheduledExecutorService expiryTimer = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("redis-expiry").daemon().factory());
    private final ExecutorService connections = Executors.newVirtualThreadPerTaskExecutor();
    private final Set<Socket> clients = ConcurrentHashMap.newKeySet();
    private volatile boolean running;

    public RedisServer(int port, CommandDispatcher dispatcher) throws IOException {
        this.dispatcher = dispatcher;
        this.activeExpiry = new ActiveExpiry(dispatcher);
        this.serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress(port));
    }

    /** The bound port; useful when constructed with port 0. */
    public int port() {
        return serverSocket.getLocalPort();
    }

    public void start() {
        running = true;
        Thread.ofPlatform().name("redis-accept").start(this::acceptLoop);
        long interval = ActiveExpiry.INTERVAL.toMillis();
        expiryTimer.scheduleAtFixedRate(this::removeExpiredKeys, interval, interval, TimeUnit.MILLISECONDS);
    }

    /** Logs failures here: the timer silently drops a task that throws, and expired keys would pile up. */
    private void removeExpiredKeys() {
        try {
            activeExpiry.runCycle();
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.ERROR, "active expiry failed", e);
        }
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                clients.add(socket);
                connections.submit(() -> serve(socket));
            } catch (IOException e) {
                if (running) {
                    LOG.log(System.Logger.Level.ERROR, "accept failed", e);
                }
            }
        }
    }

    private void serve(Socket socket) {
        try (socket) {
            socket.setTcpNoDelay(true);
            RespReader reader = new RespReader(new BufferedInputStream(socket.getInputStream()));
            RespWriter writer = new RespWriter(new BufferedOutputStream(socket.getOutputStream()));
            try {
                RespValue request;
                while ((request = reader.read()) != null) {
                    RespValue reply = dispatcher.dispatch(request);
                    if (reply != null) {
                        writer.write(reply);
                        writer.flush();
                    }
                }
            } catch (RespProtocolException e) {
                // Like Redis: report the protocol error, then drop the connection.
                writer.write(new RespValue.ErrorReply("ERR Protocol error: " + e.getMessage()));
                writer.flush();
            }
        } catch (IOException e) {
            if (running) {
                LOG.log(System.Logger.Level.DEBUG, "client connection closed: " + e.getMessage());
            }
        } finally {
            clients.remove(socket);
        }
    }

    @Override
    public void close() throws IOException {
        running = false;
        expiryTimer.shutdownNow();
        serverSocket.close();
        for (Socket client : clients) {
            try {
                client.close();
            } catch (IOException e) {
                LOG.log(System.Logger.Level.WARNING, "failed to close client socket", e);
            }
        }
        connections.shutdownNow();
    }
}
