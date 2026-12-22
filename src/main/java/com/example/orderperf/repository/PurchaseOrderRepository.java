package com.example.orderperf.repository;

import com.example.orderperf.domain.OrderStatus;
import com.example.orderperf.domain.PurchaseOrder;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {

    /** Used by the naive report: loads bare entities, every association stays lazy. */
    Page<PurchaseOrder> findByStatusOrderByOrderedAtDescIdDesc(OrderStatus status, Pageable pageable);

    /** Used by the optimized report: customer joined in, no entities materialised. */
    @Query(value = """
            select new com.example.orderperf.repository.OrderHeaderRow(
                o.id, o.orderedAt, o.status, c.name, c.email)
            from PurchaseOrder o
            join o.customer c
            where o.status = :status
            order by o.orderedAt desc, o.id desc
            """,
            countQuery = "select count(o) from PurchaseOrder o where o.status = :status")
    Page<OrderHeaderRow> findHeaders(@Param("status") OrderStatus status, Pageable pageable);

    /**
     * JOIN FETCH is the right tool for a single aggregate. It is deliberately not used for the
     * paginated report: fetching a collection while paginating makes Hibernate page in memory.
     */
    @Query("""
            select o from PurchaseOrder o
            join fetch o.customer
            left join fetch o.items i
            left join fetch i.product
            where o.id = :id
            """)
    Optional<PurchaseOrder> findDetailById(@Param("id") Long id);
}
