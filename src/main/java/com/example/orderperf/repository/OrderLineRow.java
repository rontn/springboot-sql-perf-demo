package com.example.orderperf.repository;

import java.math.BigDecimal;

public record OrderLineRow(
        Long orderId,
        String sku,
        String productName,
        int quantity,
        BigDecimal unitPrice,
        Integer stockOnHand) {
}
