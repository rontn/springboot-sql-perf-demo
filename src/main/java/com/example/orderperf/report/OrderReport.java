package com.example.orderperf.report;

import com.example.orderperf.domain.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderReport(
        Long orderId,
        Instant orderedAt,
        OrderStatus status,
        String customerName,
        String customerEmail,
        int itemCount,
        BigDecimal totalAmount,
        List<OrderLine> lines) {

    /** Single place for derived values, so every read path computes them identically. */
    public static OrderReport of(Long orderId, Instant orderedAt, OrderStatus status,
            String customerName, String customerEmail, List<OrderLine> lines) {
        int itemCount = lines.stream().mapToInt(OrderLine::quantity).sum();
        BigDecimal total = lines.stream()
                .map(line -> line.unitPrice().multiply(BigDecimal.valueOf(line.quantity())))
                .reduce(new BigDecimal("0.00"), BigDecimal::add);
        return new OrderReport(orderId, orderedAt, status, customerName, customerEmail,
                itemCount, total, List.copyOf(lines));
    }
}
