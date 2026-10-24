package com.Lumina.dto.common;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data @Builder
public class PagedResponse<T> {
    public static <T> PagedResponse<T> from(org.springframework.data.domain.Page<T> page) {
        return PagedResponse.<T>builder().content(page.getContent()).pageNumber(page.getNumber())
                .pageSize(page.getSize()).totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages()).last(page.isLast()).build();
    }
    private List<T> content;
    private int pageNumber;
    private int pageSize;
    private long totalElements;
    private int totalPages;
    private boolean last;
}
