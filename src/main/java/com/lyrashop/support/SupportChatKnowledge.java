package com.lyrashop.support;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import com.fasterxml.jackson.databind.JsonNode;
import com.lyrashop.brand.service.BrandService;
import com.lyrashop.cart.service.StorePricing;
import com.lyrashop.catalog.product.dto.ProductDetailResponse;
import com.lyrashop.catalog.product.dto.ProductResponse;
import com.lyrashop.catalog.product.service.ProductQuery;
import com.lyrashop.catalog.product.service.ProductService;
import com.lyrashop.catalog.variant.dto.PublicProductVariantResponse;
import com.lyrashop.order.entity.ShopOrder;
import com.lyrashop.order.service.OrderService;
import com.lyrashop.support.SupportChatResponse.ProductCard;
import org.springframework.stereotype.Service;

@Service
public class SupportChatKnowledge {
    private final ProductService products;
    private final BrandService brands;
    private final OrderService orders;

    public SupportChatKnowledge(ProductService products, BrandService brands, OrderService orders) {
        this.products = products;
        this.brands = brands;
        this.orders = orders;
    }

    public Object storeContext(boolean signedIn) {
        var brand = brands.get();
        return Map.of("shopName", safe(brand.name(), 120),
                "hotline", safe(brand.hotline(), 100), "email", safe(brand.email(), 150),
                "standardShippingFee", StorePricing.standardShippingFee(),
                "freeShippingThreshold", StorePricing.freeShippingThreshold(),
                "giftWrapFee", StorePricing.giftWrapFee(),
                "returnWindowDays", ShopOrder.RETURN_WINDOW.toDays(), "signedIn", signedIn);
    }

    public List<ProductCard> search(JsonNode args) {
        String keyword = string(args, "keyword", 100);
        String category = string(args, "category", 100);
        String size = string(args, "size", 20);
        String color = string(args, "color", 50);
        String min = price(args, "minPrice");
        String max = price(args, "maxPrice");
        // Support search matches public titles and actual stocked variants before pagination.
        var validated = ProductQuery.from(keyword, category, size, color, min, max, null, "0", "24");
        var criteria = new SupportProductCriteria(SupportProductCriteria.kindIn(keyword), validated.minPrice(), validated.maxPrice());
        var page = products.listForSupport(validated);
        return products.publicResponses(page.getContent()).stream()
                .filter(item -> criteria.matchesKind(item.name(), item.slug())).map(item -> {
            var matching = item.variants().stream().filter(variant -> variant.stock() > 0
                    && (size == null || normalized(variant.size()).equals(normalized(size)))
                    && (color == null || normalized(variant.color()).contains(normalized(color)))
                    && (validated.minPrice() == null || variant.price().compareTo(validated.minPrice()) >= 0)
                    && (validated.maxPrice() == null || variant.price().compareTo(validated.maxPrice()) <= 0))
                    .limit(20).toList();
            return card(item, matching);
        }).filter(item -> !item.variants().isEmpty()).limit(3).toList();
    }

    public ProductCard detail(UUID id) {
        return card(ProductDetailResponse.from(products.getActiveDetail(id)));
    }

    public ProductCard detailBySlug(String slug) {
        if (slug == null || slug.length() > 200 || !slug.matches("[a-z0-9]+(?:-[a-z0-9]+)*")) {
            throw new IllegalArgumentException();
        }
        return card(ProductDetailResponse.from(products.getActiveDetailBySlug(slug)));
    }

    private ProductCard card(ProductDetailResponse item) {
        return new ProductCard(item.id(), safe(item.name(), 180), item.slug(), safe(item.description(), 1000),
                item.basePrice(), item.variants().stream().limit(20).toList(), item.images().stream().limit(1).toList());
    }

    public List<OrderSummary> recentOrders(UUID userId) {
        if (userId == null) return List.of();
        return orders.listForUser(userId).stream().limit(3).map(order -> new OrderSummary(order.id(),
                order.status(), order.paymentStatus(), order.paymentMethod(), order.totalAmount(),
                order.returnEligible(), order.returnStatus())).toList();
    }

    private ProductCard card(ProductResponse item, List<PublicProductVariantResponse> variants) {
        return new ProductCard(item.id(), safe(item.name(), 180), item.slug(), safe(item.description(), 1000),
                item.basePrice(), variants, item.images().stream().limit(1).toList());
    }

    private static String string(JsonNode node, String field, int max) {
        var value = node.get(field);
        if (value == null || value.isNull()) return null;
        if (!value.isTextual() || value.asText().length() > max) throw new IllegalArgumentException();
        return value.asText().isBlank() ? null : value.asText().strip();
    }

    private static String price(JsonNode node, String field) {
        var value = node.get(field);
        if (value == null || value.isNull()) return null;
        if (!value.isNumber()) throw new IllegalArgumentException();
        return value.decimalValue().toPlainString();
    }

    private static String normalized(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
    }

    private static String safe(String value, int max) {
        return value == null ? "" : value.substring(0, Math.min(value.length(), max));
    }

    public record OrderSummary(UUID id, String status, String paymentStatus, String paymentMethod,
            BigDecimal totalAmount, boolean returnEligible, String returnStatus) {}
}
