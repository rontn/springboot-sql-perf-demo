package com.example.orderperf.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "inventory")
public class Inventory {

    @Id
    private Long id;

    @Column(name = "product_id")
    private Long productId;

    @Column(name = "quantity_on_hand")
    private int quantityOnHand;

    protected Inventory() {
    }

    public Inventory(Long id, Long productId, int quantityOnHand) {
        this.id = id;
        this.productId = productId;
        this.quantityOnHand = quantityOnHand;
    }

    public Long getProductId() {
        return productId;
    }

    public int getQuantityOnHand() {
        return quantityOnHand;
    }
}
