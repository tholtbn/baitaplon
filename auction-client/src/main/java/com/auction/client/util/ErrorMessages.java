package com.auction.client.util;

import com.auction.client.network.ServerException;
import com.auction.contract.vocab.ErrorCode;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.Alert;

public final class ErrorMessages {
    private ErrorMessages() {}

    public static String from(Throwable throwable) {
        Throwable cause = throwable instanceof CompletionException && throwable.getCause() != null
                ? throwable.getCause()
                : throwable;

        if (cause instanceof TimeoutException) {
            return "Máy chủ không phản hồi (quá 10 giây). Vui lòng thử lại.";
        }
        if (cause instanceof ServerException se) {
            return mapCode(se.code(), se.getMessage());
        }
        return cause != null && cause.getMessage() != null
                ? cause.getMessage()
                : "Đã xảy ra lỗi không xác định.";
    }

    public static String mapCode(ErrorCode code, String serverMsg) {
        if (code == null) {
            return serverMsg != null ? serverMsg : "Lỗi hệ thống.";
        }
        return switch (code) {
            case INVALID_BID -> serverMsg != null && !serverMsg.isBlank()
                    ? serverMsg : "Giá đặt không hợp lệ (phải cao hơn giá hiện tại).";
            case AUCTION_CLOSED -> "Phiên đấu giá đã đóng hoặc chưa bắt đầu.";
            case INVALID_STATE -> "Trạng thái phiên không cho phép thực hiện thao tác này.";
            case UNAUTHENTICATED -> "Phiên đăng nhập hết hạn hoặc sai thông tin xác thực.";
            case FORBIDDEN -> "Bạn không có quyền thực hiện thao tác này.";
            case NOT_FOUND -> "Không tìm thấy dữ liệu yêu cầu.";
            case CONFLICT -> serverMsg != null && !serverMsg.isBlank()
                    ? serverMsg : "Dữ liệu bị xung đột hoặc tài nguyên đang bận.";
            case VALIDATION -> serverMsg != null && !serverMsg.isBlank()
                    ? serverMsg : "Dữ liệu nhập vào chưa đúng định dạng.";
            case BAD_REQUEST -> "Yêu cầu không hợp lệ.";
            case INTERNAL -> "Lỗi kết nối hoặc lỗi xử lý từ máy chủ.";
        };
    }

    public static void showAlert(String title, Throwable throwable) {
        String msg = from(throwable);
        FxThread.run(() -> {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle(title);
            alert.setHeaderText(null);
            alert.setContentText(msg);
            alert.showAndWait();
        });
    }
}
