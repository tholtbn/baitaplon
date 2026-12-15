package com.auction.client.view;

import com.auction.client.controller.AdminController;
import com.auction.client.controller.AuctionDetailController;
import com.auction.client.controller.BidderController;
import com.auction.client.controller.LoginController;
import com.auction.client.controller.SellerController;
import com.auction.client.model.SessionContext;
import com.auction.client.network.ConnectionListener;
import com.auction.client.network.ServerConnection;
import com.auction.client.service.AuctionApi;
import com.auction.client.util.ErrorMessages;
import com.auction.client.util.FxThread;
import com.auction.contract.dto.UserDto;
import com.auction.contract.vocab.AuctionStatus;
import java.io.IOException;
import java.net.URL;
import java.util.function.Consumer;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

public final class SceneNavigator {
    private static Stage primaryStage;
    private static Object activeController;
    private static Label offlineBanner;
    private static boolean online = true;

    private SceneNavigator() {}

    public static void init(Stage stage) {
        primaryStage = stage;
        ServerConnection.getInstance().addConnectionListener(new ConnectionListener() {
            @Override
            public void onDisconnected(String reason) {
                handleDisconnected(reason);
            }

            @Override
            public void onReconnected() {
                handleReconnected();
            }
        });
    }

    private static void handleDisconnected(String reason) {
        setOnline(false);
        if (SessionContext.isLoggedIn() && activeController instanceof ConnectionListener screen) {
            screen.onDisconnected(reason);
        }
    }

    /**
     * Server khởi động lại thì token cũ mất hiệu lực. Thử một lệnh cần đăng nhập: còn hiệu lực thì cho
     * màn hình hiện tại tải lại, hết hiệu lực thì về màn đăng nhập kèm lời giải thích.
     */
    private static void handleReconnected() {
        setOnline(true);
        String token = SessionContext.token();
        if (token == null) {
            return;
        }
        new AuctionApi().listAuctions(AuctionStatus.OPEN, true)
                .whenComplete((ok, ex) -> FxThread.run(() -> {
                    if (!token.equals(SessionContext.token())) {
                        return; // người dùng đã đăng xuất hoặc đăng nhập lại trong lúc chờ
                    }
                    if (ErrorMessages.isUnauthenticated(ex)) {
                        showLogin("Máy chủ đã khởi động lại hoặc tài khoản không còn hiệu lực. "
                                + "Vui lòng đăng nhập lại.");
                    } else if (ex == null && activeController instanceof ConnectionListener screen) {
                        screen.onReconnected();
                    }
                }));
    }

    private static void setOnline(boolean value) {
        online = value;
        if (offlineBanner != null) {
            boolean show = !online && SessionContext.isLoggedIn();
            offlineBanner.setVisible(show);
            offlineBanner.setManaged(show);
        }
    }

    private static Label createOfflineBanner() {
        Label banner = new Label("Mất kết nối tới máy chủ. Đang tự kết nối lại...");
        banner.getStyleClass().add("offline-banner");
        banner.setMaxWidth(Double.MAX_VALUE);
        banner.setAlignment(Pos.CENTER);
        return banner;
    }

    public static void navigate(String fxmlPath, String title) {
        navigate(fxmlPath, title, null);
    }

    public static <T> void navigate(String fxmlPath, String title, Consumer<T> controllerInit) {
        try {
            if (activeController instanceof AuctionDetailController detailCtrl) {
                detailCtrl.cleanup();
            }

            URL resource = SceneNavigator.class.getResource(fxmlPath);
            if (resource == null) {
                throw new IllegalArgumentException("Không tìm thấy FXML: " + fxmlPath);
            }
            FXMLLoader loader = new FXMLLoader(resource);
            Parent root = loader.load();

            T controller = loader.getController();
            activeController = controller;

            if (controllerInit != null) {
                controllerInit.accept(controller);
            }

            offlineBanner = createOfflineBanner();
            setOnline(online);
            BorderPane shell = new BorderPane(root);
            shell.setTop(offlineBanner);
            if (!online && controller instanceof ConnectionListener screen) {
                screen.onDisconnected("Mất kết nối tới máy chủ");
            }

            Scene scene = new Scene(shell);
            URL css = SceneNavigator.class.getResource("/css/style.css");
            if (css != null) {
                scene.getStylesheets().add(css.toExternalForm());
            }

            primaryStage.setTitle(title);
            primaryStage.setScene(scene);
            primaryStage.show();
        } catch (IOException e) {
            throw new RuntimeException("Lỗi nạp màn hình: " + fxmlPath, e);
        }
    }

    public static void showLogin() {
        showLogin("");
    }

    private static void showLogin(String message) {
        SessionContext.clear();
        navigate("/fxml/login.fxml", "Online Auction - Đăng nhập",
                (LoginController ctrl) -> ctrl.showMessage(message));
    }

    public static void routeAfterLogin() {
        setOnline(ServerConnection.getInstance().isConnected());
        UserDto user = SessionContext.currentUser();
        if (user == null) {
            showLogin();
            return;
        }
        switch (user.role()) {
            case SELLER -> showSellerDashboard();
            case ADMIN -> showAdminDashboard();
            case BIDDER -> showBidderDashboard();
        }
    }

    /** Màn hình chính của Bidder: danh sách phiên; chọn phiên để vào đấu giá, "Quay lại" về đây. */
    public static void showBidderDashboard() {
        navigate("/fxml/bidder-view.fxml", "Online Auction - Sàn Đấu Giá",
                (BidderController ctrl) -> ctrl.setCallbacks(
                        SceneNavigator::showLogin,
                        auctionId -> showAuctionDetail(auctionId, SceneNavigator::showBidderDashboard)
                ));
    }

    public static void showSellerDashboard() {
        navigate("/fxml/seller-view.fxml", "Online Auction - Kênh Người Bán",
                (SellerController ctrl) -> ctrl.setCallbacks(
                        SceneNavigator::showLogin,
                        auctionId -> showAuctionDetail(auctionId, SceneNavigator::showSellerDashboard)
                ));
    }

    public static void showAdminDashboard() {
        navigate("/fxml/admin-view.fxml", "Online Auction - Quản Trị Hệ Thống",
                (AdminController ctrl) -> ctrl.setCallbacks(
                        SceneNavigator::showLogin,
                        auctionId -> showAuctionDetail(auctionId, SceneNavigator::showAdminDashboard)
                ));
    }

    public static void showAuctionDetail(String auctionId, Runnable onBack) {
        navigate("/fxml/auction-detail.fxml", "Online Auction - Chi tiết phiên #" + auctionId,
                (AuctionDetailController ctrl) -> ctrl.loadAuction(auctionId, onBack));
    }
}