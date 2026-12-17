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
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Một kết nối client. Chạy trên luồng riêng: đọc từng dòng JSON, giải mã thành {@link Request},
 * giao cho {@link CommandDispatcher}, rồi gửi {@link Response} về.
 *
 * <p>Mọi dòng gửi đi (Response lẫn event realtime) chỉ được xếp vào {@link #outbox}; một luồng ghi
 * riêng của kết nối lấy ra và ghi socket. Nhờ vậy luồng đang xử lý đặt giá không bao giờ phải chờ
 * một client mạng chậm hoặc bị treo. Client đọc quá chậm làm đầy hàng đợi thì bị ngắt kết nối.
 */
public class ClientSession implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(ClientSession.class);

    /** Số dòng chờ gửi tối đa của một client trước khi bị coi là treo. */
    static final int MAX_PENDING_LINES = 10_000;

    private final Socket socket;
    private final SessionRegistry registry;
    private final CommandDispatcher dispatcher;
    private final Set<String> subscribedAuctions = ConcurrentHashMap.newKeySet();

    private final BlockingQueue<String> outbox = new LinkedBlockingQueue<>(MAX_PENDING_LINES);
    private final AtomicBoolean closed = new AtomicBoolean();

    private volatile Thread writerThread;
    private volatile String userId;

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
            startWriter();
            BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)
            );
            String line;
            while (!closed.get() && (line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    send(handleLine(line));
                }
            }
        } catch (SocketTimeoutException e) {
            log.info("Closing idle connection {}", remoteAddress());
        } catch (IOException e) {
            if (!closed.get()) {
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

    /**
     * Xếp một dòng JSON đã mã hóa sẵn vào hàng đợi gửi (broadcaster mã hóa một lần cho mọi người
     * nhận). Trả về ngay, không chờ mạng. Thứ tự gửi đúng bằng thứ tự gọi.
     */
    public void sendLine(String line) {
        if (closed.get()) {
            return;
        }
        if (!outbox.offer(line)) {
            log.warn("Client {} reads too slowly, closing connection", remoteAddress());
            close();
        }
    }

    private void startWriter() throws IOException {
        BufferedWriter writer = new BufferedWriter(
            new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8)
        );
        Thread thread = new Thread(
            () -> writeLoop(writer),
            Thread.currentThread().getName() + "-writer"
        );
        thread.setDaemon(true);
        writerThread = thread;
        thread.start();
    }

    private void writeLoop(BufferedWriter writer) {
        try {
            while (!closed.get()) {
                writer.write(outbox.take());
                writer.write('\n');
                if (outbox.isEmpty()) {
                    writer.flush(); // gộp nhiều dòng liên tiếp vào một lần gửi
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // close() yêu cầu dừng
        } catch (IOException e) {
            log.debug("Cannot write to {}: {}", remoteAddress(), e.getMessage());
            close();
        }
    }

    /** Đóng kết nối, gọi nhiều lần hay từ nhiều luồng đều an toàn. */
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        registry.unregister(this);
        Thread writer = writerThread;
        if (writer != null) {
            writer.interrupt(); // đang chờ outbox.take()
        }
        try {
            socket.close();
        } catch (IOException ignored) {
            // đang đóng kết nối, không còn gì để làm
        }
    }

    public boolean isClosed() {
        return closed.get();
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
