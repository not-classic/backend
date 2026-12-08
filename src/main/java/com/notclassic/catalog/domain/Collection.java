package com.notclassic.catalog.domain;

import com.notclassic.shared.domain.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Getter
@Setter
@Entity
@Table(name = "collection")
@NoArgsConstructor
public class Collection extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(nullable = false, length = 120)
    private String slug;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> name;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CollectionType type = CollectionType.STANDARD;

    @Column(name = "launch_date")
    private LocalDate launchDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(nullable = false)
    private boolean featured;

    @Column(name = "cover_media_url")
    private String coverMediaUrl;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private boolean active = true;

    @OneToMany(mappedBy = "collection", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    @Setter(AccessLevel.NONE)
    private List<CollectionProduct> entries = new ArrayList<>();

    /** Remplace la liste ordonnée des produits de la collection. */
    public void replaceProducts(List<Product> products) {
        // Diff plutôt que clear() + add() : Hibernate exécute les INSERT avant les DELETE,
        // recréer une ligne de même clé dans le même flush violerait la clé primaire.
        entries.removeIf(e -> products.stream().noneMatch(p -> p.getId().equals(e.getProduct().getId())));
        for (int i = 0; i < products.size(); i++) {
            Product product = products.get(i);
            int position = i;
            entries.stream().filter(e -> e.getProduct().getId().equals(product.getId())).findFirst()
                    .ifPresentOrElse(e -> e.moveTo(position),
                            () -> entries.add(new CollectionProduct(this, product, position)));
        }
        entries.sort(java.util.Comparator.comparingInt(CollectionProduct::getPosition));
    }

    /** Ajoute le produit en fin de collection s'il n'y figure pas déjà. */
    public void addProduct(Product product) {
        if (!contains(product)) {
            int next = entries.stream().mapToInt(CollectionProduct::getPosition).max().orElse(-1) + 1;
            entries.add(new CollectionProduct(this, product, next));
        }
    }

    public void removeProduct(Product product) {
        entries.removeIf(e -> e.getProduct().getId().equals(product.getId()));
    }

    public boolean contains(Product product) {
        return entries.stream().anyMatch(e -> e.getProduct().getId().equals(product.getId()));
    }

    public List<Product> products() {
        return entries.stream().map(CollectionProduct::getProduct).toList();
    }
}
