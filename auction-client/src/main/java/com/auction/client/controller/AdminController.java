package com.auction.client.controller;

import com.auction.client.model.SessionContext;
import com.auction.client.service.AdminApi;
import com.auction.client.service.AuctionApi;
import com.auction.client.util.ErrorMessages;
import com.auction.client.util.Formats;
import com.auction.client.util.FxThread;
import com.auction.contract.dto.AuctionDto;
import com.auction.contract.dto.UserDto;
import com.auction.contract.vocab.AuctionStatus;
import java.util.List;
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

public class AdminController {

    @FXML private Label lblUserInfo;

    // Tab 1: Quản lý người dùng
    @FXML private Label lblUserCount;
    @FXML private TableView<UserDto> tblUsers;
    @FXML private TableColumn<UserDto, String> colUserId;
    @FXML private TableColumn<UserDto, String> colUsername;
    @FXML private TableColumn<UserDto, String> colEmail;
    @FXML private TableColumn<UserDto, String> colRole;

    // Tab 2: Giám sát phiên đấu giá
    @FXML private ComboBox<String> cbStatusFilter;
    @FXML private TableView<AuctionDto> tblAuctions;
    @FXML private TableColumn<AuctionDto, String> colAucId;
    @FXML private TableColumn<AuctionDto, String> colAucItem;
    @FXML private TableColumn<AuctionDto, String> colAucSeller;
    @FXML private TableColumn<AuctionDto, String> colAucStatus;
    @FXML private TableColumn<AuctionDto, String> colAucPrice;
    @FXML private TableColumn<AuctionDto, String> colAucEnd;
    @FXML private Label lblAdminStatus;

    private final AdminApi adminApi = new AdminApi();
    private final AuctionApi auctionApi = new AuctionApi();
    private final ObservableList<UserDto> users = FXCollections.observableArrayList();
    private final ObservableList<AuctionDto> auctions = FXCollections.observableArrayList();

    private Runnable onBackCallback;
    private Consumer<String> onOpenDetailCallback;

    @FXML
    public void initialize() {
        UserDto current = SessionContext.currentUser();
        if (current != null) {
            lblUserInfo.setText(current.username() + " (" + current.role() + ")");
        }

        // Bảng người dùng
        colUserId.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().id()));
        colUsername.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().username()));
        colEmail.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().email()));
        colRole.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().role())));
        tblUsers.setItems(users);

        // Bộ lọc trạng thái phiên
        cbStatusFilter.setItems(FXCollections.observableArrayList(
                "TẤT CẢ", "OPEN", "RUNNING", "FINISHED", "PAID", "CANCELED"
        ));
        cbStatusFilter.getSelectionModel().selectFirst();
        cbStatusFilter.valueProperty().addListener((obs, oldVal, newVal) -> loadAuctionsByFilter());

        // Bảng phiên đấu giá
        colAucId.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().id()));
        colAucItem.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().item().name()));
        colAucSeller.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().sellerId()));
        colAucStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().status().name()));
        colAucPrice.setCellValueFactory(c -> new SimpleStringProperty(Formats.money(c.getValue().currentPrice())));
        colAucEnd.setCellValueFactory(c -> new SimpleStringProperty(Formats.dateTime(c.getValue().endTime())));
        tblAuctions.setItems(auctions);

        handleRefresh();
    }

    public void setCallbacks(Runnable onBack, Consumer<String> onOpenDetail) {
        this.onBackCallback = onBack;
        this.onOpenDetailCallback = onOpenDetail;
    }

    @FXML
    private void handleRefresh() {
        adminApi.listUsers()
                .thenAccept(res -> FxThread.run(() -> {
                    List<UserDto> list = res.users();
                    users.setAll(list);
                    lblUserCount.setText("Tổng: " + list.size() + " tài khoản");
                }))
                .exceptionally(ex -> {
                    ErrorMessages.showAlert("Lỗi tải danh sách người dùng", ex);
                    return null;
                });

        loadAuctionsByFilter();
    }

    private void loadAuctionsByFilter() {
        String selected = cbStatusFilter.getValue();
        AuctionStatus filter = null;
        if (selected != null && !"TẤT CẢ".equals(selected)) {
            filter = AuctionStatus.valueOf(selected);
        }

        auctionApi.listAuctions(filter, false)
                .thenAccept(res -> FxThread.run(() -> auctions.setAll(res.auctions())))
                .exceptionally(ex -> {
                    ErrorMessages.showAlert("Lỗi tải danh sách phiên đấu giá", ex);
                    return null;
                });
    }

    @FXML
    private void handleOpenDetail() {
        AuctionDto selected = tblAuctions.getSelectionModel().getSelectedItem();
        if (selected == null) {
            lblAdminStatus.setText("Vui lòng chọn một phiên đấu giá trong bảng.");
            return;
        }
        if (onOpenDetailCallback != null) {
            onOpenDetailCallback.accept(selected.id());
        }
    }

    @FXML
    private void handleForceCancel() {
        AuctionDto selected = tblAuctions.getSelectionModel().getSelectedItem();
        if (selected == null) {
            lblAdminStatus.setText("Vui lòng chọn phiên cần hủy khẩn cấp.");
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Bạn chắc chắn muốn hủy khẩn cấp phiên #" + selected.id() + "?",
                ButtonType.YES, ButtonType.NO);
        confirm.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.YES) {
                auctionApi.cancelAuction(selected.id())
                        .thenAccept(canceled -> FxThread.run(() -> {
                            lblAdminStatus.setText("Admin đã hủy phiên #" + canceled.id());
                            loadAuctionsByFilter();
                        }))
                        .exceptionally(ex -> {
                            ErrorMessages.showAlert("Không thể hủy phiên", ex);
                            return null;
                        });
            }
        });
    }

    @FXML
    private void handleBack() {
        if (onBackCallback != null) {
            onBackCallback.run();
        }
    }
}