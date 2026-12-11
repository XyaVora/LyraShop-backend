package com.lyrashop.support;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import com.lyrashop.catalog.product.dto.ProductImageResponse;
import com.lyrashop.catalog.variant.dto.PublicProductVariantResponse;

public record SupportChatResponse(String text, String mode, List<ProductCard> products, List<OrderCard> orders) {
    public record ProductCard(UUID id, String name, String slug, String description, BigDecimal basePrice,
            List<PublicProductVariantResponse> variants, List<ProductImageResponse> images) {}
    public record OrderCard(UUID id, String label) {}
}
