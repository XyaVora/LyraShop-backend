package com.lyrashop.order.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.lyrashop.order.entity.ShopOrder;

public record OrderResponse(
        UUID id,
        BigDecimal subtotalAmount,
        BigDecimal discountAmount,
        long loyaltyCoinsUsed,
        BigDecimal loyaltyDiscountAmount,
        BigDecimal shippingFee,
        BigDecimal giftWrapFee,
        BigDecimal totalAmount,
        String status,
        String paymentMethod,
        String paymentStatus,
        Instant paidAt,
        String shippingAddress,
        String shippingPhone,
        String shippingRecipientName,
        String note,
        String voucherCode,
        boolean giftWrap,
        String giftMessage,
        String cancellationReason,
        String shippingCarrier,
        String trackingCode,
        String trackingUrl,
        Instant estimatedDeliveryAt,
        Instant deliveredAt,
        int deliveryFailureCount,
        String deliveryFailureReason,
        Instant deliveryFailedAt,
        String returnToShopReason,
        Instant returnToShopStartedAt,
        Instant returnedToShopAt,
        Instant returnDeadline,
        boolean returnEligible,
        Instant expiresAt,
        String returnStatus,
        String returnReason,
        Instant returnRequestedAt,
        BigDecimal refundedAmount,
        Instant createdAt,
        Instant updatedAt,
        List<OrderItemResponse> items,
        @JsonInclude(JsonInclude.Include.NON_NULL) SepayPaymentDetails sepay
) {
    public static OrderResponse from(ShopOrder order) {
        return from(order, null);
    }

    public static OrderResponse from(ShopOrder order, SepayPaymentDetails sepay) {
        return new OrderResponse(
                order.getId(),
                order.getSubtotalAmount(),
                order.getDiscountAmount(),
                order.getLoyaltyCoinsUsed(),
                order.getLoyaltyDiscountAmount(),
                order.getShippingFee(),
                order.getGiftWrapFee(),
                order.getTotalAmount(),
                order.getStatus().name(),
                order.getPaymentMethod().name(),
                order.getPaymentStatus().name(),
                order.getPaidAt(),
                order.getShippingAddress(),
                order.getShippingPhone(),
                order.getShippingRecipientName(),
                order.getNote(),
                order.getVoucherCode(),
                order.isGiftWrap(),
                order.getGiftMessage(),
                order.getCancellationReason(),
                order.getShippingCarrier(),
                order.getTrackingCode(),
                order.getTrackingUrl(),
                order.getEstimatedDeliveryAt(),
                order.getDeliveredAt(),
                order.getDeliveryFailureCount(),
                order.getDeliveryFailureReason(),
                order.getDeliveryFailedAt(),
                order.getReturnToShopReason(),
                order.getReturnToShopStartedAt(),
                order.getReturnedToShopAt(),
                order.getReturnDeadline(),
                order.canRequestReturn(Instant.now()),
                order.getExpiresAt(),
                order.getReturnStatus(),
                order.getReturnReason(),
                order.getReturnRequestedAt(),
                order.getRefundedAmount(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getItems().stream().map(OrderItemResponse::from).toList(),
                sepay
        );
    }
}
