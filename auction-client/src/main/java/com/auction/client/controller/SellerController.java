package com.auction.client.controller;

import com.auction.client.model.ItemForm;
import com.auction.client.model.MoneyInput;
import com.auction.client.model.SessionContext;
import com.auction.client.network.ConnectionListener;
import com.auction.client.service.AuctionApi;
import com.auction.client.service.AuthApi;
import com.auction.client.service.ItemApi;
import com.auction.client.util.ErrorMessages;
import com.auction.client.util.Formats;
import com.auction.client.util.FxThread;
import com.auction.client.util.MoneyFields;
import com.auction.client.view.AppStyle;
import com.auction.client.view.SceneNavigator;
import com.auction.contract.dto.AuctionDto;
import com.auction.contract.dto.ItemDto;
import com.auction.contract.dto.UserDto;
import com.auction.contract.vocab.ItemType;
import com.auction.contract.vocab.Role;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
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
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

public class SellerController implements ConnectionListener {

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
    @FXML private ComboBox<String> cbCondition;
    @FXML private Label lblItemFormTitle;
    @FXML private Label lblTypeLockedHint;
    @FXML private Label lblItemStatus;

    // Thông số riêng theo loại sản phẩm (mỗi loại một khung, chỉ hiện khung của loại đang chọn)
    @FXML private VBox boxElectronics;
    @FXML private TextField txtBrand;
    @FXML private TextField txtWarrantyMonths;
    @FXML private VBox boxArt;
    @FXML private TextField txtArtist;
    @FXML private TextField txtCreationYear;
    @FXML private VBox boxVehicle;
    @FXML private TextField txtMake;
    @FXML private TextField txtVehicleModel;
    @FXML private TextField txtManufactureYear;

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
    private final AuthApi authApi = new AuthApi();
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

        MoneyFields.install(txtStartingPrice);
        cbItemType.setItems(FXCollections.observableArrayList(ItemType.values()));
        // Đổi loại sản phẩm → chỉ hiện khung thông số của loại đó
        cbItemType.valueProperty().addListener((obs, oldType, newType) -> showFieldsFor(newType));
        cbCondition.setItems(FXCollections.observableArrayList(ItemForm.CONDITIONS));
        if (!cbItemType.getItems().isEmpty()) {
            cbItemType.getSelectionModel().selectFirst();
        }
        showFieldsFor(cbItemType.getValue());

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
        txtStartingPrice.setText(MoneyInput.format(item.startingPrice()));
        String[] description = ItemForm.splitDescription(item.description());
        cbCondition.setValue(description[0]);
        txtDescription.setText(description[1]);

        Map<String, String> attrs = item.attributes() == null ? Map.of() : item.attributes();
        attributeFields().forEach((key, field) -> field.setText(attrs.getOrDefault(key, "")));

        // Server chỉ cho sửa tên, mô tả, giá; loại và thông số riêng cố định sau khi tạo.
        setEditingExistingItem(true);
        lblItemFormTitle.setText("Sửa sản phẩm: " + item.name());
    }

    @FXML
    private void handleCreateItem() {
        ItemType type = cbItemType.getValue();
        Map<String, String> attrs = collectAttributes(type);
        if (!checkForm(type, attrs)) {
            return;
        }
        itemApi.createItem(type, txtItemName.getText().trim(), currentDescription(),
                        MoneyInput.parse(txtStartingPrice.getText()), attrs)
                .thenAccept(created -> FxThread.run(() -> {
                    handleClearItemForm();
                    showItemMessage("Đã tạo sản phẩm: " + created.name(), false);
                    handleRefresh();
                }))
                .exceptionally(ex -> {
                    FxThread.run(() -> showItemMessage(ErrorMessages.from(ex), true));
                    return null;
                });
    }

    @FXML
    private void handleUpdateItem() {
        ItemDto selected = tblItems.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showItemMessage("Vui lòng chọn một sản phẩm trong bảng để cập nhật.", true);
            return;
        }
        ItemType type = selected.type();
        Map<String, String> attrs = collectAttributes(type);
        if (!checkForm(type, attrs)) {
            return;
        }
        itemApi.updateItem(selected.id(), type, txtItemName.getText().trim(), currentDescription(),
                        MoneyInput.parse(txtStartingPrice.getText()), attrs)
                .thenAccept(updated -> FxThread.run(() -> {
                    showItemMessage("Đã cập nhật sản phẩm: " + updated.name(), false);
                    handleRefresh();
                }))
                .exceptionally(ex -> {
                    FxThread.run(() -> showItemMessage(ErrorMessages.from(ex), true));
                    return null;
                });
    }

    @FXML
    private void handleDeleteItem() {
        ItemDto selected = tblItems.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showItemMessage("Vui lòng chọn sản phẩm cần xóa.", true);
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Bạn chắc chắn muốn xóa sản phẩm \"" + selected.name() + "\"?",
                ButtonType.YES, ButtonType.NO);
        AppStyle.apply(confirm).showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.YES) {
                itemApi.deleteItem(selected.id())
                        .thenAccept(v -> FxThread.run(() -> {
                            showItemMessage("Đã xóa sản phẩm.", false);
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
        cbCondition.setValue(null);
        attributeFields().values().forEach(TextField::clear);
        setEditingExistingItem(false);
        lblItemFormTitle.setText("Thêm sản phẩm mới");
    }

    /** Ô nhập của từng thông số, theo khóa mà server dùng (brand, warrantyMonths...). */
    private Map<String, TextField> attributeFields() {
        Map<String, TextField> fields = new LinkedHashMap<>();
        fields.put("brand", txtBrand);
        fields.put("warrantyMonths", txtWarrantyMonths);
        fields.put("artist", txtArtist);
        fields.put("creationYear", txtCreationYear);
        fields.put("make", txtMake);
        fields.put("model", txtVehicleModel);
        fields.put("manufactureYear", txtManufactureYear);
        return fields;
    }

    private void showFieldsFor(ItemType type) {
        show(boxElectronics, type == ItemType.ELECTRONICS);
        show(boxArt, type == ItemType.ART);
        show(boxVehicle, type == ItemType.VEHICLE);
    }

    private static void show(VBox box, boolean visible) {
        box.setVisible(visible);
        box.setManaged(visible);
    }

    private void setEditingExistingItem(boolean editing) {
        cbItemType.setDisable(editing);
        attributeFields().values().forEach(field -> field.setDisable(editing));
        lblTypeLockedHint.setVisible(editing);
        lblTypeLockedHint.setManaged(editing);
    }

    private Map<String, String> collectAttributes(ItemType type) {
        Map<String, String> raw = new LinkedHashMap<>();
        attributeFields().forEach((key, field) -> raw.put(key, field.getText()));
        return ItemForm.attributes(type, raw);
    }

    private String currentDescription() {
        return ItemForm.composeDescription(cbCondition.getValue(), txtDescription.getText());
    }

    /** Kiểm tra form ở client; báo lỗi tiếng Việt ngay dưới form thay vì gửi lên server. */
    private boolean checkForm(ItemType type, Map<String, String> attrs) {
        List<String> errors = ItemForm.validate(type, txtItemName.getText(), txtStartingPrice.getText(),
                cbCondition.getValue(), attrs);
        String descriptionError = ItemForm.descriptionError(currentDescription());
        if (descriptionError != null) {
            errors.add(descriptionError);
        }
        if (!errors.isEmpty()) {
            showItemMessage(String.join("\n", errors), true);
            return false;
        }
        return true;
    }

    private void showItemMessage(String message, boolean error) {
        lblItemStatus.setStyle(error
                ? "-fx-text-fill: #dc2626; -fx-font-weight: bold;"
                : "-fx-text-fill: #16a34a; -fx-font-weight: bold;");
        lblItemStatus.setText(message);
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
        // Đăng xuất: báo server hủy token rồi về màn đăng nhập (kể cả khi mất mạng).
        authApi.logout().whenComplete((ok, ex) -> FxThread.run(() -> {
            if (onBackCallback != null) {
                onBackCallback.run();
            }
        }));
    }

    /** Chuyển tài khoản sang chế độ mua ngay trong ứng dụng. */
    @FXML
    private void handleSwitchToBuying() {
        authApi.switchRole(Role.BIDDER)
                .thenAccept(user -> FxThread.run(SceneNavigator::routeAfterLogin))
                .exceptionally(ex -> {
                    ErrorMessages.showAlert("Không chuyển được sang chế độ mua", ex);
                    return null;
                });
    }

    @Override
    public void onDisconnected(String reason) {
        // SceneNavigator đã hiện thanh báo mất kết nối, màn hình này không cần làm gì thêm.
    }

    @Override
    public void onReconnected() {
        handleRefresh();
    }
}
