package com.notclassic.studio.domain;

import com.notclassic.shared.domain.BaseEntity;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Design de la bibliothèque NOT CLASSIC (EF-17), plaçable uniquement sur ses zones compatibles (RG-03). */
@Getter
@Setter
@Entity
@Table(name = "design")
@NoArgsConstructor
public class Design extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    /** Nom traduisible {"fr", "en"} (V12). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> name;

    @Column(name = "file_url", nullable = false)
    private String fileUrl;

    @Column(name = "thumbnail_url", nullable = false)
    private String thumbnailUrl;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false, columnDefinition = "text[]")
    private String[] tags = new String[0];

    @Column(nullable = false)
    private boolean premium;

    @Column(name = "extra_price_minor", nullable = false)
    private long extraPriceMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency = CurrencyCode.XOF.name();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DesignStatus status = DesignStatus.DRAFT;

    @Column(name = "width_px")
    private Integer widthPx;

    @Column(name = "height_px")
    private Integer heightPx;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "design_zone",
            joinColumns = @JoinColumn(name = "design_id"),
            inverseJoinColumns = @JoinColumn(name = "print_zone_id"))
    private Set<PrintZone> zones = new LinkedHashSet<>();

    /** Supplément facturé : uniquement pour un design premium (RG-02). */
    public Money surcharge() {
        return premium ? Money.of(extraPriceMinor, CurrencyCode.valueOf(currency)) : Money.zero(CurrencyCode.valueOf(currency));
    }

    /** Supplément paramétré (affiché en admin même si le design n'est pas premium). */
    public Money extraPriceAsMoney() {
        return Money.of(extraPriceMinor, CurrencyCode.valueOf(currency));
    }

    public boolean isCompatibleWith(PrintZone zone) {
        return zones.stream().anyMatch(z -> z.getId().equals(zone.getId()));
    }

    public boolean isActive() {
        return status == DesignStatus.ACTIVE;
    }

    /** Rapport largeur / hauteur (1 si inconnu) : sert au calcul d'encombrement dans la zone. */
    public double aspectRatio() {
        return widthPx == null || heightPx == null || heightPx == 0 ? 1.0 : (double) widthPx / heightPx;
    }
}
