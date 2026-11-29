package com.lyrashop.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeliveryActionRequest(@NotBlank @Size(max = 400) String reason) {
    public DeliveryActionRequest {
        reason = reason == null ? null : reason.strip();
    }
}
