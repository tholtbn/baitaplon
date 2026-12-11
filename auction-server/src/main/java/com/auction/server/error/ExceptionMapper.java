package com.auction.server.error;

import com.auction.domain.exception.DomainException;
import com.google.gson.Gson;

public class ExceptionMapper {
    private static final Gson gson = new Gson();

    public String toJson(Exception e) {
        return mapException(e);
    }

    public static String mapException(Exception e) {
        ErrorResponse response = new ErrorResponse();
        if (e instanceof DomainException) {
            response.code = "DOMAIN_ERROR";
            response.message = e.getMessage() != null && !e.getMessage().isBlank()
                    ? e.getMessage()
                    : "Lỗi nghiệp vụ không hợp lệ.";
        } else if (e instanceof IllegalArgumentException) {
            response.code = "BAD_REQUEST";
            response.message = e.getMessage() != null && !e.getMessage().isBlank()
                    ? e.getMessage()
                    : "Dữ liệu yêu cầu không hợp lệ.";
        } else {
            response.code = "INTERNAL_SERVER_ERROR";
            response.message = "Đã xảy ra lỗi hệ thống nội bộ.";
            if (e != null) {
                e.printStackTrace();
            }
        }
        return gson.toJson(response);
    }

    public static class ErrorResponse {
        public String code;
        public String message;
    }
}
