package com.auction.infrastructure.repository;

import com.auction.application.port.UserRepository;
import com.auction.contract.vocab.Role;
import com.auction.domain.model.user.Admin;
import com.auction.domain.model.user.Bidder;
import com.auction.domain.model.user.Seller;
import com.auction.domain.model.user.User;
import com.auction.infrastructure.dao.UserDao;
import com.auction.infrastructure.dao.UserDao.UserRow;
import com.auction.infrastructure.persistence.DataSourceProvider;
import java.util.List;
import java.util.Optional;

/** Lưu người dùng; khi đọc lên tạo đúng lớp con Bidder/Seller/Admin theo cột {@code role}. */
public class JdbcUserRepository implements UserRepository {

    private final DataSourceProvider db;
    private final UserDao dao = new UserDao();

    public JdbcUserRepository(DataSourceProvider db) {
        this.db = db;
    }

    @Override
    public Optional<User> findById(String userId) {
        return db.withConnection(c -> dao.findById(c, userId)).map(JdbcUserRepository::toDomain);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return db
            .withConnection(c -> dao.findByUsername(c, username))
            .map(JdbcUserRepository::toDomain);
    }

    @Override
    public List<User> findAll() {
        return db.withConnection(dao::findAll).stream().map(JdbcUserRepository::toDomain).toList();
    }

    @Override
    public void save(User user) {
        UserRow row = new UserRow(
            user.getId(),
            user.getUsername(),
            user.getPasswordHash(),
            user.getEmail(),
            user.getRole().name()
        );
        db.withConnection(c -> {
            dao.upsert(c, row);
            return null;
        });
    }

    /** Số người dùng (dùng để quyết định có nạp dữ liệu demo hay không). */
    public long count() {
        return db.withConnection(dao::count);
    }

    static User toDomain(UserRow row) {
        return switch (Role.valueOf(row.role())) {
            case BIDDER -> new Bidder(row.id(), row.username(), row.passwordHash(), row.email());
            case SELLER -> new Seller(row.id(), row.username(), row.passwordHash(), row.email());
            case ADMIN -> new Admin(row.id(), row.username(), row.passwordHash(), row.email());
        };
    }
}
