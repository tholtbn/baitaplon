package com.auction.server.network;

import com.auction.server.dispatch.CommandDispatcher;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Socket server TCP: mỗi client một luồng riêng. Giao thức: mỗi dòng một JSON, UTF-8
 * (xem docs/protocol.md).
 */
public class SocketServer {

    private static final Logger log = LoggerFactory.getLogger(SocketServer.class);

    private final int requestedPort;
    private final SessionRegistry registry;
    private final CommandDispatcher dispatcher;
    private final AtomicInteger clientCounter = new AtomicInteger();
    private final ExecutorService clientThreads = Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "client-" + clientCounter.incrementAndGet());
        thread.setDaemon(true);
        return thread;
    });

    private volatile ServerSocket serverSocket;
    private Thread acceptThread;

    public SocketServer(int port, SessionRegistry registry, CommandDispatcher dispatcher) {
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("Invalid port: " + port);
        }
        this.requestedPort = port;
        this.registry = registry;
        this.dispatcher = dispatcher;
    }

    /** Mở cổng (cổng 0 = hệ điều hành tự chọn) rồi nhận kết nối trên một luồng nền. */
    public synchronized void start() throws IOException {
        if (serverSocket != null) {
            return;
        }
        serverSocket = new ServerSocket(requestedPort);
        acceptThread = new Thread(this::acceptLoop, "socket-accept");
        acceptThread.start();
        log.info("Listening on port {}", getPort());
    }

    private void acceptLoop() {
        while (!serverSocket.isClosed()) {
            try {
                Socket socket = serverSocket.accept();
                socket.setTcpNoDelay(true);
                clientThreads.submit(new ClientSession(socket, registry, dispatcher));
            } catch (IOException e) {
                if (!serverSocket.isClosed()) {
                    log.warn("Accept failed: {}", e.getMessage());
                }
            }
        }
    }

    public int getPort() {
        ServerSocket current = serverSocket;
        return current == null ? requestedPort : current.getLocalPort();
    }

    /** Chờ tới khi server dừng (dùng cho ServerMain). */
    public void awaitStop() throws InterruptedException {
        Thread thread = acceptThread;
        if (thread != null) {
            thread.join();
        }
    }

    public synchronized void stop() {
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
            // đang dừng server
        }
        registry.allSessions().forEach(ClientSession::close);
        clientThreads.shutdownNow();
        try {
            clientThreads.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
