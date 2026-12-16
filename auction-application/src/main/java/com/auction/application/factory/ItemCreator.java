package com.auction.application.factory;

import com.auction.domain.exception.ValidationException;
import com.auction.domain.model.item.Item;
import java.math.BigDecimal;
import java.util.Map;

/**
 * Creator của mẫu Factory Method. {@link #create} là phần chung cho mọi loại sản phẩm;
 * {@link #newItem} là factory method, mỗi lớp con quyết định tạo lớp {@link Item} nào và cần thông
 * số riêng gì.
 */
abstract class ItemCreator {

    /** Thông tin mà loại sản phẩm nào cũng có. */
    record BasicInfo(
            String id, String sellerId, String name, String description, BigDecimal startingPrice) {}

    final Item create(BasicInfo info, Map<String, String> attributes) {
        return newItem(info, attributes == null ? Map.of() : attributes);
    }

    /** Factory method. */
    protected abstract Item newItem(BasicInfo info, Map<String, String> attributes);

    protected static String text(Map<String, String> attributes, String key) {
        String value = attributes.get(key);
        if (value == null || value.isBlank()) {
            throw new ValidationException("Missing attribute: " + key);
        }
        return value;
    }

    protected static int integer(Map<String, String> attributes, String key) {
        String value = text(attributes, key);
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException("Attribute " + key + " must be an integer: " + value);
        }
    }
}
