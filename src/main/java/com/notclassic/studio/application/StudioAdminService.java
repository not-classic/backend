package com.notclassic.studio.application;

import com.notclassic.catalog.application.GarmentTypeQueryService;
import com.notclassic.shared.api.ApiException;
import com.notclassic.studio.api.StudioMapper;
import com.notclassic.studio.api.dto.AdminStudioDtos.DesignRequest;
import com.notclassic.studio.api.dto.AdminStudioDtos.DesignResponse;
import com.notclassic.studio.api.dto.AdminStudioDtos.GarmentModelRequest;
import com.notclassic.studio.api.dto.AdminStudioDtos.GarmentModelResponse;
import com.notclassic.studio.api.dto.AdminStudioDtos.MockupRequest;
import com.notclassic.studio.api.dto.AdminStudioDtos.MockupResponse;
import com.notclassic.studio.api.dto.AdminStudioDtos.ZoneRequest;
import com.notclassic.studio.api.dto.AdminStudioDtos.ZoneResponse;
import com.notclassic.studio.domain.Design;
import com.notclassic.studio.domain.DesignStatus;
import com.notclassic.studio.domain.GarmentModel;
import com.notclassic.studio.domain.MockupTemplate;
import com.notclassic.studio.domain.PrintZone;
import com.notclassic.studio.infrastructure.DesignRepository;
import com.notclassic.studio.infrastructure.GarmentModelRepository;
import com.notclassic.studio.infrastructure.MockupTemplateRepository;
import com.notclassic.studio.infrastructure.PrintZoneRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** Back-office du Custom Studio : zones d'impression, mockups, designs (EF-37). */
@Service
@RequiredArgsConstructor
@Transactional
public class StudioAdminService {

    private final PrintZoneRepository zones;
    private final MockupTemplateRepository mockups;
    private final DesignRepository designs;
    private final GarmentModelRepository models;
    private final GarmentTypeQueryService garmentTypes;
    private final StudioMapper mapper;

    // ---------- Zones ----------

    @Transactional(readOnly = true)
    public List<ZoneResponse> listZones(Long garmentTypeId) {
        return zones.findAllByGarmentTypeIdOrderByPositionAscIdAsc(garmentTypeId).stream().map(mapper::toResponse).toList();
    }

    public ZoneResponse createZone(ZoneRequest req) {
        requireGarmentType(req.garmentTypeId());
        if (zones.existsByGarmentTypeIdAndCode(req.garmentTypeId(), req.code())) {
            throw ApiException.conflict("studio.zone-code-taken", "This garment type already has a zone " + req.code() + ".");
        }
        PrintZone zone = new PrintZone();
        applyZone(zone, req);
        return mapper.toResponse(zones.save(zone));
    }

    public ZoneResponse updateZone(Long id, ZoneRequest req) {
        PrintZone zone = zones.findById(id).orElseThrow(() -> notFound("zone"));
        if (zones.existsByGarmentTypeIdAndCodeAndIdNot(req.garmentTypeId(), req.code(), id)) {
            throw ApiException.conflict("studio.zone-code-taken", "This garment type already has a zone " + req.code() + ".");
        }
        if (!zone.getGarmentTypeId().equals(req.garmentTypeId())) {
            throw ApiException.unprocessable("studio.zone-garment-immutable", "A zone cannot move to another garment type.");
        }
        applyZone(zone, req);
        return mapper.toResponse(zone);
    }

    /**
     * Refusée (409) si une création l'utilise : la désactiver plutôt.
     * Les compatibilités design_zone sont supprimées par la base (ON DELETE CASCADE).
     */
    public void deleteZone(Long id) {
        PrintZone zone = zones.findById(id).orElseThrow(() -> notFound("zone"));
        zones.delete(zone);
        zones.flush();
    }

    private static void applyZone(PrintZone zone, ZoneRequest req) {
        if (!PrintZone.isValidRect(req.x(), req.y(), req.width(), req.height())) {
            throw ApiException.unprocessable("studio.zone-out-of-mockup", "The zone must stay inside the mockup (x + width ≤ 1, y + height ≤ 1).");
        }
        zone.setGarmentTypeId(req.garmentTypeId());
        zone.setCode(req.code());
        zone.setName(req.name());
        zone.setView(req.view());
        zone.setX(req.x());
        zone.setY(req.y());
        zone.setWidth(req.width());
        zone.setHeight(req.height());
        zone.setExtraPriceMinor(req.extraPrice());
        zone.setPosition(req.position() == null ? 0 : req.position());
        zone.setActive(req.active() == null || req.active());
    }

    // ---------- Mockups ----------

    @Transactional(readOnly = true)
    public List<MockupResponse> listMockups(Long garmentTypeId) {
        return mockups.findAllByGarmentTypeIdOrderByMannequinAscViewAsc(garmentTypeId).stream().map(mapper::toResponse).toList();
    }

    public MockupResponse createMockup(MockupRequest req) {
        requireGarmentType(req.garmentTypeId());
        if (mockups.existsByGarmentTypeIdAndMannequinAndView(req.garmentTypeId(), req.mannequin(), req.view())) {
            throw ApiException.conflict("studio.mockup-exists", "A mockup already exists for this mannequin and view.");
        }
        MockupTemplate mockup = new MockupTemplate();
        mockup.setGarmentTypeId(req.garmentTypeId());
        mockup.setMannequin(req.mannequin());
        mockup.setView(req.view());
        applyMockup(mockup, req);
        return mapper.toResponse(mockups.save(mockup));
    }

    /** Le couple mannequin / vue est fixe ; seuls les calques et dimensions changent. */
    public MockupResponse updateMockup(Long id, MockupRequest req) {
        MockupTemplate mockup = mockups.findById(id).orElseThrow(() -> notFound("mockup"));
        applyMockup(mockup, req);
        return mapper.toResponse(mockup);
    }

    public void deleteMockup(Long id) {
        mockups.delete(mockups.findById(id).orElseThrow(() -> notFound("mockup")));
    }

    private static void applyMockup(MockupTemplate mockup, MockupRequest req) {
        mockup.setBaseLayerUrl(req.baseLayerUrl());
        mockup.setShadowLayerUrl(blankToNull(req.shadowLayerUrl()));
        mockup.setMaskUrl(blankToNull(req.maskUrl()));
        mockup.setWidthPx(req.widthPx());
        mockup.setHeightPx(req.heightPx());
    }

    // ---------- Modèle 3D ----------

    @Transactional(readOnly = true)
    public java.util.Optional<GarmentModelResponse> getModel(Long garmentTypeId) {
        return models.findByGarmentTypeId(garmentTypeId).map(StudioAdminService::toResponse);
    }

    public GarmentModelResponse putModel(Long garmentTypeId, GarmentModelRequest req) {
        requireGarmentType(garmentTypeId);
        validateDecal(req.decal());
        GarmentModel model = models.findByGarmentTypeId(garmentTypeId).orElseGet(GarmentModel::new);
        model.setGarmentTypeId(garmentTypeId);
        model.setModelUrl(req.modelUrl());
        model.setFabricMaterial(blankToNull(req.fabricMaterial()));
        model.setDecal(req.decal());
        model.setCameraDistance(req.cameraDistance() == null ? 3 : req.cameraDistance());
        return toResponse(models.save(model));
    }

    public void deleteModel(Long garmentTypeId) {
        models.findByGarmentTypeId(garmentTypeId).ifPresent(models::delete);
    }

    /** decal = {"front":{"position":[x,y,z],"scale":[w,h,d]},"back":{...}} : 3 nombres par vecteur. */
    static void validateDecal(java.util.Map<String, Object> decal) {
        for (String side : List.of("front", "back")) {
            if (!(decal.get(side) instanceof java.util.Map<?, ?> m)
                    || !isVector(m.get("position")) || !isVector(m.get("scale"))) {
                throw ApiException.unprocessable("studio.invalid-decal",
                        "decal." + side + " needs position and scale as [x, y, z] numbers.");
            }
        }
    }

    private static boolean isVector(Object value) {
        return value instanceof List<?> list && list.size() == 3 && list.stream().allMatch(v -> v instanceof Number);
    }

    private static GarmentModelResponse toResponse(GarmentModel m) {
        return new GarmentModelResponse(m.getGarmentTypeId(), m.getModelUrl(), m.getFabricMaterial(), m.getDecal(), m.getCameraDistance());
    }

    // ---------- Designs ----------

    @Transactional(readOnly = true)
    public List<DesignResponse> listDesigns() {
        return designs.findAllByOrderByUpdatedAtDesc().stream().map(mapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public DesignResponse getDesign(Long id) {
        return mapper.toResponse(designs.findById(id).orElseThrow(() -> notFound("design")));
    }

    public DesignResponse createDesign(DesignRequest req) {
        Design design = new Design();
        applyDesign(design, req);
        return mapper.toResponse(designs.save(design));
    }

    public DesignResponse updateDesign(Long id, DesignRequest req) {
        Design design = designs.findById(id).orElseThrow(() -> notFound("design"));
        applyDesign(design, req);
        return mapper.toResponse(design);
    }

    /** Un design déjà utilisé dans une création ne se supprime pas : il s'archive (409 sinon). */
    public void deleteDesign(Long id) {
        Design design = designs.findById(id).orElseThrow(() -> notFound("design"));
        if (designs.isUsed(id)) {
            throw ApiException.conflict("studio.design-in-use", "This design is used by creations: archive it instead.");
        }
        designs.delete(design);
    }

    private void applyDesign(Design design, DesignRequest req) {
        if (req.status() == DesignStatus.ACTIVE && (req.zoneIds() == null || req.zoneIds().isEmpty())) {
            throw ApiException.unprocessable("studio.design-without-zone", "An active design needs at least one compatible zone.");
        }
        design.setName(req.name().trim());
        design.setFileUrl(req.fileUrl());
        design.setThumbnailUrl(req.thumbnailUrl() == null || req.thumbnailUrl().isBlank() ? req.fileUrl() : req.thumbnailUrl());
        design.setTags(req.tags() == null ? new String[0]
                : req.tags().stream().map(t -> t.toLowerCase(Locale.ROOT)).distinct().toArray(String[]::new));
        design.setPremium(req.premium());
        design.setExtraPriceMinor(req.extraPrice() == null ? 0 : req.extraPrice());
        design.setStatus(req.status());
        design.setWidthPx(req.widthPx());
        design.setHeightPx(req.heightPx());
        if (req.zoneIds() != null) {
            List<PrintZone> found = zones.findAllById(req.zoneIds());
            if (found.size() != new HashSet<>(req.zoneIds()).size()) {
                throw ApiException.unprocessable("studio.zone-not-found", "Unknown zone.");
            }
            design.getZones().clear();
            design.getZones().addAll(found);
        }
    }

    private void requireGarmentType(Long id) {
        if (garmentTypes.find(id).isEmpty()) {
            throw ApiException.unprocessable("studio.garment-type-not-found", "Unknown garment type.");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static ApiException notFound(String what) {
        return ApiException.notFound("studio." + what + "-not-found", "Studio " + what + " not found.");
    }
}
