package com.coffee.ordering.common;

import java.time.OffsetDateTime;
import java.time.ZoneId;

public record ApiResponse<T>(int code, String message, T data, OffsetDateTime timestamp) {
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(0, "成功", data, now());
    }

    public static <T> ApiResponse<T> error(int code, String message) {
        return new ApiResponse<>(code, message, null, now());
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneId.of("Asia/Shanghai"));
    }
}
