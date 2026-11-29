package com.lyrashop.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.order")
public record OrderProperties(
        Duration confirmationTtl,
        Duration sepayPaymentTtl
) {
    public OrderProperties {
        if (confirmationTtl == null || confirmationTtl.isZero() || confirmationTtl.isNegative()) {
            throw new IllegalArgumentException("order confirmation TTL must be positive");
        }
        if (sepayPaymentTtl == null || sepayPaymentTtl.isZero() || sepayPaymentTtl.isNegative()) {
            throw new IllegalArgumentException("SePay payment TTL must be positive");
        }
    }
}
