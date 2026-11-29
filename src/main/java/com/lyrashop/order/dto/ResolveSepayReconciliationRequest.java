package com.lyrashop.order.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ResolveSepayReconciliationRequest(
        @NotNull Action action,
        UUID orderId,
        @NotBlank @Size(max = 1000) String note,
        @Size(max = 100) String reference
) {
    public enum Action { CONFIRM_PAYMENT, REFUND_RECORDED, DISMISS }

    public ResolveSepayReconciliationRequest {
        note = note == null ? null : note.strip();
        reference = reference == null || reference.isBlank() ? null : reference.strip();
    }
}
