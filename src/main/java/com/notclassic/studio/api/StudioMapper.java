package com.notclassic.studio.api;

import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shared.domain.LocalizedText;
import com.notclassic.shared.domain.Money;
import com.notclassic.studio.api.dto.AdminStudioDtos.DesignResponse;
import com.notclassic.studio.api.dto.AdminStudioDtos.MockupResponse;
import com.notclassic.studio.api.dto.AdminStudioDtos.ZoneResponse;
import com.notclassic.studio.api.dto.StudioDtos.DesignDto;
import com.notclassic.studio.api.dto.StudioDtos.MockupDto;
import com.notclassic.studio.api.dto.StudioDtos.PlacementDto;
import com.notclassic.studio.api.dto.StudioDtos.ZoneDto;
import com.notclassic.studio.domain.Design;
import com.notclassic.studio.domain.DesignPlacement;
import com.notclassic.studio.domain.MockupTemplate;
import com.notclassic.studio.domain.PrintZone;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.Locale;
import java.util.Map;

@Mapper
public interface StudioMapper {

    MockupDto toDto(MockupTemplate mockup);

    @Mapping(target = "extraPrice", expression = "java(money(zone.extraPrice()))")
    ZoneDto toDto(PrintZone zone, @Context Locale locale);

    @Mapping(target = "tags", expression = "java(java.util.List.of(design.getTags()))")
    @Mapping(target = "extraPrice", expression = "java(money(design.surcharge()))")
    @Mapping(target = "zoneIds", expression = "java(design.getZones().stream().map(z -> z.getId()).sorted().toList())")
    DesignDto toDto(Design design, @Context Locale locale);

    @Mapping(target = "designId", source = "design.id")
    @Mapping(target = "zoneCode", source = "zone.code")
    PlacementDto toDto(DesignPlacement placement);

    @Mapping(target = "extraPrice", expression = "java(money(zone.extraPrice()))")
    ZoneResponse toResponse(PrintZone zone);

    MockupResponse toResponse(MockupTemplate mockup);

    @Mapping(target = "tags", expression = "java(java.util.List.of(design.getTags()))")
    @Mapping(target = "extraPrice", expression = "java(money(design.extraPriceAsMoney()))")
    @Mapping(target = "zoneIds", expression = "java(design.getZones().stream().map(z -> z.getId()).sorted().toList())")
    DesignResponse toResponse(Design design);

    default String localize(Map<String, String> values, @Context Locale locale) {
        return LocalizedText.resolve(values, locale);
    }

    default MoneyDto money(Money money) {
        return MoneyDto.from(money);
    }
}
