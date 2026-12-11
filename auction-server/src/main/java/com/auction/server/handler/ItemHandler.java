package com.auction.server.handler;

import com.auction.server.network.ClientSession;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.math.BigDecimal;
import java.util.Objects;

public class ItemHandler {
    private final Object itemService; // Thay bằng ItemService thật khi tầng application ổn định

    public ItemHandler(Object itemService) {
        this.itemService = Objects.requireNonNull(itemService, "itemService must not be null");
    }

    public JsonObject handleCreateItem(JsonObject req, ClientSession session) {
        String sellerId = requireAuthenticatedUserId(session);
        String name = requireNonBlankString(req, "name");
        String type = requireNonBlankString(req, "type");
        BigDecimal startingPrice = requirePositiveAmount(req, "startingPrice");
        String description = optionalString(req, "description", "");

        // TODO: Gọi ItemService tạo item, ví dụ:
        // var item = ((ItemService) itemService).createItem(sellerId, name, description, startingPrice, type);

        JsonObject data = new JsonObject();
        data.addProperty("sellerId", sellerId);
        data.addProperty("name", name);
        data.addProperty("description", description);
        data.addProperty("startingPrice", startingPrice);
        data.addProperty("type", type);
        return data;
    }

    private String requireAuthenticatedUserId(ClientSession session) {
        if (session == null) {
            throw new IllegalArgumentException("Session is required");
        }
        String userId = session.getUserId();
        if (userId == null || userId.isBlank()) {
            throw new IllegalStateException("Session is not authenticated");
        }
        return userId;
    }

    private String requireNonBlankString(JsonObject req, String field) {
        if (req == null || !req.has(field)) {
            throw new IllegalArgumentException(field + " is required");
        }
        JsonElement el = req.get(field);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            throw new IllegalArgumentException(field + " must be a string");
        }
        String value = el.getAsString().trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }

    private String optionalString(JsonObject req, String field, String defaultValue) {
        if (req == null || !req.has(field)) {
            return defaultValue;
        }
        JsonElement el = req.get(field);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return defaultValue;
        }
        return el.getAsString();
    }

    private BigDecimal requirePositiveAmount(JsonObject req, String field) {
        if (req == null || !req.has(field)) {
            throw new IllegalArgumentException(field + " is required");
        }
        JsonElement el = req.get(field);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            throw new IllegalArgumentException(field + " must be a number");
        }
        try {
            BigDecimal value = el.getAsBigDecimal();
            if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException(field + " must be greater than 0");
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(field + " is not a valid number");
        }
    }
}
