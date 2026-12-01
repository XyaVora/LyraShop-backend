package com.lyrashop.dashboard.dto;
import java.time.LocalDate;
public record DashboardPeriodResponse(LocalDate from, LocalDate to, String timezone) {}
