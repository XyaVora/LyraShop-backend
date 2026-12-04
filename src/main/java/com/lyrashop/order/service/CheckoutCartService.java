package com.lyrashop.order.service;

import com.lyrashop.cart.repository.CartItemRepository;
import com.lyrashop.cart.repository.CartRepository;
import com.lyrashop.order.entity.PaymentMethod;
import com.lyrashop.order.entity.PaymentStatus;
import com.lyrashop.order.entity.ShopOrder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Consumes a QR checkout only inside the transaction that first records its payment. */
@Service
public class CheckoutCartService {
    private final CartRepository carts;
    private final CartItemRepository items;

    public CheckoutCartService(CartRepository carts, CartItemRepository items) {
        this.carts = carts;
        this.items = items;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void consumePaidOrder(ShopOrder order) {
        if (order.getPaymentMethod() != PaymentMethod.SEPAY || order.getPaymentStatus() != PaymentStatus.PAID) return;
        var cart = carts.findByUserId(order.getUserId()).orElse(null);
        if (cart == null) return;
        for (var line : order.getItems()) {
            if (line.getCheckoutCartItemId() == null) continue; // Older checkouts already emptied their cart.
            var item = items.findByIdAndCartId(line.getCheckoutCartItemId(), cart.getId()).orElse(null);
            if (item == null || !item.getVariantId().equals(line.getVariantId())) continue;
            int remaining = item.getQuantity() - line.getQuantity();
            if (remaining <= 0) items.delete(item);
            else {
                item.setQuantity(remaining);
                items.save(item);
            }
        }
    }
}
