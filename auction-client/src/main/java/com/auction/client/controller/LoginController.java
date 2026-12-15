package com.auction.client.controller;

import com.auction.client.model.RegistrationForm;
import com.auction.client.network.ServerConnection;
import com.auction.client.service.AuthApi;
import com.auction.client.util.ErrorMessages;
import com.auction.client.util.FxThread;
import com.auction.client.view.AppStyle;
import com.auction.client.view.SceneNavigator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;

public class LoginController {
    @FXML private TextField txtUsername;
    @FXML private PasswordField txtPassword;
    @FXML private Label lblError;
    @FXML private Label lblKeyboardHint;

    private final AuthApi authApi = new AuthApi();

    @FXML
    public void initialize() {
        // Không thể bắt Windows đổi bàn phím, nên phát hiện chữ có dấu ngay khi gõ và nhắc người dùng.
        watchForVietnameseInput(txtPassword, lblKeyboardHint);
    }

    /** Giải thích vì sao bị đưa về màn đăng nhập (rỗng = không có gì cần báo). */
    public void showMessage(String message) {
        lblError.setText(message);
    }

    @FXML
    private void handleLogin() {
        String user = txtUsername.getText().trim();
        String pass = txtPassword.getText();
        if (user.isEmpty() || pass.isEmpty()) {
            lblError.setText("Vui lòng nhập đầy đủ tài khoản và mật khẩu.");
            return;
        }
        if (RegistrationForm.hasVietnameseOrNonAscii(pass)) {
            lblError.setText(RegistrationForm.VIETNAMESE_INPUT_WARNING);
            return;
        }

        lblError.setText("Đang kết nối và đăng nhập...");

        CompletableFuture.runAsync(() -> {
                    try {
                        ServerConnection.getInstance().connectDefault();
                    } catch (Exception e) {
                        throw new RuntimeException("Không thể kết nối tới Server (kiểm tra Server đã chạy chưa).", e);
                    }
                }).thenCompose(v -> authApi.login(user, pass))
                .thenAccept(res -> FxThread.run(SceneNavigator::routeAfterLogin))
                .exceptionally(ex -> {
                    FxThread.run(() -> lblError.setText(ErrorMessages.forLogin(ex)));
                    return null;
                });
    }

    /**
     * Đăng ký không chọn vai trò: tài khoản mới vào chế độ mua, muốn bán thì bấm "Chuyển sang Bán
     * hàng" trong ứng dụng. Lỗi hiện ngay trong hộp thoại, hộp thoại không đóng cho đến khi hợp lệ.
     */
    @FXML
    private void handleGoToRegister() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Đăng ký tài khoản mới");
        dialog.setHeaderText("Một tài khoản dùng được cả để mua (đấu giá) và để bán.\n"
                + "Chuyển giữa hai chế độ ngay trong ứng dụng.");

        ButtonType btnRegisterType = new ButtonType("Đăng ký", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnRegisterType, ButtonType.CANCEL);

        TextField regUser = new TextField();
        regUser.setPromptText("3–32 ký tự, không dấu");
        TextField regEmail = new TextField();
        regEmail.setPromptText("example@gmail.com");
        PasswordField regPass = new PasswordField();
        regPass.setPromptText("Ít nhất 6 ký tự, không dấu");
        PasswordField regConfirm = new PasswordField();
        regConfirm.setPromptText("Nhập lại mật khẩu");
        Label hint = new Label();
        hint.setWrapText(true);
        hint.setMaxWidth(360);
        hint.setStyle("-fx-text-fill: #b45309;");
        Label errors = new Label();
        errors.setWrapText(true);
        errors.setMaxWidth(360);
        errors.setStyle("-fx-text-fill: #dc2626;");
        watchForVietnameseInput(regPass, hint);
        watchForVietnameseInput(regConfirm, hint);

        for (TextField field : List.of(regUser, regEmail, regPass, regConfirm)) {
            field.setPrefColumnCount(22);
        }

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 20, 10, 20));
        grid.add(new Label("Tên đăng nhập:"), 0, 0);
        grid.add(regUser, 1, 0);
        grid.add(new Label("Email:"), 0, 1);
        grid.add(regEmail, 1, 1);
        grid.add(new Label("Mật khẩu:"), 0, 2);
        grid.add(regPass, 1, 2);
        grid.add(new Label("Nhập lại mật khẩu:"), 0, 3);
        grid.add(regConfirm, 1, 3);
        grid.add(hint, 0, 4, 2, 1);
        grid.add(errors, 0, 5, 2, 1);
        dialog.getDialogPane().setContent(grid);

        // Kiểm tra trước khi đóng hộp thoại: sai thì giữ hộp thoại mở và hiện lỗi ngay trong đó.
        Node registerButton = dialog.getDialogPane().lookupButton(btnRegisterType);
        registerButton.addEventFilter(ActionEvent.ACTION, event -> {
            List<String> problems = RegistrationForm.validate(
                    regUser.getText(), regEmail.getText(), regPass.getText(), regConfirm.getText());
            if (!problems.isEmpty()) {
                errors.setText("• " + String.join("\n• ", problems));
                event.consume();
            }
        });

        AppStyle.apply(dialog).showAndWait().ifPresent(result -> {
            if (result != btnRegisterType) {
                return;
            }
            String u = regUser.getText().trim();
            String p = regPass.getText();
            String email = regEmail.getText().trim();

            lblError.setText("Đang tạo tài khoản...");
            CompletableFuture.runAsync(() -> {
                        try {
                            ServerConnection.getInstance().connectDefault();
                        } catch (Exception e) {
                            throw new RuntimeException("Không thể kết nối tới Server.", e);
                        }
                    }).thenCompose(v -> authApi.register(u, p, email, null))
                    .thenAccept(created -> FxThread.run(() -> {
                        lblError.setText("");
                        txtUsername.setText(u);
                        txtPassword.setText(p);
                        Alert info = new Alert(Alert.AlertType.INFORMATION);
                        info.setTitle("Thành công");
                        info.setHeaderText(null);
                        info.setContentText("Đã tạo tài khoản \"" + created.username()
                                + "\". Bấm Đăng nhập để vào hệ thống!");
                        AppStyle.apply(info).showAndWait();
                    }))
                    .exceptionally(ex -> {
                        FxThread.run(() -> lblError.setText(ErrorMessages.from(ex)));
                        return null;
                    });
        });
    }

    private static void watchForVietnameseInput(TextField field, Label hint) {
        field.textProperty().addListener((obs, oldText, newText) ->
                hint.setText(RegistrationForm.hasVietnameseOrNonAscii(newText)
                        ? RegistrationForm.VIETNAMESE_INPUT_WARNING
                        : ""));
    }
}
