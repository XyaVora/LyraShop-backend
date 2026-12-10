package com.lyrashop.cart.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import com.lyrashop.cart.entity.Cart;
import com.lyrashop.cart.entity.CartItem;
import com.lyrashop.cart.repository.CartRepository;
import com.lyrashop.cart.repository.CartItemRepository;
import com.lyrashop.catalog.variant.entity.ProductVariant;
import com.lyrashop.catalog.product.entity.Product;
import com.lyrashop.catalog.product.repository.ProductRepository;
import com.lyrashop.catalog.product.repository.ProductImageRepository;
import com.lyrashop.catalog.variant.repository.ProductVariantRepository;
import com.lyrashop.promotion.service.PromotionService;
import com.lyrashop.user.entity.User;
import com.lyrashop.user.repository.UserRepository;

class CartSelectionQuoteTests {
    @Test
    void quotesOnlySelectedLinesIncludingTheirPromotionAndShippingThreshold() {
        var userId = UUID.randomUUID();
        var cartId = UUID.randomUUID();
        var variantId = UUID.randomUUID();
        var productId = UUID.randomUUID();
        var carts = mock(CartRepository.class);
        var items = mock(CartItemRepository.class);
        var variants = mock(ProductVariantRepository.class);
        var promotions = mock(PromotionService.class);
        var users = mock(UserRepository.class);
        var cart = mock(Cart.class);
        var selected = mock(CartItem.class);
        var unselected = mock(CartItem.class);
        var variant = mock(ProductVariant.class);
        when(users.findByIdForUpdate(userId)).thenReturn(Optional.of(mock(User.class)));
        when(carts.findByUserId(userId)).thenReturn(Optional.of(cart));
        when(cart.getId()).thenReturn(cartId);
        when(items.findAllByCartIdOrderByIdAsc(cartId)).thenReturn(List.of(selected, unselected));
        when(selected.getId()).thenReturn(1L);
        when(unselected.getId()).thenReturn(2L);
        when(selected.getVariantId()).thenReturn(variantId);
        when(selected.getQuantity()).thenReturn(1);
        when(variants.findById(variantId)).thenReturn(Optional.of(variant));
        when(variant.getId()).thenReturn(variantId);
        when(variant.getProductId()).thenReturn(productId);
        when(variant.getPrice()).thenReturn(new BigDecimal("200000"));
        when(promotions.activePrices()).thenReturn(Map.of(productId, new BigDecimal("100000")));
        var products = mock(ProductRepository.class);
        when(products.findById(productId)).thenReturn(Optional.of(mock(Product.class)));
        var service = new CartService(carts, items, variants, products, null, promotions, users,
                mock(ProductImageRepository.class));

        var quote = service.get(userId, List.of(1L));
        assertThat(quote.items()).hasSize(1);
        assertThat(quote.items().getFirst().id()).isEqualTo(1L);
        assertThat(quote.subtotalAmount()).isEqualByComparingTo("200000");
        assertThat(quote.discountAmount()).isEqualByComparingTo("100000");
        assertThat(quote.shippingFee()).isEqualByComparingTo("30000");
        assertThat(quote.totalAmount()).isEqualByComparingTo("130000");
        verify(unselected, never()).getVariantId();
        verify(items, never()).deleteAllByCartId(any());
    }
}
