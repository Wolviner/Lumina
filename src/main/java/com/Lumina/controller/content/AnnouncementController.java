package com.Lumina.controller.content;

import com.Lumina.dto.content.*;
import com.Lumina.dto.common.PagedResponse;
import com.Lumina.service.content.AnnouncementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@RestController
@RequestMapping("/api/v1/courses/{courseId}/announcements")
@RequiredArgsConstructor
public class AnnouncementController {
    private final AnnouncementService service;

    @GetMapping
    public PagedResponse<AnnouncementResponse> list(@PathVariable UUID courseId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        Pageable validated = ContentPageable.create(page, size, "createdAt,desc", Set.of("createdAt"));
        return service.list(courseId, PageRequest.of(validated.getPageNumber(), validated.getPageSize(),
                Sort.by(Sort.Order.desc("isPinned"), Sort.Order.desc("createdAt"))));
    }

    @GetMapping("/{id}")
    public AnnouncementResponse get(@PathVariable UUID courseId, @PathVariable UUID id) {
        return service.get(courseId, id);
    }

    @PostMapping
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<AnnouncementResponse> create(@PathVariable UUID courseId, @Valid @RequestBody AnnouncementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(courseId, request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MENTOR')")
    public AnnouncementResponse update(@PathVariable UUID courseId, @PathVariable UUID id,
                                   @Valid @RequestBody AnnouncementRequest request) {
        return service.update(courseId, id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<Void> delete(@PathVariable UUID courseId, @PathVariable UUID id) {
        service.delete(courseId, id);
        return ResponseEntity.noContent().build();
    }
}
