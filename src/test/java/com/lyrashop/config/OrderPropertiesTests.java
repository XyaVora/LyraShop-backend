package com.lyrashop.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class OrderPropertiesTests {
    @Test
    void rejectsInvalidPaymentReservationDurations() {
        for (Duration invalid : new Duration[] {null, Duration.ZERO, Duration.ofMinutes(-1)}) {
            assertThatThrownBy(() -> new OrderProperties(Duration.ofHours(24), invalid))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new OrderProperties(invalid, Duration.ofMinutes(30)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
