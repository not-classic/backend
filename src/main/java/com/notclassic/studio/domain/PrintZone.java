package com.notclassic.studio.domain;

import com.notclassic.shared.domain.BaseEntity;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Map;

/**
 * Zone d'impression d'un type de vêtement, en coordonnées relatives au mockup (0..1).
 * Le type de vêtement appartient au module catalog : il est référencé par son identifiant.
 */
@Getter
@Setter
@Entity
@Table(name = "print_zone")
@NoArgsConstructor
public class PrintZone extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(name = "garment_type_id", nullable = false)
    private Long garmentTypeId;

    @Column(nullable = false, length = 40)
    private String code;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private GarmentView view;

    @Column(nullable = false)
    private double x;

    @Column(nullable = false)
    private double y;

    @Column(nullable = false)
    private double width;

    @Column(nullable = false)
    private double height;

    @Column(name = "extra_price_minor", nullable = false)
    private long extraPriceMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency = CurrencyCode.XOF.name();

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private boolean active = true;

    public Money extraPrice() {
        return Money.of(extraPriceMinor, CurrencyCode.valueOf(currency));
    }

    /** Rectangle valide : dans le mockup, dimensions positives (miroir de chk_print_zone_bounds). */
    public static boolean isValidRect(double x, double y, double width, double height) {
        return x >= 0 && y >= 0 && width > 0 && height > 0 && x + width <= 1 + 1e-9 && y + height <= 1 + 1e-9;
    }
}
