package com.auction.client.controller;

import com.auction.client.network.ServerConnection;
import com.auction.client.service.AuthApi;
import com.auction.client.util.ErrorMessages;
import com.auction.client.util.FxThread;
import com.auction.client.view.SceneNavigator;
import com.auction.contract.vocab.Role;
import java.util.concurrent.CompletableFuture;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;

public class LoginController {
    @FXML private TextField txtUsername;
    @FXML private PasswordField txtPassword;
    @FXML private Label lblError;

    private final AuthApi authApi = new AuthApi();

    @FXML
    private void handleLogin() {
        String user = txtUsername.getText().trim();
        String pass = txtPassword.getText();
        if (user.isEmpty() || pass.isEmpty()) {
            lblError.setText("Vui lòng nhập đầy đủ tài khoản và mật khẩu.");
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
                    FxThread.run(() -> lblError.setText(ErrorMessages.from(ex)));
                    return null;
                });
    }

    @FXML
    private void handleGoToRegister() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Đăng ký tài khoản mới");
        dialog.setHeaderText("Nhập thông tin tài khoản để tham gia hệ thống");

        ButtonType btnRegisterType = new ButtonType("Đăng ký", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnRegisterType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 20, 10, 20));

        TextField regUser = new TextField();
        regUser.setPromptText("Tên đăng nhập");
        PasswordField regPass = new PasswordField();
        regPass.setPromptText("Mật khẩu");
        TextField regEmail = new TextField();
        regEmail.setPromptText("email@example.com");
        ComboBox<Role> regRole = new ComboBox<>(FXCollections.observableArrayList(Role.values()));
        regRole.getSelectionModel().selectFirst();
        regRole.setMaxWidth(Double.MAX_VALUE);

        grid.add(new Label("Tên đăng nhập:"), 0, 0);
        grid.add(regUser, 1, 0);
        grid.add(new Label("Mật khẩu:"), 0, 1);
        grid.add(regPass, 1, 1);
        grid.add(new Label("Email:"), 0, 2);
        grid.add(regEmail, 1, 2);
        grid.add(new Label("Vai trò:"), 0, 3);
        grid.add(regRole, 1, 3);

        dialog.getDialogPane().setContent(grid);

        dialog.showAndWait().ifPresent(result -> {
            if (result != btnRegisterType) {
                return;
            }
            String u = regUser.getText().trim();
            String p = regPass.getText();
            String email = regEmail.getText().trim();
            Role role = regRole.getValue();

            if (u.isEmpty() || p.isEmpty() || email.isEmpty() || role == null) {
                lblError.setText("Vui lòng điền đầy đủ thông tin đăng ký.");
                return;
            }

            lblError.setText("Đang tạo tài khoản...");
            CompletableFuture.runAsync(() -> {
                        try {
                            ServerConnection.getInstance().connectDefault();
                        } catch (Exception e) {
                            throw new RuntimeException("Không thể kết nối tới Server.", e);
                        }
                    }).thenCompose(v -> authApi.register(u, p, email, role))
                    .thenAccept(created -> FxThread.run(() -> {
                        lblError.setText("");
                        txtUsername.setText(u);
                        txtPassword.setText(p);
                        Alert info = new Alert(Alert.AlertType.INFORMATION);
                        info.setTitle("Thành công");
                        info.setHeaderText(null);
                        info.setContentText("Đã tạo tài khoản \"" + created.username() + "\" (" + created.role() + "). Bấm Đăng nhập để vào hệ thống!");
                        info.showAndWait();
                    }))
                    .exceptionally(ex -> {
                        FxThread.run(() -> lblError.setText(ErrorMessages.from(ex)));
                        return null;
                    });
        });
    }
}