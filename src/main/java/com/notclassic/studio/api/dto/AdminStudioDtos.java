package com.notclassic.studio.api.dto;

import com.notclassic.shared.api.LocalizedTextRequired;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.studio.domain.DesignStatus;
import com.notclassic.studio.domain.GarmentView;
import com.notclassic.studio.domain.Gender;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** DTO du back-office Studio : zones, mockups, designs (EF-37). */
public final class AdminStudioDtos {

    private AdminStudioDtos() {
    }

    public record ZoneRequest(
            @NotNull Long garmentTypeId,
            @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,39}$") String code,
            @NotNull @LocalizedTextRequired(maxLength = 80) Map<String, String> name,
            @NotNull GarmentView view,
            @NotNull @DecimalMin("0.0") @DecimalMax("1.0") Double x,
            @NotNull @DecimalMin("0.0") @DecimalMax("1.0") Double y,
            @NotNull @DecimalMin(value = "0.0", inclusive = false) @DecimalMax("1.0") Double width,
            @NotNull @DecimalMin(value = "0.0", inclusive = false) @DecimalMax("1.0") Double height,
            @NotNull @PositiveOrZero Long extraPrice,
            @Min(0) Integer position,
            Boolean active
    ) {
    }

    public record ZoneResponse(Long id, Long garmentTypeId, String code, Map<String, String> name, String view,
                               double x, double y, double width, double height, MoneyDto extraPrice, int position,
                               boolean active) {
    }

    public record MockupRequest(
            @NotNull Long garmentTypeId,
            @NotNull Gender mannequin,
            @NotNull GarmentView view,
            @NotBlank @Size(max = 2048) String baseLayerUrl,
            @Size(max = 2048) String shadowLayerUrl,
            @Size(max = 2048) String maskUrl,
            @NotNull @Min(1) @Max(8000) Integer widthPx,
            @NotNull @Min(1) @Max(8000) Integer heightPx
    ) {
    }

    public record MockupResponse(Long id, Long garmentTypeId, String mannequin, String view, String baseLayerUrl,
                                 String shadowLayerUrl, String maskUrl, int widthPx, int heightPx) {
    }

    public record GarmentModelRequest(
            @NotBlank @Size(max = 2048) String modelUrl,
            @Size(max = 80) String fabricMaterial,
            @NotNull Map<String, Object> decal,
            @DecimalMin(value = "0.1") @DecimalMax("50") Double cameraDistance
    ) {
    }

    public record GarmentModelResponse(Long garmentTypeId, String modelUrl, String fabricMaterial,
                                       Map<String, Object> decal, double cameraDistance) {
    }

    public record DesignRequest(
            @NotNull @LocalizedTextRequired(maxLength = 120) Map<String, String> name,
            @NotBlank @Size(max = 2048) String fileUrl,
            @Size(max = 2048) String thumbnailUrl,
            @Size(max = 20) List<@Pattern(regexp = "^[a-z0-9-]{1,30}$") String> tags,
            boolean premium,
            @PositiveOrZero Long extraPrice,
            @NotNull DesignStatus status,
            @Min(1) Integer widthPx,
            @Min(1) Integer heightPx,
            List<Long> zoneIds
    ) {
    }

    public record DesignResponse(Long id, Map<String, String> name, String fileUrl, String thumbnailUrl, List<String> tags,
                                 boolean premium, MoneyDto extraPrice, String status, Integer widthPx,
                                 Integer heightPx, List<Long> zoneIds, Instant updatedAt) {
    }
}
