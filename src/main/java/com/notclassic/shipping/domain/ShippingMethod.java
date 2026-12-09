package com.notclassic.shipping.domain;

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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Map;

/** Mode de livraison d'une zone : frais (gratuits au-dessus d'un seuil), délai, paiement à la livraison possible. */
@Getter
@Setter
@Entity
@Table(name = "shipping_method")
@NoArgsConstructor
public class ShippingMethod extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "zone_id", nullable = false)
    @Setter(AccessLevel.NONE)
    private ShippingZone zone;

    @Column(nullable = false, length = 40)
    private String code;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> name;

    @Column(name = "fee_minor", nullable = false)
    private long feeMinor;

    @Column(name = "free_above_minor")
    private Long freeAboveMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency = CurrencyCode.XOF.name();

    @Column(name = "min_days", nullable = false)
    private int minDays = 1;

    @Column(name = "max_days", nullable = false)
    private int maxDays = 3;

    @Column(name = "cash_on_delivery", nullable = false)
    private boolean cashOnDelivery;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private boolean active = true;

    void attachTo(ShippingZone zone) {
        this.zone = zone;
    }

    public Money fee() {
        return Money.of(feeMinor, CurrencyCode.valueOf(currency));
    }

    public Money freeAbove() {
        return freeAboveMinor == null ? null : Money.of(freeAboveMinor, CurrencyCode.valueOf(currency));
    }
}
