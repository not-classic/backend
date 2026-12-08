package com.notclassic.content.api;

import com.notclassic.content.api.dto.ContentDtos.SettingUpdateRequest;
import com.notclassic.content.application.SettingsService;
import com.notclassic.content.application.SettingsService.Setting;
import com.notclassic.shared.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Paramètres du site, dont le lien WhatsApp NOT CLASSIC MINDSET (EF-42). */
@Tag(name = "Admin — Settings")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@RestController
@RequestMapping("/api/v1/admin/settings")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminSettingsController {

    private final SettingsService settings;

    @GetMapping
    public List<Setting> list() {
        return settings.list();
    }

    @GetMapping("/{key}")
    public Setting get(@PathVariable String key) {
        return settings.getSetting(key);
    }

    @Operation(summary = "Update an existing setting (validated per key family)")
    @PutMapping("/{key}")
    public Setting update(@PathVariable String key, @Valid @RequestBody SettingUpdateRequest request) {
        return settings.update(key, request.value());
    }
}
