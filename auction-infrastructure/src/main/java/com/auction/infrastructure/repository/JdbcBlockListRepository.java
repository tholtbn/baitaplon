package com.auction.infrastructure.repository;

import com.auction.application.port.BlockListRepository;
import com.auction.infrastructure.dao.BlockListDao;
import com.auction.infrastructure.persistence.DataSourceProvider;

/** Danh sách tài khoản bị Admin khóa, lưu trong database nên còn hiệu lực sau khi khởi động lại. */
public class JdbcBlockListRepository implements BlockListRepository {

    private final DataSourceProvider db;
    private final BlockListDao dao = new BlockListDao();

    public JdbcBlockListRepository(DataSourceProvider db) {
        this.db = db;
    }

    @Override
    public void block(String userId) {
        db.withConnection(c -> {
            dao.block(c, userId);
            return null;
        });
    }

    @Override
    public void unblock(String userId) {
        db.withConnection(c -> {
            dao.unblock(c, userId);
            return null;
        });
    }

    @Override
    public boolean isBlocked(String userId) {
        return db.withConnection(c -> dao.isBlocked(c, userId));
    }
}
