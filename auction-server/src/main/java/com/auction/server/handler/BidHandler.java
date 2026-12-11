package com.auction.server.handler;

import com.auction.server.network.ClientSession;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Objects;

public class BidHandler {
    private final Object biddingService; // Thay bằng BiddingService thật khi tầng application ổn định
    private final Clock clock;

    public BidHandler(Object biddingService, Clock clock) {
        this.biddingService = Objects.requireNonNull(biddingService, "biddingService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public JsonObject handlePlaceBid(JsonObject req, ClientSession session) {
        if (session == null) {
            throw new IllegalArgumentException("Session is required");
        }
        String bidderId = session.getUserId();
        if (bidderId == null || bidderId.isBlank()) {
            throw new IllegalStateException("Session is not authenticated");
        }

        String auctionId = requireNonBlankString(req, "auctionId");
        BigDecimal amount = requirePositiveAmount(req, "amount");

        // TODO: Gọi BiddingService đặt giá (dùng clock của server), ví dụ:
        // var bidResult = ((BiddingService) biddingService).placeBid(auctionId, bidderId, amount, clock.instant());

        JsonObject data = new JsonObject();
        data.addProperty("auctionId", auctionId);
        data.addProperty("bidderId", bidderId);
        data.addProperty("amount", amount);
        data.addProperty("timestamp", clock.instant().toString());
        return data;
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
