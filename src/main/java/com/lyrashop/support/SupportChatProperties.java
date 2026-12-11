package com.lyrashop.support;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.support-chat")
public record SupportChatProperties(boolean enabled, String apiKey, String model,
        String provider, String geminiApiKey, String geminiModel) {
    @org.springframework.boot.context.properties.bind.ConstructorBinding
    public SupportChatProperties {}

    public SupportChatProperties(boolean enabled, String apiKey, String model) {
        this(enabled, apiKey, model, "openai", null, null);
    }

    public boolean available() {
        String key = gemini() ? geminiApiKey : apiKey;
        return enabled && (gemini() || "openai".equals(providerName())) && key != null && !key.isBlank();
    }

    public String providerName() {
        return provider == null || provider.isBlank() ? "gemini" : provider.strip().toLowerCase(java.util.Locale.ROOT);
    }

    public boolean gemini() { return "gemini".equals(providerName()); }

    public String geminiModelName() {
        String name = geminiModel == null || geminiModel.isBlank() ? "gemini-3.1-flash-lite" : geminiModel.strip();
        if (!name.matches("[a-zA-Z0-9._-]{1,100}")) throw SupportChatException.unavailable();
        return name;
    }

    public String modelName() {
        return model == null || model.isBlank() ? "gpt-5.4-mini" : model.strip();
    }

    @Override
    public String toString() {
        return "SupportChatProperties[enabled=" + enabled + ", provider=" + providerName() + "]";
    }
}
