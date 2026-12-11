package com.lyrashop.support;

import java.util.List;
import java.util.Map;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class OpenAiChatClient {
    private final SupportChatProperties properties;
    private final RestClient client;

    @Autowired
    public OpenAiChatClient(SupportChatProperties properties) {
        this(properties, createClient());
    }

    OpenAiChatClient(SupportChatProperties properties, RestClient client) {
        this.properties = properties;
        this.client = client;
    }

    private static RestClient createClient() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(12000);
        return RestClient.builder().baseUrl("https://api.openai.com/v1")
                .requestFactory(factory).build();
    }

    public JsonNode respond(List<JsonNode> input, List<Map<String, Object>> tools, boolean finalAnswer) {
        if (properties.gemini() || !properties.available()) throw SupportChatException.unavailable();
        try {
            JsonNode result = client.post().uri("/responses")
                    .headers(headers -> headers.setBearerAuth(properties.apiKey()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("model", properties.modelName(), "store", false,
                            "input", input, "tools", tools,
                            "tool_choice", finalAnswer ? "none" : "auto",
                            "parallel_tool_calls", false,
                            "reasoning", Map.of("effort", "low"),
                            "include", List.of("reasoning.encrypted_content"),
                            "max_output_tokens", 2000))
                    .retrieve().body(JsonNode.class);
            if (result == null || !"completed".equals(result.path("status").asText())
                    || !result.path("output").isArray()) throw SupportChatException.unavailable();
            return result;
        } catch (RestClientException exception) {
            // Do not propagate provider bodies, submitted content or credentials to logs/clients.
            throw SupportChatException.unavailable();
        }
    }
}
