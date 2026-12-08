package com.notclassic.catalog.domain;

import com.notclassic.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Map;

/**
 * Guide des tailles d'un type de vêtement (EF-12).
 * measurements : {"unit":"cm","columns":[{"key":"chest","label":{"fr":"Tour de poitrine","en":"Chest"}}],
 *                 "rows":[{"size":"M","values":{"chest":104}}]}
 */
@Getter
@Setter
@Entity
@Table(name = "size_guide")
@NoArgsConstructor
public class SizeGuide extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(lombok.AccessLevel.NONE)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "garment_type_id", nullable = false)
    private GarmentType garmentType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, Object> measurements;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> note;
}
