package com.atomtraveler.exception;

import org.springframework.http.HttpStatus;

/**
 * 业务异常：由 GlobalExceptionHandler 统一转换为与原 Express 接口兼容的 JSON。
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String error;

    public ApiException(HttpStatus status, String error, String message) {
        super(message);
        this.status = status;
        this.error = error;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getError() {
        return error;
    }
}
