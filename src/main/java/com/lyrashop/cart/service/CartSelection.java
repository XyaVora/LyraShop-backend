package com.lyrashop.cart.service;

import java.util.HashSet;
import java.util.List;
import com.lyrashop.cart.entity.CartItem;

/** Resolves a checkout selection strictly against the authenticated user's cart. */
public final class CartSelection {
    private CartSelection() {}

    public static List<CartItem> select(List<CartItem> items, List<Long> requestedIds) {
        if (requestedIds == null) return items; // Legacy clients check out their whole cart.
        var ids = new HashSet<>(requestedIds);
        if (ids.isEmpty() || ids.size() != requestedIds.size()
                || ids.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new CartItemNotFoundException();
        }
        var selected = items.stream().filter(item -> ids.contains(item.getId())).toList();
        if (selected.size() != ids.size()) throw new CartItemNotFoundException();
        return selected;
    }
}
