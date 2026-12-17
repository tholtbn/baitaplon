package com.auction.server.support;

import com.auction.contract.protocol.EventType;
import com.auction.contract.protocol.MessageCodec;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.protocol.Request;
import com.auction.contract.protocol.Response;
import com.auction.contract.protocol.ServerEvent;
import com.auction.contract.protocol.ServerMessage;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Client thử nghiệm nói đúng giao thức như client JavaFX ({@code ServerConnection}): gửi Request
 * qua MessageCodec, ghép Response theo requestId, gom ServerEvent vào hàng đợi.
 */
public final class TestClient implements AutoCloseable {

    private final Socket socket;
    private final BufferedWriter out;
    private final Map<String, BlockingQueue<Response>> responses = new ConcurrentHashMap<>();
    private final BlockingQueue<ServerEvent> events = new LinkedBlockingQueue<>();
    private volatile String token;

    public TestClient(int port) throws IOException {
        socket = new Socket("127.0.0.1", port);
        out = new BufferedWriter(
            new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8)
        );
        Thread reader = new Thread(this::readLoop, "test-client-reader");
        reader.setDaemon(true);
        reader.start();
    }

    private void readLoop() {
        try (
            BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)
            )
        ) {
            String line;
            while ((line = in.readLine()) != null) {
                ServerMessage message = MessageCodec.decodeServerMessage(line);
                if (message instanceof Response r) {
                    responses
                        .computeIfAbsent(r.requestId(), k -> new LinkedBlockingQueue<>())
                        .add(r);
                } else if (message instanceof ServerEvent e) {
                    events.add(e);
                }
            }
        } catch (IOException ignored) {
            // socket đóng
        }
    }

    public void setToken(String token) {
        this.token = token;
    }

    /** Gửi lệnh (kèm token hiện có) và chờ Response tương ứng. */
    public Response call(MessageType type, Object payload) throws Exception {
        Request request = Request.of(type, token, payload);
        sendRaw(MessageCodec.encode(request));
        return awaitResponse(request.requestId());
    }

    public Response awaitResponse(String requestId) throws InterruptedException {
        Response response = responses
            .computeIfAbsent(requestId, k -> new LinkedBlockingQueue<>())
            .poll(5, TimeUnit.SECONDS);
        if (response == null) {
            throw new AssertionError("No response for request " + requestId);
        }
        return response;
    }

    public void sendRaw(String line) throws IOException {
        synchronized (out) {
            out.write(line);
            out.write('\n');
            out.flush();
        }
    }

    /** Chờ event loại {@code type} (bỏ qua event loại khác), tối đa 5 giây; null nếu không có. */
    public ServerEvent awaitEvent(EventType type) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            ServerEvent event = events.poll(50, TimeUnit.MILLISECONDS);
            if (event != null && event.eventType() == type) {
                return event;
            }
        }
        return null;
    }

    public ServerEvent pollEvent(long millis) throws InterruptedException {
        return events.poll(millis, TimeUnit.MILLISECONDS);
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
