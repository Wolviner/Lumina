package com.Lumina.controller.content;

import com.Lumina.dto.content.*;
import com.Lumina.service.content.MaterialService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1/courses/{courseId}/materials")
@RequiredArgsConstructor
public class MaterialController {
    private final MaterialService service;

    @GetMapping("/{id}/download")
    public MaterialDownloadResponse download(@PathVariable UUID courseId, @PathVariable UUID id) {
        return service.download(courseId, id);
    }

    @GetMapping
    public List<MaterialResponse> list(@PathVariable UUID courseId) {
        return service.list(courseId);
    }

    @GetMapping("/{id}")
    public MaterialResponse get(@PathVariable UUID courseId, @PathVariable UUID id) {
        return service.get(courseId, id);
    }

    @PostMapping
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<MaterialResponse> create(@PathVariable UUID courseId, @Valid @RequestBody MaterialRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(courseId, request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MENTOR')")
    public MaterialResponse update(@PathVariable UUID courseId, @PathVariable UUID id,
                                   @Valid @RequestBody MaterialRequest request) {
        return service.update(courseId, id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<Void> delete(@PathVariable UUID courseId, @PathVariable UUID id) {
        service.delete(courseId, id);
        return ResponseEntity.noContent().build();
    }
}
