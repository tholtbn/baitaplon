package com.auction.server;

import com.auction.application.concurrency.AuctionLockRegistry;
import com.auction.application.event.InMemoryEventBus;
import com.auction.application.factory.ItemFactory;
import com.auction.application.scheduler.AuctionLifecycleScheduler;
import com.auction.application.service.AuctionService;
import com.auction.application.service.AuthService;
import com.auction.application.service.AutoBidService;
import com.auction.application.service.BiddingService;
import com.auction.application.service.ItemService;
import com.auction.application.service.UserService;
import com.auction.infrastructure.config.AppConfig;
import com.auction.infrastructure.seed.DemoDataSeeder;
import com.auction.server.broadcast.EventBroadcaster;
import com.auction.server.dispatch.CommandDispatcher;
import com.auction.server.handler.AdminHandler;
import com.auction.server.handler.AuctionHandler;
import com.auction.server.handler.AuctionViews;
import com.auction.server.handler.AuthHandler;
import com.auction.server.handler.BidHandler;
import com.auction.server.handler.ItemHandler;
import com.auction.server.handler.SubscriptionHandler;
import com.auction.server.network.SessionRegistry;
import com.auction.server.network.SocketServer;
import java.io.IOException;
import java.time.Clock;

/**
 * Nối toàn bộ hệ thống phía server: infrastructure (AppConfig) → service của application →
 * handler → dispatcher → socket server; event bus → EventBroadcaster; scheduler đóng/mở phiên.
 *
 * <p>Mọi service dùng chung MỘT {@link AuctionLockRegistry} (khóa theo phiên, chống lost update)
 * và MỘT event bus (để mọi event đều tới broadcaster).
 */
public final class ServerBootstrap implements AutoCloseable {

    private final AppConfig config;
    private final AuctionLifecycleScheduler scheduler;
    private final SocketServer socketServer;
    private final CommandDispatcher dispatcher = new CommandDispatcher();

    private ServerBootstrap(AppConfig config, int port, Clock clock) {
        this.config = config;
        AuctionLockRegistry locks = new AuctionLockRegistry();
        InMemoryEventBus eventBus = new InMemoryEventBus();
        SessionRegistry sessions = new SessionRegistry();

        AuthService auth = new AuthService(
            config.users(),
            config.passwordHasher(),
            config.tokens(),
            config.blockList(),
            config.ids()
        );
        UserService users = new UserService(config.users(), config.blockList());
        ItemService items = new ItemService(config.items(), config.auctions(), locks);
        AuctionService auctions = new AuctionService(
            config.auctions(),
            config.items(),
            locks,
            eventBus,
            config.ids(),
            clock
        );
        AutoBidService autoBids = new AutoBidService(
            config.autoBids(),
            config.auctions(),
            locks,
            eventBus,
            clock
        );
        BiddingService bidding = new BiddingService(
            config.auctions(),
            autoBids,
            locks,
            eventBus,
            clock
        );
        this.scheduler = new AuctionLifecycleScheduler(config.auctions(), locks, eventBus, clock);

        eventBus.register(new EventBroadcaster(sessions, users::displayName));

        AuctionViews views = new AuctionViews(items, users);
        new AuthHandler(auth, users, autoBids, sessions, clock).registerTo(dispatcher);
        new AuctionHandler(auth, auctions, views).registerTo(dispatcher);
        new BidHandler(auth, bidding, autoBids).registerTo(dispatcher);
        new ItemHandler(auth, items, new ItemFactory(), config.ids()).registerTo(dispatcher);
        new AdminHandler(auth, users).registerTo(dispatcher);
        new SubscriptionHandler(auth, auctions, views, sessions).registerTo(dispatcher);

        this.socketServer = new SocketServer(port, sessions, dispatcher);
    }

    /**
     * Dựng và chạy server.
     *
     * @param port cổng lắng nghe (0 = để hệ điều hành chọn, dùng trong test)
     * @param seedDemoData nạp tài khoản/phiên demo nếu database còn trống
     * @param runScheduler bật luồng tự mở/đóng phiên mỗi giây (test có thể tắt để tự điều khiển)
     */
    public static ServerBootstrap start(
        AppConfig config,
        int port,
        Clock clock,
        boolean seedDemoData,
        boolean runScheduler
    ) throws IOException {
        if (seedDemoData) {
            DemoDataSeeder seeder = new DemoDataSeeder(
                config.users(),
                config.items(),
                config.auctions(),
                config.passwordHasher(),
                config.ids(),
                clock
            );
            seeder.seedIfEmpty();
            seeder.ensureAdmin(); // database cũ (đã có người đăng ký) vẫn có tài khoản admin
        }
        ServerBootstrap server = new ServerBootstrap(config, port, clock);
        if (runScheduler) {
            server.scheduler.start();
        }
        server.socketServer.start();
        return server;
    }

    public int port() {
        return socketServer.getPort();
    }

    public AppConfig config() {
        return config;
    }

    public CommandDispatcher dispatcher() {
        return dispatcher;
    }

    /** Chạy một vòng mở/đóng phiên ngay lập tức (test dùng thay cho chờ scheduler). */
    public void processAuctionsNow() {
        scheduler.processAuctions();
    }

    public void awaitStop() throws InterruptedException {
        socketServer.awaitStop();
    }

    @Override
    public void close() {
        scheduler.close();
        socketServer.stop();
    }
}
