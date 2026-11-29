package com.lyrashop.order.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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
import com.lyrashop.order.entity.DeliveryAction;
import com.lyrashop.order.service.OrderService;
import com.lyrashop.security.RestSecurityErrorHandler;

@WebMvcTest(AdminOrderController.class)
@Import({SecurityConfig.class, ApiErrorWriter.class, RestSecurityErrorHandler.class})
class AdminDeliveryControllerTests {
    private static final UUID ORDER = UUID.randomUUID();
    @Autowired private MockMvc mvc;
    @MockitoBean private OrderService orders;
    @MockitoBean private JwtDecoder decoder;
    @MockitoBean private JwtAuthenticationConverter converter;
    @MockitoBean private RefreshCookieService cookies;
    @MockitoBean private AdminAuditInterceptor audit;

    @BeforeEach
    void allowAuditRequests() throws Exception { when(audit.preHandle(any(), any(), any())).thenReturn(true); }

    static Stream<Arguments> actions() {
        return Stream.of(Arguments.of("fail", DeliveryAction.FAIL), Arguments.of("retry", DeliveryAction.RETRY),
                Arguments.of("return-to-shop", DeliveryAction.RETURN_TO_SHOP),
                Arguments.of("receive-return", DeliveryAction.RECEIVE_RETURN));
    }

    @ParameterizedTest
    @MethodSource("actions")
    void requiresAuthenticationAndAdminAuthority(String path, DeliveryAction action) throws Exception {
        String url = "/api/v1/admin/orders/" + ORDER + "/delivery/" + path;
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Checked\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(url).with(user(UUID.randomUUID().toString()).roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Checked\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(orders);
    }

    @ParameterizedTest
    @MethodSource("actions")
    void delegatesOnlyValidatedActionsForAdmins(String path, DeliveryAction action) throws Exception {
        mvc.perform(post("/api/v1/admin/orders/" + ORDER + "/delivery/" + path)
                        .with(user(UUID.randomUUID().toString()).roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\" Verified shipment \"}"))
                .andExpect(status().isOk());
        verify(orders).updateDelivery(ORDER, action, "Verified shipment");
    }

    @Test
    void rejectsMissingOrOversizedReasons() throws Exception {
        for (String body : new String[] {"{}", "{\"reason\":\" \"}", "{\"reason\":\"" + "x".repeat(401) + "\"}"}) {
            mvc.perform(post("/api/v1/admin/orders/" + ORDER + "/delivery/fail")
                            .with(user(UUID.randomUUID().toString()).roles("ADMIN"))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(orders);
    }
}
