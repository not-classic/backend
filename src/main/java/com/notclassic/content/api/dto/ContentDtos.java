package com.notclassic.content.api.dto;

import com.notclassic.catalog.api.dto.CatalogDtos.CollectionDto;
import com.notclassic.catalog.api.dto.CatalogDtos.ProductCardDto;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class ContentDtos {

    private ContentDtos() {
    }

    public record HeroDto(String type, String mediaUrl, String posterUrl) {
    }

    public record PhilosophyDto(String title, String body) {
    }

    /** Contenu agrégé de la HOME (EF-01, EF-04) en un seul appel. */
    public record HomeDto(HeroDto hero, List<CollectionDto> collections, List<ProductCardDto> exclusives,
                          List<ProductCardDto> latest, PhilosophyDto philosophy) {
    }

    public record MindsetBlockDto(Long id, String type, String title, String body, String mediaUrl,
                                  String attribution) {
    }

    public record TestimonialDto(Long id, String authorName, String authorCity, String quote, String photoUrl) {
    }

    public record MindsetDto(List<MindsetBlockDto> blocks, List<TestimonialDto> testimonials) {
    }

    public record SettingUpdateRequest(@NotNull @Size(max = 4000) String value) {
    }
}
