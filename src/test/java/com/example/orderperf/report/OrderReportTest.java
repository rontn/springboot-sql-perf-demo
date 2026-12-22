package com.example.orderperf.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.orderperf.domain.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderReportTest {

    @Test
    void derivesItemCountAndTotalFromLines() {
        OrderReport report = OrderReport.of(1L, Instant.EPOCH, OrderStatus.PAID, "A", "a@example.com",
                List.of(new OrderLine("SKU-1", "One", 2, new BigDecimal("10.25"), 5),
                        new OrderLine("SKU-2", "Two", 1, new BigDecimal("0.10"), 0)));

        assertThat(report.itemCount()).isEqualTo(3);
        assertThat(report.totalAmount()).isEqualByComparingTo("20.60");
    }

    @Test
    void orderWithoutLinesTotalsZero() {
        OrderReport report = OrderReport.of(1L, Instant.EPOCH, OrderStatus.PAID, "A", "a@example.com",
                List.of());

        assertThat(report.itemCount()).isZero();
        assertThat(report.totalAmount()).isEqualByComparingTo("0");
    }
}
