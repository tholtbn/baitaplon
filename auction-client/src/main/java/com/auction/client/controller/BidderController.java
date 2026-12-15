package com.auction.client.controller;

import com.auction.client.model.SessionContext;
import com.auction.client.network.ConnectionListener;
import com.auction.client.service.AuctionApi;
import com.auction.client.service.AuthApi;
import com.auction.client.util.ErrorMessages;
import com.auction.client.util.Formats;
import com.auction.client.util.FxThread;
import com.auction.client.view.SceneNavigator;
import com.auction.contract.dto.AuctionDto;
import com.auction.contract.dto.UserDto;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.contract.vocab.Role;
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

/**
 * Màn hình chính của Bidder: danh sách phiên đấu giá lấy từ server (LIST_AUCTIONS). Chọn một phiên
 * để vào màn hình đấu giá trực tiếp.
 */
public class BidderController implements ConnectionListener {

    private static final String ALL = "TẤT CẢ";

    @FXML private Label lblUserInfo;
    @FXML private ComboBox<String> cbStatusFilter;
    @FXML private TableView<AuctionDto> tblAuctions;
    @FXML private TableColumn<AuctionDto, String> colItem;
    @FXML private TableColumn<AuctionDto, String> colType;
    @FXML private TableColumn<AuctionDto, String> colStatus;
    @FXML private TableColumn<AuctionDto, String> colPrice;
    @FXML private TableColumn<AuctionDto, String> colBids;
    @FXML private TableColumn<AuctionDto, String> colEnd;
    @FXML private Label lblStatus;

    private final AuctionApi auctionApi = new AuctionApi();
    private final AuthApi authApi = new AuthApi();
    private final ObservableList<AuctionDto> auctions = FXCollections.observableArrayList();

    private Runnable onLogoutCallback;
    private Consumer<String> onOpenDetailCallback;

    @FXML
    public void initialize() {
        UserDto user = SessionContext.currentUser();
        if (user != null) {
            lblUserInfo.setText(user.username() + " (" + user.role() + ")");
        }

        ObservableList<String> filters = FXCollections.observableArrayList(ALL);
        for (AuctionStatus status : AuctionStatus.values()) {
            filters.add(status.name());
        }
        cbStatusFilter.setItems(filters);
        cbStatusFilter.getSelectionModel().select(AuctionStatus.RUNNING.name());
        cbStatusFilter.valueProperty().addListener((obs, oldVal, newVal) -> handleRefresh());

        colItem.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().item().name()));
        colType.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().item().type())));
        colStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().status().name()));
        colPrice.setCellValueFactory(c -> new SimpleStringProperty(Formats.money(c.getValue().currentPrice())));
        colBids.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().bidCount())));
        colEnd.setCellValueFactory(c -> new SimpleStringProperty(Formats.dateTime(c.getValue().endTime())));
        tblAuctions.setItems(auctions);
        tblAuctions.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                handleOpenDetail();
            }
        });

        handleRefresh();
    }

    public void setCallbacks(Runnable onLogout, Consumer<String> onOpenDetail) {
        this.onLogoutCallback = onLogout;
        this.onOpenDetailCallback = onOpenDetail;
    }

    @FXML
    private void handleRefresh() {
        String selected = cbStatusFilter.getValue();
        AuctionStatus filter = selected == null || ALL.equals(selected) ? null : AuctionStatus.valueOf(selected);
        lblStatus.setText("");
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
            lblStatus.setText("Vui lòng chọn một phiên trong bảng.");
            return;
        }
        if (onOpenDetailCallback != null) {
            onOpenDetailCallback.accept(selected.id());
        }
    }

    /** Chuyển tài khoản sang chế độ bán ngay trong ứng dụng (không cần đăng ký tài khoản khác). */
    @FXML
    private void handleSwitchToSelling() {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Chuyển sang chế độ bán? Các Auto-Bid đang bật của bạn sẽ bị tắt; những giá đã đặt vẫn giữ nguyên.",
                ButtonType.YES, ButtonType.NO);
        confirm.setHeaderText(null);
        if (confirm.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) {
            return;
        }
        authApi.switchRole(Role.SELLER)
                .thenAccept(user -> FxThread.run(SceneNavigator::routeAfterLogin))
                .exceptionally(ex -> {
                    ErrorMessages.showAlert("Không chuyển được sang chế độ bán", ex);
                    return null;
                });
    }

    @FXML
    private void handleLogout() {
        // Báo server hủy token; dù thành công hay lỗi mạng vẫn quay về màn đăng nhập.
        authApi.logout().whenComplete((ok, ex) -> FxThread.run(() -> {
            if (onLogoutCallback != null) {
                onLogoutCallback.run();
            }
        }));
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
