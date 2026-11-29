package com.lyrashop.order.controller;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.lyrashop.order.service.SepayPaymentService;
import com.lyrashop.order.service.SepayReconciliationService;
import com.lyrashop.order.service.SepayReconciliationService.Source;
import com.lyrashop.order.dto.ResolveSepayReconciliationRequest;
import com.lyrashop.order.dto.SepayReconciliationResolutionResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/admin/payments/sepay")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSepayPaymentController {
    private final SepayPaymentService sepay;
    private final SepayReconciliationService reconciliation;

    public AdminSepayPaymentController(SepayPaymentService sepay, SepayReconciliationService reconciliation) {
        this.sepay = sepay;
        this.reconciliation = reconciliation;
    }

    @GetMapping(path = "/reconciliation", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<Map<String, Object>> reconciliation() {
        return sepay.reconciliation();
    }

    @GetMapping(path = "/reconciliation/resolved", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<SepayReconciliationResolutionResponse> resolved() {
        return reconciliation.resolved();
    }

    @PostMapping(path = "/reconciliation/{source}/{transactionId}/resolve",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public SepayReconciliationResolutionResponse resolve(@PathVariable Source source,
            @PathVariable String transactionId, Authentication authentication,
            @Valid @RequestBody ResolveSepayReconciliationRequest request) {
        return reconciliation.resolve(source, transactionId, UUID.fromString(authentication.getName()), request);
    }
}
