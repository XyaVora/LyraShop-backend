package com.lyrashop.dashboard.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public record ReportPeriod(LocalDate from, LocalDate to) {
    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    public ReportPeriod {
        if (from == null || to == null || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) >= 366
                || from.isBefore(LocalDate.of(1970, 1, 1)) || to.isAfter(LocalDate.of(9999, 12, 30))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a valid report range of 1 to 366 days");
        }
    }
    public Instant start() { return from.atStartOfDay(ZONE).toInstant(); }
    public Instant end() { return to.plusDays(1).atStartOfDay(ZONE).toInstant(); }
    public Instant previousStart() {
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        return from.minusDays(days).atStartOfDay(ZONE).toInstant();
    }
}
