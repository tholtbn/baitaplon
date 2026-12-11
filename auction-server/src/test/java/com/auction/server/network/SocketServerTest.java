package com.auction.server.network;

import com.auction.server.dispatch.CommandDispatcher;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class SocketServerTest {

    @Test
    void serverShouldStartOnEphemeralPortAndAcceptClientConnection() throws Exception {
        SessionRegistry registry = new SessionRegistry();
        SocketServer server = new SocketServer(0, registry);

        Thread serverThread = new Thread(() -> {
            try {
                server.start();
            } catch (Exception ignored) {
            }
        });
        serverThread.setDaemon(true);
        serverThread.start();

        int boundPort = waitForBoundPort(server);
        assertTrue(boundPort > 0, "SocketServer phải bind được cổng > 0");

        try (Socket client = new Socket("127.0.0.1", boundPort)) {
            client.setSoTimeout(3000);
            PrintWriter out = new PrintWriter(client.getOutputStream(), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream()));

            assertTrue(client.isConnected());
            out.println("{\"type\":\"PING\"}");
            String line = in.readLine();
            assertNotNull(line);
            assertTrue(line.contains("ERROR"));
        } finally {
            server.stop();
            serverThread.join(2000);
        }
    }

    @Test
    void serverShouldDispatchRegisteredCommandToSession() throws Exception {
        SessionRegistry registry = new SessionRegistry();
        CommandDispatcher dispatcher = new CommandDispatcher();
        dispatcher.register("PING", (reqJson, session) ->
                session.sendResponse("{\"status\":\"OK\",\"message\":\"PONG\"}"));

        SocketServer server = new SocketServer(0, registry, dispatcher, null);

        Thread serverThread = new Thread(() -> {
            try {
                server.start();
            } catch (Exception ignored) {
            }
        });
        serverThread.setDaemon(true);
        serverThread.start();

        int boundPort = waitForBoundPort(server);
        assertTrue(boundPort > 0);

        try (Socket client = new Socket("127.0.0.1", boundPort)) {
            client.setSoTimeout(3000);
            PrintWriter out = new PrintWriter(client.getOutputStream(), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream()));

            out.println("{\"type\":\"PING\"}");
            String line = in.readLine();
            assertEquals("{\"status\":\"OK\",\"message\":\"PONG\"}", line);
        } finally {
            server.stop();
            serverThread.join(2000);
        }
    }

    private static int waitForBoundPort(SocketServer server) throws InterruptedException {
        long deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(3);
        while (System.currentTimeMillis() < deadline) {
            int port = server.getBoundPort();
            if (port > 0) {
                return port;
            }
            Thread.sleep(20);
        }
        return -1;
    }
}
