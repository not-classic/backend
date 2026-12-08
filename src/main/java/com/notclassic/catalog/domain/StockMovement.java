package com.notclassic.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** Journal immuable des mouvements de stock. order_id / created_by restent des identifiants (autres modules). */
@Getter
@Entity
@Table(name = "stock_movement")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_variant_id", nullable = false)
    private ProductVariant variant;

    @Column(nullable = false)
    private int delta;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StockReason reason;

    @Column(name = "order_id")
    private Long orderId;

    @Column(name = "created_by")
    private Long createdBy;

    private String note;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public StockMovement(ProductVariant variant, int delta, StockReason reason, Long orderId, Long createdBy, String note) {
        if (delta == 0) {
            throw new IllegalArgumentException("A stock movement needs a non-zero delta");
        }
        this.variant = variant;
        this.delta = delta;
        this.reason = reason;
        this.orderId = orderId;
        this.createdBy = createdBy;
        this.note = note;
    }
}
