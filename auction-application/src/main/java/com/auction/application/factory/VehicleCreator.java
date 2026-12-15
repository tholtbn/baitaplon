package com.auction.application.factory;

import com.auction.domain.model.item.Vehicle;
import com.auction.domain.model.item.Item;
import java.util.Map;

/** Tạo phương tiện. */
final class VehicleCreator extends ItemCreator {

    @Override
    protected Item newItem(BasicInfo info, Map<String, String> attributes) {
        return new Vehicle(
                info.id(),
                info.sellerId(),
                info.name(),
                info.description(),
                info.startingPrice(),
                text(attributes, "make"),
                text(attributes, "model"),
                integer(attributes, "manufactureYear"));
    }
}
