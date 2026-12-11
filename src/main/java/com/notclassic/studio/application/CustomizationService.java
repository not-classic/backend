package com.notclassic.studio.application;

import com.notclassic.catalog.application.GarmentTypeQueryService;
import com.notclassic.catalog.application.GarmentTypeQueryService.GarmentTypeInfo;
import com.notclassic.media.application.MediaService;
import com.notclassic.security.application.CurrentUser;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shared.domain.LocalizedText;
import com.notclassic.studio.api.StudioMapper;
import com.notclassic.studio.api.dto.StudioDtos.CustomizationDto;
import com.notclassic.studio.api.dto.StudioDtos.CustomizationRequest;
import com.notclassic.studio.api.dto.StudioDtos.PlacementDto;
import com.notclassic.studio.api.dto.StudioDtos.QuoteDto;
import com.notclassic.studio.api.dto.StudioDtos.QuoteLineDto;
import com.notclassic.studio.api.dto.StudioDtos.QuoteRequest;
import com.notclassic.studio.domain.Customization;
import com.notclassic.studio.domain.Design;
import com.notclassic.studio.domain.GarmentView;
import com.notclassic.studio.domain.Gender;
import com.notclassic.studio.domain.MockupTemplate;
import com.notclassic.studio.domain.PlacementBounds;
import com.notclassic.studio.domain.PrintZone;
import com.notclassic.studio.domain.StudioPricing;
import com.notclassic.studio.domain.StudioPricing.Line;
import com.notclassic.studio.infrastructure.CustomizationRepository;
import com.notclassic.studio.infrastructure.DesignRepository;
import com.notclassic.studio.infrastructure.MockupTemplateRepository;
import com.notclassic.studio.infrastructure.PrintZoneRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Devis et enregistrement des créations (UC6). Le navigateur fait le rendu ; le serveur revalide toute la
 * configuration (RG-03) et recalcule toujours le prix (RG-02) : le prix envoyé par le client n'est jamais lu.
 */
@Service
@RequiredArgsConstructor
public class CustomizationService {

    /** Aperçu exporté par le canvas : 3 Mo décodés au plus. */
    static final int MAX_PREVIEW_BYTES = 3 * 1024 * 1024;
    private static final String PNG_PREFIX = "data:image/png;base64,";
    private static final String TOKEN_ALPHABET = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final GarmentTypeQueryService garmentTypes;
    private final PrintZoneRepository zones;
    private final DesignRepository designs;
    private final MockupTemplateRepository mockups;
    private final CustomizationRepository customizations;
    private final MediaService media;
    private final StudioMapper mapper;

    /** Configuration validée : prête à être chiffrée ou enregistrée. */
    record Validated(GarmentTypeInfo garmentType, List<Line> lines, List<PlacementDto> placements,
                     StudioPricing.Quote quote) {
    }

    @Transactional(readOnly = true)
    public QuoteDto quote(QuoteRequest req) {
        Validated v = validate(req.garmentTypeId(), req.colorId(), null, req.mannequin(), req.placements());
        return toQuoteDto(v);
    }

    @Transactional
    public CustomizationDto create(CustomizationRequest req, Locale locale) {
        Validated v = validate(req.garmentTypeId(), req.colorId(), req.sizeId(), req.mannequin(), req.placements());
        String front = media.upload(decodePreview(req.previewFront()), MediaService.Folder.PREVIEWS).url();
        String back = media.upload(decodePreview(req.previewBack()), MediaService.Folder.PREVIEWS).url();
        Long userId = CurrentUser.idOrNull();
        Customization c = new Customization(req.garmentTypeId(), req.colorId(), req.sizeId(), req.mannequin(),
                userId, v.quote().total(), front, back, req.save(), req.save() ? newShareToken() : null);
        for (int i = 0; i < v.lines().size(); i++) {
            Line line = v.lines().get(i);
            PlacementDto p = v.placements().get(i);
            c.addPlacement(line.design(), line.zone(), p.scale(), p.offsetX(), p.offsetY(), p.rotation());
        }
        customizations.saveAndFlush(c); // flush : created_at renseigné pour la réponse
        return toDto(c, v.garmentType(), locale);
    }

    @Transactional(readOnly = true)
    public CustomizationDto byShareToken(String token, Locale locale) {
        Customization c = customizations.findByShareToken(token)
                .orElseThrow(() -> ApiException.notFound("studio.customization-not-found", "Creation not found."));
        return toDto(c, garmentTypes.find(c.getGarmentTypeId()).orElseThrow(), locale);
    }

    @Transactional(readOnly = true)
    public List<CustomizationDto> mine(Long userId, Locale locale) {
        return customizations.findAllByUserIdAndSavedTrueOrderByCreatedAtDesc(userId).stream()
                .map(c -> toDto(c, garmentTypes.find(c.getGarmentTypeId()).orElseThrow(), locale))
                .toList();
    }

    /** RG-03 : type personnalisable, couleur et taille proposées, designs actifs, zones compatibles, design dans la zone. */
    Validated validate(Long garmentTypeId, Long colorId, Long sizeId, Gender mannequin, List<PlacementDto> placements) {
        GarmentTypeInfo g = garmentTypes.find(garmentTypeId)
                .filter(t -> t.active() && t.customizable())
                .orElseThrow(() -> invalid("studio.garment-type-not-found", "Garment type not available in the studio."));
        if (!g.offersColor(colorId)) {
            throw invalid("studio.color-not-available", "This colour is not available for this garment.");
        }
        if (sizeId != null && !g.offersSize(sizeId)) {
            throw invalid("studio.size-not-available", "This size is not available for this garment.");
        }
        Map<String, PrintZone> zonesByCode = zones.findAllByGarmentTypeIdAndActiveTrueOrderByPositionAscIdAsc(g.id())
                .stream().collect(Collectors.toMap(PrintZone::getCode, Function.identity()));
        Map<Long, Design> designsById = designs.findAllById(placements.stream().map(PlacementDto::designId).toList())
                .stream().collect(Collectors.toMap(Design::getId, Function.identity()));

        Set<String> usedZones = new HashSet<>();
        List<Line> lines = new ArrayList<>();
        for (PlacementDto p : placements) {
            PrintZone zone = zonesByCode.get(p.zoneCode());
            if (zone == null) {
                throw invalid("studio.zone-not-available", "Zone " + p.zoneCode() + " does not exist for this garment.");
            }
            if (!usedZones.add(zone.getCode())) {
                throw invalid("studio.zone-already-used", "Only one design per zone (" + zone.getCode() + ").");
            }
            Design design = designsById.get(p.designId());
            if (design == null || !design.isActive()) {
                throw invalid("studio.design-not-available", "Design " + p.designId() + " is not available.");
            }
            if (!design.isCompatibleWith(zone)) {
                throw invalid("studio.design-zone-incompatible",
                        "Design " + LocalizedText.resolve(design.getName(), Locale.FRENCH) + " cannot be placed on " + zone.getCode() + ".");
            }
            double zoneAspect = zoneAspect(zone, g.id(), mannequin);
            if (!PlacementBounds.fitsInZone(design.aspectRatio(), zoneAspect, p.scale(), p.offsetX(), p.offsetY(), p.rotation())) {
                throw invalid("studio.placement-out-of-zone", "The design must stay inside zone " + zone.getCode() + ".");
            }
            lines.add(new Line(zone, design));
        }
        return new Validated(g, lines, placements, StudioPricing.quote(g.customBasePrice(), lines));
    }

    /** Rapport largeur / hauteur de la zone en pixels, d'après le mockup du mannequin choisi. */
    private double zoneAspect(PrintZone zone, Long garmentTypeId, Gender mannequin) {
        GarmentView view = zone.getView();
        MockupTemplate mockup = mockups.findByGarmentTypeIdAndMannequinAndView(garmentTypeId, mannequin, view)
                .orElseThrow(() -> invalid("studio.mockup-missing", "No " + mannequin + " " + view + " mockup for this garment."));
        return (zone.getWidth() * mockup.getWidthPx()) / (zone.getHeight() * mockup.getHeightPx());
    }

    static byte[] decodePreview(String dataUrl) {
        if (dataUrl == null || !dataUrl.startsWith(PNG_PREFIX)) {
            throw invalid("studio.invalid-preview", "Previews must be PNG data URLs.");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(dataUrl.substring(PNG_PREFIX.length()));
        } catch (IllegalArgumentException e) {
            throw invalid("studio.invalid-preview", "Preview is not valid base64.");
        }
        if (bytes.length > MAX_PREVIEW_BYTES) {
            throw invalid("studio.preview-too-large", "Preview exceeds 3 MB.");
        }
        return bytes;
    }

    /** Jeton de partage court et non devinable : « nc- » + 10 caractères (~57 bits). */
    static String newShareToken() {
        StringBuilder sb = new StringBuilder("nc-");
        for (int i = 0; i < 10; i++) {
            sb.append(TOKEN_ALPHABET.charAt(RANDOM.nextInt(TOKEN_ALPHABET.length())));
        }
        return sb.toString();
    }

    private QuoteDto toQuoteDto(Validated v) {
        List<QuoteLineDto> lines = new ArrayList<>();
        for (int i = 0; i < v.lines().size(); i++) {
            Line l = v.lines().get(i);
            lines.add(new QuoteLineDto(l.zone().getCode(), MoneyDto.from(v.quote().zoneExtras().get(i)),
                    l.design().getId(), MoneyDto.from(v.quote().designExtras().get(i))));
        }
        return new QuoteDto(MoneyDto.from(v.quote().base()), lines, MoneyDto.from(v.quote().total()));
    }

    /** Instantané d'une création pour la commande (RG-07) : prix calculé serveur à la création. */
    public record OrderSnapshot(java.util.UUID id, String garmentName, String colorName, String sizeLabel,
                                String previewUrl, com.notclassic.shared.domain.Money price, boolean orderable) {
    }

    @Transactional(readOnly = true)
    public java.util.Optional<OrderSnapshot> describeForOrder(java.util.UUID id, Locale locale) {
        return customizations.findById(id).flatMap(c -> garmentTypes.find(c.getGarmentTypeId()).map(g -> {
            CustomizationDto d = toDto(c, g, locale);
            return new OrderSnapshot(c.getId(), d.garmentTypeName(), d.colorName(), d.sizeLabel(), c.getPreviewFrontUrl(),
                    c.computedPrice(), c.getSizeId() != null && d.sizeLabel() != null);
        }));
    }

    /** Commande créée : la création est figée (RG-04) ; la modifier en créera une nouvelle. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public OrderSnapshot lockForOrder(java.util.UUID id, Locale locale) {
        OrderSnapshot snapshot = describeForOrder(id, locale)
                .orElseThrow(() -> ApiException.unprocessable("studio.customization-not-found", "Creation not found."));
        if (!snapshot.orderable()) {
            throw ApiException.unprocessable("studio.size-required", "A size must be chosen for this creation.");
        }
        customizations.findById(id).orElseThrow().lock();
        return snapshot;
    }

    private CustomizationDto toDto(Customization c, GarmentTypeInfo g, Locale locale) {
        String colorName = g.colors().stream().filter(col -> col.id().equals(c.getColorId())).findFirst()
                .map(col -> LocalizedText.resolve(col.name(), locale))
                .orElseGet(() -> garmentTypes.color(c.getColorId()).map(col -> LocalizedText.resolve(col.name(), locale)).orElse(null));
        String sizeLabel = c.getSizeId() == null ? null
                : garmentTypes.size(c.getSizeId()).map(GarmentTypeQueryService.SizeInfo::label).orElse(null);
        UUID id = c.getId();
        return new CustomizationDto(id, c.getShareToken(), g.id(), g.code(), LocalizedText.resolve(g.name(), locale),
                c.getColorId(), colorName, c.getSizeId(), sizeLabel, c.getMannequin().name(),
                c.getPlacements().stream().map(mapper::toDto).toList(),
                c.getPreviewFrontUrl(), c.getPreviewBackUrl(), MoneyDto.from(c.computedPrice()), c.isSaved(),
                c.isLocked(), c.getCreatedAt());
    }

    private static ApiException invalid(String code, String message) {
        return ApiException.unprocessable(code, message);
    }
}
