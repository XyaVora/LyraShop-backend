package com.lyrashop.order.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.lyrashop.audit.web.AdminAuditInterceptor;
import com.lyrashop.auth.service.RefreshCookieService;
import com.lyrashop.config.SecurityConfig;
import com.lyrashop.exception.ApiErrorWriter;
import com.lyrashop.order.dto.ResolveSepayReconciliationRequest;
import com.lyrashop.order.dto.ResolveSepayReconciliationRequest.Action;
import com.lyrashop.order.dto.SepayReconciliationResolutionResponse;
import com.lyrashop.order.service.SepayPaymentService;
import com.lyrashop.order.service.SepayReconciliationService;
import com.lyrashop.order.service.SepayReconciliationService.Source;
import com.lyrashop.security.RestSecurityErrorHandler;

@WebMvcTest(AdminSepayPaymentController.class)
@Import({SecurityConfig.class, ApiErrorWriter.class, RestSecurityErrorHandler.class})
class AdminSepayPaymentControllerTests {
    private static final UUID ADMIN = UUID.randomUUID();
    private static final String BASE = "/api/v1/admin/payments/sepay/reconciliation";
    private static final String RESOLVE = BASE + "/WEBHOOK/123/resolve";
    private static final String BODY = """
            {"action":"DISMISS","note":"Reviewed duplicate"}
            """;
    @Autowired private MockMvc mvc;
    @MockitoBean private SepayPaymentService payments;
    @MockitoBean private SepayReconciliationService reconciliation;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private JwtAuthenticationConverter jwtConverter;
    @MockitoBean private RefreshCookieService refreshCookies;
    @MockitoBean private AdminAuditInterceptor audit;

    @BeforeEach
    void allowRequestsThroughAuditInterceptor() throws Exception {
        when(audit.preHandle(any(), any(), any())).thenReturn(true);
    }

    @Test
    void anonymousCannotReadOrResolveCases() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE + "/resolved")).andExpect(status().isUnauthorized());
        mvc.perform(post(RESOLVE).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(payments, reconciliation);
    }

    @Test
    void customerCannotReadOrResolveCases() throws Exception {
        mvc.perform(get(BASE).with(user(UUID.randomUUID().toString()).roles("CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/resolved").with(user(UUID.randomUUID().toString()).roles("CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(post(RESOLVE).with(user(UUID.randomUUID().toString()).roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(payments, reconciliation);
    }

    @Test
    void adminResolvesWithAuthenticatedIdentityWithoutBusinessCsrf() throws Exception {
        when(reconciliation.resolve(eq(Source.WEBHOOK), eq("123"), eq(ADMIN), any()))
                .thenReturn(new SepayReconciliationResolutionResponse("WEBHOOK", "123", Action.DISMISS,
                        null, "Reviewed duplicate", null, ADMIN, Instant.now()));

        mvc.perform(post(RESOLVE).with(user(ADMIN.toString()).roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("DISMISS"))
                .andExpect(jsonPath("$.resolvedBy").value(ADMIN.toString()));
        verify(reconciliation).resolve(Source.WEBHOOK, "123", ADMIN,
                new ResolveSepayReconciliationRequest(Action.DISMISS, null, "Reviewed duplicate", null));
    }

    @Test
    void adminCanReadOpenCasesAndResolutionHistory() throws Exception {
        when(payments.reconciliation()).thenReturn(List.of());
        when(reconciliation.resolved()).thenReturn(List.of());
        mvc.perform(get(BASE).with(user(ADMIN.toString()).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
        mvc.perform(get(BASE + "/resolved").with(user(ADMIN.toString()).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
    }

    @Test
    void rejectsMissingNoteAndUnknownActionsBeforeCallingService() throws Exception {
        for (String invalid : List.of("{\"action\":\"DISMISS\",\"note\":\" \"}",
                "{\"action\":\"OVERRIDE\",\"note\":\"Checked\"}")) {
            mvc.perform(post(RESOLVE).with(user(ADMIN.toString()).roles("ADMIN"))
                            .contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(reconciliation);
    }
}
