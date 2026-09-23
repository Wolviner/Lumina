// com.Lumina.controller.content.CourseController.java
package com.Lumina.controller.content;

import com.Lumina.dto.common.PagedResponse;
import com.Lumina.dto.course.*;
import com.Lumina.service.content.CourseService;
import com.Lumina.util.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/courses")
@RequiredArgsConstructor
public class CourseController {

    private final CourseService courseService;

    // ==================== PUBLIC ENDPOINTS ====================

    @GetMapping
    public ResponseEntity<PagedResponse<CourseSummaryResponse>> listPublishedCourses(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            CourseSearchRequest searchRequest) {

        Pageable pageable = createPageable(page, size, sort);
        // Force public only
        searchRequest.setIsPublished(true);

        return ResponseEntity.ok(courseService.searchCourses(searchRequest, pageable));
    }

    @GetMapping("/search")
    public ResponseEntity<PagedResponse<CourseSummaryResponse>> searchCourses(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            CourseSearchRequest searchRequest) {

        Pageable pageable = createPageable(page, size, sort);
        return ResponseEntity.ok(courseService.searchCourses(searchRequest, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CourseResponse> getCourseById(@PathVariable UUID id) {
        UUID currentUserId = SecurityUtils.getCurrentUserId(); // null if anonymous
        return ResponseEntity.ok(courseService.getCourseById(id, currentUserId));
    }

    @GetMapping("/slug/{slug}")
    public ResponseEntity<CourseResponse> getCourseBySlug(@PathVariable String slug) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(courseService.getCourseBySlug(slug, currentUserId));
    }

    // ==================== MENTOR ENDPOINTS ====================

    @PostMapping
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<CourseResponse> createCourse(
            @Valid @RequestBody CourseCreateRequest request) {

        UUID mentorId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(courseService.createCourse(request, mentorId));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<CourseResponse> updateCourse(
            @PathVariable UUID id,
            @Valid @RequestBody CourseUpdateRequest request) {

        UUID mentorId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(courseService.updateCourse(id, request, mentorId));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<Void> deleteCourse(@PathVariable UUID id) {
        UUID mentorId = SecurityUtils.getCurrentUserId();
        courseService.deleteCourse(id, mentorId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/publish")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<CourseResponse> publishCourse(@PathVariable UUID id) {
        UUID mentorId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(courseService.publishCourse(id, mentorId));
    }

    @PatchMapping("/{id}/archive")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<CourseResponse> archiveCourse(@PathVariable UUID id) {
        UUID mentorId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(courseService.archiveCourse(id, mentorId));
    }

    @GetMapping("/mentor/my-courses")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<PagedResponse<CourseSummaryResponse>> getMyCourses(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort) {

        UUID mentorId = SecurityUtils.getCurrentUserId();
        Pageable pageable = createPageable(page, size, sort);
        return ResponseEntity.ok(courseService.getMentorCourses(mentorId, pageable));
    }

    // ==================== ADMIN ENDPOINTS ====================

    @GetMapping("/admin/all")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PagedResponse<CourseSummaryResponse>> getAllCourses(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            CourseSearchRequest searchRequest) {

        Pageable pageable = createPageable(page, size, "createdAt,desc");
        // Admin sees everything including drafts
        searchRequest.setIsPublished(null);
        return ResponseEntity.ok(courseService.searchCourses(searchRequest, pageable));
    }

    // ==================== HELPER ====================

    private Pageable createPageable(int page, int size, String sort) {
        String[] parts = sort.split(",");
        Sort.Direction direction = parts.length > 1 && parts[1].equalsIgnoreCase("asc")
                ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort sortObj = Sort.by(direction, parts[0]);
        return PageRequest.of(page, Math.min(size, 100), sortObj); // Cap at 100
    }
}