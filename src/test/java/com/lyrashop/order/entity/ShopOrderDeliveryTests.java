package com.lyrashop.order.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ShopOrderDeliveryTests {
    @Test
    void failedCodDeliveryCanBeRetriedWithoutRecordingPayment() {
        ShopOrder order = shipping(PaymentMethod.COD);
        order.reportDeliveryFailure(" Không liên hệ được khách ");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.DELIVERY_FAILED);
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(order.getDeliveryFailureReason()).isEqualTo("Không liên hệ được khách");
        assertThat(order.getDeliveryFailureCount()).isEqualTo(1);
        assertThat(order.getDeliveredAt()).isNull();
        assertThat(order.getDeliveryFailedAt()).isNotNull();
        assertThatThrownBy(order::confirmReceived).isInstanceOf(IllegalStateException.class);

        order.retryDelivery("Đã hẹn lại khách");
        order.reportDeliveryFailure("Khách từ chối nhận");
        assertThat(order.getDeliveryFailureCount()).isEqualTo(2);
        order.retryDelivery("Khách đã xác nhận nhận lại");
        order.confirmReceived();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
    }

    @Test
    void carrierReturnMustBeReceivedBeforeTheShipmentIsClosed() {
        ShopOrder order = shipping(PaymentMethod.COD);
        assertThatThrownBy(() -> order.startReturnToShop("Khách từ chối"))
                .isInstanceOf(IllegalStateException.class);
        order.reportDeliveryFailure("Khách từ chối");
        assertThatThrownBy(() -> order.receiveReturnedShipment("Đã nhận"))
                .isInstanceOf(IllegalStateException.class);
        order.startReturnToShop("Hoàn về kho");
        assertThat(order.getReturnToShopStartedAt()).isNotNull();
        assertThat(order.getReturnToShopReason()).isEqualTo("Hoàn về kho");
        assertThatThrownBy(() -> order.retryDelivery("Giao lại"))
                .isInstanceOf(IllegalStateException.class);
        order.receiveReturnedShipment("Đã kiểm đếm đủ hàng");
        assertThat(order.getReturnedToShopAt()).isNotNull();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.RETURNED_TO_SHOP);
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(order.canRequestReturn(java.time.Instant.now())).isFalse();
        assertThatThrownBy(() -> order.receiveReturnedShipment("Nhận lại lần hai"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(order::confirmReceived).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void returnedSepayPaymentRemainsPaidUntilASeparateRefundIsRecorded() {
        ShopOrder order = shipping(PaymentMethod.SEPAY);
        order.reportDeliveryFailure("Sai địa chỉ");
        order.startReturnToShop("Hoàn về shop");
        order.receiveReturnedShipment("Đã nhận đủ hàng");
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(order.getRefundedAmount()).isZero();
        assertThat(order.getDeliveredAt()).isNull();
    }

    @Test
    void generalStatusUpdatesCannotBypassTheShipmentReturnWorkflow() {
        ShopOrder order = shipping(PaymentMethod.COD);
        assertThatThrownBy(() -> order.transitionTo(OrderStatus.RETURNED_TO_SHOP))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> order.transitionTo(OrderStatus.DELIVERY_FAILED))
                .isInstanceOf(IllegalStateException.class);
        order.reportDeliveryFailure("Không giao được");
        assertThatThrownBy(() -> order.transitionTo(OrderStatus.SHIPPING))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void invalidReasonsDoNotChangeTheDeliveryState() {
        ShopOrder order = shipping(PaymentMethod.COD);
        for (String reason : new String[] {null, " ", "x".repeat(401)}) {
            assertThatThrownBy(() -> order.reportDeliveryFailure(reason)).isInstanceOf(IllegalArgumentException.class);
            assertThat(order.getStatus()).isEqualTo(OrderStatus.SHIPPING);
            assertThat(order.getDeliveryFailureCount()).isZero();
        }
    }

    private ShopOrder shipping(PaymentMethod method) {
        ShopOrder order = ShopOrder.create(UUID.randomUUID(), new BigDecimal("130000.00"), method,
                "12 Test Street", "0900000000", null);
        if (method == PaymentMethod.SEPAY) order.markPaid();
        order.transitionTo(OrderStatus.CONFIRMED);
        order.transitionTo(OrderStatus.PROCESSING);
        order.transitionTo(OrderStatus.SHIPPING);
        return order;
    }
}
