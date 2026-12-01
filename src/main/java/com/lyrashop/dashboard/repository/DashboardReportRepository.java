package com.lyrashop.dashboard.repository;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import com.lyrashop.dashboard.dto.DashboardBestSellerResponse;
import com.lyrashop.dashboard.dto.DashboardDayResponse;
import com.lyrashop.order.entity.OrderStatus;

@Repository
public class DashboardReportRepository {
    private final NamedParameterJdbcTemplate jdbc;
    public DashboardReportRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    // Split the legacy fallback from paid_at so each date predicate can use the payment index.
    private static final String PAID_ORDERS = """
            WITH paid_orders AS (
                SELECT o.*, o.paid_at AS report_at FROM orders o
                WHERE o.payment_status IN ('PAID','REFUNDED') AND o.status NOT IN ('CANCELLED','RETURNED_TO_SHOP')
                  AND o.paid_at IS NOT NULL
                  AND (:start IS NULL OR o.paid_at >= :start) AND (:end IS NULL OR o.paid_at < :end)
                UNION ALL
                SELECT o.*, o.created_at AS report_at FROM orders o
                WHERE o.payment_status IN ('PAID','REFUNDED') AND o.status NOT IN ('CANCELLED','RETURNED_TO_SHOP')
                  AND o.paid_at IS NULL
                  AND (:start IS NULL OR o.created_at >= :start) AND (:end IS NULL OR o.created_at < :end)
            )
            """;

    public Revenue revenue(Instant start, Instant end) {
        return jdbc.queryForObject(PAID_ORDERS + """
                SELECT COALESCE(SUM(total_amount), 0),
                       COALESCE(SUM(LEAST(total_amount, refunded_amount)), 0), COUNT(*) FROM paid_orders
                """, parameters(start, end), (rs, row) -> new Revenue(rs.getBigDecimal(1), rs.getBigDecimal(2), rs.getLong(3)));
    }

    public Map<OrderStatus, Long> counts(Instant start, Instant end) {
        Map<OrderStatus, Long> result = new EnumMap<>(OrderStatus.class);
        jdbc.query("""
                SELECT status, COUNT(*) FROM orders
                WHERE (:start IS NULL OR created_at >= :start) AND (:end IS NULL OR created_at < :end)
                GROUP BY status
                """, parameters(start, end), rs -> { result.put(OrderStatus.valueOf(rs.getString(1)), rs.getLong(2)); });
        return result;
    }

    public List<DashboardDayResponse> days(Instant start, Instant end) {
        return jdbc.query(PAID_ORDERS + """
                SELECT DATE(DATE_ADD(report_at, INTERVAL 7 HOUR)) AS day,
                       SUM(total_amount - LEAST(total_amount, refunded_amount)),
                       SUM(total_amount), SUM(LEAST(total_amount, refunded_amount))
                FROM paid_orders GROUP BY day ORDER BY day
                """, parameters(start, end), (rs, row) -> new DashboardDayResponse(rs.getDate(1).toLocalDate(),
                        rs.getBigDecimal(2), rs.getBigDecimal(3), rs.getBigDecimal(4)));
    }

    public List<DashboardBestSellerResponse> bestSellers(Instant start, Instant end) {
        return jdbc.query(PAID_ORDERS + """
                , received_items AS (
                    SELECT ri.order_item_id, SUM(ri.quantity) AS returned_quantity
                    FROM customer_return_items ri JOIN customer_return_requests r ON r.id = ri.return_request_id
                    JOIN paid_orders p ON p.id = r.order_id
                    WHERE r.status IN ('RECEIVED','PARTIALLY_REFUNDED','REFUNDED') GROUP BY ri.order_item_id
                ), line_basis AS (
                    SELECT i.id, i.order_id, i.product_id, i.product_name, i.quantity,
                           LEAST(i.quantity, COALESCE(r.returned_quantity,0)) AS returned_quantity,
                           i.subtotal, i.unit_price,
                           SUM(i.subtotal) OVER (PARTITION BY i.order_id) AS line_total,
                           SUM(i.quantity) OVER (PARTITION BY i.order_id) AS quantity_total,
                           ROUND(GREATEST(p.total_amount - p.shipping_fee - p.gift_wrap_fee,0) * 100) AS merchandise_cents,
                           ROUND(LEAST(p.refunded_amount, GREATEST(p.total_amount - p.shipping_fee - p.gift_wrap_fee,0)) * 100) AS refund_cents
                    FROM paid_orders p JOIN order_items i ON i.order_id = p.id
                    LEFT JOIN received_items r ON r.order_item_id = i.id
                ), weights AS (
                    SELECT b.*, CASE WHEN line_total > 0 THEN subtotal ELSE quantity END AS sale_weight,
                           CASE WHEN line_total > 0 THEN line_total ELSE quantity_total END AS sale_weight_total,
                           unit_price * returned_quantity AS return_weight,
                           SUM(unit_price * returned_quantity) OVER (PARTITION BY order_id) AS return_weight_total
                    FROM line_basis b
                ), retained AS (
                    SELECT w.*, GREATEST(0,
                        CAST(merchandise_cents AS DECIMAL(40,12)) * sale_weight / NULLIF(sale_weight_total,0)
                        - CAST(refund_cents AS DECIMAL(40,12)) *
                          CASE WHEN return_weight_total > 0 THEN return_weight ELSE sale_weight END /
                          NULLIF(CASE WHEN return_weight_total > 0 THEN return_weight_total ELSE sale_weight_total END,0)
                    ) AS retained_weight FROM weights w
                ), exact_cents AS (
                    SELECT r.*, COALESCE(CAST(merchandise_cents - refund_cents AS DECIMAL(40,12)) * retained_weight /
                        NULLIF(SUM(retained_weight) OVER (PARTITION BY order_id),0), 0) AS exact_value
                    FROM retained r
                ), rounded AS (
                    SELECT e.*, FLOOR(exact_value) AS base_cents,
                           ROW_NUMBER() OVER (PARTITION BY order_id ORDER BY exact_value - FLOOR(exact_value) DESC, id) AS remainder_rank,
                           merchandise_cents - refund_cents - SUM(FLOOR(exact_value)) OVER (PARTITION BY order_id) AS remaining_cents
                    FROM exact_cents e
                )
                SELECT product_id, MIN(product_name) AS product_name,
                       SUM(quantity - returned_quantity) AS quantity_sold,
                       SUM(base_cents + CASE WHEN remainder_rank <= remaining_cents THEN 1 ELSE 0 END) / 100 AS revenue
                FROM rounded GROUP BY product_id HAVING SUM(quantity - returned_quantity) > 0
                ORDER BY quantity_sold DESC, revenue DESC, product_id LIMIT 10
                """, parameters(start, end), (rs, row) -> new DashboardBestSellerResponse(uuid(rs.getBytes(1)),
                        rs.getString(2), rs.getLong(3), rs.getBigDecimal(4).setScale(2)));
    }

    private static MapSqlParameterSource parameters(Instant start, Instant end) {
        return new MapSqlParameterSource().addValue("start", start == null ? null : Timestamp.from(start), Types.TIMESTAMP)
                .addValue("end", end == null ? null : Timestamp.from(end), Types.TIMESTAMP);
    }
    private static UUID uuid(byte[] bytes) {
        var buffer = ByteBuffer.wrap(bytes);
        return new UUID(buffer.getLong(), buffer.getLong());
    }
    public record Revenue(BigDecimal gross, BigDecimal refunded, long count) {
        public BigDecimal net() { return gross.subtract(refunded); }
    }
}
