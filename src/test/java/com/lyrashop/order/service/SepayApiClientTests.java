package com.lyrashop.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.lyrashop.config.SepayProperties;

class SepayApiClientTests {
    @Test
    void queriesSandboxWithBearerTokenAndParsesTransaction() {
        var properties = new SepayProperties("VCB", "1017588888", "LYRA TEST", "",
                "test-token", "sandbox");
        RestClient.Builder builder = RestClient.builder().baseUrl(properties.apiBaseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SepayApiClient client = new SepayApiClient(properties, builder.build());
        server.expect(once(), requestTo("https://userapi-sandbox.sepay.vn/v2/transactions"
                        + "?q=LYRA1234567890ABCDEF&transfer_type=in&per_page=100&page=1&timestamp_format=iso8601"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-token"))
                .andRespond(withSuccess("""
                        {"status":"success","data":[{"id":"a1b2c3d4-e5f6-7890-abcd-ef1234567890",
                         "transaction_date":"2026-11-10T09:00:00+07:00","account_number":"1017588888",
                         "transfer_type":"in","amount_in":100000,
                         "transaction_content":"LYRA1234567890ABCDEF","code":"LYRA1234567890ABCDEF"}],
                         "meta":{"pagination":{"has_more":false}}}
                        """, MediaType.APPLICATION_JSON));

        var result = client.findByCode("LYRA1234567890ABCDEF");
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().accountNumber()).isEqualTo("1017588888");
        server.verify();
    }
}
