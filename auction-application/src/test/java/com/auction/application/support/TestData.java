package com.auction.application.support;

import com.auction.domain.model.item.Art;
import com.auction.domain.model.item.Electronics;
import com.auction.domain.model.item.Vehicle;
import com.auction.domain.model.user.Admin;
import com.auction.domain.model.user.Bidder;
import com.auction.domain.model.user.Seller;
import java.math.BigDecimal;

/** Tạo nhanh đối tượng domain thật (không dùng lớp con vô danh). */
public final class TestData {

    private TestData() {}

    public static Bidder bidder(String id) {
        return new Bidder(id, "user-" + id, "hashed:pw", id + "@test.com");
    }

    public static Seller seller(String id) {
        return new Seller(id, "user-" + id, "hashed:pw", id + "@test.com");
    }

    public static Admin admin(String id) {
        return new Admin(id, "user-" + id, "hashed:pw", id + "@test.com");
    }

    public static Electronics phone(String id, String sellerId, String price) {
        return new Electronics(id, sellerId, "Phone " + id, "Like new", new BigDecimal(price), "Sony", 12);
    }

    public static Art painting(String id, String sellerId, String price) {
        return new Art(id, sellerId, "Painting " + id, "Oil on canvas", new BigDecimal(price), "An", 1999);
    }

    public static Vehicle car(String id, String sellerId, String price) {
        return new Vehicle(id, sellerId, "Car " + id, "One owner", new BigDecimal(price), "Toyota", "Vios", 2020);
    }

    public static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
