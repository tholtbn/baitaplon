package com.auction.domain.model.item;

import com.auction.contract.vocab.ItemType;
import com.auction.domain.model.Entity;
import com.auction.domain.model.Guard;
import java.math.BigDecimal;

/**
 * Sản phẩm đem ra đấu giá. {@link #printInfo()} là template method: phần chung ở đây,
 * phần riêng của từng loại do {@link #describeDetails()} cung cấp.
 */
public abstract class Item extends Entity {

    /** Giới hạn độ dài, khớp với các cột trong database. */
    public static final int MAX_NAME_LENGTH = 255;
    public static final int MAX_DESCRIPTION_LENGTH = 2000;
    protected static final int MAX_DETAIL_LENGTH = 255;

    private final String sellerId;
    private String name;
    private String description;
    private BigDecimal startingPrice;

    protected Item(
            String id, String sellerId, String name, String description, BigDecimal startingPrice) {
        super(id);
        this.sellerId = Guard.requireNotBlank(sellerId, "sellerId");
        this.name = requireName(name);
        this.description = requireDescription(description);
        this.startingPrice = Guard.requireMoney(startingPrice, "startingPrice");
    }

    public void updateBasicInfo(String name, String description, BigDecimal startingPrice) {
        String newName = requireName(name);
        String newDescription = requireDescription(description);
        BigDecimal newPrice = Guard.requireMoney(startingPrice, "startingPrice");
        this.name = newName;
        this.description = newDescription;
        this.startingPrice = newPrice;
    }

    private static String requireName(String name) {
        return requireText(name, MAX_NAME_LENGTH, "name");
    }

    private static String requireDescription(String description) {
        return description == null
                ? ""
                : Guard.requireMaxLength(description, MAX_DESCRIPTION_LENGTH, "description");
    }

    /** Dùng cho thông số dạng chữ của lớp con (brand, artist...). */
    protected static String requireDetail(String value, String fieldName) {
        return requireText(value, MAX_DETAIL_LENGTH, fieldName);
    }

    private static String requireText(String value, int maxLength, String fieldName) {
        Guard.requireNotBlank(value, fieldName);
        return Guard.requireMaxLength(value, maxLength, fieldName);
    }

    /** Loại sản phẩm, do lớp con quyết định. */
    public abstract ItemType getType();

    /** Thông tin đặc thù của từng loại sản phẩm. */
    protected abstract String describeDetails();

    public String getSellerId() {
        return sellerId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getStartingPrice() {
        return startingPrice;
    }

    @Override
    public final String printInfo() {
        return "[" + getType() + "] " + name + " | starting price: " + startingPrice.toPlainString()
                + " | " + describeDetails();
    }
}