package com.Lumina.service.content;

import com.Lumina.dto.content.*;
import com.Lumina.dto.common.PagedResponse;
import org.springframework.data.domain.Pageable;
import java.util.UUID;

public interface CategoryService {
    PagedResponse<CategoryResponse> list(Pageable pageable);
    CategoryResponse get(UUID id);
    CategoryResponse create(CategoryRequest request);
    CategoryResponse update(UUID id, CategoryRequest request);
    void delete(UUID id);
}
