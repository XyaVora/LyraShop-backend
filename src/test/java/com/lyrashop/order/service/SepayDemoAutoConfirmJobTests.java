package com.lyrashop.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lyrashop.config.SepayProperties;

class SepayDemoAutoConfirmJobTests {
    @Test
    void signsExactOrderDetailsForExistingWebhookFlow() throws Exception {
        var payments = mock(SepayPaymentService.class);
        var properties = new SepayProperties("MB", "0000000001", "Test", "demo-secret", "", "sandbox");
        var job = new SepayDemoAutoConfirmJob(mock(JdbcTemplate.class), new ObjectMapper(), payments, properties);

        job.simulate(new SepayDemoAutoConfirmJob.DemoOrder(
                "LYRA1D2C0E866BD54399", "0000000001", new BigDecimal("720000.00")));

        var body = ArgumentCaptor.forClass(byte[].class);
        var timestamp = ArgumentCaptor.forClass(String.class);
        var signature = ArgumentCaptor.forClass(String.class);
        verify(payments).receive(body.capture(), timestamp.capture(), signature.capture());

        var json = new ObjectMapper().readTree(body.getValue());
        assertThat(json.path("code").asText()).isEqualTo("LYRA1D2C0E866BD54399");
        assertThat(json.path("content").asText()).isEqualTo("LYRA1D2C0E866BD54399");
        assertThat(json.path("accountNumber").asText()).isEqualTo("0000000001");
        assertThat(json.path("transferAmount").asLong()).isEqualTo(720000);
        assertThat(json.path("transferType").asText()).isEqualTo("in");
        assertThat(json.path("id").asLong()).isPositive();

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("demo-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        mac.update(timestamp.getValue().getBytes(StandardCharsets.UTF_8));
        mac.update((byte) '.');
        assertThat(signature.getValue()).isEqualTo("sha256=" + HexFormat.of().formatHex(mac.doFinal(body.getValue())));
    }

    @Test
    void refusesLiveApiMode() {
        var properties = new SepayProperties("MB", "0000000001", "Test", "demo-secret", "token", "live");
        assertThatThrownBy(() -> new SepayDemoAutoConfirmJob(mock(JdbcTemplate.class),
                new ObjectMapper(), mock(SepayPaymentService.class), properties))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refusesRealReceivingAccount() {
        var properties = new SepayProperties("MB", "1234567890", "Real", "demo-secret", "", "sandbox");
        assertThatThrownBy(() -> new SepayDemoAutoConfirmJob(mock(JdbcTemplate.class),
                new ObjectMapper(), mock(SepayPaymentService.class), properties))
                .isInstanceOf(IllegalStateException.class);
    }
}
