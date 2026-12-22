package com.example.orderperf.report;

import com.example.orderperf.domain.Inventory;
import com.example.orderperf.domain.PurchaseOrder;
import com.example.orderperf.repository.InventoryRepository;
import com.example.orderperf.repository.PurchaseOrderRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Single-order view: one JOIN FETCH for the aggregate, one IN query for the stock levels. */
@Service
public class OrderDetailService {

    private final PurchaseOrderRepository orders;
    private final InventoryRepository inventory;

    public OrderDetailService(PurchaseOrderRepository orders, InventoryRepository inventory) {
        this.orders = orders;
        this.inventory = inventory;
    }

    @Transactional(readOnly = true)
    public OrderReport findOrder(long id) {
        PurchaseOrder order = orders.findDetailById(id)
                .orElseThrow(() -> new OrderNotFoundException(id));
        Map<Long, Integer> stock = inventory.findByProductIdIn(
                        order.getItems().stream().map(i -> i.getProduct().getId()).toList())
                .stream()
                .collect(Collectors.toMap(Inventory::getProductId, Inventory::getQuantityOnHand));
        List<OrderLine> lines = order.getItems().stream()
                .map(i -> new OrderLine(i.getProduct().getSku(), i.getProduct().getName(),
                        i.getQuantity(), i.getUnitPrice(), stock.get(i.getProduct().getId())))
                .toList();
        return OrderReport.of(order.getId(), order.getOrderedAt(), order.getStatus(),
                order.getCustomer().getName(), order.getCustomer().getEmail(), lines);
    }
}
