package com.auction.client.network;

import com.auction.client.model.SessionContext;
import com.auction.client.util.FxThread;
import com.auction.contract.protocol.EventType;
import com.auction.contract.protocol.MessageCodec;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.protocol.Protocol;
import com.auction.contract.protocol.Request;
import com.auction.contract.protocol.Response;
import com.auction.contract.protocol.ServerEvent;
import com.auction.contract.protocol.ServerMessage;
import com.auction.contract.response.PongResponse;
import com.auction.contract.vocab.ErrorCode;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Kết nối duy nhất tới server (Singleton). Mất kết nối ngoài ý muốn thì tự thử kết nối lại trên luồng
 * nền, báo cho {@link ConnectionListener} khi mất và khi có lại.
 */
public final class ServerConnection {
    private static final int CONNECT_TIMEOUT_MILLIS = 5000;
    private static final int MAX_RETRY_DELAY_SECONDS = 5;

    private static final ServerConnection INSTANCE = new ServerConnection();

    private final Map<String, CompletableFuture<Response>> pending = new ConcurrentHashMap<>();
    private final Map<EventType, List<Consumer<ServerEvent>>> listeners = new ConcurrentHashMap<>();
    private final List<ConnectionListener> connectionListeners = new CopyOnWriteArrayList<>();
    private final Object writeLock = new Object();
    /** Chỉ một luồng được mở kết nối tại một thời điểm (nút Đăng nhập và luồng kết nối lại). */
    private final Object connectLock = new Object();
    private final AtomicBoolean reconnecting = new AtomicBoolean();

    private volatile Socket socket;
    private volatile BufferedWriter out;
    private volatile boolean connected;
    private volatile boolean closedByUser;
    // Địa chỉ server: mặc định máy này (localhost:8080). Để nhiều máy cùng vào một server, đặt biến
    // môi trường AUCTION_SERVER_HOST (và AUCTION_SERVER_PORT nếu khác 8080) trước khi mở client.
    private volatile String lastHost = configured("AUCTION_SERVER_HOST", "localhost");
    private volatile int lastPort = Integer.parseInt(
            configured("AUCTION_SERVER_PORT", String.valueOf(Protocol.DEFAULT_PORT)));
    private ScheduledExecutorService pingScheduler;

    private ServerConnection() {}

    public static ServerConnection getInstance() {
        return INSTANCE;
    }

    public void connect(String host, int port) throws IOException {
        synchronized (connectLock) {
            if (isConnected()) {
                return;
            }
            lastHost = host;
            lastPort = port;
            closedByUser = false;
            open();
        }
    }

    /** Mở socket ngoài khóa {@code this} để luồng giao diện không phải chờ mạng. */
    private void open() throws IOException {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(lastHost, lastPort), CONNECT_TIMEOUT_MILLIS);
            BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
            synchronized (this) {
                if (closedByUser) {
                    throw new IOException("Connection closed by user");
                }
                socket = s;
                out = writer;
                connected = true;
                startPingTask(s);
            }
        } catch (IOException e) {
            s.close();
            throw e;
        }
        startDaemon("server-reader", () -> readLoop(s));
    }

    private void startReconnecting() {
        if (reconnecting.compareAndSet(false, true)) {
            startDaemon("server-reconnect", this::reconnectLoop);
        }
    }

    /** Thử lại sau 1, 2, 3... rồi mỗi 5 giây, cho đến khi nối được hoặc người dùng đóng ứng dụng. */
    private void reconnectLoop() {
        try {
            for (int attempt = 1; !closedByUser && !isConnected(); attempt++) {
                TimeUnit.SECONDS.sleep(Math.min(attempt, MAX_RETRY_DELAY_SECONDS));
                tryReconnect();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            reconnecting.set(false);
        }
        if (isConnected()) {
            connectionListeners.forEach(l -> FxThread.run(l::onReconnected));
        } else if (!closedByUser) {
            startReconnecting(); // vừa nối được lại mất ngay
        }
    }

    private void tryReconnect() {
        synchronized (connectLock) {
            if (closedByUser || isConnected()) {
                return;
            }
            try {
                open();
            } catch (IOException e) {
                // Server chưa chạy lại: vòng lặp sẽ thử tiếp.
            }
        }
    }

    private static void startDaemon(String name, Runnable task) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }

    /** Đọc system property (vd. auction.server.host), rồi đến biến môi trường, cuối cùng là mặc định. */
    private static String configured(String envName, String defaultValue) {
        String property = System.getProperty(envName.toLowerCase().replace('_', '.'));
        if (property != null && !property.isBlank()) {
            return property.trim();
        }
        String env = System.getenv(envName);
        return env == null || env.isBlank() ? defaultValue : env.trim();
    }

    public void connectDefault() throws IOException {
        connect(lastHost, lastPort);
    }

    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed();
    }

    public <T> CompletableFuture<T> call(MessageType type, Object payload, Class<T> resultType) {
        if (!isConnected()) {
            return CompletableFuture.failedFuture(
                    new ServerException(ErrorCode.INTERNAL, "Chưa kết nối tới máy chủ"));
        }
        Request req = Request.of(type, SessionContext.token(), payload);
        CompletableFuture<Response> future = new CompletableFuture<>();
        pending.put(req.requestId(), future);
        Socket usedSocket = socket;

        try {
            writeLine(MessageCodec.encode(req));
        } catch (IOException e) {
            pending.remove(req.requestId());
            handleDisconnect(usedSocket, "Không thể gửi dữ liệu tới máy chủ");
            return CompletableFuture.failedFuture(
                    new ServerException(ErrorCode.INTERNAL, "Mất kết nối tới máy chủ"));
        }

        return future.orTimeout(10, TimeUnit.SECONDS)
                .whenComplete((res, ex) -> pending.remove(req.requestId()))
                .thenApply(res -> {
                    if (!res.success()) {
                        throw new ServerException(res.error(), res.message());
                    }
                    if (resultType == null || resultType == Void.class || res.payload() == null) {
                        return null;
                    }
                    return res.payloadAs(resultType);
                });
    }

    public Runnable on(EventType type, Consumer<ServerEvent> listener) {
        listeners.computeIfAbsent(type, k -> new CopyOnWriteArrayList<>()).add(listener);
        return () -> {
            List<Consumer<ServerEvent>> list = listeners.get(type);
            if (list != null) {
                list.remove(listener);
            }
        };
    }

    public Runnable addConnectionListener(ConnectionListener listener) {
        connectionListeners.add(listener);
        return () -> connectionListeners.remove(listener);
    }

    private void writeLine(String line) throws IOException {
        synchronized (writeLock) {
            if (out == null) {
                throw new IOException("Socket writer is null");
            }
            out.write(line);
            out.write('\n');
            out.flush();
        }
    }

    private void readLoop(Socket activeSocket) {
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(activeSocket.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                ServerMessage msg = MessageCodec.decodeServerMessage(line);
                if (msg instanceof Response r) {
                    CompletableFuture<Response> f = pending.remove(r.requestId());
                    if (f != null) {
                        f.complete(r);
                    }
                } else if (msg instanceof ServerEvent e) {
                    List<Consumer<ServerEvent>> subs = listeners.getOrDefault(e.eventType(), List.of());
                    for (Consumer<ServerEvent> sub : subs) {
                        FxThread.run(() -> sub.accept(e));
                    }
                }
            }
        } catch (Exception ignored) {
            // Sẽ xử lý ngắt kết nối ngay bên dưới
        } finally {
            handleDisconnect(activeSocket, "Mất kết nối với máy chủ");
        }
    }

    private void startPingTask(Socket activeSocket) {
        stopPingTask();
        pingScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "server-ping");
            t.setDaemon(true);
            return t;
        });
        pingScheduler.scheduleAtFixedRate(() -> {
            if (isConnected()) {
                call(MessageType.PING, null, PongResponse.class)
                        .whenComplete((pong, ex) -> {
                            if (pong != null) {
                                SessionContext.updateServerTime(pong.serverTime());
                            } else if (isTimeout(ex)) {
                                // Rút dây mạng hay server treo: socket không báo lỗi, chỉ im lặng.
                                handleDisconnect(activeSocket, "Máy chủ không phản hồi");
                            }
                        });
            }
        }, 0, Protocol.PING_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    private static boolean isTimeout(Throwable ex) {
        return ex instanceof TimeoutException || (ex != null && ex.getCause() instanceof TimeoutException);
    }

    private void stopPingTask() {
        if (pingScheduler != null) {
            pingScheduler.shutdownNow();
            pingScheduler = null;
        }
    }

    /** Bỏ qua nếu {@code failedSocket} là kết nối cũ, để không làm rớt kết nối mới. */
    private void handleDisconnect(Socket failedSocket, String reason) {
        synchronized (this) {
            if (!connected || socket != failedSocket) {
                return;
            }
            connected = false;
            stopPingTask();
            try {
                socket.close();
            } catch (IOException ignored) {
                // đang bỏ kết nối này, không còn gì để làm
            }
        }

        pending.values().forEach(f -> f.completeExceptionally(
                new ServerException(ErrorCode.INTERNAL, reason)));
        pending.clear();

        if (!closedByUser) {
            connectionListeners.forEach(l -> FxThread.run(() -> l.onDisconnected(reason)));
            startReconnecting();
        }
    }

    /** Người dùng đóng ứng dụng: ngắt hẳn, không tự kết nối lại. */
    public void close() {
        closedByUser = true;
        handleDisconnect(socket, "Đã ngắt kết nối");
    }
}
