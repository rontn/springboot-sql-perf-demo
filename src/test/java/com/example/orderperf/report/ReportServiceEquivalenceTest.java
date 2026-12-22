package com.example.orderperf.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.orderperf.domain.Customer;
import com.example.orderperf.domain.Inventory;
import com.example.orderperf.domain.OrderItem;
import com.example.orderperf.domain.OrderStatus;
import com.example.orderperf.domain.Product;
import com.example.orderperf.domain.PurchaseOrder;
import com.example.orderperf.repository.InventoryRepository;
import com.example.orderperf.repository.OrderHeaderRow;
import com.example.orderperf.repository.OrderItemRepository;
import com.example.orderperf.repository.OrderLineRow;
import com.example.orderperf.repository.PurchaseOrderRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

/** Both services must map the same underlying data to the same response. No database needed. */
class ReportServiceEquivalenceTest {

    private final PurchaseOrderRepository orders = mock(PurchaseOrderRepository.class);
    private final OrderItemRepository items = mock(OrderItemRepository.class);
    private final InventoryRepository inventory = mock(InventoryRepository.class);

    @Test
    void bothServicesBuildTheSameReport() {
        Instant at = Instant.parse("2025-06-01T12:00:00Z");
        Customer customer = new Customer(7L, "Customer 7", "customer7@example.com");
        PurchaseOrder order = new PurchaseOrder(1L, customer, OrderStatus.PAID, at);
        Product product = new Product(3L, "SKU-00003", "Product 3");
        order.getItems().add(new OrderItem(11L, order, product, 2, new BigDecimal("9.50")));
        PageRequest page = PageRequest.of(0, 10);

        when(orders.findByStatusOrderByOrderedAtDescIdDesc(OrderStatus.PAID, page))
                .thenReturn(new PageImpl<>(List.of(order), page, 1));
        when(inventory.findByProductId(3L)).thenReturn(Optional.of(new Inventory(3L, 3L, 42)));
        when(orders.findHeaders(OrderStatus.PAID, page)).thenReturn(new PageImpl<>(
                List.of(new OrderHeaderRow(1L, at, OrderStatus.PAID,
                        "Customer 7", "customer7@example.com")), page, 1));
        when(items.findLines(any())).thenReturn(List.of(
                new OrderLineRow(1L, "SKU-00003", "Product 3", 2, new BigDecimal("9.50"), 42)));

        var slow = new NaiveOrderReportService(orders, inventory).report(OrderStatus.PAID, 0, 10);
        var fast = new OptimizedOrderReportService(orders, items).report(OrderStatus.PAID, 0, 10);

        assertThat(fast).isEqualTo(slow);
        assertThat(fast.content()).singleElement()
                .satisfies(r -> assertThat(r.totalAmount()).isEqualByComparingTo("19.00"));
    }

    @Test
    void naiveServiceKeepsALineWhoseProductHasNoInventoryRow() {
        PurchaseOrder order = new PurchaseOrder(1L, new Customer(7L, "Customer 7", "c7@example.com"),
                OrderStatus.PAID, Instant.EPOCH);
        order.getItems().add(new OrderItem(11L, order, new Product(3L, "SKU-00003", "Product 3"), 2,
                new BigDecimal("9.50")));
        PageRequest page = PageRequest.of(0, 10);
        when(orders.findByStatusOrderByOrderedAtDescIdDesc(OrderStatus.PAID, page))
                .thenReturn(new PageImpl<>(List.of(order), page, 1));
        when(inventory.findByProductId(3L)).thenReturn(Optional.empty());

        var report = new NaiveOrderReportService(orders, inventory)
                .report(OrderStatus.PAID, 0, 10).content().get(0);

        assertThat(report.totalAmount()).isEqualByComparingTo("19.00");
        assertThat(report.lines()).singleElement()
                .satisfies(line -> assertThat(line.stockOnHand()).isNull());
    }
}
