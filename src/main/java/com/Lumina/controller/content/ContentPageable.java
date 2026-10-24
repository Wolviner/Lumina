package com.Lumina.controller.content;

import org.springframework.data.domain.*;
import java.util.Set;

final class ContentPageable {
    private ContentPageable() {}

    static Pageable create(int page, int size, String sort, Set<String> allowedProperties) {
        if (page < 0 || size < 1) throw new IllegalArgumentException("Page must be non-negative and size must be positive");
        String[] parts = sort.split(",", -1);
        if (parts.length > 2 || !allowedProperties.contains(parts[0])
                || (parts.length == 2 && !parts[1].equalsIgnoreCase("asc") && !parts[1].equalsIgnoreCase("desc"))) {
            throw new IllegalArgumentException("Unsupported sort field or direction");
        }
        Sort.Direction direction = parts.length == 2 ? Sort.Direction.fromString(parts[1]) : Sort.Direction.DESC;
        return PageRequest.of(page, Math.min(size, 100), Sort.by(direction, parts[0]));
    }
}
