package com.example.orderperf.report;

import com.example.orderperf.domain.OrderStatus;
import com.example.orderperf.repository.OrderHeaderRow;
import com.example.orderperf.repository.OrderItemRepository;
import com.example.orderperf.repository.OrderLineRow;
import com.example.orderperf.repository.PurchaseOrderRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The "after" case: at most three statements (page, count, lines) regardless of page size. Spring
 * Data skips the count when a short page already reveals the total, and an empty page has no lines
 * to load, so the last page and pages past the end take two.
 */
@Service
public class OptimizedOrderReportService {

    private final PurchaseOrderRepository orders;
    private final OrderItemRepository items;

    public OptimizedOrderReportService(PurchaseOrderRepository orders, OrderItemRepository items) {
        this.orders = orders;
        this.items = items;
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderReport> report(OrderStatus status, int page, int size) {
        Page<OrderHeaderRow> headers = orders.findHeaders(status, PageRequest.of(page, size));
        List<Long> ids = headers.getContent().stream().map(OrderHeaderRow::orderId).toList();

        Map<Long, List<OrderLine>> linesByOrder = ids.isEmpty()
                ? Map.of()
                : items.findLines(ids).stream().collect(Collectors.groupingBy(
                        OrderLineRow::orderId,
                        Collectors.mapping(row -> new OrderLine(row.sku(), row.productName(),
                                row.quantity(), row.unitPrice(), row.stockOnHand()),
                                Collectors.toList())));

        List<OrderReport> content = headers.getContent().stream()
                .map(h -> OrderReport.of(h.orderId(), h.orderedAt(), h.status(),
                        h.customerName(), h.customerEmail(),
                        linesByOrder.getOrDefault(h.orderId(), List.of())))
                .toList();
        return new PageResponse<>(content, page, size, headers.getTotalElements());
    }
}
