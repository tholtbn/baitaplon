package com.auction.client.model;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.contract.vocab.ItemType;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ItemFormTest {

    @Test
    void eachTypeHasItsOwnFieldsMatchingTheServer() {
        assertEquals(List.of("brand", "warrantyMonths"), keys(ItemType.ELECTRONICS));
        assertEquals(List.of("artist", "creationYear"), keys(ItemType.ART));
        assertEquals(List.of("make", "model", "manufactureYear"), keys(ItemType.VEHICLE));
    }

    @Test
    void validElectronicsFormHasNoErrors() {
        List<String> errors = ItemForm.validate(ItemType.ELECTRONICS, "iPhone 15", "15000000", "Như mới (99%)",
                Map.of("brand", "Apple", "warrantyMonths", "12"));
        assertTrue(errors.isEmpty(), errors.toString());
    }

    @Test
    void missingAndInvalidValuesAreReportedInVietnamese() {
        List<String> errors = ItemForm.validate(ItemType.VEHICLE, " ", "15.000.000", null,
                Map.of("make", "Toyota", "model", "", "manufactureYear", "20x0"));

        assertTrue(errors.contains("Nhập tên sản phẩm."), errors.toString());
        assertTrue(errors.stream().anyMatch(e -> e.startsWith("Giá khởi điểm")), errors.toString());
        assertTrue(errors.contains("Chọn tình trạng sản phẩm."), errors.toString());
        assertTrue(errors.contains("Nhập dòng xe."), errors.toString());
        assertTrue(errors.stream().anyMatch(e -> e.startsWith("Năm sản xuất phải là số nguyên")), errors.toString());
    }

    @Test
    void numericRangesAreChecked() {
        List<String> errors = ItemForm.validate(ItemType.ELECTRONICS, "TV", "100", "Mới 100%",
                Map.of("brand", "Sony", "warrantyMonths", "500"));
        assertEquals(List.of("Bảo hành (tháng) phải là số nguyên từ 0 đến 120."), errors);
    }

    @Test
    void descriptionRoundTripsConditionAndOtherInfo() {
        String description = ItemForm.composeDescription("Đã qua sử dụng", "Trầy nhẹ, đủ hộp");
        assertEquals("Tình trạng: Đã qua sử dụng\nTrầy nhẹ, đủ hộp", description);
        assertArrayEquals(new String[] {"Đã qua sử dụng", "Trầy nhẹ, đủ hộp"}, ItemForm.splitDescription(description));

        assertArrayEquals(new String[] {"Mới 100%", ""},
                ItemForm.splitDescription(ItemForm.composeDescription("Mới 100%", "  ")));
        assertArrayEquals(new String[] {null, "Mô tả cũ không có tình trạng"},
                ItemForm.splitDescription("Mô tả cũ không có tình trạng"));
    }

    @Test
    void attributesAreTrimmedAndOnlyContainTheTypesKeys() {
        Map<String, String> attrs = ItemForm.attributes(ItemType.ART,
                Map.of("artist", "  Bùi Xuân Phái ", "creationYear", "1970", "brand", "lẫn từ loại khác"));
        assertEquals(Map.of("artist", "Bùi Xuân Phái", "creationYear", "1970"), attrs);
    }

    private static List<String> keys(ItemType type) {
        return ItemForm.fieldsOf(type).stream().map(ItemForm.Field::key).toList();
    }
}
