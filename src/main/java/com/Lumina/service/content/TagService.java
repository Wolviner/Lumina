package com.Lumina.service.content;

import com.Lumina.dto.content.*;
import com.Lumina.dto.common.PagedResponse;
import org.springframework.data.domain.Pageable;
import java.util.UUID;

public interface TagService {
    PagedResponse<TagResponse> list(Pageable pageable);
    TagResponse get(UUID id);
    TagResponse create(TagRequest request);
    TagResponse update(UUID id, TagRequest request);
    void delete(UUID id);
}
