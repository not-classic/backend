package com.notclassic.studio.domain;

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
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** Un design posé sur une zone (repère relatif à la zone, voir {@link PlacementBounds}). */
@Getter
@Entity
@Table(name = "design_placement")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DesignPlacement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customization_id", nullable = false)
    private Customization customization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "design_id", nullable = false)
    private Design design;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "print_zone_id", nullable = false)
    private PrintZone zone;

    @Column(nullable = false)
    private double scale;

    @Column(name = "offset_x", nullable = false)
    private double offsetX;

    @Column(name = "offset_y", nullable = false)
    private double offsetY;

    @Column(nullable = false)
    private double rotation;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    DesignPlacement(Customization customization, Design design, PrintZone zone, double scale,
                    double offsetX, double offsetY, double rotation) {
        this.customization = customization;
        this.design = design;
        this.zone = zone;
        this.scale = scale;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.rotation = rotation;
    }
}
