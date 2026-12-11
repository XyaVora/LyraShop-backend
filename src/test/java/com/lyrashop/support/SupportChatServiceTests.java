package com.lyrashop.support;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lyrashop.support.SupportChatResponse.ProductCard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SupportChatServiceTests {
    private final ObjectMapper mapper = new ObjectMapper();
    private final SupportChatClient client = mock(SupportChatClient.class);
    private final SupportChatKnowledge knowledge = mock(SupportChatKnowledge.class);
    private final SupportChatService service = new SupportChatService(client, knowledge, mapper,
            new SupportChatProperties(true, "test-key", null));

    @BeforeEach void context() { when(knowledge.storeContext(anyBoolean())).thenReturn(Map.of("returnWindowDays", 7)); }
    private SupportChatRequest request() { return new SupportChatRequest("Tôi muốn áo đen dưới 500 nghìn", List.of(), null, null); }
    private JsonNode answer(String text) {
        return mapper.valueToTree(Map.of("output", List.of(Map.of("type", "message", "content",
                List.of(Map.of("type", "output_text", "text", text))))));
    }
    private JsonNode call(String name, String arguments) {
        return mapper.valueToTree(Map.of("output", List.of(Map.of("type", "function_call", "call_id", "call-1",
                "name", name, "arguments", arguments))));
    }

    @Test void historyIsForwardedAndCurrentProductIsAnUntrustedDataItem() {
        when(client.respond(anyList(), anyList(), anyBoolean())).thenAnswer(invocation -> {
            List<JsonNode> input = invocation.getArgument(0);
            assertThat(input.getFirst().path("role").asText()).isEqualTo("developer");
            assertThat(input.stream().filter(item -> "user".equals(item.path("role").asText())
                    && item.path("content").asText().contains("store_context"))
                    .findFirst().orElseThrow().path("role").asText()).isEqualTo("user");
            assertThat(input.toString()).contains("áo đi làm", "Màu nào", "currentProductSlug", "ao-so-mi");
            return answer("Bạn thích dáng suông hay ôm?");
        });
        var request = new SupportChatRequest("Dáng suông", List.of(new SupportChatRequest.Message("user", "áo đi làm"),
                new SupportChatRequest.Message("assistant", "Màu nào?")), null, "ao-so-mi");
        assertThat(service.reply(request, null).mode()).isEqualTo("ai");
    }

    @Test void productCardsComeOnlyFromReadOnlySearchAndToolOutputIsReplayed() {
        var product = new ProductCard(UUID.randomUUID(), "Áo thật", "ao-that", "Cotton", BigDecimal.TEN,
                List.of(new com.lyrashop.catalog.variant.dto.PublicProductVariantResponse(UUID.randomUUID(), "sku", "M", "Đen", BigDecimal.TEN, 2)), List.of());
        when(knowledge.search(any())).thenReturn(List.of(product));
        when(client.respond(anyList(), anyList(), anyBoolean()))
                .thenReturn(call("search_products", "{\"keyword\":\"áo\",\"maxPrice\":500000}"))
                .thenAnswer(invocation -> {
                    assertThat(invocation.getArgument(0).toString()).contains("function_call_output", "Áo thật", "call-1");
                    return answer("Bạn có thể xem áo này.");
                });
        assertThat(service.reply(request(), null).products()).containsExactly(product);
        verify(client, times(2)).respond(anyList(), anyList(), eq(false));
    }

    @Test void guestsCannotRetrieveOrdersEvenWhenModelSuppliesAUserId() {
        when(client.respond(anyList(), anyList(), anyBoolean()))
                .thenReturn(call("recent_orders", "{\"userId\":\"victim\"}"))
                .thenAnswer(invocation -> {
                    assertThat(invocation.getArgument(0).toString()).contains("loginRequired");
                    return answer("Bạn hãy đăng nhập.");
                });
        assertThat(service.reply(request(), null).orders()).isEmpty();
        verify(knowledge, never()).recentOrders(any());
    }

    @Test void authenticatedOrdersAlwaysUseServerIdentityAndOnlySanitizedSummaries() {
        UUID owner = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        when(knowledge.recentOrders(owner)).thenReturn(List.of(new SupportChatKnowledge.OrderSummary(orderId,
                "SHIPPING", "PAID", "COD", BigDecimal.TEN, false, null)));
        when(client.respond(anyList(), anyList(), anyBoolean()))
                .thenReturn(call("recent_orders", "{\"userId\":\"victim\"}"))
                .thenReturn(answer("Đơn của bạn đang giao."));
        assertThat(service.reply(request(), owner).orders().getFirst().id()).isEqualTo(orderId);
        verify(knowledge).recentOrders(owner);
    }

    @Test void malformedUnknownAndMutatingToolsAreNotExecuted() {
        when(client.respond(anyList(), anyList(), anyBoolean()))
                .thenReturn(call("cancel_order", "{}"))
                .thenAnswer(invocation -> {
                    assertThat(invocation.getArgument(0).toString()).contains("Unknown read-only tool");
                    return answer("Bạn cần mở đơn hàng để hủy.");
                });
        service.reply(request(), null);
        verify(knowledge, never()).recentOrders(any());
        verify(knowledge, never()).search(any());
    }

    @Test void loopingModelIsBoundedAndLastRequestDisablesTools() {
        when(client.respond(anyList(), anyList(), anyBoolean())).thenReturn(call("search_products", "{}"));
        when(knowledge.search(any())).thenReturn(List.of());
        assertThatThrownBy(() -> service.reply(request(), null)).isInstanceOf(SupportChatException.class);
        verify(client, times(3)).respond(anyList(), anyList(), anyBoolean());
        verify(client).respond(anyList(), anyList(), eq(true));
        verify(knowledge, times(2)).search(any());
    }

    @Test void pantsAbove500kCannotBeRelaxedByModelSearchOrDetailCalls() {
        var variant = new com.lyrashop.catalog.variant.dto.PublicProductVariantResponse(UUID.randomUUID(), "sku", "M", "Đen", new BigDecimal("650000"), 2);
        var pants = new ProductCard(UUID.randomUUID(), "Quần tây", "quan-tay", "", BigDecimal.TEN, List.of(variant), List.of());
        var shirt = new ProductCard(UUID.randomUUID(), "Áo sơ mi", "ao-so-mi", "Phối với quần", BigDecimal.TEN, List.of(variant), List.of());
        when(knowledge.search(any())).thenAnswer(invocation -> {
            JsonNode args = invocation.getArgument(0);
            assertThat(args.path("keyword").asText()).isEqualTo("quan");
            assertThat(args.path("category").isNull()).isTrue();
            assertThat(args.path("minPrice").decimalValue()).isEqualByComparingTo("500000.01");
            assertThat(args.path("maxPrice").isNull()).isTrue();
            return List.of(shirt, pants);
        });
        when(knowledge.detail(shirt.id())).thenReturn(shirt);
        when(client.respond(anyList(), anyList(), anyBoolean()))
                .thenReturn(call("search_products", "{\"keyword\":\"áo\",\"category\":\"ao-nam\",\"maxPrice\":500000}"))
                .thenReturn(call("product_details", "{\"id\":\"" + shirt.id() + "\"}"))
                .thenReturn(answer("Bạn xem mẫu quần phù hợp dưới đây."));
        var reply = service.reply(new SupportChatRequest("Quần trên 500 nghìn", List.of(), null, null), null);
        assertThat(reply.products()).containsExactly(pants);
    }

    @Test void emptyPantsResultsDoNotTurnIntoAnAlternativeShirtRecommendation() {
        when(knowledge.search(any())).thenReturn(List.of());
        when(client.respond(anyList(), anyList(), anyBoolean()))
                .thenReturn(call("search_products", "{}"))
                .thenReturn(answer("Bạn có thể mua áo sơ mi thay thế."));
        var reply = service.reply(new SupportChatRequest("quần trên 500 nghìn", List.of(), null, null), null);
        assertThat(reply.products()).isEmpty();
        assertThat(reply.text()).contains("đúng loại và khoảng giá").doesNotContain("áo sơ mi");
    }
}
