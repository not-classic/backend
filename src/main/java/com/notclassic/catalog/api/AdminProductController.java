package com.notclassic.catalog.api;

import com.notclassic.catalog.api.dto.AdminCatalogDtos.MediaRequest;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.ProductRequest;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.ProductResponse;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.ProductSummary;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.StatusRequest;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.VariantRequest;
import com.notclassic.catalog.application.ProductAdminService;
import com.notclassic.catalog.domain.ProductStatus;
import com.notclassic.shared.api.PageResponse;
import com.notclassic.shared.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin — Products")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Validated
@RestController
@RequestMapping("/api/v1/admin/products")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminProductController {

    private final ProductAdminService service;

    @GetMapping
    public PageResponse<ProductSummary> list(@RequestParam(required = false) ProductStatus status,
                                             @RequestParam(required = false) String q,
                                             @RequestParam(defaultValue = "0") @Min(0) int page,
                                             @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, q, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt")));
    }

    @GetMapping("/{id}")
    public ProductResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponse create(@Valid @RequestBody ProductRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public ProductResponse update(@PathVariable Long id, @Valid @RequestBody ProductRequest request) {
        return service.update(id, request);
    }

    @PatchMapping("/{id}/status")
    public ProductResponse changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return service.changeStatus(id, request.status());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    @PostMapping("/{id}/variants")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponse addVariant(@PathVariable Long id, @Valid @RequestBody VariantRequest request) {
        return service.addVariant(id, request);
    }

    @PutMapping("/{id}/variants/{variantId}")
    public ProductResponse updateVariant(@PathVariable Long id, @PathVariable Long variantId,
                                         @Valid @RequestBody VariantRequest request) {
        return service.updateVariant(id, variantId, request);
    }

    @DeleteMapping("/{id}/variants/{variantId}")
    public ProductResponse deleteVariant(@PathVariable Long id, @PathVariable Long variantId) {
        return service.deleteVariant(id, variantId);
    }

    @PostMapping("/{id}/media")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponse addMedia(@PathVariable Long id, @Valid @RequestBody MediaRequest request) {
        return service.addMedia(id, request);
    }

    @PutMapping("/{id}/media/{mediaId}")
    public ProductResponse updateMedia(@PathVariable Long id, @PathVariable Long mediaId,
                                       @Valid @RequestBody MediaRequest request) {
        return service.updateMedia(id, mediaId, request);
    }

    @DeleteMapping("/{id}/media/{mediaId}")
    public ProductResponse deleteMedia(@PathVariable Long id, @PathVariable Long mediaId) {
        return service.deleteMedia(id, mediaId);
    }
}
