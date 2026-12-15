package com.auction.application.factory;

import com.auction.domain.model.item.Electronics;
import com.auction.domain.model.item.Item;
import java.util.Map;

/** Tạo sản phẩm điện tử. */
final class ElectronicsCreator extends ItemCreator {

    @Override
    protected Item newItem(BasicInfo info, Map<String, String> attributes) {
        return new Electronics(
                info.id(),
                info.sellerId(),
                info.name(),
                info.description(),
                info.startingPrice(),
                text(attributes, "brand"),
                integer(attributes, "warrantyMonths"));
    }
}
