package com.notclassic.catalog.domain;

import com.notclassic.shared.domain.BaseEntity;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Type de vêtement (T-shirt, polo, hoodie, veste) : porte le guide des tailles et le prix de base Studio. */
@Getter
@Setter
@Entity
@Table(name = "garment_type")
@NoArgsConstructor
public class GarmentType extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(lombok.AccessLevel.NONE)
    private Long id;

    @Column(nullable = false, length = 40)
    private String code;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> name;

    @Column(name = "custom_base_price_minor", nullable = false)
    private long customBasePriceMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency = CurrencyCode.XOF.name();

    @Column(nullable = false)
    private boolean customizable;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private boolean active = true;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "garment_type_color",
            joinColumns = @JoinColumn(name = "garment_type_id"),
            inverseJoinColumns = @JoinColumn(name = "color_id"))
    @OrderBy("id")
    private Set<Color> colors = new LinkedHashSet<>();

    @OneToOne(mappedBy = "garmentType", fetch = FetchType.LAZY)
    private SizeGuide sizeGuide;

    public Money customBasePrice() {
        return Money.of(customBasePriceMinor, CurrencyCode.valueOf(currency));
    }
}
