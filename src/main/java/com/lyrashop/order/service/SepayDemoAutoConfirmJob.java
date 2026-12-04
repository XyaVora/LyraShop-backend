package com.lyrashop.order.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lyrashop.config.SepayProperties;

/** Automatically creates a fake incoming transfer for new orders in local demos only. */
@Component
@Profile("dev")
@ConditionalOnProperty(prefix = "app.sepay", name = "demo-auto-confirm", havingValue = "true")
public class SepayDemoAutoConfirmJob {
    private static final Logger log = LoggerFactory.getLogger(SepayDemoAutoConfirmJob.class);
    private static final int BATCH_SIZE = 50;
    private static final int CONFIRM_DELAY_SECONDS = 15;

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final SepayPaymentService payments;
    private final SepayProperties properties;
    private final Instant startedAt = Instant.now();

    public SepayDemoAutoConfirmJob(JdbcTemplate jdbc, ObjectMapper mapper,
            SepayPaymentService payments, SepayProperties properties) {
        if (!properties.webhookEnabled() || !"sandbox".equalsIgnoreCase(properties.apiMode())
                || !"0000000001".equals(properties.accountNumber())) {
            throw new IllegalStateException("SePay demo auto confirmation requires a secret, sandbox mode and the demo bank account");
        }
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.payments = payments;
        this.properties = properties;
    }

    @Scheduled(fixedDelay = 5000, initialDelay = 5000)
    public void confirmNewDemoOrders() {
        var targets = jdbc.query("""
                SELECT r.payment_code, r.account_number, r.amount
                FROM sepay_payment_requests r JOIN orders o ON o.id = r.order_id
                WHERE o.payment_method = 'SEPAY' AND o.status = 'PENDING' AND o.payment_status = 'UNPAID'
                  AND r.created_at >= ? AND r.created_at <= ?
                  AND (o.expires_at IS NULL OR o.expires_at > UTC_TIMESTAMP(6))
                ORDER BY r.created_at LIMIT ?
                """, (rs, row) -> new DemoOrder(rs.getString(1), rs.getString(2), rs.getBigDecimal(3)),
                Timestamp.from(startedAt), Timestamp.from(Instant.now().minusSeconds(CONFIRM_DELAY_SECONDS)),
                BATCH_SIZE);
        for (DemoOrder target : targets) {
            try {
                simulate(target);
            } catch (RuntimeException exception) {
                log.warn("SePay demo transfer for {} failed: {}", target.code(), exception.getClass().getSimpleName());
            }
        }
    }

    void simulate(DemoOrder target) {
        try {
            long transactionId = ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
            byte[] body = mapper.writeValueAsBytes(Map.of(
                    "id", transactionId,
                    "code", target.code(),
                    "content", target.code(),
                    "accountNumber", target.accountNumber(),
                    "transferAmount", target.amount().longValueExact(),
                    "transferType", "in"));
            String timestamp = Long.toString(Instant.now().getEpochSecond());
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.webhookSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update(timestamp.getBytes(StandardCharsets.UTF_8));
            mac.update((byte) '.');
            String signature = "sha256=" + HexFormat.of().formatHex(mac.doFinal(body));
            payments.receive(body, timestamp, signature);
        } catch (GeneralSecurityException | JsonProcessingException exception) {
            throw new IllegalStateException("Cannot create SePay demo transfer", exception);
        }
    }

    record DemoOrder(String code, String accountNumber, BigDecimal amount) {}
}
