package com.notclassic.catalog.api;

import com.notclassic.catalog.api.dto.AdminCatalogDtos.CategoryRequest;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.CategoryResponse;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.CollectionRequest;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.CollectionResponse;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.GarmentTypeRequest;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.GarmentTypeResponse;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.ReferenceData;
import com.notclassic.catalog.application.CatalogStructureAdminService;
import com.notclassic.shared.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Admin — Categories & collections")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminCatalogController {

    private final CatalogStructureAdminService service;

    @Operation(summary = "Categories, colors, sizes, garment types and collections for admin forms")
    @GetMapping("/catalog/reference-data")
    public ReferenceData referenceData() {
        return service.referenceData();
    }

    @GetMapping("/garment-types")
    public List<GarmentTypeResponse> garmentTypes() {
        return service.listGarmentTypes();
    }

    @PostMapping("/garment-types")
    @ResponseStatus(HttpStatus.CREATED)
    public GarmentTypeResponse createGarmentType(@Valid @RequestBody GarmentTypeRequest request) {
        return service.createGarmentType(request);
    }

    @PutMapping("/garment-types/{id}")
    public GarmentTypeResponse updateGarmentType(@PathVariable Long id, @Valid @RequestBody GarmentTypeRequest request) {
        return service.updateGarmentType(id, request);
    }

    @DeleteMapping("/garment-types/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteGarmentType(@PathVariable Long id) {
        service.deleteGarmentType(id);
    }

    @GetMapping("/categories")
    public List<CategoryResponse> categories() {
        return service.listCategories();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponse createCategory(@Valid @RequestBody CategoryRequest request) {
        return service.createCategory(request);
    }

    @PutMapping("/categories/{id}")
    public CategoryResponse updateCategory(@PathVariable Long id, @Valid @RequestBody CategoryRequest request) {
        return service.updateCategory(id, request);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable Long id) {
        service.deleteCategory(id);
    }

    @GetMapping("/collections")
    public List<CollectionResponse> collections() {
        return service.listCollections();
    }

    @GetMapping("/collections/{id}")
    public CollectionResponse collection(@PathVariable Long id) {
        return service.getCollection(id);
    }

    @PostMapping("/collections")
    @ResponseStatus(HttpStatus.CREATED)
    public CollectionResponse createCollection(@Valid @RequestBody CollectionRequest request) {
        return service.createCollection(request);
    }

    @PutMapping("/collections/{id}")
    public CollectionResponse updateCollection(@PathVariable Long id, @Valid @RequestBody CollectionRequest request) {
        return service.updateCollection(id, request);
    }

    @DeleteMapping("/collections/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCollection(@PathVariable Long id) {
        service.deleteCollection(id);
    }
}
