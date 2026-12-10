package com.lyrashop.cart.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.lyrashop.cart.entity.Cart;
import com.lyrashop.cart.entity.CartItem;
import com.lyrashop.catalog.product.entity.Product;
import com.lyrashop.catalog.product.entity.ProductImage;
import com.lyrashop.catalog.variant.entity.ProductVariant;
import com.lyrashop.cart.repository.CartItemRepository;
import com.lyrashop.cart.repository.CartRepository;
import com.lyrashop.catalog.category.repository.CategoryRepository;
import com.lyrashop.catalog.product.repository.ProductRepository;
import com.lyrashop.catalog.product.repository.ProductImageRepository;
import com.lyrashop.catalog.variant.repository.ProductVariantRepository;
import com.lyrashop.promotion.service.PromotionService;
import com.lyrashop.user.entity.User;
import com.lyrashop.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class CartServiceTests {
    @Mock CartRepository carts;
    @Mock CartItemRepository items;
    @Mock ProductVariantRepository variants;
    @Mock ProductRepository products;
    @Mock CategoryRepository categories;
    @Mock PromotionService promotions;
    @Mock UserRepository users;
    @Mock ProductImageRepository images;

    private CartService service;

    @BeforeEach
    void setUp() {
        service = new CartService(carts, items, variants, products, categories, promotions, users, images);
    }

    @Test
    void locksTheUserBeforeCreatingAMissingCart() {
        UUID userId = UUID.randomUUID();
        Cart created = Cart.create(userId);
        when(users.findByIdForUpdate(userId)).thenReturn(Optional.of(org.mockito.Mockito.mock(User.class)));
        when(carts.findByUserId(userId)).thenReturn(Optional.empty());
        when(carts.saveAndFlush(any(Cart.class))).thenReturn(created);
        when(items.findAllByCartIdOrderByIdAsc(null)).thenReturn(List.of());
        when(promotions.activePrices()).thenReturn(Map.of());

        assertThat(service.get(userId).items()).isEmpty();

        InOrder order = inOrder(users, carts);
        order.verify(users).findByIdForUpdate(userId);
        order.verify(carts).findByUserId(userId);
        order.verify(carts).saveAndFlush(any(Cart.class));
        verify(items).findAllByCartIdOrderByIdAsc(null);
    }

    @Test
    void returnsProductMetadataAndFreshStockWithoutLoadingAPublicCatalogPage() {
        UUID userId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID variantId = UUID.randomUUID();
        Cart cart = Cart.create(userId);
        CartItem item = CartItem.create(UUID.randomUUID(), variantId, 2);
        Product product = mock(Product.class);
        ProductVariant variant = mock(ProductVariant.class);
        when(users.findByIdForUpdate(userId)).thenReturn(Optional.of(mock(User.class)));
        when(carts.findByUserId(userId)).thenReturn(Optional.of(cart));
        when(items.findAllByCartIdOrderByIdAsc(null)).thenReturn(List.of(item));
        when(variants.findById(variantId)).thenReturn(Optional.of(variant));
        when(variant.getId()).thenReturn(variantId);
        when(variant.getProductId()).thenReturn(productId);
        when(variant.getPrice()).thenReturn(new java.math.BigDecimal("55000"));
        when(variant.getStock()).thenReturn(12, 0);
        when(products.findById(productId)).thenReturn(Optional.of(product));
        when(product.getId()).thenReturn(productId);
        when(product.getName()).thenReturn("Sản phẩm ngoài trang đầu");
        when(product.getSlug()).thenReturn("san-pham-ngoai-trang-dau");
        when(images.findAllByProductIdInOrderByProductIdAscSortOrderAscIdAsc(List.of(productId)))
                .thenReturn(List.of(
                        ProductImage.create(productId, null, "https://example.com/first.jpg", false, 0),
                        ProductImage.create(productId, null, "https://example.com/primary.jpg", true, 10)));

        var line = service.get(userId).items().getFirst();
        assertThat(line.productId()).isEqualTo(productId);
        assertThat(line.productName()).isEqualTo("Sản phẩm ngoài trang đầu");
        assertThat(line.productSlug()).isEqualTo("san-pham-ngoai-trang-dau");
        assertThat(line.imageUrl()).isEqualTo("https://example.com/primary.jpg");
        assertThat(line.quantity()).isEqualTo(2);
        assertThat(line.stock()).isEqualTo(12);
        assertThat(service.get(userId).items().getFirst().stock()).isZero();
    }
}
