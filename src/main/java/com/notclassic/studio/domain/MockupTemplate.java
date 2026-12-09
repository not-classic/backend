package com.notclassic.studio.domain;

import com.notclassic.shared.domain.BaseEntity;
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

/**
 * Calques de rendu d'un vêtement pour un mannequin et une vue (EF-15, EF-20, EF-22) :
 * base (mannequin, non teintée), masque (silhouette du vêtement, teintée par la couleur choisie),
 * ombres (plis en niveaux de gris, appliquées en « multiply » par-dessus couleur et designs).
 */
@Getter
@Setter
@Entity
@Table(name = "mockup_template")
@NoArgsConstructor
public class MockupTemplate extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(name = "garment_type_id", nullable = false)
    private Long garmentTypeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Gender mannequin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private GarmentView view;

    @Column(name = "base_layer_url", nullable = false)
    private String baseLayerUrl;

    @Column(name = "shadow_layer_url")
    private String shadowLayerUrl;

    @Column(name = "mask_url")
    private String maskUrl;

    @Column(name = "width_px", nullable = false)
    private int widthPx;

    @Column(name = "height_px", nullable = false)
    private int heightPx;
}
