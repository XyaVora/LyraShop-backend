package com.lyrashop.order.service;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** A transaction-scoped mutex per customer, independent of cart and inventory locks. */
@Component
public class CheckoutGuard {
    private final JdbcTemplate jdbc;

    public CheckoutGuard(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional(propagation = Propagation.MANDATORY)
    public void acquire(UUID userId) {
        jdbc.update("""
                INSERT INTO checkout_guards (user_id) VALUES (UUID_TO_BIN(?))
                ON DUPLICATE KEY UPDATE user_id = checkout_guards.user_id
                """, userId.toString());
    }
}
