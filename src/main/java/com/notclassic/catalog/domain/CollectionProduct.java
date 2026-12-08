package com.notclassic.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** Table d'association ordonnée collection ↔ produit (collection_product). */
@Getter
@Entity
@Table(name = "collection_product")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CollectionProduct {

    @EmbeddedId
    private Key id;

    @MapsId("collectionId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "collection_id")
    private Collection collection;

    @MapsId("productId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(nullable = false)
    private int position;

    CollectionProduct(Collection collection, Product product, int position) {
        this.id = new Key(collection.getId(), product.getId());
        this.collection = collection;
        this.product = product;
        this.position = position;
    }

    void moveTo(int newPosition) {
        this.position = newPosition;
    }

    @Getter
    @Embeddable
    @EqualsAndHashCode
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    public static class Key implements Serializable {

        @Column(name = "collection_id")
        private Long collectionId;

        @Column(name = "product_id")
        private Long productId;

        Key(Long collectionId, Long productId) {
            this.collectionId = collectionId;
            this.productId = productId;
        }
    }
}
