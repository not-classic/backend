package com.notclassic.studio.domain;

import com.notclassic.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * Modèle 3D (GLB) d'un type de vêtement pour la vue rotative du Studio.
 * {@code decal} : où projeter la composition face / dos sur le modèle (position et taille en unités du modèle).
 */
@Getter
@Setter
@Entity
@Table(name = "garment_model")
@NoArgsConstructor
public class GarmentModel extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(name = "garment_type_id", nullable = false)
    private Long garmentTypeId;

    @Column(name = "model_url", nullable = false)
    private String modelUrl;

    @Column(name = "fabric_material", length = 80)
    private String fabricMaterial;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, Object> decal;

    @Column(name = "camera_distance", nullable = false)
    private double cameraDistance = 3;
}
