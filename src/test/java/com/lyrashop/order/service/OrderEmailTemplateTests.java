package com.lyrashop.order.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.lyrashop.order.entity.PaymentMethod;
import com.lyrashop.order.entity.ShopOrder;

class OrderEmailTemplateTests {
    private static final UUID ORDER_ID = UUID.fromString("11111111-2222-3333-4444-555555555555");

    @Test
    void unpaidSepayPlacementShowsThePaymentDeadlineAndAnAuthenticatedOrderLink() {
        var order = order(PaymentMethod.SEPAY);
        order.assignExpiration(Instant.parse("2026-11-29T00:30:00Z"));
        var message = OrderEmailTemplate.render(order, "Ngọc", "ORDER_PLACED", "Đã tiếp nhận đơn", "https://shop.example.test");
        assertThat(message.subject()).contains("Đã tiếp nhận", "#11111111");
        assertThat(message.body()).contains("Chào Ngọc", "Chưa thanh toán", "Hạn thanh toán: 29/11/2026 07:30",
                "https://shop.example.test/orders/" + ORDER_ID, "cần đăng nhập");
        assertThat(message.body()).doesNotContain(order.getShippingPhone(), order.getShippingAddress(), "accessToken", "Bearer");
    }

    @Test
    void codPlacementDoesNotAskForAnOnlinePayment() {
        var message = OrderEmailTemplate.render(order(PaymentMethod.COD), "An", "ORDER_PLACED", "Đã tiếp nhận", "https://shop.example.test");
        assertThat(message.body()).contains("Thu hộ COD", "Chưa thanh toán").doesNotContain("Hạn thanh toán", "mã QR");
    }

    @Test
    void aPaidShipmentReturnDoesNotFalselyClaimThatMoneyWasRefunded() {
        var order = order(PaymentMethod.SEPAY);
        order.markPaid();
        var message = OrderEmailTemplate.render(order, "An", "RETURNED_TO_SHOP", "Kho nhận lại hàng", "https://shop.example.test");
        assertThat(message.body()).doesNotContain("Thanh toán: SePay QR · Đã ghi nhận hoàn tiền");
        assertThat(message.body()).contains("không có nghĩa là tiền đã được hoàn", "Đã thanh toán");
    }

    @Test
    void partialRefundShowsBothTheCurrentRecordedAmountAndTheCumulativeTotal() {
        var order = order(PaymentMethod.SEPAY);
        order.markPaid();
        order.recordRefund(new BigDecimal("20000.00"), false, false, false);
        var message = OrderEmailTemplate.render(order, "An", "PARTIALLY_REFUNDED",
                "Đã ghi nhận hoàn 20000.00 VND, mã BANK-001", "https://shop.example.test");
        assertThat(message.body()).contains("BANK-001", "20000.00 VND", "Tổng tiền hoàn đã ghi nhận: 20.000 VND");
        assertThat(message.subject()).contains("Đã ghi nhận khoản hoàn tiền");
    }

    @Test
    void freeFormTrackingScansAreNotAutomaticallyEmailed() {
        assertThat(OrderEmailTemplate.supports("IN_TRANSIT")).isFalse();
        assertThat(OrderEmailTemplate.supports("PAYMENT_CONFIRMED")).isTrue();
    }

    private ShopOrder order(PaymentMethod method) {
        var order = ShopOrder.create(UUID.randomUUID(), new BigDecimal("130000.00"), method,
                "PRIVATE DELIVERY ADDRESS", "0912345678", null);
        ReflectionTestUtils.setField(order, "id", ORDER_ID);
        return order;
    }
}
