package com.lyrashop.support;

import org.springframework.http.HttpStatus;

public class SupportChatException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public SupportChatException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() { return status; }
    public String code() { return code; }

    public static SupportChatException unavailable() {
        return new SupportChatException(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE",
                "Trợ lý AI tạm thời chưa sẵn sàng. Vui lòng dùng các chủ đề hỗ trợ hoặc thử lại sau.");
    }
}
