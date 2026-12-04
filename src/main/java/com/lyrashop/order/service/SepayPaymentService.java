package com.lyrashop.order.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lyrashop.config.SepayProperties;
import com.lyrashop.order.dto.SepayPaymentDetails;
import com.lyrashop.order.entity.OrderStatus;
import com.lyrashop.order.entity.PaymentMethod;
import com.lyrashop.order.entity.PaymentStatus;
import com.lyrashop.order.entity.ShopOrder;
import com.lyrashop.order.repository.ShopOrderRepository;

@Service
public class SepayPaymentService {
    private static final Pattern PAYMENT_CODE_IN_MEMO = Pattern.compile(
            "(?<![A-Z0-9])LYRA[0-9A-F]{16}(?![A-Z0-9])", Pattern.CASE_INSENSITIVE);
    private final SepayProperties properties;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final ShopOrderRepository orders;
    private final OrderActivityService activity;
    private final CheckoutCartService checkoutCart;

    public SepayPaymentService(SepayProperties properties, JdbcTemplate jdbc, ObjectMapper mapper,
            ShopOrderRepository orders, OrderActivityService activity, CheckoutCartService checkoutCart) {
        this.properties = properties;
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.orders = orders;
        this.activity = activity;
        this.checkoutCart = checkoutCart;
    }

    public boolean enabled() {
        return properties.enabled();
    }

    public boolean webhookEnabled() {
        return properties.webhookEnabled();
    }

    public boolean automaticConfirmationEnabled() {
        return properties.automaticConfirmationEnabled();
    }

    public boolean apiPollingEnabled() {
        return properties.apiPollingEnabled();
    }

    @Transactional(readOnly = true)
    public List<ApiPollTarget> pendingApiPollTargets(int limit, Instant cutoff) {
        if (!properties.apiPollingEnabled()) return List.of();
        return jdbc.query("""
                SELECT r.order_id, r.payment_code
                FROM sepay_payment_requests r JOIN orders o ON o.id = r.order_id
                WHERE o.payment_method = 'SEPAY' AND o.payment_status = 'UNPAID'
                  AND (o.status = 'PENDING' OR
                       (o.status = 'CANCELLED' AND o.updated_at >= UTC_TIMESTAMP(6) - INTERVAL 1 DAY))
                  AND (r.last_api_poll_at IS NULL OR r.last_api_poll_at < ?)
                ORDER BY r.last_api_poll_at IS NOT NULL, r.last_api_poll_at, r.created_at
                LIMIT ?
                """, (rs, row) -> new ApiPollTarget(bytesUuid(rs.getBytes(1)), rs.getString(2)),
                java.sql.Timestamp.from(cutoff), limit);
    }

    @Transactional
    public boolean claimApiPoll(UUID orderId, Instant cutoff) {
        return jdbc.update("""
                UPDATE sepay_payment_requests SET last_api_poll_at = ?
                WHERE order_id = ? AND (last_api_poll_at IS NULL OR last_api_poll_at < ?)
                """, java.sql.Timestamp.from(Instant.now()), uuidBytes(orderId),
                java.sql.Timestamp.from(cutoff)) == 1;
    }

    @Transactional
    public void confirmFromApi(UUID orderId, SepayApiTransaction transaction) {
        var requests = jdbc.query("""
                SELECT payment_code, amount, account_number, created_at
                FROM sepay_payment_requests WHERE order_id = ?
                """, (rs, row) -> new ApiRequestRow(rs.getString(1), rs.getBigDecimal(2),
                        rs.getString(3), rs.getTimestamp(4).toInstant()), uuidBytes(orderId));
        if (requests.isEmpty()) return;
        ApiRequestRow request = requests.getFirst();
        if (!transaction.matchesCode(request.code())) return;
        ShopOrder order = orders.findForUpdate(orderId).orElse(null);
        int inserted = jdbc.update("""
                INSERT IGNORE INTO sepay_api_transactions
                (transaction_id, payment_code, order_id, account_number, amount, outcome, reason, received_at)
                VALUES (?, ?, ?, ?, ?, 'RECONCILIATION_REQUIRED', 'UNCLASSIFIED', ?)
                """, transaction.id().toString(), request.code(), uuidBytes(orderId),
                transaction.accountNumber(), transaction.amountIn(), java.sql.Timestamp.from(Instant.now()));
        if (inserted == 0) return;
        String reason = null;
        if (!"in".equals(transaction.transferType())) reason = "NOT_INCOMING";
        else if (!request.accountNumber().equals(transaction.accountNumber())) reason = "ACCOUNT_MISMATCH";
        else if (request.amount().compareTo(transaction.amountIn()) != 0 || order == null
                || order.getTotalAmount().compareTo(transaction.amountIn()) != 0) reason = "AMOUNT_MISMATCH";
        else if (transaction.occurredAt().isBefore(request.createdAt().minusSeconds(300))
                || transaction.occurredAt().isAfter(Instant.now().plusSeconds(300))) reason = "INVALID_TRANSACTION_TIME";
        else if (order.getPaymentMethod() != PaymentMethod.SEPAY || order.getStatus() != OrderStatus.PENDING
                || order.getPaymentStatus() != PaymentStatus.UNPAID) reason = "ORDER_NOT_PAYABLE";
        else if (order.getExpiresAt() != null && !order.getExpiresAt().isAfter(Instant.now())) reason = "ORDER_EXPIRED";

        if (reason == null) {
            order.markPaid();
            checkoutCart.consumePaidOrder(order);
            orders.saveAndFlush(order);
            activity.record(order, "PAYMENT_CONFIRMED", "Thanh toán SePay đã được xác nhận qua API", null);
            jdbc.update("UPDATE sepay_api_transactions SET outcome = 'APPLIED', reason = NULL WHERE transaction_id = ?",
                    transaction.id().toString());
        } else {
            jdbc.update("UPDATE sepay_api_transactions SET reason = ? WHERE transaction_id = ?",
                    reason, transaction.id().toString());
        }
    }

    public record ApiPollTarget(UUID orderId, String code) {}

    private record ApiRequestRow(String code, BigDecimal amount, String accountNumber, Instant createdAt) {}

    @Transactional(readOnly = true)
    public List<java.util.Map<String, Object>> reconciliation() {
        List<Map<String, Object>> results = new ArrayList<>(jdbc.query("""
                SELECT transaction_id, payment_code, order_id, account_number, amount, reason, received_at
                FROM sepay_webhook_transactions WHERE outcome = 'RECONCILIATION_REQUIRED'
                ORDER BY received_at DESC, transaction_id DESC LIMIT 200
                """, (rs, row) -> {
            java.util.Map<String, Object> result = new java.util.LinkedHashMap<>();
            result.put("source", "WEBHOOK");
            result.put("transactionId", rs.getString(1));
            result.put("paymentCode", rs.getString(2));
            byte[] orderId = rs.getBytes(3);
            result.put("orderId", orderId == null ? null : bytesUuid(orderId));
            result.put("accountNumber", rs.getString(4));
            result.put("amount", rs.getBigDecimal(5));
            result.put("reason", rs.getString(6));
            result.put("receivedAt", rs.getTimestamp(7).toInstant());
            return result;
        }));
        results.addAll(jdbc.query("""
                SELECT transaction_id, payment_code, order_id, account_number, amount, reason, received_at
                FROM sepay_api_transactions WHERE outcome = 'RECONCILIATION_REQUIRED'
                ORDER BY received_at DESC, transaction_id DESC LIMIT 200
                """, (rs, row) -> {
            Map<String, Object> result = new java.util.LinkedHashMap<>();
            result.put("source", "API");
            result.put("transactionId", rs.getString(1));
            result.put("paymentCode", rs.getString(2));
            result.put("orderId", bytesUuid(rs.getBytes(3)));
            result.put("accountNumber", rs.getString(4));
            result.put("amount", rs.getBigDecimal(5));
            result.put("reason", rs.getString(6));
            result.put("receivedAt", rs.getTimestamp(7).toInstant());
            return result;
        }));
        results.sort(Comparator.comparing((Map<String, Object> row) -> (Instant) row.get("receivedAt")).reversed());
        return results.stream().limit(200).toList();
    }

    @Transactional
    public SepayPaymentDetails create(ShopOrder order) {
        if (!enabled() || order.getPaymentMethod() != PaymentMethod.SEPAY) {
            throw new InvalidPaymentMethodException();
        }
        try {
            order.getTotalAmount().setScale(0, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new InvalidPaymentMethodException();
        }
        String code = "LYRA" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        jdbc.update("""
                INSERT INTO sepay_payment_requests
                (order_id, payment_code, amount, bank_code, account_number, account_name, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, uuidBytes(order.getId()), code, order.getTotalAmount(), properties.bankCode().strip(),
                properties.accountNumber().strip(), properties.accountName().strip(), java.sql.Timestamp.from(Instant.now()));
        return details(order, code, properties.bankCode().strip(), properties.accountNumber().strip(),
                properties.accountName().strip(), order.getTotalAmount());
    }

    @Transactional(readOnly = true)
    public SepayPaymentDetails detailsFor(ShopOrder order) {
        if (order.getPaymentMethod() != PaymentMethod.SEPAY || order.getPaymentStatus() != PaymentStatus.UNPAID
                || order.getStatus() != OrderStatus.PENDING
                || (order.getExpiresAt() != null && !order.getExpiresAt().isAfter(Instant.now()))) return null;
        return jdbc.query("""
                SELECT payment_code, bank_code, account_number, account_name, amount
                FROM sepay_payment_requests WHERE order_id = ?
                """, rs -> rs.next() ? details(order, rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getBigDecimal(5)) : null, uuidBytes(order.getId()));
    }

    private SepayPaymentDetails details(ShopOrder order, String code, String bank, String account,
            String name, BigDecimal amount) {
        String qr = "https://vietqr.app/img?acc=" + encode(account) + "&bank=" + encode(bank)
                + "&amount=" + amount.toBigIntegerExact() + "&des=" + encode(code);
        return new SepayPaymentDetails(qr, code, bank, account, name, amount, order.getExpiresAt(),
                automaticConfirmationEnabled());
    }

    @Transactional
    public void receive(byte[] rawBody, String timestamp, String signature) {
        verify(rawBody, timestamp, signature);
        JsonNode body;
        try {
            body = mapper.readTree(rawBody);
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid SePay JSON");
        }
        if (body == null || !body.path("id").canConvertToLong() || body.path("id").asLong() <= 0
                || !body.path("transferAmount").canConvertToLong() || body.path("transferAmount").asLong() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid SePay transaction");
        }
        long id = body.path("id").asLong();
        BigDecimal amount = BigDecimal.valueOf(body.path("transferAmount").asLong()).setScale(2);
        String code = body.path("code").asText("").strip().toUpperCase(Locale.ROOT);
        if (!code.matches("LYRA[0-9A-F]{16}")) {
            code = paymentCodeFromMemo(body.path("content").asText(""));
        }
        String account = body.path("accountNumber").asText("").strip();
        if (account.length() > 40) account = account.substring(0, 40);
        String type = body.path("transferType").asText("");
        var matches = jdbc.query("SELECT order_id, amount, account_number FROM sepay_payment_requests WHERE payment_code = ?",
                (rs, row) -> new RequestRow(bytesUuid(rs.getBytes(1)), rs.getBigDecimal(2), rs.getString(3)), code);
        RequestRow request = matches.isEmpty() ? null : matches.getFirst();
        ShopOrder order = request == null ? null : orders.findForUpdate(request.orderId()).orElse(null);
        int inserted = jdbc.update("""
                INSERT IGNORE INTO sepay_webhook_transactions
                (transaction_id, payment_code, order_id, account_number, amount, outcome, reason, received_at)
                VALUES (?, ?, ?, ?, ?, 'RECONCILIATION_REQUIRED', 'UNCLASSIFIED', ?)
                """, id, code.isEmpty() ? null : code, request == null ? null : uuidBytes(request.orderId()),
                account, amount, java.sql.Timestamp.from(Instant.now()));
        if (inserted == 0) return;
        String reason = null;
        if (!"in".equals(type)) reason = "NOT_INCOMING";
        else if (request == null || order == null) reason = "UNKNOWN_CODE";
        else if (!request.accountNumber().equals(account)) reason = "ACCOUNT_MISMATCH";
        else if (request.amount().compareTo(amount) != 0 || order.getTotalAmount().compareTo(amount) != 0)
            reason = "AMOUNT_MISMATCH";
        else if (order.getPaymentMethod() != PaymentMethod.SEPAY || order.getStatus() != OrderStatus.PENDING
                || order.getPaymentStatus() != PaymentStatus.UNPAID) reason = "ORDER_NOT_PAYABLE";
        else if (order.getExpiresAt() != null && !order.getExpiresAt().isAfter(Instant.now())) reason = "ORDER_EXPIRED";

        if (reason == null) {
            order.markPaid();
            checkoutCart.consumePaidOrder(order);
            orders.saveAndFlush(order);
            activity.record(order, "PAYMENT_CONFIRMED", "Thanh toán SePay đã được xác nhận", null);
            jdbc.update("UPDATE sepay_webhook_transactions SET outcome = 'APPLIED', reason = NULL WHERE transaction_id = ?", id);
        } else {
            jdbc.update("UPDATE sepay_webhook_transactions SET reason = ? WHERE transaction_id = ?", reason, id);
        }
    }

    private void verify(byte[] body, String timestamp, String signature) {
        if (!webhookEnabled() || timestamp == null || signature == null || !signature.matches("sha256=[0-9a-fA-F]{64}"))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid SePay signature");
        long time;
        try {
            time = Long.parseLong(timestamp);
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid SePay timestamp");
        }
        if (Math.abs(Instant.now().getEpochSecond() - time) > 300)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Expired SePay signature");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.webhookSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update(timestamp.getBytes(StandardCharsets.UTF_8));
            mac.update((byte) '.');
            byte[] expected = mac.doFinal(body);
            byte[] supplied = HexFormat.of().parseHex(signature.substring(7));
            if (!MessageDigest.isEqual(expected, supplied))
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid SePay signature");
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot verify SePay signature", exception);
        }
    }

    private static String paymentCodeFromMemo(String memo) {
        if (memo == null || memo.length() > 500) return "";
        var match = PAYMENT_CODE_IN_MEMO.matcher(memo);
        return match.find() ? match.group().toUpperCase(Locale.ROOT) : "";
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    private static byte[] uuidBytes(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }

    private static UUID bytesUuid(byte[] bytes) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        return new UUID(buffer.getLong(), buffer.getLong());
    }

    private record RequestRow(UUID orderId, BigDecimal amount, String accountNumber) {}
}
