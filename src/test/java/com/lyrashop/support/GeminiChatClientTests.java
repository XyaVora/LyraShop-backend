package com.lyrashop.support;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class GeminiChatClientTests {
    private static final String URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent";
    private final ObjectMapper mapper = new ObjectMapper();
    private final SupportChatProperties properties = new SupportChatProperties(true, "unused-openai-key", null,
            "gemini", "private-gemini-key", null);
    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://generativelanguage.googleapis.com/v1beta");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final GeminiChatClient client = new GeminiChatClient(properties, mapper, builder.build());

    @Test void sendsGeminiKeyInHeaderAndNativeTextAndToolSchema() {
        server.expect(requestTo(URL)).andExpect(header("x-goog-api-key", "private-gemini-key"))
                .andExpect(content().json("""
                        {"systemInstruction":{"parts":[{"text":"Store instructions"}]},
                         "contents":[{"role":"user","parts":[{"text":"Tôi cần áo"}]}],
                         "generationConfig":{"maxOutputTokens":2000,"thinkingConfig":{"thinkingLevel":"LOW"}},
                         "tools":[{"functionDeclarations":[{"name":"search_products","description":"Search",
                         "parametersJsonSchema":{"type":"object","properties":{}}}]}],
                         "toolConfig":{"functionCallingConfig":{"mode":"AUTO"}}}
                        """))
                .andRespond(withSuccess("""
                        {"candidates":[{"finishReason":"STOP","content":{"role":"model","parts":[
                          {"text":"Hidden reasoning","thought":true},{"text":"Bạn thích màu nào?"}]}}]}
                        """, MediaType.APPLICATION_JSON));
        List<JsonNode> input = List.of(mapper.valueToTree(Map.of("role", "developer", "content", "Store instructions")),
                mapper.valueToTree(Map.of("role", "user", "content", "Tôi cần áo")));
        List<Map<String, Object>> tools = List.of(Map.of("name", "search_products", "description", "Search",
                "parameters", Map.of("type", "object", "properties", Map.of()), "strict", true));
        var response = client.respond(input, tools, false);
        assertThat(response.path("output").path(1).path("content").path(0).path("text").asText()).isEqualTo("Bạn thích màu nào?");
        assertThat(response.path("output").path(1).toString()).doesNotContain("Hidden reasoning");
        assertThat(properties.toString()).doesNotContain("private-gemini-key", "unused-openai-key");
        server.verify();
    }

    @Test void preservesSignedNativeToolCallsAndGroupsTheirResults() {
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                {"candidates":[{"finishReason":"STOP","content":{"role":"model","parts":[
                  {"thoughtSignature":"signed-value","functionCall":{"id":"google-1","name":"search_products","args":{"keyword":"áo"}}},
                  {"functionCall":{"id":"google-2","name":"product_details","args":{"id":"public-product"}}}]}}]}
                """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL)).andExpect(content().json("""
                {"contents":[{"role":"user","parts":[{"text":"Tìm áo"}]},
                  {"role":"model","parts":[
                    {"thoughtSignature":"signed-value","functionCall":{"id":"google-1","name":"search_products","args":{"keyword":"áo"}}},
                    {"functionCall":{"id":"google-2","name":"product_details","args":{"id":"public-product"}}}]},
                  {"role":"user","parts":[
                    {"functionResponse":{"id":"google-1","name":"search_products","response":{"result":{"stock":2}}}},
                    {"functionResponse":{"id":"google-2","name":"product_details","response":{"result":{"stock":2}}}}]}],
                 "toolConfig":{"functionCallingConfig":{"mode":"NONE"}}}
                """))
                .andRespond(withSuccess("{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"role\":\"model\",\"parts\":[{\"text\":\"Có áo còn hàng.\"}]}}]}", MediaType.APPLICATION_JSON));
        List<JsonNode> input = new ArrayList<>();
        input.add(mapper.valueToTree(Map.of("role", "user", "content", "Tìm áo")));
        JsonNode first = client.respond(input, List.of(), false);
        first.path("output").forEach(input::add);
        for (var call : first.path("output")) if ("function_call".equals(call.path("type").asText())) {
            input.add(mapper.valueToTree(Map.of("type", "function_call_output", "call_id", call.path("call_id").asText(),
                    "output", "{\"stock\":2}")));
        }
        assertThat(client.respond(input, List.of(), true).path("status").asText()).isEqualTo("completed");
        server.verify();
    }

    @Test void quotaErrorsAreRedactedAndNotRetriedOrSentToAnotherProvider() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body("private-gemini-key quota details"));
        assertThatThrownBy(() -> client.respond(List.of(), List.of(), false))
                .isInstanceOfSatisfying(SupportChatException.class, error -> {
                    assertThat(error.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(error.getMessage()).doesNotContain("private-gemini-key");
                });
        server.verify();
    }

    @Test void blockedOrTruncatedOutputIsNotShownAsAnAnswer() {
        server.expect(requestTo(URL)).andRespond(withSuccess(
                "{\"candidates\":[{\"finishReason\":\"MAX_TOKENS\",\"content\":{\"parts\":[{\"text\":\"incomplete\"}]}}]}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.respond(List.of(), List.of(), false)).isInstanceOf(SupportChatException.class);
        server.verify();
    }
}
