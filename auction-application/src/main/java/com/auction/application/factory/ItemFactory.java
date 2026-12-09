package com.auction.application.factory;

import com.auction.contract.vocab.ItemType;
import com.auction.domain.exception.ValidationException;
import com.auction.domain.model.item.Art;
import com.auction.domain.model.item.Electronics;
import com.auction.domain.model.item.Item;
import com.auction.domain.model.item.Vehicle;

import java.math.BigDecimal;
import java.util.Map;

public class ItemFactory {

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
        Map<String, String> attrs = attributes == null ? Map.of() : attributes;

        return switch (type) {
            case ELECTRONICS -> new Electronics(id, sellerId, name, description, startingPrice,
                    text(attrs, "brand"),
                    integer(attrs, "warrantyMonths"));

            case ART -> new Art(id, sellerId, name, description, startingPrice,
                    text(attrs, "artist"),
                    integer(attrs, "creationYear"));

            case VEHICLE -> new Vehicle(id, sellerId, name, description, startingPrice,
                    text(attrs, "make"),
                    text(attrs, "model"),
                    integer(attrs, "manufactureYear"));
        };
    }

    private static String text(Map<String, String> attrs, String key) {
        String value = attrs.get(key);
        if (value == null || value.isBlank()) {
            throw new ValidationException("Missing attribute: " + key);
        }
        return value;
    }

    private static int integer(Map<String, String> attrs, String key) {
        String value = text(attrs, key);
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException("Attribute " + key + " must be an integer: " + value);
        }
    }
}
