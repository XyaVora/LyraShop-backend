package com.lyrashop.support;

import java.util.Map;
import java.util.UUID;
import com.lyrashop.exception.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/support-chat")
public class SupportChatController {
    private final SupportChatProperties properties;
    private final SupportChatService chat;
    private final SupportChatGuard guard;

    public SupportChatController(SupportChatProperties properties, SupportChatService chat, SupportChatGuard guard) {
        this.properties = properties;
        this.chat = chat;
        this.guard = guard;
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("available", properties.available(),
                "provider", properties.providerName()));
    }

    @PostMapping
    public ResponseEntity<SupportChatResponse> reply(@Valid @RequestBody SupportChatRequest request,
            Authentication authentication, HttpServletRequest servletRequest) {
        if (!properties.available()) throw SupportChatException.unavailable();
        // AnonymousAuthenticationFilter is not exposed as an MVC principal. Accept only validated JWT subjects.
        UUID userId = authentication instanceof JwtAuthenticationToken
                ? UUID.fromString(authentication.getName()) : null;
        guard.acquire(servletRequest.getRemoteAddr(), userId == null ? null : userId.toString());
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(chat.reply(request, userId));
        } finally { guard.release(); }
    }

    @ExceptionHandler(SupportChatException.class)
    public ResponseEntity<ApiErrorResponse> handle(SupportChatException exception, HttpServletRequest request) {
        var builder = ResponseEntity.status(exception.status()).cacheControl(CacheControl.noStore());
        if (exception.status().value() == 429) builder.header("Retry-After", "60");
        return builder.body(ApiErrorResponse.of(exception.status().value(), exception.code(),
                exception.getMessage(), request.getRequestURI()));
    }
}
