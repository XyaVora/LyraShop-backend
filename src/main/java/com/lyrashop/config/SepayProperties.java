package com.lyrashop.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.sepay")
public record SepayProperties(String bankCode, String accountNumber, String accountName,
        String webhookSecret, String apiToken, String apiMode) {
    public boolean enabled() {
        return present(bankCode) && present(accountNumber) && present(accountName);
    }

    public boolean webhookEnabled() {
        return enabled() && present(webhookSecret);
    }

    public boolean apiPollingEnabled() {
        return enabled() && present(apiToken) && ("sandbox".equalsIgnoreCase(apiMode)
                || "live".equalsIgnoreCase(apiMode));
    }

    public boolean automaticConfirmationEnabled() {
        return webhookEnabled() || apiPollingEnabled();
    }

    public String apiBaseUrl() {
        if (!apiPollingEnabled()) throw new IllegalStateException("SePay API polling is not configured");
        return "sandbox".equalsIgnoreCase(apiMode)
                ? "https://userapi-sandbox.sepay.vn/v2" : "https://userapi.sepay.vn/v2";
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }
}
