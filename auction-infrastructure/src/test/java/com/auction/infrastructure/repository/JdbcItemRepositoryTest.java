package com.auction.infrastructure.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.auction.application.mapper.DtoMapper;
import com.auction.application.port.ItemRepository;
import com.auction.domain.model.item.Art;
import com.auction.domain.model.item.Electronics;
import com.auction.domain.model.item.Item;
import com.auction.domain.model.item.Vehicle;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JdbcItemRepositoryTest extends RepositoryTestSupport {

    private final ItemRepository items = config.items();

    @BeforeEach
    void setUp() {
        config.users().save(seller);
    }

    @Test
    void eachItemTypeKeepsItsSubclassAndAttributes() {
        items.save(phone);
        items.save(new Art("i2", "s1", "Painting", "Oil", new BigDecimal("50.00"), "An", 1999));
        items.save(
            new Vehicle(
                "i3",
                "s1",
                "Car",
                "One owner",
                new BigDecimal("5000.00"),
                "Toyota",
                "Vios",
                2020
            )
        );

        Item restoredPhone = items.findById("i1").orElseThrow();
        assertInstanceOf(Electronics.class, restoredPhone);
        assertEquals("Sony", ((Electronics) restoredPhone).getBrand());

        Item car = items.findById("i3").orElseThrow();
        assertInstanceOf(Vehicle.class, car);
        assertEquals(
            Map.of("make", "Toyota", "model", "Vios", "manufactureYear", "2020"),
            DtoMapper.toItemDto(car).attributes()
        );
        assertInstanceOf(Art.class, items.findById("i2").orElseThrow());
        assertEquals(3, items.findBySellerId("s1").size());
    }

    @Test
    void updateAndDelete() {
        items.save(phone);
        phone.updateBasicInfo("Phone v2", "Updated", new BigDecimal("120.00"));
        items.save(phone);

        Item updated = items.findById("i1").orElseThrow();
        assertEquals("Phone v2", updated.getName());
        assertEquals(0, new BigDecimal("120").compareTo(updated.getStartingPrice()));

        items.deleteById("i1");
        assertFalse(items.findById("i1").isPresent());
    }
}
