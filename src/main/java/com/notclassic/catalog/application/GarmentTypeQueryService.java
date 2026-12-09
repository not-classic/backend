package com.notclassic.catalog.application;

import com.notclassic.catalog.domain.Color;
import com.notclassic.catalog.domain.GarmentType;
import com.notclassic.catalog.domain.SizeGuide;
import com.notclassic.catalog.infrastructure.ColorRepository;
import com.notclassic.catalog.infrastructure.GarmentTypeRepository;
import com.notclassic.catalog.infrastructure.SizeRepository;
import com.notclassic.shared.domain.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * API publique du catalogue pour les autres modules (studio, panier, commande) : types de vêtement, couleurs et
 * tailles sous forme de modèles de lecture immuables, jamais d'entité JPA.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GarmentTypeQueryService {

    private final GarmentTypeRepository garmentTypes;
    private final ColorRepository colors;
    private final SizeRepository sizes;

    public record ColorInfo(Long id, String code, Map<String, String> name, String hex) {
    }

    public record SizeInfo(Long id, String label) {
    }

    public record GarmentTypeInfo(Long id, String code, Map<String, String> name, Money customBasePrice,
                                  boolean customizable, boolean active, List<ColorInfo> colors, List<SizeInfo> sizes,
                                  Map<String, Object> sizeGuide, Map<String, String> sizeGuideNote) {

        public boolean offersColor(Long colorId) {
            return colors.stream().anyMatch(c -> c.id().equals(colorId));
        }

        public boolean offersSize(Long sizeId) {
            return sizes.stream().anyMatch(s -> s.id().equals(sizeId));
        }
    }

    /** Types proposés dans le Custom Studio (EF-14). */
    public List<GarmentTypeInfo> customizable() {
        return garmentTypes.findAllByOrderByPositionAscIdAsc().stream()
                .filter(g -> g.isActive() && g.isCustomizable())
                .map(this::toInfo).toList();
    }

    public Optional<GarmentTypeInfo> find(Long id) {
        return garmentTypes.findById(id).map(this::toInfo);
    }

    public Optional<ColorInfo> color(Long id) {
        return colors.findById(id).map(GarmentTypeQueryService::toInfo);
    }

    public Optional<SizeInfo> size(Long id) {
        return sizes.findById(id).map(s -> new SizeInfo(s.getId(), s.getLabel()));
    }

    public Map<Long, ColorInfo> colors(Collection<Long> ids) {
        return colors.findAllById(ids).stream().collect(Collectors.toMap(Color::getId, GarmentTypeQueryService::toInfo));
    }

    private GarmentTypeInfo toInfo(GarmentType g) {
        SizeGuide guide = g.getSizeGuide();
        return new GarmentTypeInfo(g.getId(), g.getCode(), g.getName(), g.customBasePrice(), g.isCustomizable(),
                g.isActive(), g.getColors().stream().map(GarmentTypeQueryService::toInfo).toList(),
                availableSizes(guide), guide == null ? null : guide.getMeasurements(),
                guide == null ? null : guide.getNote());
    }

    /** Tailles couvertes par le guide du type (sinon toutes les tailles), dans l'ordre de taille. */
    private List<SizeInfo> availableSizes(SizeGuide guide) {
        Set<String> labels = guideLabels(guide);
        return sizes.findAllByOrderBySortOrderAscIdAsc().stream()
                .filter(s -> labels.isEmpty() || labels.contains(s.getLabel()))
                .map(s -> new SizeInfo(s.getId(), s.getLabel())).toList();
    }

    private static Set<String> guideLabels(SizeGuide guide) {
        if (guide == null || !(guide.getMeasurements().get("rows") instanceof List<?> rows)) {
            return Set.of();
        }
        return rows.stream()
                .map(r -> r instanceof Map<?, ?> m ? m.get("size") : null)
                .filter(Objects::nonNull).map(Object::toString).collect(Collectors.toSet());
    }

    private static ColorInfo toInfo(Color c) {
        return new ColorInfo(c.getId(), c.getCode(), c.getName(), c.getHexCode());
    }
}
