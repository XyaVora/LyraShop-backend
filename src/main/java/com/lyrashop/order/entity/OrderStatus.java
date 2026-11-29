package com.lyrashop.order.entity;

public enum OrderStatus {
    PENDING,
    CONFIRMED,
    PROCESSING,
    SHIPPING,
    DELIVERY_FAILED,
    RETURNING_TO_SHOP,
    RETURNED_TO_SHOP,
    DELIVERED,
    CANCELLED
}
