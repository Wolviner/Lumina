package com.Lumina.service.content;

import com.Lumina.dto.content.*;
import java.util.*;

public interface MaterialService {
    List<MaterialResponse> list(UUID courseId);
    MaterialResponse get(UUID courseId, UUID id);
    MaterialDownloadResponse download(UUID courseId, UUID id);
    MaterialResponse create(UUID courseId, MaterialRequest request);
    MaterialResponse update(UUID courseId, UUID id, MaterialRequest request);
    void delete(UUID courseId, UUID id);
}
