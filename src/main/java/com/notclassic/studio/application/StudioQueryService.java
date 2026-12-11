package com.notclassic.studio.application;

import com.notclassic.catalog.application.GarmentTypeQueryService;
import com.notclassic.catalog.application.GarmentTypeQueryService.GarmentTypeInfo;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shared.domain.LocalizedText;
import com.notclassic.studio.api.StudioMapper;
import com.notclassic.studio.api.dto.StudioDtos.ColorDto;
import com.notclassic.studio.api.dto.StudioDtos.DesignDto;
import com.notclassic.studio.api.dto.StudioDtos.GarmentTypeSummaryDto;
import com.notclassic.studio.api.dto.StudioDtos.MockupDto;
import com.notclassic.studio.api.dto.StudioDtos.Model3dDto;
import com.notclassic.studio.api.dto.StudioDtos.SizeDto;
import com.notclassic.studio.api.dto.StudioDtos.SizeGuideDto;
import com.notclassic.studio.api.dto.StudioDtos.StudioConfigDto;
import com.notclassic.studio.domain.GarmentView;
import com.notclassic.studio.domain.Gender;
import com.notclassic.studio.domain.MockupTemplate;
import com.notclassic.studio.infrastructure.DesignRepository;
import com.notclassic.studio.infrastructure.GarmentModelRepository;
import com.notclassic.studio.infrastructure.MockupTemplateRepository;
import com.notclassic.studio.infrastructure.PrintZoneRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Lectures publiques du Custom Studio. Le catalogue est consulté via son service public. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudioQueryService {

    private final GarmentTypeQueryService garmentTypes;
    private final MockupTemplateRepository mockups;
    private final PrintZoneRepository zones;
    private final DesignRepository designs;
    private final GarmentModelRepository models;
    private final StudioMapper mapper;

    /** Types personnalisables qui ont au moins un mockup (sinon rien à afficher dans le canvas). */
    public List<GarmentTypeSummaryDto> garmentTypes(Locale locale) {
        return garmentTypes.customizable().stream()
                .map(g -> {
                    List<MockupTemplate> list = mockups.findAllByGarmentTypeIdOrderByMannequinAscViewAsc(g.id());
                    if (list.isEmpty()) {
                        return null;
                    }
                    MockupTemplate preview = list.stream()
                            .filter(m -> m.getView() == GarmentView.FRONT)
                            .min(Comparator.comparing((MockupTemplate m) -> m.getMannequin() != Gender.MALE))
                            .orElse(list.getFirst());
                    String hex = g.colors().isEmpty() ? null : g.colors().getFirst().hex();
                    return new GarmentTypeSummaryDto(g.id(), g.code(), LocalizedText.resolve(g.name(), locale),
                            MoneyDto.from(g.customBasePrice()), mapper.toDto(preview), hex);
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    public StudioConfigDto config(Long garmentTypeId, Locale locale) {
        GarmentTypeInfo g = garmentTypes.find(garmentTypeId)
                .filter(t -> t.active() && t.customizable())
                .orElseThrow(() -> ApiException.notFound("studio.garment-type-not-found", "Garment type not available in the studio."));
        List<MockupDto> mockupDtos = mockups.findAllByGarmentTypeIdOrderByMannequinAscViewAsc(g.id()).stream()
                .map(mapper::toDto).toList();
        return new StudioConfigDto(
                g.id(), g.code(), LocalizedText.resolve(g.name(), locale), MoneyDto.from(g.customBasePrice()),
                g.colors().stream().map(c -> new ColorDto(c.id(), c.code(), LocalizedText.resolve(c.name(), locale), c.hex())).toList(),
                g.sizes().stream().map(s -> new SizeDto(s.id(), s.label())).toList(),
                mockupDtos,
                zones.findAllByGarmentTypeIdAndActiveTrueOrderByPositionAscIdAsc(g.id()).stream()
                        .map(z -> mapper.toDto(z, locale)).toList(),
                g.sizeGuide() == null ? null
                        : new SizeGuideDto(g.sizeGuide(), LocalizedText.resolve(g.sizeGuideNote(), locale)),
                models.findByGarmentTypeId(g.id())
                        .map(m -> new Model3dDto(m.getModelUrl(), m.getFabricMaterial(), m.getDecal(), m.getCameraDistance()))
                        .orElse(null));
    }

    /** Bibliothèque de designs (EF-17), filtrable par code de zone, type de vêtement et étiquette. */
    public List<DesignDto> designs(String zoneCode, Long garmentTypeId, String tag, Locale locale) {
        return designs.findLibrary(blankToNull(zoneCode), garmentTypeId, blankToNull(tag)).stream()
                .map(d -> mapper.toDto(d, locale)).toList();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
