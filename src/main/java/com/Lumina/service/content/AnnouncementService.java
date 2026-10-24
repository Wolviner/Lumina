package com.Lumina.service.content;

import com.Lumina.dto.content.*;
import com.Lumina.dto.common.PagedResponse;
import org.springframework.data.domain.Pageable;
import java.util.UUID;

public interface AnnouncementService {
    PagedResponse<AnnouncementResponse> list(UUID courseId, Pageable pageable);
    AnnouncementResponse get(UUID courseId, UUID id);
    AnnouncementResponse create(UUID courseId, AnnouncementRequest request);
    AnnouncementResponse update(UUID courseId, UUID id, AnnouncementRequest request);
    void delete(UUID courseId, UUID id);
}
