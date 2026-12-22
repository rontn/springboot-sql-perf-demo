package com.example.orderperf.report;

import com.example.orderperf.domain.Inventory;
import com.example.orderperf.domain.OrderItem;
import com.example.orderperf.domain.OrderStatus;
import com.example.orderperf.domain.PurchaseOrder;
import com.example.orderperf.repository.InventoryRepository;
import com.example.orderperf.repository.PurchaseOrderRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * INTENTIONALLY INEFFICIENT. This is the "before" case of the demo.
 *
 * <p>It reads like ordinary object navigation, which is why the pattern survives code review:
 * each getter on a lazy association can issue its own SELECT, and the inventory lookup runs
 * once per order line.
 */
@Service
public class NaiveOrderReportService {

    private final PurchaseOrderRepository orders;
    private final InventoryRepository inventory;

    public NaiveOrderReportService(PurchaseOrderRepository orders, InventoryRepository inventory) {
        this.orders = orders;
        this.inventory = inventory;
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderReport> report(OrderStatus status, int page, int size) {
        Page<PurchaseOrder> result =
                orders.findByStatusOrderByOrderedAtDescIdDesc(status, PageRequest.of(page, size));
        return new PageResponse<>(
                result.getContent().stream().map(this::toReport).toList(),
                page, size, result.getTotalElements());
    }

    private OrderReport toReport(PurchaseOrder order) {
        return OrderReport.of(
                order.getId(),
                order.getOrderedAt(),
                order.getStatus(),
                order.getCustomer().getName(),
                order.getCustomer().getEmail(),
                order.getItems().stream().map(this::toLine).toList());
    }

    private OrderLine toLine(OrderItem item) {
        Integer stock = inventory.findByProductId(item.getProduct().getId())
                .map(Inventory::getQuantityOnHand)
                .orElse(null);
        return new OrderLine(
                item.getProduct().getSku(),
                item.getProduct().getName(),
                item.getQuantity(),
                item.getUnitPrice(),
                stock);
    }
}
