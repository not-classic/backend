package com.notclassic.content.api;

import com.notclassic.content.api.dto.ContentDtos.MindsetBlockDto;
import com.notclassic.content.api.dto.ContentDtos.TestimonialDto;
import com.notclassic.content.domain.MindsetBlock;
import com.notclassic.content.domain.Testimonial;
import com.notclassic.shared.domain.LocalizedText;
import org.mapstruct.Context;
import org.mapstruct.Mapper;

import java.util.Locale;
import java.util.Map;

@Mapper
public interface ContentMapper {

    MindsetBlockDto toDto(MindsetBlock block, @Context Locale locale);

    TestimonialDto toDto(Testimonial testimonial, @Context Locale locale);

    default String localize(Map<String, String> values, @Context Locale locale) {
        return LocalizedText.resolve(values, locale);
    }
}
