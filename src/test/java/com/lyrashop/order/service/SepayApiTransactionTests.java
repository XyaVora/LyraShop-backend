package com.lyrashop.order.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

class SepayApiTransactionTests {
    @Test
    void parsesApiV2AndMatchesExactPaymentCode() throws Exception {
        String code = "LYRA1234567890ABCDEF";
        var json = new ObjectMapper().readTree("""
                {"id":"a1b2c3d4-e5f6-7890-abcd-ef1234567890","transaction_date":"2026-11-10T09:00:00+07:00",
                 "account_number":"1017588888","transfer_type":"in","amount_in":100000,
                 "transaction_content":"Thanh toan LYRA1234567890ABCDEF","code":null}
                """);
        SepayApiTransaction transaction = SepayApiClient.parse(json);
        assertThat(transaction).isNotNull();
        assertThat(transaction.amountIn()).isEqualByComparingTo(new BigDecimal("100000"));
        assertThat(transaction.matchesCode(code)).isTrue();
        assertThat(transaction.matchesCode("LYRA0000000000000000")).isFalse();
        assertThat(new SepayApiTransaction(UUID.randomUUID(), "OTHER", code, "1017588888",
                BigDecimal.ONE, "in", Instant.now()).matchesCode(code)).isFalse();
        assertThat(new SepayApiTransaction(UUID.randomUUID(), "", "X" + code + "Y", "1017588888",
                BigDecimal.ONE, "in", Instant.now()).matchesCode(code)).isFalse();
    }
}
