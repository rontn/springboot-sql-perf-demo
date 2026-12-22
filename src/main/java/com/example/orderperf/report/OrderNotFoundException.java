package com.example.orderperf.report;

public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(long id) {
        super("Order " + id + " does not exist");
    }
}
