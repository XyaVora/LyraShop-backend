package com.lyrashop.support;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class GeminiSupportPrivacyTests {
    private final ObjectMapper mapper = new ObjectMapper();
    private final SupportChatProperties properties = new SupportChatProperties(true, null, null, "gemini", "key", null);
    private final SupportChatClient client = mock(SupportChatClient.class);
    private final SupportChatKnowledge knowledge = mock(SupportChatKnowledge.class);
    private final SupportChatService service = new SupportChatService(client, knowledge, mapper, properties);

    @Test void localOrderRequestsNeverReachGemini() {
        UUID owner = UUID.randomUUID();
        when(knowledge.recentOrders(owner)).thenReturn(List.of());
        var result = service.reply(new SupportChatRequest("Đơn hàng của tôi", List.of(), null, null), owner);
        assertThat(result.mode()).isEqualTo("basic");
        verify(knowledge).recentOrders(owner);
        verifyNoInteractions(client);
    }

    @Test void obviousPrivateQuestionsAndHistoryAreKeptOutOfProviderRequests() {
        assertThat(SupportChatPrivacy.localOnly("Email customer@example.test")).isTrue();
        assertThat(SupportChatPrivacy.localOnly("Số tôi là 0912345678")).isTrue();
        assertThat(SupportChatPrivacy.localOnly("Tôi cần áo dưới 500 nghìn")).isFalse();
        when(knowledge.storeContext(false)).thenReturn(Map.of("returnWindowDays", 7));
        when(client.respond(anyList(), anyList(), anyBoolean())).thenAnswer(invocation -> {
            assertThat(invocation.getArgument(0).toString()).doesNotContain("customer@example.test", "0912345678", "Đơn hàng của tôi");
            assertThat(invocation.getArgument(1).toString()).doesNotContain("recent_orders");
            return mapper.readTree("{\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"Bạn thích màu nào?\"}]}]}");
        });
        service.reply(new SupportChatRequest("Tìm áo", List.of(
                new SupportChatRequest.Message("user", "Email customer@example.test"),
                new SupportChatRequest.Message("user", "0912345678"),
                new SupportChatRequest.Message("user", "Đơn hàng của tôi")), null, null), null);
    }

    @Test void evenAnUnexpectedModelOrderToolCallGetsNoPrivateData() throws Exception {
        UUID owner = UUID.randomUUID();
        when(knowledge.storeContext(true)).thenReturn(Map.of("signedIn", true));
        when(client.respond(anyList(), anyList(), anyBoolean()))
                .thenReturn(mapper.readTree("{\"output\":[{\"type\":\"function_call\",\"name\":\"recent_orders\",\"call_id\":\"bad-call\",\"arguments\":\"{}\"}]}"))
                .thenReturn(mapper.readTree("{\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"Bạn hãy mở tài khoản.\"}]}]}"));
        assertThat(service.reply(new SupportChatRequest("Bạn giúp tôi nhé", List.of(), null, null), owner).orders()).isEmpty();
        verify(knowledge, never()).recentOrders(any());
    }

    @Test void onlySelectedProviderIsUsedAndGeminiDoesNotRequireAnOpenAiKey() {
        var openAi = mock(OpenAiChatClient.class);
        var gemini = mock(GeminiChatClient.class);
        var router = new SupportChatClient(properties, openAi, gemini);
        assertThat(properties.available()).isTrue();
        when(gemini.respond(anyList(), anyList(), anyBoolean())).thenThrow(SupportChatException.unavailable());
        assertThatThrownBy(() -> router.respond(List.of(), List.of(), false)).isInstanceOf(SupportChatException.class);
        verifyNoInteractions(openAi);
    }
}
