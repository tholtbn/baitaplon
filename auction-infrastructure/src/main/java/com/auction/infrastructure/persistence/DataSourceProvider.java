package com.auction.infrastructure.persistence;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Cấp kết nối JDBC (Singleton cho cấu hình mặc định).
 *
 * <p>URL lấy theo thứ tự: system property {@code auction.db.url}, biến môi trường
 * {@code AUCTION_DB_URL}, mặc định H2 dạng file {@value #DEFAULT_URL}. Ký hiệu {@code ~} là thư mục
 * người dùng (Windows: {@code C:\Users\<tên>}), nên chạy server từ IntelliJ hay từ lệnh mvn ở thư
 * mục nào cũng dùng CHUNG một database và tài khoản đã đăng ký không bị "mất" khi khởi động lại.
 * Test tạo instance riêng bằng constructor public với database trong bộ nhớ.
 */
public final class DataSourceProvider {

    public static final String DEFAULT_URL = "jdbc:h2:~/.auction-system/auctiondb;DB_CLOSE_DELAY=-1";

    private static volatile DataSourceProvider instance;

    private final String url;
    private final String user;
    private final String password;

    public DataSourceProvider(String url, String user, String password) {
        this.url = Objects.requireNonNull(url, "url");
        this.user = user;
        this.password = password;
    }

    public static DataSourceProvider getInstance() {
        if (instance == null) {
            synchronized (DataSourceProvider.class) {
                if (instance == null) {
                    instance = new DataSourceProvider(configuredUrl(), "sa", "");
                }
            }
        }
        return instance;
    }

    private static String configuredUrl() {
        String fromProperty = System.getProperty("auction.db.url");
        if (fromProperty != null && !fromProperty.isBlank()) {
            return fromProperty;
        }
        String fromEnv = System.getenv("AUCTION_DB_URL");
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv;
        }
        return DEFAULT_URL;
    }

    public String getUrl() {
        return url;
    }

    /** URL dễ đọc cho log: thay {@code ~} bằng đường dẫn thật của thư mục người dùng. */
    public String describe() {
        return url.replace("jdbc:h2:~", "jdbc:h2:" + System.getProperty("user.home").replace('\\', '/'));
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    /** Chạy {@code work} trên một kết nối auto-commit rồi đóng kết nối. */
    public <T> T withConnection(SqlWork<T> work) {
        try (Connection connection = getConnection()) {
            return work.run(connection);
        } catch (SQLException e) {
            throw new PersistenceException("Database operation failed", e);
        }
    }

    /**
     * Chạy {@code work} trong một giao dịch: commit khi xong, rollback nếu có lỗi. Dùng khi một
     * thao tác ghi nhiều bảng (phiên đấu giá và các bid) phải thành công hoặc thất bại cùng nhau.
     */
    public <T> T inTransaction(SqlWork<T> work) {
        try (Connection connection = getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException e) {
            throw new PersistenceException("Database transaction failed", e);
        }
    }
}
