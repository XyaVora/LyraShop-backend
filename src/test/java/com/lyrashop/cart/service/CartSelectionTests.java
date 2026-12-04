package com.lyrashop.cart.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.lyrashop.cart.entity.CartItem;
import java.util.List;
import org.junit.jupiter.api.Test;

class CartSelectionTests {
    private CartItem item(long id) {
        CartItem item = mock(CartItem.class);
        when(item.getId()).thenReturn(id);
        return item;
    }

    @Test
    void selectsOnlyRequestedLinesAndPreservesCartOrder() {
        var first = item(1);
        var second = item(2);
        var third = item(3);
        assertThat(CartSelection.select(List.of(first, second, third), List.of(3L, 1L)))
                .containsExactly(first, third);
    }

    @Test
    void rejectsItemsOutsideThisUsersCartAndDuplicateOrEmptySelections() {
        var items = List.of(item(1), item(2));
        for (var ids : List.of(List.of(999L), List.of(1L, 999L), List.of(1L, 1L), List.<Long>of())) {
            assertThatThrownBy(() -> CartSelection.select(items, ids)).isInstanceOf(CartItemNotFoundException.class);
        }
    }

    @Test
    void legacyRequestsStillUseTheFullCart() {
        var items = List.of(mock(CartItem.class), mock(CartItem.class));
        assertThat(CartSelection.select(items, null)).isSameAs(items);
    }
}
