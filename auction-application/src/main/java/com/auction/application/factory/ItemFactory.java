package com.auction.application.factory;

import com.auction.contract.vocab.ItemType;
import com.auction.domain.exception.ValidationException;
import com.auction.domain.model.item.Item;
import java.math.BigDecimal;
import java.util.Map;

/**
 * Điểm vào để tạo sản phẩm: chọn {@link ItemCreator} theo loại rồi gọi factory method của nó. Thêm
 * loại sản phẩm mới = thêm một lớp con của ItemCreator và một dòng trong bảng dưới đây.
 */
public class ItemFactory {

    private static final Map<ItemType, ItemCreator> CREATORS = Map.of(
            ItemType.ELECTRONICS, new ElectronicsCreator(),
            ItemType.ART, new ArtCreator(),
            ItemType.VEHICLE, new VehicleCreator());

    public Item create(
            ItemType type,
            String id,
            String sellerId,
            String name,
            String description,
            BigDecimal startingPrice,
            Map<String, String> attributes) {
        if (type == null) {
            throw new ValidationException("Item type is required");
        }
        ItemCreator creator = CREATORS.get(type);
        if (creator == null) {
            throw new ValidationException("Unsupported item type: " + type);
        }
        return creator.create(
                new ItemCreator.BasicInfo(id, sellerId, name, description, startingPrice), attributes);
    }
}
