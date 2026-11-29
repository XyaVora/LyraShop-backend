package com.lyrashop.order.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.lyrashop.order.service.SepayPaymentService;

@RestController
@RequestMapping("/api/v1/payments/sepay")
public class SepayController {
    private final SepayPaymentService sepay;

    public SepayController(SepayPaymentService sepay) {
        this.sepay = sepay;
    }

    @GetMapping(path = "/status", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Boolean> status() {
        return Map.of("enabled", sepay.enabled(), "automaticConfirmation", sepay.automaticConfirmationEnabled(),
                "webhookEnabled", sepay.webhookEnabled(), "apiPollingEnabled", sepay.apiPollingEnabled());
    }

    @PostMapping(path = "/webhook", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Boolean>> webhook(@RequestBody byte[] body,
            @RequestHeader(name = "X-SePay-Timestamp", required = false) String timestamp,
            @RequestHeader(name = "X-SePay-Signature", required = false) String signature) {
        sepay.receive(body, timestamp, signature);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("success", true));
    }
}
