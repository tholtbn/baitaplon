package com.auction.server.support;

import com.auction.infrastructure.config.AppConfig;
import com.auction.infrastructure.persistence.DataSourceProvider;
import com.auction.server.ServerBootstrap;
import com.auction.server.dispatch.CommandDispatcher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Server thật trên cổng ngẫu nhiên, database trong bộ nhớ riêng cho mỗi test, đồng hồ điều khiển
 * được (để thử mở/đóng phiên và anti-sniping mà không phải chờ). Mặc định H2; có thể đổi database
 * qua system property {@code auction.test.jdbcUrlPattern} (%s = tên database).
 */
public final class TestServer implements AutoCloseable {

    public static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    public final MutableClock clock = new MutableClock(T0);
    public final DataSourceProvider db;
    public final AppConfig config;
    private ServerBootstrap server;

    public TestServer() throws Exception {
        this(newInMemoryDatabase(), false);
    }

    public TestServer(DataSourceProvider db, boolean seedDemoData) throws Exception {
        this.db = db;
        this.config = new AppConfig(db);
        this.server = ServerBootstrap.start(config, 0, clock, seedDemoData, false);
    }

    public static DataSourceProvider newInMemoryDatabase() {
        String pattern = System.getProperty(
            "auction.test.jdbcUrlPattern",
            "jdbc:h2:mem:%s;DB_CLOSE_DELAY=-1"
        );
        return new DataSourceProvider(
            String.format(pattern, "srv" + UUID.randomUUID().toString().replace("-", "")),
            "sa",
            ""
        );
    }

    public int port() {
        return server.port();
    }

    public CommandDispatcher dispatcher() {
        return server.dispatcher();
    }

    public TestClient connect() throws Exception {
        return new TestClient(port());
    }

    /** Một vòng của scheduler: mở phiên đến giờ, đóng phiên hết giờ. */
    public void tick() {
        server.processAuctionsNow();
    }

    @Override
    public void close() {
        server.close();
    }

    /** Đồng hồ đứng yên cho tới khi test chỉnh. */
    public static final class MutableClock extends Clock {

        private volatile Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        public void set(Instant instant) {
            now = instant;
        }

        public void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
