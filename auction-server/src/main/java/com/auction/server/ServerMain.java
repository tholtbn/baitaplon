package com.auction.server;

import com.auction.contract.protocol.Protocol;
import com.auction.infrastructure.config.AppConfig;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Điểm chạy server.
 *
 * <pre>
 * mvn -pl auction-server -am install -DskipTests
 * mvn -pl auction-server exec:java                         (cổng 8080)
 * mvn -pl auction-server exec:java -Dexec.args="9090"       (cổng khác)
 * </pre>
 *
 * Database mặc định: H2 file {@code ~/.auction-system/auctiondb}; đổi bằng {@code -Dauction.db.url=...}.
 */
public final class ServerMain {

    private static final Logger log = LoggerFactory.getLogger(ServerMain.class);

    private ServerMain() {}

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : Protocol.DEFAULT_PORT;
        AppConfig config = AppConfig.getInstance();
        ServerBootstrap server = ServerBootstrap.start(config, port, Clock.systemUTC(), true, true);
        Runtime.getRuntime().addShutdownHook(new Thread(server::close, "shutdown"));

        log.info(
            "Auction server started on port {} (database: {})",
            server.port(),
            config.dataSource().describe()
        );
        log.info("Demo accounts: admin/admin123, seller1/123456, bidder1/123456, bidder2/123456");
        server.awaitStop();
    }
}
