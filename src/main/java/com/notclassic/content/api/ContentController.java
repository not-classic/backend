package com.notclassic.content.api;

import com.notclassic.content.api.dto.ContentDtos.HomeDto;
import com.notclassic.content.api.dto.ContentDtos.MindsetDto;
import com.notclassic.content.application.HomeService;
import com.notclassic.content.application.SettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "Content")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ContentController {

    private final HomeService home;
    private final SettingsService settings;

    @Operation(summary = "Aggregated home page content")
    @GetMapping("/home")
    public HomeDto home() {
        return home.home(LocaleContextHolder.getLocale());
    }

    @Operation(summary = "OUR MINDSET page blocks and testimonials")
    @GetMapping("/content/mindset")
    public MindsetDto mindset() {
        return home.mindset(LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Public site settings (flags and links the storefront needs)")
    @GetMapping("/content/settings")
    public Map<String, String> publicSettings() {
        return settings.publicSettings();
    }
}
