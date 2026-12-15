package com.auction.application.factory;

import com.auction.domain.model.item.Art;
import com.auction.domain.model.item.Item;
import java.util.Map;

/** Tạo tác phẩm nghệ thuật. */
final class ArtCreator extends ItemCreator {

    @Override
    protected Item newItem(BasicInfo info, Map<String, String> attributes) {
        return new Art(
                info.id(),
                info.sellerId(),
                info.name(),
                info.description(),
                info.startingPrice(),
                text(attributes, "artist"),
                integer(attributes, "creationYear"));
    }
}
