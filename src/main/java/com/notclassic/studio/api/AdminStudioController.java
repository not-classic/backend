package com.notclassic.studio.api;

import com.notclassic.shared.config.OpenApiConfig;
import com.notclassic.studio.api.dto.AdminStudioDtos.DesignRequest;
import com.notclassic.studio.api.dto.AdminStudioDtos.DesignResponse;
import com.notclassic.studio.api.dto.AdminStudioDtos.GarmentModelRequest;
import com.notclassic.studio.api.dto.AdminStudioDtos.GarmentModelResponse;
import com.notclassic.studio.api.dto.AdminStudioDtos.MockupRequest;
import com.notclassic.studio.api.dto.AdminStudioDtos.MockupResponse;
import com.notclassic.studio.api.dto.AdminStudioDtos.ZoneRequest;
import com.notclassic.studio.api.dto.AdminStudioDtos.ZoneResponse;
import com.notclassic.studio.application.StudioAdminService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Admin — Studio")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminStudioController {

    private final StudioAdminService service;

    @GetMapping("/print-zones")
    public List<ZoneResponse> zones(@RequestParam Long garmentTypeId) {
        return service.listZones(garmentTypeId);
    }

    @PostMapping("/print-zones")
    @ResponseStatus(HttpStatus.CREATED)
    public ZoneResponse createZone(@Valid @RequestBody ZoneRequest request) {
        return service.createZone(request);
    }

    @PutMapping("/print-zones/{id}")
    public ZoneResponse updateZone(@PathVariable Long id, @Valid @RequestBody ZoneRequest request) {
        return service.updateZone(id, request);
    }

    @DeleteMapping("/print-zones/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteZone(@PathVariable Long id) {
        service.deleteZone(id);
    }

    @GetMapping("/mockups")
    public List<MockupResponse> mockups(@RequestParam Long garmentTypeId) {
        return service.listMockups(garmentTypeId);
    }

    @PostMapping("/mockups")
    @ResponseStatus(HttpStatus.CREATED)
    public MockupResponse createMockup(@Valid @RequestBody MockupRequest request) {
        return service.createMockup(request);
    }

    @PutMapping("/mockups/{id}")
    public MockupResponse updateMockup(@PathVariable Long id, @Valid @RequestBody MockupRequest request) {
        return service.updateMockup(id, request);
    }

    @DeleteMapping("/mockups/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMockup(@PathVariable Long id) {
        service.deleteMockup(id);
    }

    @GetMapping("/garment-models/{garmentTypeId}")
    public org.springframework.http.ResponseEntity<GarmentModelResponse> model(@PathVariable Long garmentTypeId) {
        return service.getModel(garmentTypeId).map(org.springframework.http.ResponseEntity::ok)
                .orElse(org.springframework.http.ResponseEntity.noContent().build());
    }

    @PutMapping("/garment-models/{garmentTypeId}")
    public GarmentModelResponse putModel(@PathVariable Long garmentTypeId, @Valid @RequestBody GarmentModelRequest request) {
        return service.putModel(garmentTypeId, request);
    }

    @DeleteMapping("/garment-models/{garmentTypeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteModel(@PathVariable Long garmentTypeId) {
        service.deleteModel(garmentTypeId);
    }

    @GetMapping("/designs")
    public List<DesignResponse> designs() {
        return service.listDesigns();
    }

    @GetMapping("/designs/{id}")
    public DesignResponse design(@PathVariable Long id) {
        return service.getDesign(id);
    }

    @PostMapping("/designs")
    @ResponseStatus(HttpStatus.CREATED)
    public DesignResponse createDesign(@Valid @RequestBody DesignRequest request) {
        return service.createDesign(request);
    }

    @PutMapping("/designs/{id}")
    public DesignResponse updateDesign(@PathVariable Long id, @Valid @RequestBody DesignRequest request) {
        return service.updateDesign(id, request);
    }

    @DeleteMapping("/designs/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDesign(@PathVariable Long id) {
        service.deleteDesign(id);
    }
}
