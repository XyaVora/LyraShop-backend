package com.lyrashop.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SepayPropertiesTests {
    @Test
    void bankDetailsEnableQrWithoutWebhookSecret() {
        SepayProperties properties = new SepayProperties("VCB", "1017588888", "LYRA TEST", "", "", "");
        assertThat(properties.enabled()).isTrue();
        assertThat(properties.webhookEnabled()).isFalse();
        assertThat(properties.automaticConfirmationEnabled()).isFalse();
        assertThat(new SepayProperties("VCB", "", "LYRA TEST", "secret", "", "").enabled()).isFalse();
        SepayProperties sandbox = new SepayProperties("VCB", "1017588888", "LYRA TEST", "", "token", "sandbox");
        assertThat(sandbox.apiPollingEnabled()).isTrue();
        assertThat(sandbox.automaticConfirmationEnabled()).isTrue();
        assertThat(sandbox.apiBaseUrl()).isEqualTo("https://userapi-sandbox.sepay.vn/v2");
        assertThat(new SepayProperties("VCB", "1017588888", "LYRA TEST", "", "token", "live")
                .apiBaseUrl()).isEqualTo("https://userapi.sepay.vn/v2");
    }
}
