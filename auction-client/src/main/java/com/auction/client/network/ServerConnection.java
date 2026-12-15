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
import java.util.function.Consumer;

public final class ServerConnection {
    private static final ServerConnection INSTANCE = new ServerConnection();

    private final Map<String, CompletableFuture<Response>> pending = new ConcurrentHashMap<>();
    private final Map<EventType, List<Consumer<ServerEvent>>> listeners = new ConcurrentHashMap<>();
    private final List<ConnectionListener> connectionListeners = new CopyOnWriteArrayList<>();
    private final Object writeLock = new Object();

    private volatile Socket socket;
    private volatile BufferedWriter out;
    private volatile boolean connected;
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

    public synchronized void connect(String host, int port) throws IOException {
        if (connected && socket != null && !socket.isClosed()) {
            return;
        }
        this.lastHost = host;
        this.lastPort = port;

        Socket s = new Socket(host, port);
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));

        this.socket = s;
        this.out = writer;
        this.connected = true;

        Thread reader = new Thread(() -> readLoop(s), "server-reader");
        reader.setDaemon(true);
        reader.start();

        startPingTask();
        connectionListeners.forEach(l -> FxThread.run(l::onReconnected));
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

        try {
            writeLine(MessageCodec.encode(req));
        } catch (IOException e) {
            pending.remove(req.requestId());
            handleDisconnect("Không thể gửi dữ liệu tới máy chủ");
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
            if (this.socket == activeSocket) {
                handleDisconnect("Mất kết nối với máy chủ");
            }
        }
    }

    private void startPingTask() {
        stopPingTask();
        pingScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "server-ping");
            t.setDaemon(true);
            return t;
        });
        pingScheduler.scheduleAtFixedRate(() -> {
            if (isConnected()) {
                call(MessageType.PING, null, PongResponse.class)
                        .thenAccept(pong -> {
                            if (pong != null) {
                                SessionContext.updateServerTime(pong.serverTime());
                            }
                        });
            }
        }, 0, Protocol.PING_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    private void stopPingTask() {
        if (pingScheduler != null) {
            pingScheduler.shutdownNow();
            pingScheduler = null;
        }
    }

    private synchronized void handleDisconnect(String reason) {
        if (!connected) {
            return;
        }
        connected = false;
        stopPingTask();
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {}

        pending.values().forEach(f -> f.completeExceptionally(
                new ServerException(ErrorCode.INTERNAL, reason)));
        pending.clear();

        connectionListeners.forEach(l -> FxThread.run(() -> l.onDisconnected(reason)));
    }

    public synchronized void close() {
        handleDisconnect("Đã ngắt kết nối");
    }
}