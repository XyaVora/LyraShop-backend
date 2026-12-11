package com.lyrashop.support;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Adapts the bounded chat transcript to Gemini's native generateContent protocol. */
@Component
public class GeminiChatClient {
    private final SupportChatProperties properties;
    private final RestClient client;
    private final ObjectMapper mapper;

    @Autowired
    public GeminiChatClient(SupportChatProperties properties, ObjectMapper mapper) {
        this(properties, mapper, createClient());
    }

    GeminiChatClient(SupportChatProperties properties, ObjectMapper mapper, RestClient client) {
        this.properties = properties;
        this.mapper = mapper;
        this.client = client;
    }

    private static RestClient createClient() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(12000);
        return RestClient.builder().baseUrl("https://generativelanguage.googleapis.com/v1beta")
                .requestFactory(factory).build();
    }

    public JsonNode respond(List<JsonNode> input, List<Map<String, Object>> tools, boolean finalAnswer) {
        if (!properties.gemini() || !properties.available()) throw SupportChatException.unavailable();
        try {
            JsonNode response = client.post().uri("/models/{model}:generateContent", properties.geminiModelName())
                    .header("x-goog-api-key", properties.geminiApiKey().strip())
                    .contentType(MediaType.APPLICATION_JSON).body(request(input, tools, finalAnswer))
                    .retrieve().body(JsonNode.class);
            return normalize(response);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 429) {
                throw new SupportChatException(HttpStatus.TOO_MANY_REQUESTS, "AI_PROVIDER_RATE_LIMITED",
                        "Gemini đã đạt hạn mức. Vui lòng dùng hỗ trợ theo chủ đề hoặc thử lại sau.");
            }
            throw SupportChatException.unavailable();
        } catch (RestClientException | JsonProcessingException exception) {
            // Never expose provider error bodies, submitted content or credentials.
            throw SupportChatException.unavailable();
        }
    }

    private Object request(List<JsonNode> input, List<Map<String, Object>> tools, boolean finalAnswer)
            throws JsonProcessingException {
        var contents = mapper.createArrayNode();
        var instructions = mapper.createArrayNode();
        Map<String, JsonNode> calls = new HashMap<>();
        for (var item : input) {
            String type = item.path("type").asText();
            String role = item.path("role").asText();
            if ("developer".equals(role)) {
                instructions.add(mapper.valueToTree(Map.of("text", item.path("content").asText())));
            } else if ("user".equals(role) || "assistant".equals(role)) {
                contents.add(mapper.valueToTree(Map.of("role", "assistant".equals(role) ? "model" : "user",
                        "parts", List.of(Map.of("text", item.path("content").asText())))));
            } else if ("gemini_content".equals(type)) {
                // Preserve the entire native model content, including all thought signatures.
                contents.add(item.path("content"));
            } else if ("function_call".equals(type)) {
                calls.put(item.path("call_id").asText(), item);
            } else if ("function_call_output".equals(type)) {
                JsonNode call = calls.get(item.path("call_id").asText());
                if (call == null) throw SupportChatException.unavailable();
                Map<String, Object> result = new HashMap<>();
                result.put("name", call.path("name").asText());
                result.put("response", Map.of("result", mapper.readTree(item.path("output").asText())));
                if (!call.path("gemini_id").asText().isBlank()) result.put("id", call.path("gemini_id").asText());
                JsonNode last = contents.isEmpty() ? null : contents.get(contents.size() - 1);
                JsonNode part = mapper.valueToTree(Map.of("functionResponse", result));
                if (last != null && "user".equals(last.path("role").asText())
                        && last.path("parts").path(0).has("functionResponse")) {
                    ((ArrayNode) last.path("parts")).add(part);
                } else {
                    contents.add(mapper.valueToTree(Map.of("role", "user", "parts", List.of(part))));
                }
            }
        }
        var declarations = tools.stream().map(tool -> Map.of("name", tool.get("name"),
                "description", tool.get("description"), "parametersJsonSchema", tool.get("parameters"))).toList();
        return Map.of("systemInstruction", Map.of("parts", instructions), "contents", contents,
                "tools", List.of(Map.of("functionDeclarations", declarations)),
                "toolConfig", Map.of("functionCallingConfig", Map.of("mode", finalAnswer ? "NONE" : "AUTO")),
                "generationConfig", Map.of("maxOutputTokens", 2000,
                        "thinkingConfig", Map.of("thinkingLevel", "LOW")));
    }

    private JsonNode normalize(JsonNode response) throws JsonProcessingException {
        if (response == null) throw SupportChatException.unavailable();
        var candidate = response.path("candidates").path(0);
        var content = candidate.path("content");
        if (!"STOP".equals(candidate.path("finishReason").asText()) || !content.path("parts").isArray()) {
            throw SupportChatException.unavailable();
        }
        var output = mapper.createArrayNode();
        output.addObject().put("type", "gemini_content").set("content", content);
        StringBuilder text = new StringBuilder();
        int index = 0;
        for (var part : content.path("parts")) {
            if (part.has("functionCall")) {
                var call = part.path("functionCall");
                var normalized = output.addObject().put("type", "function_call")
                        .put("name", call.path("name").asText())
                        .put("call_id", "gemini-" + java.util.UUID.randomUUID() + "-" + index++)
                        .put("gemini_id", call.path("id").asText());
                normalized.put("arguments", mapper.writeValueAsString(call.path("args")));
            } else if (part.has("text") && !part.path("thought").asBoolean(false)) {
                text.append(part.path("text").asText());
            }
        }
        if (!text.isEmpty()) output.addObject().put("type", "message").set("content",
                mapper.valueToTree(List.of(Map.of("type", "output_text", "text", text.toString()))));
        return mapper.createObjectNode().put("status", "completed").set("output", output);
    }
}
