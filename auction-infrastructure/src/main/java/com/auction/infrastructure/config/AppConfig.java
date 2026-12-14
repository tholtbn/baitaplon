package com.auction.infrastructure.config;

import com.auction.application.port.AuctionRepository;
import com.auction.application.port.AutoBidRepository;
import com.auction.application.port.BlockListRepository;
import com.auction.application.port.IdGenerator;
import com.auction.application.port.ItemRepository;
import com.auction.application.port.PasswordHasher;
import com.auction.application.port.TokenService;
import com.auction.application.port.UserRepository;
import com.auction.infrastructure.persistence.DataSourceProvider;
import com.auction.infrastructure.persistence.SchemaInitializer;
import com.auction.infrastructure.repository.JdbcAuctionRepository;
import com.auction.infrastructure.repository.JdbcAutoBidRepository;
import com.auction.infrastructure.repository.JdbcBlockListRepository;
import com.auction.infrastructure.repository.JdbcItemRepository;
import com.auction.infrastructure.repository.JdbcUserRepository;
import com.auction.infrastructure.security.BCryptPasswordHasher;
import com.auction.infrastructure.security.InMemoryTokenService;
import com.auction.infrastructure.security.UuidGenerator;

/**
 * Nơi duy nhất tạo các cài đặt của port (Singleton cho cấu hình mặc định). Tầng trên chỉ thấy
 * interface của {@code application.port}, không thấy lớp JDBC cụ thể.
 *
 * <p>Test tạo instance riêng bằng {@link #AppConfig(DataSourceProvider)} với database trong bộ nhớ.
 */
public final class AppConfig {

    private static volatile AppConfig instance;

    private final DataSourceProvider dataSource;
    private final JdbcUserRepository userRepository;
    private final ItemRepository itemRepository;
    private final AuctionRepository auctionRepository;
    private final AutoBidRepository autoBidRepository;
    private final BlockListRepository blockListRepository;
    private final PasswordHasher passwordHasher = new BCryptPasswordHasher();
    private final TokenService tokenService = new InMemoryTokenService();
    private final IdGenerator idGenerator = new UuidGenerator();

    public AppConfig(DataSourceProvider dataSource) {
        this.dataSource = dataSource;
        new SchemaInitializer(dataSource).initialize();
        this.userRepository = new JdbcUserRepository(dataSource);
        this.itemRepository = new JdbcItemRepository(dataSource);
        this.auctionRepository = new JdbcAuctionRepository(dataSource);
        this.autoBidRepository = new JdbcAutoBidRepository(dataSource);
        this.blockListRepository = new JdbcBlockListRepository(dataSource);
    }

    public static AppConfig getInstance() {
        if (instance == null) {
            synchronized (AppConfig.class) {
                if (instance == null) {
                    instance = new AppConfig(DataSourceProvider.getInstance());
                }
            }
        }
        return instance;
    }

    public DataSourceProvider dataSource() {
        return dataSource;
    }

    public UserRepository users() {
        return userRepository;
    }

    public ItemRepository items() {
        return itemRepository;
    }

    public AuctionRepository auctions() {
        return auctionRepository;
    }

    public AutoBidRepository autoBids() {
        return autoBidRepository;
    }

    public BlockListRepository blockList() {
        return blockListRepository;
    }

    public PasswordHasher passwordHasher() {
        return passwordHasher;
    }

    public TokenService tokens() {
        return tokenService;
    }

    public IdGenerator ids() {
        return idGenerator;
    }

    /** Database chưa có người dùng nào (lần chạy đầu tiên). */
    public boolean isEmpty() {
        return userRepository.count() == 0;
    }
}
