package com.notclassic.studio.domain;

import com.notclassic.shared.domain.BaseEntity;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.Money;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.springframework.data.domain.Persistable;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Création du Custom Studio, figée dès son enregistrement : la modifier revient à en créer une nouvelle (RG-04).
 * {@code locked} passe à true quand elle est commandée (Sprint 3) et interdit toute suppression.
 */
@Getter
@Entity
@Table(name = "customization")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Customization extends BaseEntity implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "garment_type_id", nullable = false)
    private Long garmentTypeId;

    @Column(name = "color_id", nullable = false)
    private Long colorId;

    @Column(name = "size_id")
    private Long sizeId;

    @Column(name = "user_id")
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Gender mannequin;

    @Column(name = "share_token", length = 32)
    private String shareToken;

    @Column(name = "preview_front_url")
    private String previewFrontUrl;

    @Column(name = "preview_back_url")
    private String previewBackUrl;

    @Column(name = "computed_price_minor", nullable = false)
    private long computedPriceMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private boolean saved;

    @Column(nullable = false)
    private boolean locked;

    @OneToMany(mappedBy = "customization", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<DesignPlacement> placements = new ArrayList<>();

    public Customization(Long garmentTypeId, Long colorId, Long sizeId, Gender mannequin, Long userId,
                         Money computedPrice, String previewFrontUrl, String previewBackUrl,
                         boolean saved, String shareToken) {
        this.id = UUID.randomUUID();
        this.garmentTypeId = garmentTypeId;
        this.colorId = colorId;
        this.sizeId = sizeId;
        this.mannequin = mannequin;
        this.userId = userId;
        this.computedPriceMinor = computedPrice.amount();
        this.currency = computedPrice.currency().name();
        this.previewFrontUrl = previewFrontUrl;
        this.previewBackUrl = previewBackUrl;
        this.saved = saved;
        this.shareToken = shareToken;
    }

    public DesignPlacement addPlacement(Design design, PrintZone zone, double scale, double offsetX, double offsetY,
                                        double rotation) {
        DesignPlacement placement = new DesignPlacement(this, design, zone, scale, offsetX, offsetY, rotation);
        placements.add(placement);
        return placement;
    }

    public Money computedPrice() {
        return Money.of(computedPriceMinor, CurrencyCode.valueOf(currency));
    }

    /** Identifiant attribué par l'application : nouvelle tant qu'elle n'a pas été persistée (évite un SELECT). */
    @Override
    public boolean isNew() {
        return getCreatedAt() == null;
    }

    /** Figée à la commande (RG-04). */
    public void lock() {
        this.locked = true;
    }
}
