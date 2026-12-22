package com.example.orderperf.web;

import com.example.orderperf.domain.OrderStatus;
import com.example.orderperf.report.NaiveOrderReportService;
import com.example.orderperf.report.OptimizedOrderReportService;
import com.example.orderperf.report.OrderReport;
import com.example.orderperf.report.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports/orders")
public class ReportController {

    private final NaiveOrderReportService naive;
    private final OptimizedOrderReportService optimized;

    public ReportController(NaiveOrderReportService naive, OptimizedOrderReportService optimized) {
        this.naive = naive;
        this.optimized = optimized;
    }

    @GetMapping("/slow")
    public PageResponse<OrderReport> slow(
            @RequestParam(defaultValue = "PAID") OrderStatus status,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return naive.report(status, page, size);
    }

    @GetMapping("/optimized")
    public PageResponse<OrderReport> optimized(
            @RequestParam(defaultValue = "PAID") OrderStatus status,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return optimized.report(status, page, size);
    }
}
