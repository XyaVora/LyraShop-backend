package com.lyrashop.order.service;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;

import com.lyrashop.config.SepayProperties;

@Component
public class SepayApiPollingJob {
    private static final Logger log = LoggerFactory.getLogger(SepayApiPollingJob.class);
    private static final int BATCH_SIZE = 10;

    private final SepayProperties properties;
    private final SepayPaymentService payments;
    private final SepayApiClient client;

    public SepayApiPollingJob(SepayProperties properties, SepayPaymentService payments, SepayApiClient client) {
        this.properties = properties;
        this.payments = payments;
        this.client = client;
    }

    @Scheduled(fixedDelayString = "${app.sepay.api-poll-delay:30s}",
            initialDelayString = "${app.sepay.api-poll-initial-delay:30s}")
    public void reconcilePendingPayments() {
        if (!properties.apiPollingEnabled()) return;
        Instant cutoff = Instant.now().minusSeconds(30);
        for (var target : payments.pendingApiPollTargets(BATCH_SIZE, cutoff)) {
            if (!payments.claimApiPoll(target.orderId(), cutoff)) continue;
            try {
                for (var transaction : client.findByCode(target.code())) {
                    if (transaction.matchesCode(target.code())) {
                        payments.confirmFromApi(target.orderId(), transaction);
                    }
                }
            } catch (RestClientResponseException exception) {
                log.warn("SePay API returned HTTP {}; pending orders will be retried",
                        exception.getStatusCode().value());
                return;
            } catch (RuntimeException exception) {
                log.warn("SePay API reconciliation failed; pending orders will be retried: {}",
                        exception.getClass().getSimpleName());
                return;
            }
            try {
                Thread.sleep(500);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
