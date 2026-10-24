package com.Lumina.controller.content;

import com.Lumina.dto.content.*;
import com.Lumina.service.content.LessonService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/courses/{courseId}/lessons")
@RequiredArgsConstructor
public class LessonController {
    private final LessonService service;

    @GetMapping
    public List<LessonResponse> list(@PathVariable UUID courseId) { return service.list(courseId); }

    @GetMapping("/{lessonId}")
    public LessonResponse get(@PathVariable UUID courseId, @PathVariable UUID lessonId) {
        return service.get(courseId, lessonId);
    }

    @PostMapping
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<LessonResponse> create(@PathVariable UUID courseId, @Valid @RequestBody LessonRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(courseId, request));
    }

    @PutMapping("/{lessonId}")
    @PreAuthorize("hasRole('MENTOR')")
    public LessonResponse update(@PathVariable UUID courseId, @PathVariable UUID lessonId,
                                 @Valid @RequestBody LessonRequest request) {
        return service.update(courseId, lessonId, request);
    }

    @DeleteMapping("/{lessonId}")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<Void> delete(@PathVariable UUID courseId, @PathVariable UUID lessonId) {
        service.delete(courseId, lessonId);
        return ResponseEntity.noContent().build();
    }
}
