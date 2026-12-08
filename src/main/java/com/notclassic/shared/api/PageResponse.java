package com.notclassic.shared.api;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/** Page stable côté API : { content: [...], page: { number, size, totalElements, totalPages } }. */
public record PageResponse<T>(List<T> content, PageMeta page) {

    public record PageMeta(int number, int size, long totalElements, int totalPages) {
    }

    public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(),
                new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages()));
    }
}
