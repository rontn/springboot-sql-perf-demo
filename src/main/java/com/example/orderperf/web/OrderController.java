package com.example.orderperf.web;

import com.example.orderperf.report.OrderDetailService;
import com.example.orderperf.report.OrderReport;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderController {

    private final OrderDetailService details;

    public OrderController(OrderDetailService details) {
        this.details = details;
    }

    @GetMapping("/api/v1/orders/{id}")
    public OrderReport order(@PathVariable long id) {
        return details.findOrder(id);
    }
}
