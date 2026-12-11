package com.lyrashop.support;

import static org.assertj.core.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class SupportProductCriteriaTests {
    private SupportProductCriteria parse(String message) {
        return SupportProductCriteria.from(new SupportChatRequest(message, List.of(), null, null));
    }

    @Test void vietnameseAmountsPreserveStrictAndInclusiveBoundaries() {
        assertThat(parse("quần trên 500 nghìn").minPrice()).isEqualByComparingTo("500000.01");
        assertThat(parse("quần trên 500k").minPrice()).isEqualByComparingTo("500000.01");
        assertThat(parse("quần dưới 500.000 đồng").maxPrice()).isEqualByComparingTo("499999.99");
        assertThat(parse("quần từ 0,5 triệu").minPrice()).isEqualByComparingTo("500000");
        assertThat(parse("quần không quá 500 nghìn").maxPrice()).isEqualByComparingTo("500000");
        assertThat(parse("quần từ 500 đến 700 nghìn").minPrice()).isEqualByComparingTo("500000");
        assertThat(parse("quần từ 500 đến 700 nghìn").maxPrice()).isEqualByComparingTo("700000");
    }

    @Test void onlyCustomerHistorySuppliesFollowUpConstraintsAndNewTypeResetsBudget() {
        var history = List.of(new SupportChatRequest.Message("user", "Tìm quần dưới 300k"),
                new SupportChatRequest.Message("assistant", "Bạn muốn áo trên 1 triệu không?"));
        var result = SupportProductCriteria.from(new SupportChatRequest("Trên 500 nghìn nhé", history, null, null));
        assertThat(result.kind()).isEqualTo("quan");
        assertThat(result.minPrice()).isEqualByComparingTo("500000.01");
        assertThat(result.maxPrice()).isNull();
        assertThat(SupportProductCriteria.from(new SupportChatRequest("Chuyển sang áo", history, null, null)).maxPrice()).isNull();
    }

    @Test void typeMatchingDoesNotUseDescriptionsOrOtherTypeNamesLaterInTitle() throws Exception {
        var criteria = parse("quần trên 500 nghìn");
        assertThat(criteria.matchesKind("Quần tây nam", "quan-tay-nam")).isTrue();
        assertThat(criteria.matchesKind("Áo sơ mi phối quần", "ao-so-mi-phoi-quan")).isFalse();
        assertThat(criteria.matchesKind("Jeans slim fit", "jeans-slim-fit")).isTrue();
        assertThat(criteria.matchesPrice(new java.math.BigDecimal("500000"))).isFalse();
        assertThat(parse("quần áo dưới 1 triệu").kind()).isNull();
        var args = new com.fasterxml.jackson.databind.ObjectMapper().readTree("{\"keyword\":\"quần tây\"}");
        assertThat(criteria.constrain(args).path("keyword").asText()).isEqualTo("quần tây");
    }
}
