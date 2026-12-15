package com.auction.client.controller;

import com.auction.client.model.SessionContext;
import com.auction.client.network.ServerConnection;
import com.auction.client.service.AuctionApi;
import com.auction.client.util.ErrorMessages;
import com.auction.client.util.Formats;
import com.auction.client.util.FxThread;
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
import java.util.Comparator;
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
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;

public class AuctionDetailController {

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
    private AuctionDto currentAuction;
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

        colTime.setCellValueFactory(c -> new SimpleStringProperty(Formats.timeOnly(c.getValue().placedAt())));
        colBidder.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().bidderId()));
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

        auctionApi.subscribe(auctionId)
                .thenAccept(dto -> FxThread.run(() -> applyAuctionState(dto)))
                .exceptionally(ex -> {
                    ErrorMessages.showAlert("Lỗi tải phiên đấu giá", ex);
                    return null;
                });

        auctionApi.getBidHistory(auctionId)
                .thenAccept(res -> FxThread.run(() -> {
                    List<BidDto> sorted = new ArrayList<>(res.bids());
                    sorted.sort(Comparator.comparing(BidDto::placedAt).reversed());
                    bidItems.setAll(sorted);
                    rebuildChart(res.bids());
                }))
                .exceptionally(ex -> {
                    ErrorMessages.showAlert("Lỗi tải lịch sử đặt giá", ex);
                    return null;
                });
    }

    private void applyAuctionState(AuctionDto dto) {
        this.currentAuction = dto;
        lblTitle.setText("Phiên #" + dto.id());
        lblItemName.setText(dto.item().name());
        lblItemType.setText("Loại sản phẩm: " + dto.item().type());
        lblDescription.setText(dto.item().description());

        if (dto.item().attributes() != null && !dto.item().attributes().isEmpty()) {
            String attrs = dto.item().attributes().entrySet().stream()
                    .map(e -> e.getKey() + ": " + e.getValue())
                    .collect(Collectors.joining(" | "));
            lblAttributes.setText("Thuộc tính: " + attrs);
        } else {
            lblAttributes.setText("Thuộc tính: Không có");
        }

        lblCurrentPrice.setText(Formats.money(dto.currentPrice()));
        lblLeader.setText("Người dẫn đầu: " + (dto.leaderId() != null ? dto.leaderId() : "Chưa có"));
        lblEndTime.setText("Kết thúc lúc: " + Formats.dateTime(dto.endTime()));
        updateStatusBadge(dto.status());
        updateCountdownLabel();
    }

    private void updateStatusBadge(AuctionStatus status) {
        lblStatus.setText(status.name());
        boolean running = status == AuctionStatus.RUNNING;
        lblStatus.setStyle(running
                ? "-fx-background-color: #16a34a; -fx-text-fill: white; -fx-padding: 4 10; -fx-background-radius: 4; -fx-font-weight: bold;"
                : "-fx-background-color: #64748b; -fx-text-fill: white; -fx-padding: 4 10; -fx-background-radius: 4; -fx-font-weight: bold;");
        btnPlaceBid.setDisable(!running);
        btnSetAutoBid.setDisable(!running);
    }

    private void rebuildChart(List<BidDto> bids) {
        priceSeries.getData().clear();
        bids.stream()
                .sorted(Comparator.comparing(BidDto::placedAt))
                .forEach(b -> priceSeries.getData().add(
                        new XYChart.Data<>(b.placedAt().toEpochMilli(), b.amount())));
    }

    private void registerRealtimeListeners() {
        unsubscribers.add(conn.on(EventType.BID_PLACED, this::onBidPlaced));
        unsubscribers.add(conn.on(EventType.AUCTION_EXTENDED, this::onAuctionExtended));
        unsubscribers.add(conn.on(EventType.AUCTION_FINISHED, this::onAuctionFinished));
        unsubscribers.add(conn.on(EventType.AUCTION_CANCELED, this::onAuctionCanceled));
    }

    private void onBidPlaced(ServerEvent event) {
        BidPlacedPayload data = event.payloadAs(BidPlacedPayload.class);
        if (!data.auctionId().equals(auctionId)) return;

        BidDto bid = data.bid();
        lblCurrentPrice.setText(Formats.money(data.currentPrice()));
        lblLeader.setText("Người dẫn đầu: " + (data.leaderId() != null ? data.leaderId() : bid.bidderId()));
        bidItems.add(0, bid);
        priceSeries.getData().add(new XYChart.Data<>(bid.placedAt().toEpochMilli(), bid.amount()));

        if (currentAuction != null && data.endTime() != null) {
            currentAuction = new AuctionDto(
                    currentAuction.id(), currentAuction.item(), currentAuction.sellerId(),
                    currentAuction.status(), data.currentPrice(), data.leaderId(),
                    currentAuction.startTime(), data.endTime(), currentAuction.bidCount() + 1,
                    currentAuction.sellerName(), bid.bidderName()
            );
            lblEndTime.setText("Kết thúc lúc: " + Formats.dateTime(data.endTime()));
        }
        lblNotice.setText("Có lượt đặt giá mới: " + Formats.money(bid.amount()) + " từ " + bid.bidderId());
    }

    private void onAuctionExtended(ServerEvent event) {
        AuctionExtendedPayload data = event.payloadAs(AuctionExtendedPayload.class);
        if (!data.auctionId().equals(auctionId) || currentAuction == null) return;

        currentAuction = new AuctionDto(
                currentAuction.id(), currentAuction.item(), currentAuction.sellerId(),
                currentAuction.status(), currentAuction.currentPrice(), currentAuction.leaderId(),
                currentAuction.startTime(), data.newEndTime(), currentAuction.bidCount(),
                currentAuction.sellerName(), currentAuction.leaderName()
        );
        lblEndTime.setText("Kết thúc lúc: " + Formats.dateTime(data.newEndTime()));
        lblNotice.setText("Anti-sniping: Phiên đấu giá vừa được gia hạn thêm thời gian!");
    }

    private void onAuctionFinished(ServerEvent event) {
        AuctionFinishedPayload data = event.payloadAs(AuctionFinishedPayload.class);
        if (!data.auctionId().equals(auctionId)) return;

        updateStatusBadge(AuctionStatus.FINISHED);
        String winner = data.winnerId() != null ? data.winnerId() : "Không có người thắng";
        lblNotice.setText("Phiên đã kết thúc! Người thắng: " + winner + " - Giá chốt: " + Formats.money(data.finalPrice()));
    }

    private void onAuctionCanceled(ServerEvent event) {
        AuctionLifecyclePayload data = event.payloadAs(AuctionLifecyclePayload.class);
        if (!data.auctionId().equals(auctionId)) return;

        updateStatusBadge(AuctionStatus.CANCELED);
        lblNotice.setText("Phiên đấu giá đã bị hủy lúc " + Formats.timeOnly(data.occurredAt()));
    }

    private void startCountdownTimer() {
        countdownTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> updateCountdownLabel()));
        countdownTimer.setCycleCount(Animation.INDEFINITE);
        countdownTimer.play();
    }

    private void updateCountdownLabel() {
        if (currentAuction == null) return;
        if (currentAuction.status() != AuctionStatus.RUNNING) {
            lblCountdown.setText("Đã đóng");
            return;
        }
        lblCountdown.setText(Formats.countdown(currentAuction.endTime(), SessionContext.estimatedServerNow()));
    }

    @FXML
    private void handlePlaceBid() {
        lblBidError.setText("");
        try {
            BigDecimal amount = new BigDecimal(txtBidAmount.getText().trim());
            btnPlaceBid.setDisable(true);
            auctionApi.placeBid(auctionId, amount)
                    .thenAccept(bid -> FxThread.run(() -> {
                        txtBidAmount.clear();
                        btnPlaceBid.setDisable(false);
                    }))
                    .exceptionally(ex -> {
                        FxThread.run(() -> {
                            btnPlaceBid.setDisable(false);
                            lblBidError.setText(ErrorMessages.from(ex));
                        });
                        return null;
                    });
        } catch (NumberFormatException e) {
            lblBidError.setText("Vui lòng nhập số tiền hợp lệ.");
        }
    }

    @FXML
    private void handleSetAutoBid() {
        lblAutoBidError.setText("");
        BigDecimal maxBid;
        BigDecimal increment;
        try {
            maxBid = new BigDecimal(txtMaxBid.getText().trim());
            increment = new BigDecimal(txtIncrement.getText().trim());
        } catch (NumberFormatException e) {
            lblAutoBidError.setText("Giá tối đa và bước giá phải là số hợp lệ.");
            return;
        }
        if (maxBid.signum() <= 0 || increment.signum() <= 0) {
            lblAutoBidError.setText("Giá tối đa và bước giá phải lớn hơn 0.");
            return;
        }
        btnSetAutoBid.setDisable(true);
        auctionApi.setAutoBid(auctionId, maxBid, increment)
                .thenAccept(res -> FxThread.run(() -> {
                    btnSetAutoBid.setDisable(false);
                    lblAutoBidStatus.setText("Auto-Bid đang bật: tối đa " + Formats.money(res.maxBid())
                            + ", mỗi lần +" + Formats.money(res.increment()));
                }))
                .exceptionally(ex -> {
                    FxThread.run(() -> {
                        btnSetAutoBid.setDisable(false);
                        lblAutoBidError.setText(ErrorMessages.from(ex));
                    });
                    return null;
                });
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