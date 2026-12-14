package com.auction.server.network;

import com.auction.contract.protocol.MessageCodec;
import com.auction.contract.protocol.Protocol;
import com.auction.contract.protocol.ProtocolException;
import com.auction.contract.protocol.Request;
import com.auction.contract.protocol.Response;
import com.auction.contract.protocol.ServerMessage;
import com.auction.server.dispatch.CommandDispatcher;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Một kết nối client. Chạy trên luồng riêng: đọc từng dòng JSON, giải mã thành {@link Request},
 * giao cho {@link CommandDispatcher}, rồi gửi {@link Response} về. Event realtime do luồng khác gửi
 * qua {@link #send}, nên mọi thao tác ghi socket đều {@code synchronized}.
 */
public class ClientSession implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(ClientSession.class);

    private final Socket socket;
    private final SessionRegistry registry;
    private final CommandDispatcher dispatcher;
    private final Set<String> subscribedAuctions = ConcurrentHashMap.newKeySet();

    private BufferedWriter writer;
    private volatile String userId;
    private volatile boolean closed;

    public ClientSession(Socket socket, SessionRegistry registry, CommandDispatcher dispatcher) {
        this.socket = socket;
        this.registry = registry;
        this.dispatcher = dispatcher;
    }

    @Override
    public void run() {
        registry.register(this);
        try {
            socket.setSoTimeout(Protocol.IDLE_TIMEOUT_SECONDS * 1000);
            synchronized (this) {
                writer = new BufferedWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8)
                );
            }
            BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)
            );
            String line;
            while (!closed && (line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    send(handleLine(line));
                }
            }
        } catch (SocketTimeoutException e) {
            log.info("Closing idle connection {}", remoteAddress());
        } catch (IOException e) {
            if (!closed) {
                log.debug("Connection {} lost: {}", remoteAddress(), e.getMessage());
            }
        } finally {
            close();
        }
    }

    /** Xử lý một dòng client gửi lên và trả về Response (không bao giờ ném exception). */
    Response handleLine(String line) {
        Request request;
        try {
            request = MessageCodec.decodeRequest(line);
        } catch (ProtocolException e) {
            // JSON hỏng nên không đọc được requestId: gửi requestId rỗng (docs/protocol.md mục 3),
            // không gửi null, vì Jackson bỏ trường null và client sẽ không nhận ra đây là Response.
            String requestId = e.requestId() == null ? "" : e.requestId();
            return Response.error(requestId, e.code(), e.getMessage());
        }
        return dispatcher.dispatch(request, this);
    }

    /** Gửi một Response hoặc ServerEvent. Thread-safe. */
    public void send(ServerMessage message) {
        sendLine(MessageCodec.encode(message));
    }

    /** Gửi một dòng JSON đã mã hóa sẵn (broadcaster mã hóa một lần cho mọi người nhận). */
    public synchronized void sendLine(String line) {
        if (closed || writer == null) {
            return;
        }
        try {
            writer.write(line);
            writer.write('\n');
            writer.flush();
        } catch (IOException e) {
            log.debug("Cannot write to {}: {}", remoteAddress(), e.getMessage());
            close();
        }
    }

    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        registry.unregister(this);
        try {
            socket.close();
        } catch (IOException ignored) {
            // đang đóng kết nối, không còn gì để làm
        }
    }

    public boolean isClosed() {
        return closed;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    void markSubscribed(String auctionId) {
        subscribedAuctions.add(auctionId);
    }

    void markUnsubscribed(String auctionId) {
        subscribedAuctions.remove(auctionId);
    }

    public Set<String> subscribedAuctions() {
        return Set.copyOf(subscribedAuctions);
    }

    private String remoteAddress() {
        return String.valueOf(socket.getRemoteSocketAddress());
    }
}
