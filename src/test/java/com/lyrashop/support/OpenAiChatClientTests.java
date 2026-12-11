package com.lyrashop.support;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class OpenAiChatClientTests {
    @Test
    void sendsServerKeyStatelessBoundedResponsesRequest() {
        var properties = new SupportChatProperties(true, "secret-test-key", null);
        var builder = RestClient.builder().baseUrl("https://api.openai.com/v1");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.openai.com/v1/responses"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer secret-test-key"))
                .andExpect(content().json("""
                        {"model":"gpt-5.4-mini","store":false,"max_output_tokens":2000,
                         "tool_choice":"auto","parallel_tool_calls":false,
                         "include":["reasoning.encrypted_content"],"reasoning":{"effort":"low"}}
                        """))
                .andRespond(withSuccess("{\"status\":\"completed\",\"output\":[]}", MediaType.APPLICATION_JSON));
        var response = new OpenAiChatClient(properties, builder.build()).respond(List.of(), List.of(), false);
        assertThat(response.path("status").asText()).isEqualTo("completed");
        assertThat(properties.toString()).doesNotContain("secret-test-key");
        server.verify();
    }

    @Test
    void providerErrorsAreRedactedAndNeverRetriedAutomatically() {
        var builder = RestClient.builder().baseUrl("https://api.openai.com/v1");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.openai.com/v1/responses"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body("private provider details secret-test-key"));
        var client = new OpenAiChatClient(new SupportChatProperties(true, "secret-test-key", "custom-model"), builder.build());
        assertThatThrownBy(() -> client.respond(List.of(), List.of(), false))
                .isInstanceOf(SupportChatException.class).hasMessageNotContaining("secret-test-key");
        server.verify();
    }

    @Test
    void disabledOrMissingKeyNeverCallsProvider() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new OpenAiChatClient(new SupportChatProperties(true, "", null), builder.build());
        assertThatThrownBy(() -> client.respond(List.of(), List.of(), true)).isInstanceOf(SupportChatException.class);
        assertThat(new SupportChatProperties(false, "key", null).available()).isFalse();
        server.verify();
    }

    @Test
    void incompleteOutputIsNotShownAsASuccessfulAnswer() {
        var builder = RestClient.builder().baseUrl("https://api.openai.com/v1");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.openai.com/v1/responses"))
                .andExpect(content().json("{\"tool_choice\":\"none\"}"))
                .andRespond(withSuccess("{\"status\":\"incomplete\",\"output\":[]}", MediaType.APPLICATION_JSON));
        var client = new OpenAiChatClient(new SupportChatProperties(true, "key", null), builder.build());
        assertThatThrownBy(() -> client.respond(List.of(), List.of(), true)).isInstanceOf(SupportChatException.class);
        server.verify();
    }
}
