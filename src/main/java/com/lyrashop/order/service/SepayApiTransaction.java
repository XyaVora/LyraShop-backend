package com.lyrashop.order.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

public record SepayApiTransaction(UUID id, String code, String content, String accountNumber,
        BigDecimal amountIn, String transferType, Instant occurredAt) {
    public boolean matchesCode(String expected) {
        if (expected.equalsIgnoreCase(code)) return true;
        if (code != null && !code.isBlank()) return false;
        return content != null && Pattern.compile("(?<![A-Z0-9])" + Pattern.quote(expected) + "(?![A-Z0-9])",
                Pattern.CASE_INSENSITIVE).matcher(content).find();
    }
}
