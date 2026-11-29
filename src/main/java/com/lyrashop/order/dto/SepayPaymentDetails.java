package com.lyrashop.order.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record SepayPaymentDetails(String qrUrl, String paymentCode, String bankCode,
        String accountNumber, String accountName, BigDecimal amount, Instant expiresAt,
        boolean automaticConfirmation) {}
