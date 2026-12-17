package com.auction.server.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClientSessionTest {

    private final SessionRegistry registry = new SessionRegistry();
    private Socket client;
    private ClientSession session;

    @BeforeEach
    void connect() throws Exception {
        try (ServerSocket listener = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            client = new Socket(listener.getInetAddress(), listener.getLocalPort());
            session = new ClientSession(listener.accept(), registry, null);
        }
        Thread thread = new Thread(session, "test-session");
        thread.setDaemon(true);
        thread.start();
    }

    @AfterEach
    void disconnect() throws Exception {
        session.close();
        client.close();
    }

    @Test
    void linesArriveInTheOrderTheyWereSent() throws Exception {
        for (int i = 0; i < 500; i++) {
            session.sendLine("line-" + i);
        }
        client.setSoTimeout(5000);
        BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream()));
        for (int i = 0; i < 500; i++) {
            assertEquals("line-" + i, in.readLine());
        }
    }

    /** Client không đọc socket: người gửi không được bị chặn, và client đó cuối cùng bị ngắt. */
    @Test
    void clientThatNeverReadsDoesNotBlockTheSender() {
        registry.subscribe("a1", session);
        String line = "x".repeat(2000);

        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            while (!session.isClosed()) {
                session.sendLine(line);
            }
        });

        assertTrue(registry.subscribersOf("a1").isEmpty());
    }
}
