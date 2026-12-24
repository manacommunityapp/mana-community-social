package com.manacommunity.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.data.domain.Page;

import java.util.List;

public record PageResponse<T>(
    List<T> content,
    long totalElements,
    int totalPages,
    int page,
    int size,
    @JsonProperty("number") int number,
    boolean last,
    boolean first
) {
    public static <T> PageResponse<T> of(Page<T> springPage) {
        return new PageResponse<>(
            springPage.getContent(),
            springPage.getTotalElements(),
            springPage.getTotalPages(),
            springPage.getNumber(),
            springPage.getSize(),
            springPage.getNumber(),
            springPage.isLast(),
            springPage.isFirst()
        );
    }
}
