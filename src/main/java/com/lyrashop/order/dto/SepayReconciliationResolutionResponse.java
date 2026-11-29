package com.lyrashop.order.dto;

import java.time.Instant;
import java.util.UUID;

import com.lyrashop.order.dto.ResolveSepayReconciliationRequest.Action;

public record SepayReconciliationResolutionResponse(
        String source,
        String transactionId,
        Action action,
        UUID orderId,
        String note,
        String reference,
        UUID resolvedBy,
        Instant resolvedAt
) {}
