package com.auction.client.util;

import com.auction.client.network.ServerException;
import com.auction.client.view.AppStyle;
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
        return ServerMessages.translate(serverMsg).orElseGet(() -> switch (code) {
            case INVALID_BID -> "Giá đặt không hợp lệ (phải cao hơn giá hiện tại).";
            case AUCTION_CLOSED -> "Phiên đấu giá đã đóng hoặc chưa bắt đầu.";
            case INVALID_STATE -> "Trạng thái phiên không cho phép thực hiện thao tác này.";
            case UNAUTHENTICATED -> "Phiên đăng nhập đã hết hạn (có thể máy chủ vừa khởi động lại). Vui lòng đăng xuất và đăng nhập lại.";
            case FORBIDDEN -> "Bạn không có quyền thực hiện thao tác này.";
            case NOT_FOUND -> "Không tìm thấy dữ liệu yêu cầu.";
            case CONFLICT -> withDetail("Dữ liệu bị xung đột hoặc tài nguyên đang bận.", serverMsg);
            case VALIDATION -> withDetail("Dữ liệu nhập vào chưa đúng định dạng.", serverMsg);
            case BAD_REQUEST -> "Yêu cầu không hợp lệ.";
            case INTERNAL -> "Lỗi kết nối hoặc lỗi xử lý từ máy chủ.";
        });
    }

    /** Câu chưa có bản dịch: vẫn kèm nguyên văn của server để không mất thông tin. */
    private static String withDetail(String message, String serverMsg) {
        return serverMsg == null || serverMsg.isBlank() ? message : message + " (" + serverMsg + ")";
    }

    /**
     * Thông báo cho riêng lúc đăng nhập: ở đây UNAUTHENTICATED nghĩa là sai tài khoản/mật khẩu (không
     * phải hết phiên), FORBIDDEN nghĩa là tài khoản bị khóa.
     */
    public static String forLogin(Throwable throwable) {
        Throwable cause = throwable instanceof CompletionException && throwable.getCause() != null
                ? throwable.getCause()
                : throwable;
        if (cause instanceof ServerException se && se.code() == ErrorCode.UNAUTHENTICATED) {
            return "Sai tên đăng nhập hoặc mật khẩu.";
        }
        if (cause instanceof ServerException se && se.code() == ErrorCode.FORBIDDEN) {
            return "Tài khoản này đã bị quản trị viên khóa.";
        }
        return from(throwable);
    }

    /** Token không còn được server chấp nhận. Nhận null (không có lỗi) thì trả false. */
    public static boolean isUnauthenticated(Throwable throwable) {
        Throwable cause = throwable instanceof CompletionException && throwable.getCause() != null
                ? throwable.getCause()
                : throwable;
        return cause instanceof ServerException se && se.code() == ErrorCode.UNAUTHENTICATED;
    }

    public static void showAlert(String title, Throwable throwable) {
        String msg = from(throwable);
        FxThread.run(() -> {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle(title);
            alert.setHeaderText(null);
            alert.setContentText(msg);
            AppStyle.apply(alert).showAndWait();
        });
    }
}
