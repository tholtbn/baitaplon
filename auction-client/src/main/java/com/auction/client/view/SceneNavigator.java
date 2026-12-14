package com.auction.client.view;

import com.auction.client.controller.AdminController;
import com.auction.client.controller.AuctionDetailController;
import com.auction.client.controller.BidderController;
import com.auction.client.controller.SellerController;
import com.auction.client.model.SessionContext;
import com.auction.contract.dto.UserDto;
import java.io.IOException;
import java.net.URL;
import java.util.function.Consumer;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public final class SceneNavigator {
    private static Stage primaryStage;
    private static Object activeController;

    private SceneNavigator() {}

    public static void init(Stage stage) {
        primaryStage = stage;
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

            Scene scene = new Scene(root);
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
        SessionContext.clear();
        navigate("/fxml/login.fxml", "Online Auction - Đăng nhập");
    }

    public static void routeAfterLogin() {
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