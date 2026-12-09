package com.notclassic.studio.api.dto;

import com.notclassic.shared.api.MoneyDto;
import com.notclassic.studio.domain.Gender;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** DTO publics du Custom Studio (textes résolus dans la langue de la requête). */
public final class StudioDtos {

    /** Aperçu PNG exporté par le canvas (data URL) ; ~3 Mo décodés au maximum, contrôlé à nouveau côté service. */
    public static final String PNG_DATA_URL = "^data:image/png;base64,[A-Za-z0-9+/=]+$";

    private StudioDtos() {
    }

    public record ColorDto(Long id, String code, String name, String hex) {
    }

    public record SizeDto(Long id, String label) {
    }

    public record MockupDto(String mannequin, String view, String baseLayerUrl, String shadowLayerUrl, String maskUrl,
                            int widthPx, int heightPx) {
    }

    public record ZoneDto(Long id, String code, String name, String view, double x, double y, double width,
                          double height, MoneyDto extraPrice) {
    }

    public record GarmentTypeSummaryDto(Long id, String code, String name, MoneyDto basePrice, MockupDto preview,
                                        String previewColorHex) {
    }

    public record SizeGuideDto(Map<String, Object> measurements, String note) {
    }

    /** Modèle 3D importé (absent = modèle procédural de démonstration côté navigateur). */
    public record Model3dDto(String modelUrl, String fabricMaterial, Map<String, Object> decal, double cameraDistance) {
    }

    /** Tout ce qu'il faut au canvas pour un type de vêtement (EF-14 à EF-22, vue 3D EF-26). */
    public record StudioConfigDto(Long id, String code, String name, MoneyDto basePrice, List<ColorDto> colors,
                                  List<SizeDto> sizes, List<MockupDto> mockups, List<ZoneDto> zones,
                                  SizeGuideDto sizeGuide, Model3dDto model3d) {
    }

    public record DesignDto(Long id, String name, String fileUrl, String thumbnailUrl, List<String> tags,
                            boolean premium, MoneyDto extraPrice, Integer widthPx, Integer heightPx,
                            List<Long> zoneIds) {
    }

    public record PlacementDto(
            @NotNull Long designId,
            @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,39}$") String zoneCode,
            @NotNull @DecimalMin(value = "0.05") @DecimalMax("1.0") Double scale,
            @NotNull @DecimalMin("-0.5") @DecimalMax("0.5") Double offsetX,
            @NotNull @DecimalMin("-0.5") @DecimalMax("0.5") Double offsetY,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double rotation
    ) {
    }

    public record QuoteRequest(
            @NotNull Long garmentTypeId,
            @NotNull Long colorId,
            @NotNull Gender mannequin,
            @NotEmpty @Size(max = 6) List<@Valid @NotNull PlacementDto> placements
    ) {
    }

    public record QuoteLineDto(String zoneCode, MoneyDto zoneExtra, Long designId, MoneyDto designExtra) {
    }

    public record QuoteDto(MoneyDto base, List<QuoteLineDto> lines, MoneyDto total) {
    }

    public record CustomizationRequest(
            @NotNull Long garmentTypeId,
            @NotNull Long colorId,
            Long sizeId,
            @NotNull Gender mannequin,
            @NotEmpty @Size(max = 6) List<@Valid @NotNull PlacementDto> placements,
            @NotNull @Size(max = 4_200_000) @Pattern(regexp = PNG_DATA_URL) String previewFront,
            @NotNull @Size(max = 4_200_000) @Pattern(regexp = PNG_DATA_URL) String previewBack,
            boolean save
    ) {
    }

    public record CustomizationDto(UUID id, String shareToken, Long garmentTypeId, String garmentTypeCode,
                                   String garmentTypeName, Long colorId, String colorName, Long sizeId,
                                   String sizeLabel, String mannequin, List<PlacementDto> placements,
                                   String previewFrontUrl, String previewBackUrl, MoneyDto price, boolean saved,
                                   boolean locked, Instant createdAt) {
    }
}
