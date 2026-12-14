package com.auction.client.controller;

import com.auction.client.model.SessionContext;
import com.auction.client.service.AuctionApi;
import com.auction.client.service.ItemApi;
import com.auction.client.util.ErrorMessages;
import com.auction.client.util.Formats;
import com.auction.client.util.FxThread;
import com.auction.contract.dto.AuctionDto;
import com.auction.contract.dto.ItemDto;
import com.auction.contract.dto.UserDto;
import com.auction.contract.vocab.ItemType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;

public class SellerController {

    /**
     * Thuộc tính bắt buộc của từng loại sản phẩm (tên khóa phải khớp ItemFactory ở server), kèm
     * diễn giải tiếng Việt để báo lỗi dễ hiểu.
     */
    private static final Map<ItemType, Map<String, String>> REQUIRED_ATTRIBUTES = Map.of(
            ItemType.ELECTRONICS, orderedMap("brand", "hãng sản xuất", "warrantyMonths", "số tháng bảo hành"),
            ItemType.ART, orderedMap("artist", "tác giả", "creationYear", "năm sáng tác"),
            ItemType.VEHICLE, orderedMap("make", "hãng xe", "model", "dòng xe", "manufactureYear", "năm sản xuất"));

    @FXML private Label lblUserInfo;

    // Tab 1: Kho sản phẩm
    @FXML private TableView<ItemDto> tblItems;
    @FXML private TableColumn<ItemDto, String> colItemId;
    @FXML private TableColumn<ItemDto, String> colItemName;
    @FXML private TableColumn<ItemDto, String> colItemType;
    @FXML private TableColumn<ItemDto, String> colItemPrice;

    @FXML private ComboBox<ItemType> cbItemType;
    @FXML private TextField txtItemName;
    @FXML private TextField txtStartingPrice;
    @FXML private TextArea txtDescription;
    @FXML private TextArea txtAttributes;
    @FXML private Label lblItemStatus;

    // Tab 2: Phiên đấu giá
    @FXML private TableView<AuctionDto> tblAuctions;
    @FXML private TableColumn<AuctionDto, String> colAucId;
    @FXML private TableColumn<AuctionDto, String> colAucItem;
    @FXML private TableColumn<AuctionDto, String> colAucStatus;
    @FXML private TableColumn<AuctionDto, String> colAucPrice;
    @FXML private TableColumn<AuctionDto, String> colAucEnd;

    @FXML private ComboBox<ItemDto> cbSelectItemForAuction;
    @FXML private TextField txtStartDelayMinutes;
    @FXML private TextField txtDurationMinutes;
    @FXML private TextField txtSnipingWindow;
    @FXML private TextField txtSnipingExtension;
    @FXML private Label lblAuctionStatus;

    private final ItemApi itemApi = new ItemApi();
    private final AuctionApi auctionApi = new AuctionApi();
    private final ObservableList<ItemDto> myItems = FXCollections.observableArrayList();
    private final ObservableList<AuctionDto> myAuctions = FXCollections.observableArrayList();

    private Runnable onBackCallback;
    private Consumer<String> onOpenDetailCallback;

    @FXML
    public void initialize() {
        UserDto user = SessionContext.currentUser();
        if (user != null) {
            lblUserInfo.setText(user.username() + " (" + user.role() + ")");
        }

        cbItemType.setItems(FXCollections.observableArrayList(ItemType.values()));
        // Đổi loại sản phẩm → điền sẵn các thuộc tính bắt buộc của loại đó để người bán chỉ việc nhập giá trị.
        cbItemType.valueProperty().addListener((obs, oldType, newType) -> applyAttributeTemplate(newType));
        if (!cbItemType.getItems().isEmpty()) {
            cbItemType.getSelectionModel().selectFirst();
        }

        // Bảng sản phẩm
        colItemId.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().id()));
        colItemName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().name()));
        colItemType.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().type())));
        colItemPrice.setCellValueFactory(c -> new SimpleStringProperty(Formats.money(c.getValue().startingPrice())));
        tblItems.setItems(myItems);

        tblItems.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, selected) -> {
            if (selected != null) {
                populateItemForm(selected);
            }
        });

        // ComboBox chọn sản phẩm để mở phiên
        cbSelectItemForAuction.setItems(myItems);
        cbSelectItemForAuction.setConverter(new StringConverter<>() {
            @Override
            public String toString(ItemDto item) {
                return item == null ? "" : item.name() + " (" + Formats.money(item.startingPrice()) + ")";
            }

            @Override
            public ItemDto fromString(String string) {
                return null;
            }
        });

        // Bảng phiên đấu giá
        colAucId.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().id()));
        colAucItem.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().item().name()));
        colAucStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().status().name()));
        colAucPrice.setCellValueFactory(c -> new SimpleStringProperty(Formats.money(c.getValue().currentPrice())));
        colAucEnd.setCellValueFactory(c -> new SimpleStringProperty(Formats.dateTime(c.getValue().endTime())));
        tblAuctions.setItems(myAuctions);

        handleRefresh();
    }

    public void setCallbacks(Runnable onBack, Consumer<String> onOpenDetail) {
        this.onBackCallback = onBack;
        this.onOpenDetailCallback = onOpenDetail;
    }

    @FXML
    private void handleRefresh() {
        itemApi.listMyItems()
                .thenAccept(res -> FxThread.run(() -> myItems.setAll(res.items())))
                .exceptionally(ex -> {
                    ErrorMessages.showAlert("Lỗi tải danh sách sản phẩm", ex);
                    return null;
                });

        auctionApi.listAuctions(null, true)
                .thenAccept(res -> FxThread.run(() -> myAuctions.setAll(res.auctions())))
                .exceptionally(ex -> {
                    ErrorMessages.showAlert("Lỗi tải danh sách phiên đấu giá", ex);
                    return null;
                });
    }

    private void populateItemForm(ItemDto item) {
        cbItemType.setValue(item.type());
        txtItemName.setText(item.name());
        txtStartingPrice.setText(item.startingPrice().toPlainString());
        txtDescription.setText(item.description());
        if (item.attributes() != null && !item.attributes().isEmpty()) {
            String lines = item.attributes().entrySet().stream()
                    .map(e -> e.getKey() + "=" + e.getValue())
                    .collect(Collectors.joining("\n"));
            txtAttributes.setText(lines);
        } else {
            txtAttributes.clear();
        }
    }

    private Map<String, String> parseAttributes(String raw) {
        Map<String, String> map = new LinkedHashMap<>();
        if (raw == null || raw.isBlank()) {
            return map;
        }
        for (String line : raw.split("\\R")) {
            int idx = line.indexOf('=');
            if (idx > 0) {
                String k = line.substring(0, idx).trim();
                String v = line.substring(idx + 1).trim();
                if (!k.isEmpty()) {
                    map.put(k, v);
                }
            }
        }
        return map;
    }

    @FXML
    private void handleCreateItem() {
        try {
            ItemType type = cbItemType.getValue();
            String name = txtItemName.getText().trim();
            String desc = txtDescription.getText().trim();
            BigDecimal price = new BigDecimal(txtStartingPrice.getText().trim());
            Map<String, String> attrs = parseAttributes(txtAttributes.getText());
            if (!checkRequiredAttributes(type, attrs)) {
                return;
            }

            itemApi.createItem(type, name, desc, price, attrs)
                    .thenAccept(created -> FxThread.run(() -> {
                        lblItemStatus.setText("Đã tạo sản phẩm: " + created.name());
                        handleClearItemForm();
                        handleRefresh();
                    }))
                    .exceptionally(ex -> {
                        ErrorMessages.showAlert("Lỗi tạo sản phẩm", ex);
                        return null;
                    });
        } catch (NumberFormatException e) {
            lblItemStatus.setText("Giá khởi điểm phải là số hợp lệ.");
        }
    }

    @FXML
    private void handleUpdateItem() {
        ItemDto selected = tblItems.getSelectionModel().getSelectedItem();
        if (selected == null) {
            lblItemStatus.setText("Vui lòng chọn một sản phẩm trong bảng để cập nhật.");
            return;
        }
        try {
            ItemType type = cbItemType.getValue();
            String name = txtItemName.getText().trim();
            String desc = txtDescription.getText().trim();
            BigDecimal price = new BigDecimal(txtStartingPrice.getText().trim());
            Map<String, String> attrs = parseAttributes(txtAttributes.getText());

            itemApi.updateItem(selected.id(), type, name, desc, price, attrs)
                    .thenAccept(updated -> FxThread.run(() -> {
                        lblItemStatus.setText("Đã cập nhật sản phẩm: " + updated.name());
                        handleRefresh();
                    }))
                    .exceptionally(ex -> {
                        ErrorMessages.showAlert("Lỗi cập nhật sản phẩm", ex);
                        return null;
                    });
        } catch (NumberFormatException e) {
            lblItemStatus.setText("Giá khởi điểm phải là số hợp lệ.");
        }
    }

    @FXML
    private void handleDeleteItem() {
        ItemDto selected = tblItems.getSelectionModel().getSelectedItem();
        if (selected == null) {
            lblItemStatus.setText("Vui lòng chọn sản phẩm cần xóa.");
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Bạn chắc chắn muốn xóa sản phẩm \"" + selected.name() + "\"?",
                ButtonType.YES, ButtonType.NO);
        confirm.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.YES) {
                itemApi.deleteItem(selected.id())
                        .thenAccept(v -> FxThread.run(() -> {
                            lblItemStatus.setText("Đã xóa sản phẩm.");
                            handleClearItemForm();
                            handleRefresh();
                        }))
                        .exceptionally(ex -> {
                            ErrorMessages.showAlert("Không thể xóa sản phẩm", ex);
                            return null;
                        });
            }
        });
    }

    @FXML
    private void handleClearItemForm() {
        tblItems.getSelectionModel().clearSelection();
        txtItemName.clear();
        txtStartingPrice.clear();
        txtDescription.clear();
        txtAttributes.clear();
        applyAttributeTemplate(cbItemType.getValue());
    }

    /**
     * Điền khung "khóa=" cho các thuộc tính bắt buộc của loại sản phẩm. Chỉ ghi đè khi ô đang trống
     * hoặc chỉ chứa khung của loại khác, để không xóa mất nội dung người bán đã nhập.
     */
    private void applyAttributeTemplate(ItemType type) {
        if (type == null) {
            return;
        }
        Map<String, String> current = parseAttributes(txtAttributes.getText());
        boolean onlyEmptyTemplate = current.values().stream().allMatch(String::isBlank);
        if (txtAttributes.getText() == null || txtAttributes.getText().isBlank() || onlyEmptyTemplate) {
            String template = REQUIRED_ATTRIBUTES.getOrDefault(type, Map.of()).keySet().stream()
                    .map(key -> key + "=")
                    .collect(Collectors.joining("\n"));
            txtAttributes.setText(template);
        }
    }

    /** Báo ngay ở client nếu thiếu thuộc tính bắt buộc, thay vì gửi lên rồi nhận lỗi tiếng Anh. */
    private boolean checkRequiredAttributes(ItemType type, Map<String, String> attrs) {
        if (type == null) {
            lblItemStatus.setText("Vui lòng chọn loại sản phẩm.");
            return false;
        }
        List<String> missing = REQUIRED_ATTRIBUTES.getOrDefault(type, Map.of()).entrySet().stream()
                .filter(e -> attrs.getOrDefault(e.getKey(), "").isBlank())
                .map(e -> e.getKey() + " (" + e.getValue() + ")")
                .toList();
        if (!missing.isEmpty()) {
            lblItemStatus.setText("Thiếu thông tin cho loại " + type + ": " + String.join(", ", missing));
            return false;
        }
        return true;
    }

    private static Map<String, String> orderedMap(String... keysAndLabels) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keysAndLabels.length; i += 2) {
            map.put(keysAndLabels[i], keysAndLabels[i + 1]);
        }
        return map;
    }

    @FXML
    private void handleCreateAuction() {
        ItemDto item = cbSelectItemForAuction.getValue();
        if (item == null) {
            lblAuctionStatus.setText("Vui lòng chọn sản phẩm để mở phiên.");
            return;
        }
        try {
            long delayMin = Long.parseLong(txtStartDelayMinutes.getText().trim());
            long durationMin = Long.parseLong(txtDurationMinutes.getText().trim());
            long snipeWin = Long.parseLong(txtSnipingWindow.getText().trim());
            long snipeExt = Long.parseLong(txtSnipingExtension.getText().trim());

            Instant now = SessionContext.estimatedServerNow();
            Instant startTime = now.plus(delayMin, ChronoUnit.MINUTES);
            Instant endTime = startTime.plus(durationMin, ChronoUnit.MINUTES);

            auctionApi.createAuction(item.id(), startTime, endTime, snipeWin, snipeExt)
                    .thenAccept(created -> FxThread.run(() -> {
                        lblAuctionStatus.setText("Đã mở phiên #" + created.id() + " thành công!");
                        handleRefresh();
                    }))
                    .exceptionally(ex -> {
                        ErrorMessages.showAlert("Lỗi mở phiên đấu giá", ex);
                        return null;
                    });
        } catch (NumberFormatException e) {
            lblAuctionStatus.setText("Các thông số thời gian phải là số nguyên hợp lệ.");
        }
    }

    @FXML
    private void handleOpenAuctionDetail() {
        AuctionDto selected = tblAuctions.getSelectionModel().getSelectedItem();
        if (selected == null) {
            lblAuctionStatus.setText("Vui lòng chọn một phiên đấu giá trong bảng.");
            return;
        }
        if (onOpenDetailCallback != null) {
            onOpenDetailCallback.accept(selected.id());
        }
    }

    @FXML
    private void handleCancelAuction() {
        AuctionDto selected = tblAuctions.getSelectionModel().getSelectedItem();
        if (selected == null) {
            lblAuctionStatus.setText("Vui lòng chọn phiên cần hủy.");
            return;
        }
        auctionApi.cancelAuction(selected.id())
                .thenAccept(canceled -> FxThread.run(() -> {
                    lblAuctionStatus.setText("Đã hủy phiên #" + canceled.id());
                    handleRefresh();
                }))
                .exceptionally(ex -> {
                    ErrorMessages.showAlert("Không thể hủy phiên", ex);
                    return null;
                });
    }

    @FXML
    private void handleBack() {
        if (onBackCallback != null) {
            onBackCallback.run();
        }
    }
}