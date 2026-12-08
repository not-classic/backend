package com.notclassic.content.application;

import com.notclassic.catalog.application.CatalogQueryService;
import com.notclassic.content.api.ContentMapper;
import com.notclassic.content.api.dto.ContentDtos.HeroDto;
import com.notclassic.content.api.dto.ContentDtos.HomeDto;
import com.notclassic.content.api.dto.ContentDtos.MindsetDto;
import com.notclassic.content.api.dto.ContentDtos.PhilosophyDto;
import com.notclassic.content.infrastructure.MindsetBlockRepository;
import com.notclassic.content.infrastructure.TestimonialRepository;
import com.notclassic.shared.domain.LocalizedText;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/** Contenus éditoriaux : HOME agrégée et page OUR MINDSET. Le catalogue est lu via son service public. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HomeService {

    private static final int HOME_COLLECTIONS = 3;
    private static final int HOME_PRODUCTS = 8;

    private final SettingsService settings;
    private final CatalogQueryService catalog;
    private final MindsetBlockRepository mindsetBlocks;
    private final TestimonialRepository testimonials;
    private final ContentMapper mapper;

    public HomeDto home(Locale locale) {
        HeroDto hero = new HeroDto(
                settings.find("home.hero.type").orElse("IMAGE"),
                settings.find("home.hero.media_url").orElse(null),
                settings.find("home.hero.poster_url").filter(s -> !s.isBlank()).orElse(null));
        PhilosophyDto philosophy = new PhilosophyDto(
                LocalizedText.resolve(settings.getLocalized("home.philosophy.title"), locale),
                LocalizedText.resolve(settings.getLocalized("home.philosophy.body"), locale));
        return new HomeDto(hero,
                catalog.collections(locale, HOME_COLLECTIONS),
                catalog.exclusiveProducts(HOME_PRODUCTS, locale),
                catalog.latestProducts(HOME_PRODUCTS, locale),
                philosophy);
    }

    public MindsetDto mindset(Locale locale) {
        return new MindsetDto(
                mindsetBlocks.findAllByActiveTrueOrderByPositionAscIdAsc().stream()
                        .map(b -> mapper.toDto(b, locale)).toList(),
                testimonials.findAllByApprovedTrueOrderByPositionAscIdAsc().stream()
                        .map(t -> mapper.toDto(t, locale)).toList());
    }
}
