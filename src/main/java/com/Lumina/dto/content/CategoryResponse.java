package com.Lumina.dto.content;

import java.util.UUID;

public record CategoryResponse(UUID id, String name, String slug, String description,
                               String icon, UUID parentId, Integer displayOrder) {}
