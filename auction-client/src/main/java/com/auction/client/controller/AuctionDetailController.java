package com.auction.client.controller;

import com.auction.client.model.LiveAuction;
import com.auction.client.model.MoneyInput;
import com.auction.client.model.SessionContext;
import com.auction.client.network.ConnectionListener;
import com.auction.client.network.ServerConnection;
import com.auction.client.service.AuctionApi;
import com.auction.client.util.ErrorMessages;
import com.auction.client.util.Formats;
import com.auction.client.util.FxThread;
import com.auction.client.util.MoneyFields;
import com.auction.client.view.AppStyle;
import com.auction.contract.dto.AuctionDto;
import com.auction.contract.dto.BidDto;
import com.auction.contract.dto.UserDto;
import com.auction.contract.event.AuctionExtendedPayload;
import com.auction.contract.event.AuctionFinishedPayload;
import com.auction.contract.event.AuctionLifecyclePayload;
import com.auction.contract.event.BidPlacedPayload;
import com.auction.contract.protocol.EventType;
import com.auction.contract.protocol.ServerEvent;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.contract.vocab.Role;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;

/**
 * Màn hình đấu giá trực tiếp. Controller chỉ nhận thao tác và vẽ lại; việc ghép ảnh chụp, lịch sử
 * và event realtime nằm ở {@link LiveAuction}.
 */
public class AuctionDetailController implements ConnectionListener {

    @FXML private Label lblTitle;
    @FXML private Label lblStatus;
    @FXML private Label lblUserInfo;
    @FXML private Label lblItemName;
    @FXML private Label lblItemType;
    @FXML private Label lblDescription;
    @FXML private Label lblAttributes;

    @FXML private Label lblCurrentPrice;
    @FXML private Label lblLeader;
    @FXML private Label lblCountdown;
    @FXML private Label lblEndTime;
    @FXML private Label lblNotice;
    @FXML private Button btnPay;

    @FXML private VBox boxBidControls;
    @FXML private TextField txtBidAmount;
    @FXML private Button btnPlaceBid;
    @FXML private Label lblBidError;

    @FXML private TextField txtMaxBid;
    @FXML private TextField txtIncrement;
    @FXML private Button btnSetAutoBid;
    @FXML private Button btnRemoveAutoBid;
    @FXML private Label lblAutoBidError;
    @FXML private Label lblAutoBidStatus;

    @FXML private LineChart<Number, Number> priceChart;
    @FXML private NumberAxis timeAxis;
    @FXML private NumberAxis priceAxis;

    @FXML private TableView<BidDto> tblBids;
    @FXML private TableColumn<BidDto, String> colTime;
    @FXML private TableColumn<BidDto, String> colBidder;
    @FXML private TableColumn<BidDto, String> colAmount;

    private final AuctionApi auctionApi = new AuctionApi();
    private final ServerConnection conn = ServerConnection.getInstance();
    private final ObservableList<BidDto> bidItems = FXCollections.observableArrayList();
    private final XYChart.Series<Number, Number> priceSeries = new XYChart.Series<>();
    private final List<Runnable> unsubscribers = new ArrayList<>();

    private String auctionId;
    private LiveAuction live = new LiveAuction();
    private boolean online = true;
    private boolean placingBid;
    private boolean settingAutoBid;
    private boolean paying;
    private Timeline countdownTimer;
    private Runnable onBackCallback;

    @FXML
    public void initialize() {
        UserDto user = SessionContext.currentUser();
        if (user != null) {
            lblUserInfo.setText(user.username() + " (" + user.role() + ")");
            boolean isBidder = user.role() == Role.BIDDER;
            boxBidControls.setVisible(isBidder);
            boxBidControls.setManaged(isBidder);
        }

        MoneyFields.install(txtBidAmount, txtMaxBid, txtIncrement);

        colTime.setCellValueFactory(c -> new SimpleStringProperty(Formats.timeOnly(c.getValue().placedAt())));
        colBidder.setCellValueFactory(c -> new SimpleStringProperty(displayName(c.getValue())));
        colAmount.setCellValueFactory(c -> new SimpleStringProperty(Formats.money(c.getValue().amount())));
        tblBids.setItems(bidItems);

        priceChart.getData().add(priceSeries);
        timeAxis.setTickLabelFormatter(new StringConverter<>() {
            @Override
            public String toString(Number object) {
                return Formats.timeOnly(Instant.ofEpochMilli(object.longValue()));
            }

            @Override
            public Number fromString(String string) {
                return 0;
            }
        });

        startCountdownTimer();
    }

    public void loadAuction(String auctionId, Runnable onBack) {
        this.auctionId = auctionId;
        this.onBackCallback = onBack;
        cleanupListeners();
        registerRealtimeListeners();

        reload();
    }

    /** Đăng ký event trước, lấy lịch sử sau nên không lỡ bid nào; LiveAuction tự loại bid trùng. */
    private void reload() {
        auctionApi.subscribe(auctionId)
                .thenAccept(dto -> FxThread.run(() -> {
                    live.applySnapshot(dto);
                    render();
                }))
                .exceptionally(ex -> {
                    ErrorMessages.showAlert("Lỗi tải phiên đấu giá", ex);
                    return null;
                });

        auctionApi.getBidHistory(auctionId)
                .thenAccept(res -> FxThread.run(() -> {
                    live.applyHistory(res.bids());
                    render();
                }))
                .exceptionally(ex -> {
                    ErrorMessages.showAlert("Lỗi tải lịch sử đặt giá", ex);
                    return null;
                });
    }

    // ---------- vẽ màn hình từ LiveAuction ----------

    private void render() {
        renderBids();
        renderControls();
        if (!live.isLoaded()) {
            return;
        }
        AuctionDto dto = live.snapshot();
        lblTitle.setText("Phiên: " + dto.item().name());
        lblItemName.setText(dto.item().name());
        lblItemType.setText("Loại sản phẩm: " + dto.item().type() + " | Người bán: " + dto.sellerName());
        lblDescription.setText(dto.item().description());
        lblAttributes.setText("Thuộc tính: " + describeAttributes(dto));

        lblCurrentPrice.setText(Formats.money(live.price()));
        lblLeader.setText((isDecided() ? "Người thắng: " : "Người dẫn đầu: ")
                + live.leaderName().orElse("Chưa có"));
        lblEndTime.setText("Bắt đầu lúc: " + Formats.dateTime(dto.startTime())
                + "\nKết thúc lúc: " + Formats.dateTime(live.endTime()));
        renderStatusBadge();
        updateCountdownLabel();
    }

    private boolean isDecided() {
        return live.status() == AuctionStatus.FINISHED || live.status() == AuctionStatus.PAID;
    }

    private static String describeAttributes(AuctionDto dto) {
        if (dto.item().attributes() == null || dto.item().attributes().isEmpty()) {
            return "Không có";
        }
        return dto.item().attributes().entrySet().stream()
                .map(e -> e.getKey() + ": " + e.getValue())
                .collect(Collectors.joining(" | "));
    }

    private void renderStatusBadge() {
        lblStatus.setText(live.status().name());
        String color = live.isRunning() ? "#16a34a" : "#64748b";
        lblStatus.setStyle("-fx-background-color: " + color + "; -fx-text-fill: white; "
                + "-fx-padding: 4 10; -fx-background-radius: 4; -fx-font-weight: bold;");
    }

    private void renderControls() {
        boolean canBid = online && live.isRunning();
        btnPlaceBid.setDisable(!canBid || placingBid);
        btnSetAutoBid.setDisable(!canBid || settingAutoBid);
        btnRemoveAutoBid.setDisable(!canBid);

        boolean canPay = live.canBePaidBy(SessionContext.currentUser());
        btnPay.setVisible(canPay);
        btnPay.setManaged(canPay);
        btnPay.setDisable(!online || paying);
    }

    /** Bảng: mới nhất ở trên. Biểu đồ: theo giá tăng dần. Trường hợp thường gặp chỉ thêm phần mới. */
    private void renderBids() {
        List<BidDto> ascending = live.bidsAscending();
        int shown = bidItems.size();
        boolean onlyAppended = shown <= ascending.size()
                && (shown == 0 || ascending.get(shown - 1).id().equals(bidItems.get(0).id()));
        if (!onlyAppended) {
            bidItems.clear();
            priceSeries.getData().clear();
            shown = 0;
        }
        List<BidDto> added = new ArrayList<>(ascending.subList(shown, ascending.size()));
        for (BidDto bid : added) {
            priceSeries.getData().add(
                    new XYChart.Data<>(bid.placedAt().toEpochMilli(), bid.amount()));
        }
        Collections.reverse(added);
        bidItems.addAll(0, added);
    }

    private static String displayName(BidDto bid) {
        return bid.bidderName() != null ? bid.bidderName() : bid.bidderId();
    }

    // ---------- event realtime ----------

    private void registerRealtimeListeners() {
        unsubscribers.add(conn.on(EventType.AUCTION_STARTED, this::onAuctionStarted));
        unsubscribers.add(conn.on(EventType.BID_PLACED, this::onBidPlaced));
        unsubscribers.add(conn.on(EventType.AUCTION_EXTENDED, this::onAuctionExtended));
        unsubscribers.add(conn.on(EventType.AUCTION_FINISHED, this::onAuctionFinished));
        unsubscribers.add(conn.on(EventType.AUCTION_CANCELED, this::onAuctionCanceled));
    }

    private void onAuctionStarted(ServerEvent event) {
        AuctionLifecyclePayload data = event.payloadAs(AuctionLifecyclePayload.class);
        if (!data.auctionId().equals(auctionId)) return;

        live.applyStarted();
        lblNotice.setText("Phiên đã bắt đầu, mời đặt giá!");
        render();
    }

    private void onBidPlaced(ServerEvent event) {
        BidPlacedPayload data = event.payloadAs(BidPlacedPayload.class);
        if (!data.auctionId().equals(auctionId)) return;

        live.applyBidPlaced(data);
        if (live.status() == AuctionStatus.RUNNING) {
            live.leaderName().ifPresent(leader -> lblNotice.setText(
                    "Giá mới nhất: " + Formats.money(live.price()) + " từ " + leader));
        }
        render();
    }

    private void onAuctionExtended(ServerEvent event) {
        AuctionExtendedPayload data = event.payloadAs(AuctionExtendedPayload.class);
        if (!data.auctionId().equals(auctionId)) return;

        live.applyExtended(data);
        lblNotice.setText("Anti-sniping: Phiên đấu giá vừa được gia hạn thêm thời gian!");
        render();
    }

    private void onAuctionFinished(ServerEvent event) {
        AuctionFinishedPayload data = event.payloadAs(AuctionFinishedPayload.class);
        if (!data.auctionId().equals(auctionId)) return;

        live.applyFinished(data);
        lblNotice.setText(live.leaderName()
                .map(winner -> "Phiên đã kết thúc! Người thắng: " + winner
                        + " - Giá chốt: " + Formats.money(live.price()))
                .orElse("Phiên đã kết thúc, không có người đặt giá."));
        render();
    }

    private void onAuctionCanceled(ServerEvent event) {
        AuctionLifecyclePayload data = event.payloadAs(AuctionLifecyclePayload.class);
        if (!data.auctionId().equals(auctionId)) return;

        live.applyCanceled();
        lblNotice.setText("Phiên đấu giá đã bị hủy lúc " + Formats.timeOnly(data.occurredAt()));
        render();
    }

    // ---------- mất / có lại kết nối ----------

    @Override
    public void onDisconnected(String reason) {
        online = false;
        renderControls();
    }

    /** Server không nhớ đăng ký theo dõi của kết nối cũ, nên phải đăng ký và tải lại. */
    @Override
    public void onReconnected() {
        online = true;
        renderControls();
        reload();
    }

    private void startCountdownTimer() {
        countdownTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> updateCountdownLabel()));
        countdownTimer.setCycleCount(Animation.INDEFINITE);
        countdownTimer.play();
    }

    private void updateCountdownLabel() {
        if (!live.isLoaded()) return;
        Instant now = SessionContext.estimatedServerNow();
        lblCountdown.setText(switch (live.status()) {
            case OPEN -> now.isBefore(live.snapshot().startTime())
                    ? "Chưa bắt đầu (còn " + Formats.countdown(live.snapshot().startTime(), now) + ")"
                    : "Sắp bắt đầu...";
            case RUNNING -> Formats.countdown(live.endTime(), now);
            case FINISHED, PAID -> "Đã kết thúc";
            case CANCELED -> "Đã hủy";
        });
    }

    @FXML
    private void handlePlaceBid() {
        lblBidError.setText("");
        BigDecimal amount = MoneyInput.parse(txtBidAmount.getText());
        if (amount == null) {
            lblBidError.setText("Vui lòng nhập số tiền hợp lệ.");
            return;
        }
        placingBid = true;
        renderControls();
        auctionApi.placeBid(auctionId, amount)
                .whenComplete((bid, ex) -> FxThread.run(() -> {
                    placingBid = false;
                    renderControls();
                    if (ex == null) {
                        txtBidAmount.clear();
                    } else {
                        lblBidError.setText(ErrorMessages.from(ex));
                    }
                }));
    }

    @FXML
    private void handleSetAutoBid() {
        lblAutoBidError.setText("");
        BigDecimal maxBid = MoneyInput.parse(txtMaxBid.getText());
        BigDecimal increment = MoneyInput.parse(txtIncrement.getText());
        if (maxBid == null || increment == null) {
            lblAutoBidError.setText("Giá tối đa và bước giá phải là số hợp lệ.");
            return;
        }
        if (maxBid.signum() <= 0 || increment.signum() <= 0) {
            lblAutoBidError.setText("Giá tối đa và bước giá phải lớn hơn 0.");
            return;
        }
        settingAutoBid = true;
        renderControls();
        auctionApi.setAutoBid(auctionId, maxBid, increment)
                .whenComplete((res, ex) -> FxThread.run(() -> {
                    settingAutoBid = false;
                    renderControls();
                    if (ex == null) {
                        lblAutoBidStatus.setText("Auto-Bid đang bật: tối đa " + Formats.money(res.maxBid())
                                + ", mỗi lần +" + Formats.money(res.increment()));
                    } else {
                        lblAutoBidError.setText(ErrorMessages.from(ex));
                    }
                }));
    }


    @FXML
    private void handleRemoveAutoBid() {
        lblAutoBidError.setText("");
        auctionApi.removeAutoBid(auctionId)
                .thenAccept(v -> FxThread.run(() -> lblAutoBidStatus.setText("Đã tắt Auto-Bid.")))
                .exceptionally(ex -> {
                    FxThread.run(() -> lblAutoBidError.setText(ErrorMessages.from(ex)));
                    return null;
                });
    }


    /** Người thắng (hoặc Admin) xác nhận thanh toán: FINISHED → PAID. */
    @FXML
    private void handlePay() {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Xác nhận đã thanh toán " + Formats.money(live.price()) + " cho sản phẩm \""
                        + live.snapshot().item().name() + "\"?",
                ButtonType.YES, ButtonType.NO);
        confirm.setHeaderText(null);
        if (AppStyle.apply(confirm).showAndWait().orElse(ButtonType.NO) == ButtonType.YES) {
            pay();
        }
    }

    private void pay() {
        paying = true;
        renderControls();
        auctionApi.payAuction(auctionId)
                .whenComplete((paid, ex) -> FxThread.run(() -> {
                    paying = false;
                    if (ex == null) {
                        live.applySnapshot(paid);
                        lblNotice.setText("Đã thanh toán thành công.");
                    } else {
                        ErrorMessages.showAlert("Không thanh toán được", ex);
                    }
                    render();
                }));
    }

    @FXML
    private void handleBack() {
        cleanup();
        if (onBackCallback != null) {
            onBackCallback.run();
        }
    }

    public void cleanup() {
        if (countdownTimer != null) {
            countdownTimer.stop();
        }
        cleanupListeners();
        if (auctionId != null) {
            auctionApi.unsubscribe(auctionId);
        }
    }

    private void cleanupListeners() {
        unsubscribers.forEach(Runnable::run);
        unsubscribers.clear();
    }
}