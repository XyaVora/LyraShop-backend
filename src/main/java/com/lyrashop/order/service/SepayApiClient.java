package com.lyrashop.order.service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.JsonNode;
import com.lyrashop.config.SepayProperties;

@Component
public class SepayApiClient {
    private static final int MAX_PAGES = 3;

    private final SepayProperties properties;
    private final RestClient client;

    @Autowired
    public SepayApiClient(SepayProperties properties) {
        this(properties, createClient(properties));
    }

    SepayApiClient(SepayProperties properties, RestClient client) {
        this.properties = properties;
        this.client = client;
    }

    private static RestClient createClient(SepayProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(5000);
        return RestClient.builder().requestFactory(factory)
                .baseUrl(properties.apiPollingEnabled() ? properties.apiBaseUrl()
                        : "https://userapi-sandbox.sepay.vn/v2").build();
    }

    public List<SepayApiTransaction> findByCode(String code) {
        if (!properties.apiPollingEnabled()) return List.of();
        List<SepayApiTransaction> transactions = new ArrayList<>();
        for (int page = 1; page <= MAX_PAGES; page++) {
            int currentPage = page;
            JsonNode response = client.get().uri(uri -> uri.path("/transactions")
                            .queryParam("q", code).queryParam("transfer_type", "in")
                            .queryParam("per_page", 100).queryParam("page", currentPage)
                            .queryParam("timestamp_format", "iso8601").build())
                    .headers(headers -> headers.setBearerAuth(properties.apiToken()))
                    .retrieve().body(JsonNode.class);
            if (response == null || !"success".equals(response.path("status").asText())
                    || !response.path("data").isArray()) {
                throw new IllegalStateException("Invalid SePay API response");
            }
            response.path("data").forEach(node -> {
                SepayApiTransaction transaction = parse(node);
                if (transaction != null) transactions.add(transaction);
            });
            if (!response.path("meta").path("pagination").path("has_more").asBoolean(false)) break;
            if (page < MAX_PAGES) {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("SePay API polling interrupted", exception);
                }
            }
        }
        return transactions;
    }

    static SepayApiTransaction parse(JsonNode node) {
        try {
            if (!node.path("amount_in").isNumber()) return null;
            return new SepayApiTransaction(UUID.fromString(node.path("id").asText()),
                    node.path("code").asText(""), node.path("transaction_content").asText(""),
                    node.path("account_number").asText(""), node.path("amount_in").decimalValue(),
                    node.path("transfer_type").asText(""),
                    OffsetDateTime.parse(node.path("transaction_date").asText()).toInstant());
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
