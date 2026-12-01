package com.lyrashop.dashboard.dto;
import java.math.BigDecimal;
public record DashboardSummaryResponse(BigDecimal paidTotal, BigDecimal grossPaidTotal, BigDecimal refundedTotal,
        long paidOrderCount, BigDecimal averagePaidOrder, BigDecimal completionRate, long totalOrders) {}
