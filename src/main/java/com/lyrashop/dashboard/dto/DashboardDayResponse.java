package com.lyrashop.dashboard.dto;
import java.math.BigDecimal;
import java.time.LocalDate;
public record DashboardDayResponse(LocalDate date, BigDecimal paidTotal, BigDecimal grossPaidTotal,
        BigDecimal refundedTotal) {}
