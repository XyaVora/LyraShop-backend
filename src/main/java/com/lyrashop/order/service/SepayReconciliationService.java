package com.lyrashop.order.service;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.lyrashop.order.dto.ResolveSepayReconciliationRequest;
import com.lyrashop.order.dto.ResolveSepayReconciliationRequest.Action;
import com.lyrashop.order.dto.SepayReconciliationResolutionResponse;
import com.lyrashop.order.entity.OrderStatus;
import com.lyrashop.order.entity.PaymentMethod;
import com.lyrashop.order.entity.PaymentStatus;
import com.lyrashop.order.entity.ShopOrder;
import com.lyrashop.order.repository.ShopOrderRepository;

@Service
public class SepayReconciliationService {
    public enum Source {
        WEBHOOK("sepay_webhook_transactions"), API("sepay_api_transactions");

        private final String table;

        Source(String table) { this.table = table; }

        String canonicalId(String raw) {
            try {
                if (this == WEBHOOK && raw.matches("[1-9][0-9]{0,18}")) {
                    return Long.toString(Long.parseLong(raw));
                }
                if (this == API && raw.matches("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) {
                    return UUID.fromString(raw).toString();
                }
            } catch (IllegalArgumentException ignored) {
                // Report malformed identifiers without exposing SQL details.
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid SePay transaction ID");
        }
    }

    private final JdbcTemplate jdbc;
    private final ShopOrderRepository orders;
    private final OrderActivityService activity;
    private final CheckoutCartService checkoutCart;

    public SepayReconciliationService(JdbcTemplate jdbc, ShopOrderRepository orders,
            OrderActivityService activity, CheckoutCartService checkoutCart) {
        this.jdbc = jdbc;
        this.orders = orders;
        this.activity = activity;
        this.checkoutCart = checkoutCart;
    }

    @Transactional(readOnly = true)
    public List<SepayReconciliationResolutionResponse> resolved() {
        return jdbc.query("""
                SELECT source, transaction_id, action, order_id, note, reference, resolved_by, resolved_at
                FROM sepay_reconciliation_resolutions
                ORDER BY resolved_at DESC, source, transaction_id DESC LIMIT 200
                """, SepayReconciliationService::resolutionRow);
    }

    @Transactional
    public SepayReconciliationResolutionResponse resolve(Source source, String rawId, UUID adminId,
            ResolveSepayReconciliationRequest request) {
        String id = source.canonicalId(rawId);
        validateRequest(request);
        TransactionRow snapshot = transaction(source, id, false);
        UUID orderId = request.orderId() == null ? snapshot.orderId() : request.orderId();
        if (snapshot.orderId() != null && !snapshot.orderId().equals(orderId)) {
            throw conflict("Transaction is already linked to a different order");
        }

        // Callbacks lock the order before the transaction. This also avoids reversing
        // those locks when an external-refund/dismiss resolution inserts its order FK.
        ShopOrder order = orderId != null
                ? orders.findForUpdate(orderId).orElseThrow(OrderNotFoundException::new) : null;
        TransactionRow transaction = transaction(source, id, true);
        if ("RESOLVED".equals(transaction.outcome())) {
            // Use a current read after waiting for another resolver under MySQL REPEATABLE READ.
            // Open cases are serialized by the transaction row; do not gap-lock missing resolutions.
            var existing = jdbc.query("""
                    SELECT source, transaction_id, action, order_id, note, reference, resolved_by, resolved_at
                    FROM sepay_reconciliation_resolutions WHERE source = ? AND transaction_id = ? FOR UPDATE
                    """, SepayReconciliationService::resolutionRow, source.name(), id);
            if (existing.isEmpty()) throw conflict("Transaction has already been resolved");
            var resolution = existing.getFirst();
            if (resolution.action() == request.action() && Objects.equals(resolution.orderId(), orderId)
                    && Objects.equals(resolution.note(), request.note())
                    && Objects.equals(resolution.reference(), request.reference())) {
                return resolution;
            }
            throw conflict("Transaction has already been resolved");
        }
        if (!"RECONCILIATION_REQUIRED".equals(transaction.outcome())) {
            throw conflict("Transaction does not require reconciliation");
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (request.action() == Action.CONFIRM_PAYMENT) {
            confirmPayment(order, transaction, now);
        }
        jdbc.update("""
                INSERT INTO sepay_reconciliation_resolutions
                (source, transaction_id, action, order_id, note, reference, resolved_by, resolved_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, source.name(), id, request.action().name(), uuidBytes(orderId), request.note(),
                request.reference(), uuidBytes(adminId), Timestamp.from(now));
        jdbc.update("UPDATE " + source.table + " SET outcome = 'RESOLVED' WHERE transaction_id = ?", id);
        return new SepayReconciliationResolutionResponse(source.name(), id, request.action(), orderId,
                request.note(), request.reference(), adminId, now);
    }

    private void confirmPayment(ShopOrder order, TransactionRow transaction, Instant now) {
        if (order == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An order is required to confirm payment");
        }
        if ("NOT_INCOMING".equals(transaction.reason()) || "INVALID_TRANSACTION_TIME".equals(transaction.reason())) {
            throw conflict("Transaction cannot be applied as an incoming payment");
        }
        if (order.getPaymentMethod() != PaymentMethod.SEPAY || order.getStatus() != OrderStatus.PENDING
                || order.getPaymentStatus() != PaymentStatus.UNPAID
                || (order.getExpiresAt() != null && !order.getExpiresAt().isAfter(now))) {
            throw conflict("Order is no longer payable");
        }
        var requests = jdbc.query("""
                SELECT amount, account_number FROM sepay_payment_requests WHERE order_id = ?
                """, (rs, row) -> new PaymentRequestRow(rs.getBigDecimal(1), rs.getString(2)), uuidBytes(order.getId()));
        if (requests.isEmpty() || !requests.getFirst().accountNumber().equals(transaction.accountNumber())
                || requests.getFirst().amount().compareTo(transaction.amount()) != 0
                || order.getTotalAmount().compareTo(transaction.amount()) != 0) {
            throw conflict("Payment amount or receiving account does not match the order");
        }
        order.markPaid();
        checkoutCart.consumePaidOrder(order);
        orders.saveAndFlush(order);
        activity.record(order, "PAYMENT_CONFIRMED", "Thanh toán SePay đã được xác nhận qua đối soát", null);
    }

    private TransactionRow transaction(Source source, String id, boolean forUpdate) {
        // Table names come only from Source; transaction identifiers stay bound parameters.
        var rows = jdbc.query("""
                SELECT order_id, account_number, amount, outcome, reason FROM %s
                WHERE transaction_id = ?%s
                """.formatted(source.table, forUpdate ? " FOR UPDATE" : ""),
                (rs, row) -> new TransactionRow(uuid(rs.getBytes(1)), rs.getString(2), rs.getBigDecimal(3),
                        rs.getString(4), rs.getString(5)), id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "SePay transaction was not found");
        return rows.getFirst();
    }

    private static void validateRequest(ResolveSepayReconciliationRequest request) {
        if (request.action() == null || request.note() == null || request.note().isBlank()
                || request.note().length() > 1000 || (request.reference() != null && request.reference().length() > 100)
                || (request.action() == Action.REFUND_RECORDED && request.reference() == null)
                || (request.action() != Action.CONFIRM_PAYMENT && request.orderId() != null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid reconciliation resolution");
        }
    }

    private static SepayReconciliationResolutionResponse resolutionRow(ResultSet rs, int row) throws SQLException {
        return new SepayReconciliationResolutionResponse(rs.getString(1), rs.getString(2),
                Action.valueOf(rs.getString(3)), uuid(rs.getBytes(4)), rs.getString(5), rs.getString(6),
                uuid(rs.getBytes(7)), rs.getTimestamp(8).toInstant());
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static byte[] uuidBytes(UUID id) {
        return id == null ? null : ByteBuffer.allocate(16)
                .putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }

    private static UUID uuid(byte[] bytes) {
        if (bytes == null) return null;
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        return new UUID(buffer.getLong(), buffer.getLong());
    }

    record TransactionRow(UUID orderId, String accountNumber, BigDecimal amount, String outcome, String reason) {}
    record PaymentRequestRow(BigDecimal amount, String accountNumber) {}
}
