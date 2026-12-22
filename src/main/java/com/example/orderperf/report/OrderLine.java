package com.example.orderperf.report;

import java.math.BigDecimal;

/** {@code stockOnHand} is null when the product has no inventory row: unknown, which is not zero. */
public record OrderLine(
        String sku,
        String productName,
        int quantity,
        BigDecimal unitPrice,
        Integer stockOnHand) {
}
