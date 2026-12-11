package com.lyrashop.support;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lyrashop.support.SupportChatResponse.ProductCard;

/** Explicit customer constraints take precedence over model-generated search arguments. */
public record SupportProductCriteria(String kind, BigDecimal minPrice, BigDecimal maxPrice) {
    private static final BigDecimal CENT = new BigDecimal("0.01");
    private static final String AMOUNT = "([0-9]+(?:[.,][0-9]+)*)\\s*(nghin|ngan|trieu|tr|k|vnd|dong|d)?";
    private static final Pattern BUDGET = Pattern.compile(
            "\\b(khong qua|toi da|it nhat|lon hon|nho hon|tren|hon|duoi|tu|den)\\s*" + AMOUNT + "\\b");
    private static final Pattern RANGE = Pattern.compile(
            "\\b(?:tu|khoang)\\s*" + AMOUNT + "\\s*(?:den|toi|-)\\s*" + AMOUNT + "\\b");
    private static final Pattern KIND = Pattern.compile("\\b(quan|jeans|jogger|shorts|chino|ao|blazer|so mi|vay|dam|giay|sneaker|tui)\\b");

    public static SupportProductCriteria from(SupportChatRequest request) {
        var result = new SupportProductCriteria(null, null, null);
        if (request.history() != null) for (var message : request.history()) {
            if ("user".equals(message.role()) && !SupportChatPrivacy.localOnly(message.text())) result = result.update(message.text());
        }
        return result.update(request.message());
    }

    public SupportProductCriteria update(String message) {
        String text = normalized(message);
        String nextKind = kindIn(text);
        BigDecimal min = minPrice;
        BigDecimal max = maxPrice;
        if (nextKind != null && !nextKind.equals(kind)) { min = null; max = null; }
        var range = RANGE.matcher(text);
        if (range.find()) {
            min = amount(range.group(1), range.group(2) == null ? range.group(4) : range.group(2));
            max = amount(range.group(3), range.group(4));
        } else {
            var budget = BUDGET.matcher(text);
            if (budget.find()) {
                BigDecimal value = amount(budget.group(2), budget.group(3));
                switch (budget.group(1)) {
                    case "tren", "hon", "lon hon" -> { min = value.add(CENT); max = null; }
                    case "tu", "it nhat" -> { min = value; max = null; }
                    case "duoi", "nho hon" -> { min = null; max = value.subtract(CENT).max(BigDecimal.ZERO); }
                    default -> { min = null; max = value; }
                }
            }
        }
        return new SupportProductCriteria(nextKind == null ? kind : nextKind, min, max);
    }

    public boolean active() { return kind != null || minPrice != null || maxPrice != null; }

    public JsonNode constrain(JsonNode args) {
        ObjectNode result = args.deepCopy();
        if (kind != null) {
            // Keep a correct, more specific query such as "quần tây"; replace unrelated/empty queries.
            if (!kind.equals(kindIn(args.path("keyword").asText()))) result.put("keyword", kind);
            result.putNull("category");
        }
        if (minPrice != null || maxPrice != null) {
            if (minPrice == null) result.putNull("minPrice"); else result.put("minPrice", minPrice);
            if (maxPrice == null) result.putNull("maxPrice"); else result.put("maxPrice", maxPrice);
        }
        return result;
    }

    public ProductCard filter(ProductCard product) {
        if (!active()) return product;
        if (!matchesKind(product.name(), product.slug())) return null;
        var variants = product.variants().stream().filter(variant -> variant.stock() > 0 && matchesPrice(variant.price())).toList();
        return variants.isEmpty() ? null : new ProductCard(product.id(), product.name(), product.slug(), product.description(),
                product.basePrice(), variants, product.images());
    }

    public boolean matchesKind(String name, String slug) {
        if (kind == null) return true;
        String actual = firstKind(normalized(name));
        if (actual == null) actual = firstKind(normalized(slug).replace('-', ' '));
        return kind.equals(actual);
    }

    public boolean matchesPrice(BigDecimal price) {
        return price != null && (minPrice == null || price.compareTo(minPrice) >= 0)
                && (maxPrice == null || price.compareTo(maxPrice) <= 0);
    }

    public static String kindIn(String text) {
        var matcher = KIND.matcher(normalized(text));
        String result = null;
        while (matcher.find()) {
            String value = canonical(matcher.group());
            if (result != null && !result.equals(value)) return null; // A mixed request such as "quần áo" is not pants-only.
            result = value;
        }
        return result;
    }

    private static String firstKind(String text) {
        var matcher = KIND.matcher(text);
        return matcher.find() ? canonical(matcher.group()) : null;
    }

    private static String canonical(String value) {
        return switch (value) {
            case "jeans", "jogger", "shorts", "chino" -> "quan";
            case "blazer", "so mi" -> "ao";
            case "sneaker" -> "giay";
            default -> value;
        };
    }

    private static BigDecimal amount(String value, String unit) {
        String number = value.matches("[0-9]{1,3}(?:[.,][0-9]{3})+") ? value.replaceAll("[.,]", "") : value.replace(',', '.');
        BigDecimal multiplier = unit == null ? BigDecimal.ONE : switch (unit) {
            case "k", "nghin", "ngan" -> new BigDecimal("1000");
            case "tr", "trieu" -> new BigDecimal("1000000");
            default -> BigDecimal.ONE;
        };
        return new BigDecimal(number).multiply(multiplier).setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private static String normalized(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
    }
}
