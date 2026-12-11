package com.auction.server.network;

import com.auction.server.dispatch.CommandDispatcher;
import com.auction.server.error.ExceptionMapper;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SocketServer {
    private final int port;
    private final SessionRegistry sessionRegistry;
    private final CommandDispatcher dispatcher;
    private final ExceptionMapper exceptionMapper;
    private final ExecutorService threadPool;

    private volatile boolean running = false;
    private ServerSocket serverSocket;

    public SocketServer(int port, SessionRegistry sessionRegistry) {
        this(port, sessionRegistry, null, null);
    }

    public SocketServer(
            int port,
            SessionRegistry sessionRegistry,
            CommandDispatcher dispatcher,
            ExceptionMapper exceptionMapper
    ) {
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("Invalid port: " + port);
        }
        this.port = port;
        this.sessionRegistry = Objects.requireNonNull(sessionRegistry, "sessionRegistry");
        this.dispatcher = dispatcher;
        this.exceptionMapper = exceptionMapper;
        this.threadPool = Executors.newCachedThreadPool();
    }

    public synchronized void start() throws Exception {
        if (running) {
            return;
        }
        serverSocket = new ServerSocket(port);
        running = true;
        while (running) {
            try {
                Socket clientSocket = serverSocket.accept();
                ClientSession session = createSession(clientSocket);
                threadPool.submit(session);
            } catch (SocketException e) {
                if (!running) {
                    break;
                }
                throw e;
            }
        }
    }

    protected ClientSession createSession(Socket clientSocket) {
        return new ClientSession(clientSocket, sessionRegistry, dispatcher, exceptionMapper);
    }

    public int getBoundPort() {
        return serverSocket != null ? serverSocket.getLocalPort() : port;
    }

    public void stop() {
        running = false;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
        }
        threadPool.shutdownNow();
    }
}