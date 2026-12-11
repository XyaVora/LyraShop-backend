package com.lyrashop.support;

import java.util.List;
import java.util.Map;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

/** Select exactly the configured provider, with no automatic paid-provider fallback. */
@Component
public class SupportChatClient {
    private final SupportChatProperties properties;
    private final OpenAiChatClient openAi;
    private final GeminiChatClient gemini;

    public SupportChatClient(SupportChatProperties properties, OpenAiChatClient openAi, GeminiChatClient gemini) {
        this.properties = properties;
        this.openAi = openAi;
        this.gemini = gemini;
    }

    public JsonNode respond(List<JsonNode> input, List<Map<String, Object>> tools, boolean finalAnswer) {
        if (!properties.available()) throw SupportChatException.unavailable();
        return properties.gemini() ? gemini.respond(input, tools, finalAnswer) : openAi.respond(input, tools, finalAnswer);
    }
}
