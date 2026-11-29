package com.lyrashop.order.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.lyrashop.order.entity.CustomerReturnItem;
import com.lyrashop.order.entity.OrderItem;
import com.lyrashop.order.entity.PaymentMethod;
import com.lyrashop.order.entity.ShopOrder;

class ReturnRefundLimitTests {

    @Test
    void fullyReturnedPromotionalItemRefundsItsPaidMerchandiseAmount() {
        ShopOrder order = order();
        order.addItem(item(1L, "80000.00", 1));
        order.assignPricing(amount("100000.00"), amount("20000.00"),
                amount("30000.00"), amount("0.00"), amount("110000.00"), null);

        assertThat(OrderService.returnRefundLimit(order, List.of(returned(1L, 1))))
                .isEqualByComparingTo("80000.00");
    }

    @Test
    void partialReturnSharesVoucherAndLoyaltyDiscountAcrossDiscountedItems() {
        ShopOrder order = order();
        order.addItem(item(1L, "80000.00", 1));
        order.addItem(item(2L, "100000.00", 1));
        order.assignPricing(amount("200000.00"), amount("50000.00"),
                amount("30000.00"), amount("5000.00"), amount("185000.00"), "SAVE30");
        order.applyLoyalty(20000);

        assertThat(OrderService.returnRefundLimit(order, List.of(returned(1L, 1))))
                .isEqualByComparingTo("57777.78");
        assertThat(OrderService.returnRefundLimit(order, List.of(returned(1L, 1), returned(2L, 1))))
                .isEqualByComparingTo("130000.00");
    }

    private static ShopOrder order() {
        return ShopOrder.create(UUID.randomUUID(), amount("0.00"), PaymentMethod.COD,
                "12 Test Street", "0900000000", null);
    }

    private static OrderItem item(long id, String unitPrice, int quantity) {
        OrderItem item = OrderItem.snapshot(UUID.randomUUID(), UUID.randomUUID(), "Test product",
                "SKU-" + id, "M", "Black", quantity, amount(unitPrice),
                amount(unitPrice).multiply(BigDecimal.valueOf(quantity)));
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }

    private static CustomerReturnItem returned(long itemId, int quantity) {
        return CustomerReturnItem.create(UUID.randomUUID(), itemId, quantity);
    }

    private static BigDecimal amount(String value) {
        return new BigDecimal(value);
    }
}
