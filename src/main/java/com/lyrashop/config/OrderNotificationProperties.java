package com.lyrashop.config;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@Validated
@ConfigurationProperties("app.order-notifications")
public record OrderNotificationProperties(boolean enabled, String frontendUrl, @NotBlank @Email String fromAddress) {
    public OrderNotificationProperties {
        if (frontendUrl == null || frontendUrl.isBlank()) {
            throw new IllegalArgumentException("order notification frontend URL is required");
        }
        frontendUrl = frontendUrl.strip();
        URI uri = URI.create(frontendUrl);
        if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("order notification frontend URL must be an absolute HTTP(S) base URL");
        }
        while (frontendUrl.endsWith("/")) frontendUrl = frontendUrl.substring(0, frontendUrl.length() - 1);
        if (fromAddress == null || fromAddress.isBlank() || fromAddress.contains("\r") || fromAddress.contains("\n")) {
            throw new IllegalArgumentException("order notification from address is required");
        }
        fromAddress = fromAddress.strip();
    }
}
