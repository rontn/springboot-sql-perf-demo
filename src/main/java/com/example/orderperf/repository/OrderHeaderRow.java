package com.example.orderperf.repository;

import com.example.orderperf.domain.OrderStatus;
import java.time.Instant;

/** One row of the order header projection: only the columns the report needs. */
public record OrderHeaderRow(
        Long orderId,
        Instant orderedAt,
        OrderStatus status,
        String customerName,
        String customerEmail) {
}
