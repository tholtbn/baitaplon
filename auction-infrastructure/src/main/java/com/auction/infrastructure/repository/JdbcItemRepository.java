package com.auction.infrastructure.repository;

import com.auction.application.factory.ItemFactory;
import com.auction.application.mapper.DtoMapper;
import com.auction.application.port.ItemRepository;
import com.auction.contract.json.Json;
import com.auction.contract.vocab.ItemType;
import com.auction.domain.model.item.Item;
import com.auction.infrastructure.dao.ItemDao;
import com.auction.infrastructure.dao.ItemDao.ItemRow;
import com.auction.infrastructure.persistence.DataSourceProvider;
import com.auction.infrastructure.persistence.PersistenceException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lưu sản phẩm. Thuộc tính riêng của từng loại (brand, artist, make...) ghi thành JSON; khi đọc lên
 * dùng {@link ItemFactory} (Factory Method) để tạo lại đúng Electronics/Art/Vehicle.
 */
public class JdbcItemRepository implements ItemRepository {

    private static final TypeReference<Map<String, String>> ATTRIBUTES = new TypeReference<>() {};

    private final DataSourceProvider db;
    private final ItemDao dao = new ItemDao();
    private final ItemFactory factory = new ItemFactory();

    public JdbcItemRepository(DataSourceProvider db) {
        this.db = db;
    }

    @Override
    public Optional<Item> findById(String itemId) {
        return db.withConnection(c -> dao.findById(c, itemId)).map(this::toDomain);
    }

    @Override
    public List<Item> findBySellerId(String sellerId) {
        return db
            .withConnection(c -> dao.findBySellerId(c, sellerId))
            .stream()
            .map(this::toDomain)
            .toList();
    }

    @Override
    public void save(Item item) {
        Map<String, String> attributes = DtoMapper.toItemDto(item).attributes();
        ItemRow row = new ItemRow(
            item.getId(),
            item.getSellerId(),
            item.getName(),
            item.getDescription(),
            item.getStartingPrice(),
            item.getType().name(),
            writeJson(attributes)
        );
        db.withConnection(c -> {
            dao.upsert(c, row);
            return null;
        });
    }

    @Override
    public void deleteById(String itemId) {
        db.withConnection(c -> {
            dao.deleteById(c, itemId);
            return null;
        });
    }

    private Item toDomain(ItemRow row) {
        return factory.create(
            ItemType.valueOf(row.itemType()),
            row.id(),
            row.sellerId(),
            row.name(),
            row.description(),
            row.startingPrice(),
            readJson(row.attributesJson())
        );
    }

    private static String writeJson(Map<String, String> attributes) {
        try {
            return Json.mapper().writeValueAsString(attributes == null ? Map.of() : attributes);
        } catch (JsonProcessingException e) {
            throw new PersistenceException("Cannot serialize item attributes", e);
        }
    }

    private static Map<String, String> readJson(String json) {
        try {
            return json == null || json.isBlank()
                ? Map.of()
                : Json.mapper().readValue(json, ATTRIBUTES);
        } catch (JsonProcessingException e) {
            throw new PersistenceException("Corrupted item attributes: " + json, e);
        }
    }
}
