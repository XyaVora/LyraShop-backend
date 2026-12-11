package com.lyrashop.support;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lyrashop.brand.service.BrandService;
import com.lyrashop.catalog.product.dto.ProductResponse;
import com.lyrashop.catalog.product.service.ProductQuery;
import com.lyrashop.catalog.product.service.ProductService;
import com.lyrashop.catalog.variant.dto.PublicProductVariantResponse;
import com.lyrashop.order.dto.OrderResponse;
import com.lyrashop.order.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;

class SupportChatKnowledgeTests {
    private final ProductService products = mock(ProductService.class);
    private final OrderService orders = mock(OrderService.class);
    private final SupportChatKnowledge knowledge = new SupportChatKnowledge(products, mock(BrandService.class), orders);
    private PublicProductVariantResponse variant(String size, String color, int price, int stock) {
        return new PublicProductVariantResponse(UUID.randomUUID(), "sku", size, color, BigDecimal.valueOf(price), stock);
    }

    @Test void budgetColorSizeAndStockMustMatchTheSameVariant() throws Exception {
        var match = variant("M", "Đen", 300000, 2);
        var item = new ProductResponse(UUID.randomUUID(), "Áo", "ao", "", BigDecimal.TEN, 1L,
                null, null, null, 0, List.of(match, variant("M", "Đen", 600000, 5),
                variant("L", "Đen", 250000, 3), variant("M", "Trắng", 200000, 5),
                variant("M", "Đen", 100000, 0)), List.of());
        when(products.listForSupport(any(ProductQuery.class))).thenReturn(new PageImpl<>(List.of()));
        when(products.publicResponses(anyList())).thenReturn(List.of(item));
        var result = knowledge.search(new ObjectMapper().readTree("""
                {"keyword":"áo", "color":"đen", "size":"M", "maxPrice":500000}
                """));
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().variants()).containsExactly(match);
    }

    @Test void privateOrderFieldsAreNeverIncludedInTheAiSummary() throws Exception {
        UUID userId = UUID.randomUUID();
        var order = mock(OrderResponse.class);
        when(order.id()).thenReturn(UUID.randomUUID());
        when(order.status()).thenReturn("SHIPPING");
        when(order.shippingPhone()).thenReturn("private-phone");
        when(order.shippingAddress()).thenReturn("private-address");
        when(order.shippingRecipientName()).thenReturn("private-name");
        when(orders.listForUser(userId)).thenReturn(List.of(order));
        String json = new ObjectMapper().writeValueAsString(knowledge.recentOrders(userId));
        assertThat(json).contains("SHIPPING").doesNotContain("private-phone", "private-address", "private-name", "shippingPhone");
        verify(order, never()).shippingPhone();
        verify(order, never()).shippingAddress();
        assertThat(knowledge.recentOrders(null)).isEmpty();
    }
}
