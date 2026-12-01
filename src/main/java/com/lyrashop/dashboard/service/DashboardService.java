package com.lyrashop.dashboard.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.lyrashop.dashboard.dto.DashboardDayResponse;
import com.lyrashop.dashboard.dto.DashboardOrderCountsResponse;
import com.lyrashop.dashboard.dto.DashboardPeriodResponse;
import com.lyrashop.dashboard.dto.DashboardResponse;
import com.lyrashop.dashboard.dto.DashboardRevenueResponse;
import com.lyrashop.dashboard.dto.DashboardSummaryResponse;
import com.lyrashop.dashboard.repository.DashboardReportRepository;
import com.lyrashop.order.entity.OrderStatus;

@Service
public class DashboardService {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private final DashboardReportRepository reports;
    public DashboardService(DashboardReportRepository reports) { this.reports = reports; }

    @Transactional(readOnly = true)
    public DashboardResponse snapshot() { return build(null); }

    @Transactional(readOnly = true)
    public DashboardResponse report(LocalDate from, LocalDate to) { return build(new ReportPeriod(from, to)); }

    private DashboardResponse build(ReportPeriod period) {
        var start = period == null ? null : period.start();
        var end = period == null ? null : period.end();
        var counts = reports.counts(start, end);
        var summary = summary(reports.revenue(start, end), counts);
        var previous = period == null ? null : summary(reports.revenue(period.previousStart(), start),
                reports.counts(period.previousStart(), start));
        return new DashboardResponse(new DashboardRevenueResponse(summary.paidTotal(), summary.paidOrderCount()),
                orderCounts(counts), reports.bestSellers(start, end), summary, previous,
                period == null ? null : new DashboardPeriodResponse(period.from(), period.to(), ReportPeriod.ZONE.getId()),
                period == null ? null : series(period));
    }

    private List<DashboardDayResponse> series(ReportPeriod period) {
        Map<LocalDate, DashboardDayResponse> rows = new HashMap<>();
        reports.days(period.start(), period.end()).forEach(row -> rows.put(row.date(), row));
        List<DashboardDayResponse> result = new ArrayList<>();
        for (LocalDate date = period.from(); !date.isAfter(period.to()); date = date.plusDays(1)) {
            result.add(rows.getOrDefault(date, new DashboardDayResponse(date, ZERO, ZERO, ZERO)));
        }
        return result;
    }

    private static DashboardSummaryResponse summary(DashboardReportRepository.Revenue revenue, Map<OrderStatus, Long> counts) {
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        return new DashboardSummaryResponse(revenue.net(), revenue.gross(), revenue.refunded(), revenue.count(),
                revenue.count() == 0 ? null : revenue.net().divide(BigDecimal.valueOf(revenue.count()), 2, RoundingMode.HALF_UP),
                total == 0 ? null : BigDecimal.valueOf(counts.getOrDefault(OrderStatus.DELIVERED, 0L))
                        .divide(BigDecimal.valueOf(total), 6, RoundingMode.HALF_UP), total);
    }

    private static DashboardOrderCountsResponse orderCounts(Map<OrderStatus, Long> counts) {
        return new DashboardOrderCountsResponse(counts.values().stream().mapToLong(Long::longValue).sum(),
                count(counts, OrderStatus.PENDING), count(counts, OrderStatus.CONFIRMED), count(counts, OrderStatus.PROCESSING),
                count(counts, OrderStatus.SHIPPING), count(counts, OrderStatus.DELIVERED), count(counts, OrderStatus.CANCELLED),
                count(counts, OrderStatus.DELIVERY_FAILED), count(counts, OrderStatus.RETURNING_TO_SHOP), count(counts, OrderStatus.RETURNED_TO_SHOP));
    }
    private static long count(Map<OrderStatus, Long> counts, OrderStatus status) { return counts.getOrDefault(status, 0L); }
}
