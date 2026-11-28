package com.cravedash.order.entity;

import java.util.EnumSet;
import java.util.Set;

public enum OrderStatus {
    CREATED,
    CONFIRMED,
    PREPARING,
    READY_FOR_PICKUP,
    OUT_FOR_DELIVERY,
    DELIVERED,
    CANCELLED,
    PAYMENT_FAILED;

    public boolean canTransitionTo(OrderStatus next) {
        if (next == null) {
            return false;
        }
        return switch (this) {
            case CREATED -> Set.of(CONFIRMED, PAYMENT_FAILED, CANCELLED).contains(next);
            case CONFIRMED -> EnumSet.of(PREPARING, CANCELLED).contains(next);
            case PREPARING -> EnumSet.of(READY_FOR_PICKUP, CANCELLED).contains(next);
            case READY_FOR_PICKUP -> EnumSet.of(OUT_FOR_DELIVERY).contains(next);
            case OUT_FOR_DELIVERY -> EnumSet.of(DELIVERED).contains(next);
            case DELIVERED, CANCELLED, PAYMENT_FAILED -> false;
        };
    }
}
