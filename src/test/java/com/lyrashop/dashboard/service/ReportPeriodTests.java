package com.lyrashop.dashboard.service;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ReportPeriodTests {
    @Test void usesVietnameseCalendarDaysAndAnEqualLengthPreviousPeriod() {
        var period = new ReportPeriod(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"));
        assertThat(period.start()).isEqualTo(Instant.parse("2026-10-31T17:00:00Z"));
        assertThat(period.end()).isEqualTo(Instant.parse("2026-11-30T17:00:00Z"));
        assertThat(period.previousStart()).isEqualTo(Instant.parse("2026-10-01T17:00:00Z"));
        var earliest = new ReportPeriod(LocalDate.of(1970, 1, 1), LocalDate.of(1970, 1, 1));
        assertThat(earliest.previousStart()).isBefore(earliest.start());
    }
    @Test void rejectsMissingReversedAndUnboundedRanges() {
        var date = LocalDate.parse("2026-11-30");
        assertThatThrownBy(() -> new ReportPeriod(null, date)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> new ReportPeriod(date, null)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> new ReportPeriod(date, date.minusDays(1))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> new ReportPeriod(date, date.plusDays(366))).isInstanceOf(ResponseStatusException.class);
        assertThat(new ReportPeriod(date, date.plusDays(365))).isNotNull();
    }
}
