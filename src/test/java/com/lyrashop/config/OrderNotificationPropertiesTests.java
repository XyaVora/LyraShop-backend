package com.lyrashop.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class OrderNotificationPropertiesTests {
    @Test
    void normalizesTheStorefrontBaseWithoutAllowingCredentialsOrQueryStrings() {
        var properties = new OrderNotificationProperties(true, "https://shop.example.test/", " no-reply@example.test ");
        assertThat(properties.frontendUrl()).isEqualTo("https://shop.example.test");
        assertThat(properties.fromAddress()).isEqualTo("no-reply@example.test");
        for (String invalid : new String[] {"/orders", "javascript:alert(1)", "https://user:secret@shop.example.test",
                "https://shop.example.test/?token=secret", "https://shop.example.test/#fragment"}) {
            assertThatThrownBy(() -> new OrderNotificationProperties(true, invalid, "no-reply@example.test"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
