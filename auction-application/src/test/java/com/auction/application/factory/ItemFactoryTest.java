package com.auction.application.factory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.auction.contract.vocab.ItemType;
import com.auction.domain.exception.ValidationException;
import com.auction.domain.model.item.Art;
import com.auction.domain.model.item.Electronics;
import com.auction.domain.model.item.Item;
import com.auction.domain.model.item.Vehicle;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ItemFactoryTest {

    private final ItemFactory factory = new ItemFactory();

    @Test
    void eachTypeIsCreatedByItsOwnCreator() {
        assertInstanceOf(Electronics.class,
                create(ItemType.ELECTRONICS, Map.of("brand", "Dell", "warrantyMonths", "12")));
        assertInstanceOf(Art.class,
                create(ItemType.ART, Map.of("artist", "Lan", "creationYear", "2000")));
        Vehicle car = assertInstanceOf(Vehicle.class, create(ItemType.VEHICLE,
                Map.of("make", "Toyota", "model", "Vios", "manufactureYear", "2020")));
        assertEquals("Vios", car.getModel());
    }

    @Test
    void everyItemTypeHasACreator() {
        Map<String, String> all = Map.of("brand", "x", "warrantyMonths", "1", "artist", "x",
                "creationYear", "1", "make", "x", "model", "x", "manufactureYear", "1");
        for (ItemType type : ItemType.values()) {
            assertEquals(type, create(type, all).getType());
        }
    }

    @Test
    void missingOrNonNumericAttributeIsRejected() {
        assertThrows(ValidationException.class, () -> create(ItemType.ART, null));
        assertThrows(ValidationException.class,
                () -> create(ItemType.ART, Map.of("artist", "Lan", "creationYear", "abc")));
        assertThrows(ValidationException.class, () -> create(null, Map.of()));
    }

    private Item create(ItemType type, Map<String, String> attributes) {
        return factory.create(type, "i1", "s1", "name", "desc", new BigDecimal("100"), attributes);
    }
}
