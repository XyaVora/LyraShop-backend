package com.lyrashop.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.lyrashop.order.dto.ResolveSepayReconciliationRequest;
import com.lyrashop.order.dto.ResolveSepayReconciliationRequest.Action;
import com.lyrashop.order.dto.SepayReconciliationResolutionResponse;
import com.lyrashop.order.entity.OrderStatus;
import com.lyrashop.order.entity.PaymentMethod;
import com.lyrashop.order.entity.PaymentStatus;
import com.lyrashop.order.entity.ShopOrder;
import com.lyrashop.order.repository.ShopOrderRepository;

import com.lyrashop.order.service.SepayReconciliationService.PaymentRequestRow;
import com.lyrashop.order.service.SepayReconciliationService.Source;
import com.lyrashop.order.service.SepayReconciliationService.TransactionRow;

class SepayReconciliationServiceTests {
    private static final String ID = "123456";
    private static final UUID ADMIN = UUID.randomUUID();
    private static final UUID ORDER_ID = UUID.randomUUID();
    private static final BigDecimal AMOUNT = new BigDecimal("130000.00");
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ShopOrderRepository orders = mock(ShopOrderRepository.class);
    private final OrderActivityService activity = mock(OrderActivityService.class);
    private final CheckoutCartService checkoutCart = mock(CheckoutCartService.class);
    private final SepayReconciliationService service = new SepayReconciliationService(
            jdbc, orders, activity, checkoutCart);
    private ShopOrder order;

    @BeforeEach
    void setUp() {
        order = ShopOrder.create(UUID.randomUUID(), AMOUNT, PaymentMethod.SEPAY, "Address", "0900000000", null);
        ReflectionTestUtils.setField(order, "id", ORDER_ID);
        when(orders.findForUpdate(ORDER_ID)).thenReturn(Optional.of(order));
        transaction(new TransactionRow(ORDER_ID, "1017588888", AMOUNT, "RECONCILIATION_REQUIRED", "ORDER_NOT_PAYABLE"));
        when(jdbc.query(contains("FROM sepay_reconciliation_resolutions"),
                org.mockito.ArgumentMatchers.<RowMapper<SepayReconciliationResolutionResponse>>any(),
                eq("WEBHOOK"), eq(ID))).thenReturn(List.of());
        when(jdbc.query(contains("FROM sepay_payment_requests"),
                org.mockito.ArgumentMatchers.<RowMapper<PaymentRequestRow>>any(), any(byte[].class)))
                .thenReturn(List.of(new PaymentRequestRow(AMOUNT, "1017588888")));
    }

    @Test
    void confirmsAnExactIncomingPaymentAndRecordsTheAdmin() {
        var result = service.resolve(Source.WEBHOOK, ID, ADMIN, request(Action.CONFIRM_PAYMENT));

        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(order.getExpiresAt()).isNull();
        assertThat(result.resolvedBy()).isEqualTo(ADMIN);
        assertThat(result.orderId()).isEqualTo(ORDER_ID);
        verify(orders).saveAndFlush(order);
        verify(activity).record(any(), anyString(), anyString(), any());
        verify(jdbc).update(contains("INSERT INTO sepay_reconciliation_resolutions"), eq("WEBHOOK"), eq(ID),
                eq("CONFIRM_PAYMENT"), any(byte[].class), eq("Checked bank statement"), eq(null),
                any(byte[].class), any(java.sql.Timestamp.class));
    }

    @Test
    void linksAnUnrecognizedPaymentCodeToAnExplicitOrder() {
        transaction(new TransactionRow(null, "1017588888", AMOUNT, "RECONCILIATION_REQUIRED", "UNKNOWN_CODE"));
        var request = new ResolveSepayReconciliationRequest(Action.CONFIRM_PAYMENT, ORDER_ID, "Verified sender", null);

        assertThat(service.resolve(Source.WEBHOOK, ID, ADMIN, request).orderId()).isEqualTo(ORDER_ID);
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
    }

    @Test
    void refusesToMoveATransactionToAnotherOrder() {
        conflict(new ResolveSepayReconciliationRequest(Action.CONFIRM_PAYMENT, UUID.randomUUID(), "Checked", null));
        verifyNoInteractions(orders, activity);
    }

    @Test
    void refusesWrongAmountWithoutMarkingTheOrderPaid() {
        transaction(new TransactionRow(ORDER_ID, "1017588888", BigDecimal.ONE, "RECONCILIATION_REQUIRED", "AMOUNT_MISMATCH"));
        conflict(request(Action.CONFIRM_PAYMENT));
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        verify(orders, never()).saveAndFlush(any());
    }

    @Test
    void refusesWrongReceivingAccount() {
        transaction(new TransactionRow(ORDER_ID, "0000000000", AMOUNT, "RECONCILIATION_REQUIRED", "ACCOUNT_MISMATCH"));
        conflict(request(Action.CONFIRM_PAYMENT));
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.UNPAID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"NOT_INCOMING", "INVALID_TRANSACTION_TIME"})
    void refusesTransactionsThatCannotBeIncomingOrderPayments(String reason) {
        transaction(new TransactionRow(ORDER_ID, "1017588888", AMOUNT, "RECONCILIATION_REQUIRED", reason));
        conflict(request(Action.CONFIRM_PAYMENT));
    }

    @Test
    void refusesAnExpiredOrder() {
        order.assignExpiration(Instant.now().minusSeconds(1));
        conflict(request(Action.CONFIRM_PAYMENT));
    }

    @Test
    void refusesAPaidOrder() {
        order.markPaid();
        conflict(request(Action.CONFIRM_PAYMENT));
        verify(activity, never()).record(any(), anyString(), anyString(), any());
    }

    @Test
    void refusesACancelledOrder() {
        order.cancel();
        conflict(request(Action.CONFIRM_PAYMENT));
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void refusesACodOrderEvenWhenAmountAndAccountMatch() {
        ReflectionTestUtils.setField(order, "paymentMethod", PaymentMethod.COD);
        conflict(request(Action.CONFIRM_PAYMENT));
    }

    @Test
    void anUnrecognizedCodeRequiresAnExplicitOrderBeforePaymentCanBeConfirmed() {
        transaction(new TransactionRow(null, "1017588888", AMOUNT, "RECONCILIATION_REQUIRED", "UNKNOWN_CODE"));
        assertThatThrownBy(() -> service.resolve(Source.WEBHOOK, ID, ADMIN, request(Action.CONFIRM_PAYMENT)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(orders, activity);
    }

    @Test
    void aMissingTransactionReturnsNotFound() {
        when(jdbc.query(contains("FROM sepay_webhook_transactions"),
                org.mockito.ArgumentMatchers.<RowMapper<TransactionRow>>any(), eq(ID))).thenReturn(List.of());
        assertThatThrownBy(() -> service.resolve(Source.WEBHOOK, ID, ADMIN, request(Action.DISMISS)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verifyNoInteractions(orders, activity);
    }

    @Test
    void refusesAnAlreadyAppliedTransaction() {
        transaction(new TransactionRow(ORDER_ID, "1017588888", AMOUNT, "APPLIED", null));
        conflict(request(Action.DISMISS));
    }

    @Test
    void recordsAnExternalRefundWithoutChangingOrderPaymentOrStock() {
        var result = service.resolve(Source.WEBHOOK, ID, ADMIN,
                new ResolveSepayReconciliationRequest(Action.REFUND_RECORDED, null, "Refund sent", "BANK-REF-001"));

        assertThat(result.reference()).isEqualTo("BANK-REF-001");
        verify(orders, never()).saveAndFlush(any());
        verifyNoInteractions(activity);
    }

    @Test
    void requiresAReferenceForExternalRefundsBeforeReadingTheTransaction() {
        assertThatThrownBy(() -> service.resolve(Source.WEBHOOK, ID, ADMIN,
                new ResolveSepayReconciliationRequest(Action.REFUND_RECORDED, null, "Refund sent", " ")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(jdbc, never()).query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<TransactionRow>>any(), eq(ID));
    }

    @Test
    void retryReturnsTheOriginalResolutionWithoutApplyingPaymentAgain() {
        order.markPaid();
        var existing = new SepayReconciliationResolutionResponse("WEBHOOK", ID, Action.CONFIRM_PAYMENT,
                ORDER_ID, "Checked bank statement", null, ADMIN, Instant.now());
        existingResolution(existing);

        assertThat(service.resolve(Source.WEBHOOK, ID, UUID.randomUUID(), request(Action.CONFIRM_PAYMENT)))
                .isEqualTo(existing);
        verify(orders, never()).saveAndFlush(any());
        verifyNoInteractions(activity);
    }

    @Test
    void cannotOverwriteAClosedCase() {
        existingResolution(new SepayReconciliationResolutionResponse("WEBHOOK", ID, Action.DISMISS,
                ORDER_ID, "Duplicate transfer", null, ADMIN, Instant.now()));
        conflict(request(Action.CONFIRM_PAYMENT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "00123", "9223372036854775808", "1 OR 1=1", "not-a-number"})
    void rejectsInvalidWebhookIdentifiers(String id) {
        assertThatThrownBy(() -> service.resolve(Source.WEBHOOK, id, ADMIN, request(Action.DISMISS)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void canonicalizesApiIdentifiersAndRejectsAbbreviatedUuids() {
        String id = UUID.randomUUID().toString();
        assertThat(Source.API.canonicalId(id.toUpperCase())).isEqualTo(id);
        assertThatThrownBy(() -> Source.API.canonicalId("1-1-1-1-1"))
                .isInstanceOf(ResponseStatusException.class);
    }

    private void transaction(TransactionRow row) {
        when(jdbc.query(contains("FROM sepay_webhook_transactions"),
                org.mockito.ArgumentMatchers.<RowMapper<TransactionRow>>any(), eq(ID))).thenReturn(List.of(row));
    }

    private void existingResolution(SepayReconciliationResolutionResponse resolution) {
        transaction(new TransactionRow(ORDER_ID, "1017588888", AMOUNT, "RESOLVED", "ORDER_NOT_PAYABLE"));
        when(jdbc.query(contains("FROM sepay_reconciliation_resolutions"),
                org.mockito.ArgumentMatchers.<RowMapper<SepayReconciliationResolutionResponse>>any(),
                eq("WEBHOOK"), eq(ID))).thenReturn(List.of(resolution));
    }

    private ResolveSepayReconciliationRequest request(Action action) {
        return new ResolveSepayReconciliationRequest(action, null, "Checked bank statement", null);
    }

    private void conflict(ResolveSepayReconciliationRequest request) {
        assertThatThrownBy(() -> service.resolve(Source.WEBHOOK, ID, ADMIN, request))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }
}
