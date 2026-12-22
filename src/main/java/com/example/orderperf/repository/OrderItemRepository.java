package com.example.orderperf.repository;

import com.example.orderperf.domain.OrderItem;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    /**
     * All lines for one page of orders in a single round trip. The inventory join is a LEFT JOIN
     * because the schema allows a product without an inventory row, and an inner join would drop
     * that line from the order and understate its total.
     */
    @Query("""
            select new com.example.orderperf.repository.OrderLineRow(
                i.order.id, p.sku, p.name, i.quantity, i.unitPrice, inv.quantityOnHand)
            from OrderItem i
            join i.product p
            left join Inventory inv on inv.productId = p.id
            where i.order.id in :orderIds
            order by i.order.id, i.id
            """)
    List<OrderLineRow> findLines(@Param("orderIds") Collection<Long> orderIds);
}
