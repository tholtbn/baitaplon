package com.auction.infrastructure.repository;

import com.auction.domain.model.item.Electronics;
import com.auction.domain.model.user.Seller;
import com.auction.infrastructure.TestDatabase;
import com.auction.infrastructure.config.AppConfig;
import java.math.BigDecimal;

/** Dựng AppConfig trên database mới và lưu sẵn một seller + một sản phẩm (để thỏa khóa ngoại). */
abstract class RepositoryTestSupport {

    protected final AppConfig config = new AppConfig(TestDatabase.newInMemory());
    protected final Seller seller = new Seller("s1", "seller1", "hash", "s1@test.com");
    protected final Electronics phone = new Electronics(
        "i1",
        "s1",
        "Phone",
        "Like new",
        new BigDecimal("100.00"),
        "Sony",
        12
    );

    protected void saveSellerAndItem() {
        config.users().save(seller);
        config.items().save(phone);
    }
}
