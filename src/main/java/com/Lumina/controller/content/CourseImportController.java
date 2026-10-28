package com.Lumina.controller.content;

import com.Lumina.entity.content.*;
import com.Lumina.repository.content.LessonRepository;
import com.Lumina.service.content.ContentAccessService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1/courses/{courseId}/import-videos")
@RequiredArgsConstructor
public class CourseImportController {
    private final ContentAccessService access;
    private final LessonRepository lessons;
    public record Input(@NotBlank @Size(max=500) String path, @NotBlank @Size(max=200) String title) {}
    public record Manifest(@NotEmpty @Size(max=500) List<@Valid Input> videos) {}
    public record Imported(String path, UUID lessonId, String title, UUID videoId) {}

    @PostMapping
    @PreAuthorize("hasRole('MENTOR')")
    @Transactional
    public List<Imported> importVideos(@PathVariable UUID courseId, @Valid @RequestBody Manifest manifest) {
        Course course = access.lockOwner(courseId);
        var existing = lessons.findByCourseIdOrderByPositionAscIdAsc(courseId);
        Map<String,Lesson> byPath = new HashMap<>();
        existing.forEach(lesson -> { if (lesson.getImportPath() != null) byPath.put(lesson.getImportPath(), lesson); });
        int position = existing.stream().mapToInt(Lesson::getPosition).max().orElse(-1) + 1;
        Set<String> seen = new HashSet<>();
        List<Imported> result = new ArrayList<>();
        for (Input input : manifest.videos()) {
            String path = input.path();
            if (path.startsWith("/") || path.contains("\\") || path.contains(":") || Arrays.asList(path.split("/", -1)).stream().anyMatch(p -> p.isBlank() || p.equals("..") || p.equals("."))
                    || !path.toLowerCase(Locale.ROOT).matches(".*\\.(mp4|mov|mkv|webm)$") || !seen.add(path))
                throw new IllegalArgumentException("Invalid or duplicate video path");
            Lesson lesson = byPath.get(path);
            if (lesson == null) {
                lesson = lessons.save(Lesson.builder().course(course).title(input.title().trim())
                        .position(position++).importPath(path).build());
            }
            result.add(new Imported(path, lesson.getId(), lesson.getTitle(), lesson.getVideo() == null ? null : lesson.getVideo().getId()));
        }
        lessons.flush();
        course.setTotalLessons(lessons.findByCourseIdOrderByPositionAscIdAsc(courseId).size());
        return result;
    }
}
