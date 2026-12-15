package com.auction.infrastructure.repository;

import com.auction.application.port.AutoBidRepository;
import com.auction.domain.model.auction.AutoBid;
import com.auction.infrastructure.dao.AutoBidDao;
import com.auction.infrastructure.dao.AutoBidDao.AutoBidRow;
import com.auction.infrastructure.persistence.DataSourceProvider;
import java.time.Instant;
import java.util.List;

/** Lưu auto-bid; trả về theo thứ tự đăng ký (ai đăng ký trước được ưu tiên). */
public class JdbcAutoBidRepository implements AutoBidRepository {

    private final DataSourceProvider db;
    private final AutoBidDao dao = new AutoBidDao();

    public JdbcAutoBidRepository(DataSourceProvider db) {
        this.db = db;
    }

    @Override
    public List<AutoBid> findByAuctionId(String auctionId) {
        return db
            .withConnection(c -> dao.findByAuctionId(c, auctionId))
            .stream()
            .map(r ->
                new AutoBid(
                    r.bidderId(),
                    r.maxBid(),
                    r.increment(),
                    Instant.ofEpochMilli(r.registeredAtMillis())
                )
            )
            .toList();
    }

    @Override
    public void save(String auctionId, AutoBid autoBid) {
        AutoBidRow row = new AutoBidRow(
            auctionId,
            autoBid.bidderId(),
            autoBid.maxBid(),
            autoBid.increment(),
            autoBid.registeredAt().toEpochMilli()
        );
        db.withConnection(c -> {
            dao.upsert(c, row);
            return null;
        });
    }

    @Override
    public void delete(String auctionId, String bidderId) {
        db.withConnection(c -> {
            dao.delete(c, auctionId, bidderId);
            return null;
        });
    }

    @Override
    public void deleteByBidderId(String bidderId) {
        db.withConnection(c -> {
            dao.deleteByBidderId(c, bidderId);
            return null;
        });
    }
}
